package com.praveenpuglia.cleansms

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Exports and imports text messages in SMS Backup & Restore's XML format, the format most Android SMS
 * apps and tools read (https://synctech.com.au/sms-backup-restore/fields-in-xml-backup-files/):
 *
 *   <smses count="2" backup_set="…" backup_date="…" type="full">
 *     <sms protocol="0" address="+919876543210" date="1764400000000" type="1" subject="null" body="Hi"
 *          toa="null" sc_toa="null" service_center="null" read="1" status="-1" locked="0" date_sent="0"
 *          sub_id="1" readable_date="29 Nov 2026 10:13:20 am" />
 *   </smses>
 *
 * Export then import gives the same messages back: type, read state, both dates, status, lock and SIM.
 * Stars live outside Android's SMS store, so a starred message also carries `clean_sms_starred="1"`,
 * which other apps ignore. MMS are not exported; on import they're counted and skipped. Nothing leaves
 * the phone except into the file the user picked.
 */
object SmsBackup {
    data class ImportResult(val imported: Int, val alreadyThere: Int, val skippedMms: Int, val unreadable: Int)

    /** Thrown when Clean SMS isn't the default SMS app: Android lets only that app write messages. */
    class NotDefaultSmsApp : Exception()

    private const val STARRED = "clean_sms_starred"
    private const val NULL = "null"
    private const val BATCH = 200

    private val columns = arrayOf(
        Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT, Telephony.Sms.TYPE,
        Telephony.Sms.SUBJECT, Telephony.Sms.BODY, Telephony.Sms.SERVICE_CENTER, Telephony.Sms.READ,
        Telephony.Sms.STATUS, Telephony.Sms.LOCKED, Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.PROTOCOL,
    )

    /** Writes every SMS, oldest first. Returns how many. Blocking: call off the main thread. */
    fun export(context: Context, out: OutputStream, onProgress: (done: Int, total: Int) -> Unit): Int {
        val starred = StarredMessages.ids(context)
        val readable = SimpleDateFormat("d MMM yyyy h:mm:ss a", Locale.ENGLISH)
        val writer = out.bufferedWriter(Charsets.UTF_8)
        var written = 0
        context.contentResolver.query(Telephony.Sms.CONTENT_URI, columns, null, null, "${Telephony.Sms.DATE} ASC")?.use { c ->
            val total = c.count
            writer.write("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\n")
            writer.write("<!--File Created By Clean SMS on ${readable.format(Date())}-->\n")
            writer.write("<smses count=\"$total\" backup_set=\"${UUID.randomUUID()}\" backup_date=\"${System.currentTimeMillis()}\" type=\"full\">\n")
            fun text(column: String) = c.getColumnIndex(column).takeIf { it >= 0 }?.let(c::getString)
            while (c.moveToNext()) {
                val date = text(Telephony.Sms.DATE)?.toLongOrNull() ?: 0L
                writer.write("  <sms")
                attr(writer, "protocol", text(Telephony.Sms.PROTOCOL) ?: "0")
                attr(writer, "address", text(Telephony.Sms.ADDRESS) ?: NULL)
                attr(writer, "date", date.toString())
                attr(writer, "type", text(Telephony.Sms.TYPE) ?: "1")
                attr(writer, "subject", text(Telephony.Sms.SUBJECT) ?: NULL)
                attr(writer, "body", text(Telephony.Sms.BODY).orEmpty())
                attr(writer, "toa", NULL)
                attr(writer, "sc_toa", NULL)
                attr(writer, "service_center", text(Telephony.Sms.SERVICE_CENTER) ?: NULL)
                attr(writer, "read", text(Telephony.Sms.READ) ?: "1")
                attr(writer, "status", text(Telephony.Sms.STATUS) ?: "-1")
                attr(writer, "locked", text(Telephony.Sms.LOCKED) ?: "0")
                attr(writer, "date_sent", text(Telephony.Sms.DATE_SENT) ?: "0")
                attr(writer, "sub_id", text(Telephony.Sms.SUBSCRIPTION_ID) ?: "-1")
                attr(writer, "readable_date", readable.format(Date(date)))
                if (text(Telephony.Sms._ID)?.toLongOrNull() in starred) attr(writer, STARRED, "1")
                writer.write(" />\n")
                written++
                if (written % 100 == 0) onProgress(written, total)
            }
            writer.write("</smses>\n")
            onProgress(written, total)
        }
        writer.flush()
        return written
    }

    /** The attribute escaped as SMS Backup & Restore does: line breaks and other control characters as character references. */
    private fun attr(writer: java.io.Writer, name: String, value: String) {
        writer.write(" ")
        writer.write(name)
        writer.write("=\"")
        writer.write(escape(value))
        writer.write("\"")
    }

    internal fun escape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                ch < ' ' -> append("&#").append(ch.code).append(';') // \n as &#10;, and the rare control character
                else -> append(ch)
            }
        }
    }

    /**
     * Adds the backup's messages that aren't on the phone yet (same type, number, time and text), as read
     * or unread as they were and already seen, so none of them arrive as new or notify. Blocking: call off
     * the main thread.
     */
    fun import(context: Context, input: InputStream, onProgress: (done: Int, total: Int) -> Unit): ImportResult {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) throw NotDefaultSmsApp()
        val existing = existingKeys(context)
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            // Older SMS Backup & Restore files carry control characters as references XML 1.0 forbids
            runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
            setInput(input, null)
        }
        var total = 0
        var done = 0
        var imported = 0
        var alreadyThere = 0
        var mms = 0
        var unreadable = 0
        val batch = mutableListOf<ContentValues>()
        val newlyStarred = mutableListOf<Long>()
        fun flush() {
            if (batch.isEmpty()) return
            imported += context.contentResolver.bulkInsert(Telephony.Sms.CONTENT_URI, batch.toTypedArray())
            batch.clear()
        }
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "smses" -> total = parser.getAttributeValue(null, "count")?.toIntOrNull() ?: 0
                "mms" -> mms++
                "sms" -> {
                    done++
                    val values = values(parser)
                    when {
                        values == null -> unreadable++
                        !existing.add(key(values)) -> alreadyThere++
                        parser.getAttributeValue(null, STARRED) == "1" -> {
                            // Starred: inserted alone, so its new id can be starred again
                            flush()
                            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull()?.let {
                                newlyStarred += it
                                imported++
                            }
                        }
                        else -> {
                            batch += values
                            if (batch.size >= BATCH) flush()
                        }
                    }
                    if (done % 100 == 0) onProgress(done, maxOf(total, done))
                }
            }
        }
        flush()
        newlyStarred.forEach { StarredMessages.toggle(context, it) }
        onProgress(done, maxOf(total, done))
        return ImportResult(imported, alreadyThere, mms, unreadable)
    }

    /** One <sms> as provider values, or null without the fields SMS Backup & Restore itself requires. */
    private fun values(parser: XmlPullParser): ContentValues? {
        fun attr(name: String) = parser.getAttributeValue(null, name)?.takeUnless { it == NULL }
        val address = attr("address") ?: return null
        val date = attr("date")?.toLongOrNull() ?: return null
        val type = attr("type")?.toIntOrNull() ?: return null
        val read = attr("read")?.toIntOrNull() ?: return null
        val body = parser.getAttributeValue(null, "body") ?: return null
        return ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.READ, read)
            put(Telephony.Sms.SEEN, 1) // never "new": nothing to announce for a restored message
            put(Telephony.Sms.BODY, body)
            attr("date_sent")?.toLongOrNull()?.let { put(Telephony.Sms.DATE_SENT, it) }
            attr("status")?.toIntOrNull()?.let { put(Telephony.Sms.STATUS, it) }
            attr("locked")?.toIntOrNull()?.let { put(Telephony.Sms.LOCKED, it) }
            attr("sub_id")?.toIntOrNull()?.let { put(Telephony.Sms.SUBSCRIPTION_ID, it) }
            attr("protocol")?.toIntOrNull()?.let { put(Telephony.Sms.PROTOCOL, it) }
            attr("service_center")?.let { put(Telephony.Sms.SERVICE_CENTER, it) }
            attr("subject")?.let { put(Telephony.Sms.SUBJECT, it) }
        }
    }

    private fun key(values: ContentValues) = key(
        values.getAsInteger(Telephony.Sms.TYPE), values.getAsString(Telephony.Sms.ADDRESS),
        values.getAsLong(Telephony.Sms.DATE), values.getAsString(Telephony.Sms.BODY),
    )

    private fun key(type: Int?, address: String?, date: Long?, body: String?) = "$type\u0000$address\u0000$date\u0000$body"

    private fun existingKeys(context: Context): MutableSet<String> {
        val keys = HashSet<String>()
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.TYPE, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) keys += key(c.getInt(0), c.getString(1), c.getLong(2), c.getString(3))
        }
        return keys
    }
}

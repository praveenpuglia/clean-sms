package com.praveenpuglia.cleansms

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.provider.Telephony
import android.util.Log
import androidx.core.database.sqlite.transaction
import androidx.core.net.toUri
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * One thing the user deleted: a message, or a whole conversation ([isConversation]) with its [count] messages.
 * [snippet] is the message's text, or that of the conversation's newest one.
 */
data class TrashEntry(
    val id: Long,
    val isConversation: Boolean,
    val count: Int,
    val trashedAt: Long,
    val address: String,
    val snippet: String,
    val hasUnread: Boolean,
) {
    fun daysLeft(now: Long): Int =
        TimeUnit.MILLISECONDS.toDays(trashedAt + Trash.KEEP_MS - now + TimeUnit.DAYS.toMillis(1) - 1).toInt().coerceAtLeast(0)
}

/**
 * Deleted messages, kept for 30 days. Android's SMS store has no trash, so each message's columns are copied
 * into a database of our own, and written back as they were on restore, star included. The copy is saved before
 * the original is deleted, so a failure in between leaves the message in both places, never in neither.
 *
 * The database sits in noBackupFilesDir: deleted messages never go into a cloud backup. Everything here blocks;
 * call it off the main thread.
 */
object Trash {
    const val KEEP_DAYS = 30
    val KEEP_MS = TimeUnit.DAYS.toMillis(KEEP_DAYS.toLong())

    private const val TAG = "Trash"
    private const val TABLE = "trash"
    private const val ENTRY = "entry"
    private const val CONVERSATION = "is_conversation"
    private const val TRASHED_AT = "trashed_at"
    private const val STARRED = "starred"
    private const val BATCH = 200

    /** What makes a message what it is. Its id and thread are Android's to assign, from the address. */
    private val smsColumns = listOf(
        Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT, Telephony.Sms.TYPE, Telephony.Sms.SUBJECT,
        Telephony.Sms.BODY, Telephony.Sms.SERVICE_CENTER, Telephony.Sms.READ, Telephony.Sms.SEEN, Telephony.Sms.STATUS,
        Telephony.Sms.LOCKED, Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.PROTOCOL, Telephony.Sms.ERROR_CODE,
        Telephony.Sms.REPLY_PATH_PRESENT,
    )
    private val textColumns = setOf(Telephony.Sms.ADDRESS, Telephony.Sms.SUBJECT, Telephony.Sms.BODY, Telephony.Sms.SERVICE_CENTER)

    private var helper: SQLiteOpenHelper? = null

    @Synchronized
    private fun db(context: Context): SQLiteDatabase = (helper ?: object : SQLiteOpenHelper(
        context.applicationContext, File(context.noBackupFilesDir, "trash.db").path, null, 1,
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            val sms = smsColumns.joinToString { "$it ${if (it in textColumns) "TEXT" else "INTEGER"}" }
            db.execSQL(
                "CREATE TABLE $TABLE (_id INTEGER PRIMARY KEY AUTOINCREMENT, $ENTRY INTEGER NOT NULL, " +
                    "$CONVERSATION INTEGER NOT NULL, $TRASHED_AT INTEGER NOT NULL, $STARRED INTEGER NOT NULL, $sms)",
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }.also { helper = it }).writableDatabase

    /** Moves whole conversations, one entry each. Returns the ids of the messages that left the phone's SMS store. */
    fun moveConversations(context: Context, conversations: Collection<Collection<Long>>): Set<Long> =
        conversations.flatMapTo(HashSet()) { move(context, "${Telephony.Sms.THREAD_ID} IN (${it.joinToString(",")})", asConversation = true) }

    /** Moves single messages, one entry each. Returns the ids of those that left the phone's SMS store. */
    fun moveMessages(context: Context, messageIds: Collection<Long>): Set<Long> =
        messageIds.chunked(BATCH).flatMapTo(HashSet()) { move(context, "${Telephony.Sms._ID} IN (${it.joinToString(",")})", asConversation = false) }

    private fun move(context: Context, selection: String, asConversation: Boolean): Set<Long> {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return emptySet() // Android would ignore the delete
        return try {
            val db = db(context)
            val starred = StarredMessages.ids(context)
            val threads = HashMap<Long, MutableList<Long>>() // thread to its message ids
            val rows = HashMap<Long, Long>() // message id to trash row
            db.transaction {
                var entry = DatabaseUtils.longForQuery(db, "SELECT IFNULL(MAX($ENTRY), 0) FROM $TABLE", null) + 1
                val now = System.currentTimeMillis()
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    (smsColumns + Telephony.Sms._ID + Telephony.Sms.THREAD_ID).toTypedArray(),
                    selection, null, null,
                )?.use { c ->
                    val idIndex = c.getColumnIndexOrThrow(Telephony.Sms._ID)
                    val threadIndex = c.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                    while (c.moveToNext()) {
                        val id = c.getLong(idIndex)
                        val values = smsValues(c).apply {
                            put(ENTRY, entry)
                            put(CONVERSATION, if (asConversation) 1 else 0)
                            put(TRASHED_AT, now)
                            put(STARRED, if (id in starred) 1 else 0)
                        }
                        rows[id] = db.insertOrThrow(TABLE, null, values)
                        threads.getOrPut(c.getLong(threadIndex)) { mutableListOf() } += id
                        if (!asConversation) entry++
                    }
                }
            }
            try {
                // Through the conversation, so Android updates it, or removes it with its last message. By id, so
                // a message that arrived since the copy, or an MMS (which we can't restore), isn't lost.
                threads.forEach { (thread, ids) ->
                    ids.chunked(BATCH).forEach {
                        context.contentResolver.delete("content://sms/conversations/$thread".toUri(), "${Telephony.Sms._ID} IN (${it.joinToString(",")})", null)
                    }
                }
            } finally {
                // Whatever is still on the phone wasn't deleted, so it isn't in the trash either
                val left = stillThere(context, rows.keys)
                deleteRows(db, left.map(rows::getValue))
                rows.keys.removeAll(left)
                StarredMessages.remove(context, rows.keys)
            }
            rows.keys
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't move to trash: ${e.javaClass.simpleName}")
            emptySet()
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Couldn't move to trash: ${e.javaClass.simpleName}")
            emptySet()
        } catch (e: SQLiteException) {
            Log.w(TAG, "Couldn't move to trash: ${e.javaClass.simpleName}")
            emptySet()
        }
    }

    private fun stillThere(context: Context, ids: Collection<Long>): Set<Long> = ids.chunked(BATCH).flatMapTo(HashSet()) { chunk ->
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID), "${Telephony.Sms._ID} IN (${chunk.joinToString(",")})", null, null,
        )?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }.orEmpty()
    }

    /** Most recently deleted first. */
    fun entries(context: Context): List<TrashEntry> {
        purge(context)
        // With MAX(date), SQLite takes the other columns from that newest message
        return db(context).rawQuery(
            "SELECT $ENTRY, $CONVERSATION, COUNT(*), $TRASHED_AT, ${Telephony.Sms.ADDRESS}, ${Telephony.Sms.BODY}, " +
                "MIN(${Telephony.Sms.READ}), MAX(${Telephony.Sms.DATE}) FROM $TABLE GROUP BY $ENTRY ORDER BY $TRASHED_AT DESC, $ENTRY DESC",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        TrashEntry(
                            id = c.getLong(0),
                            isConversation = c.getInt(1) == 1,
                            count = c.getInt(2),
                            trashedAt = c.getLong(3),
                            address = c.getString(4).orEmpty(),
                            snippet = c.getString(5).orEmpty(),
                            hasUnread = c.getInt(6) == 0,
                        ),
                    )
                }
            }
        }
    }

    /** An entry's messages, oldest first, under the trash's own ids, and which of those were starred. */
    fun messages(context: Context, entryId: Long): Pair<List<Message>, Set<Long>> {
        val simSlots = SimSlots.resolver(context)
        val starred = HashSet<Long>()
        val messages = db(context).query(TABLE, null, "$ENTRY = $entryId", null, null, null, "${Telephony.Sms.DATE} ASC").use { c ->
            fun long(column: String) = c.getColumnIndexOrThrow(column).let { if (c.isNull(it)) null else c.getLong(it) }
            fun text(column: String) = c.getString(c.getColumnIndexOrThrow(column)).orEmpty()
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(c.getColumnIndexOrThrow("_id"))
                    if (long(STARRED) == 1L) starred += id
                    val subscription = long(Telephony.Sms.SUBSCRIPTION_ID)?.toInt()?.takeIf { it >= 0 }
                    add(
                        Message(
                            id = id,
                            threadId = -1L,
                            address = text(Telephony.Sms.ADDRESS),
                            body = text(Telephony.Sms.BODY),
                            date = long(Telephony.Sms.DATE) ?: 0L,
                            type = long(Telephony.Sms.TYPE)?.toInt() ?: Telephony.Sms.MESSAGE_TYPE_INBOX,
                            subscriptionId = subscription,
                            simSlot = subscription?.let(simSlots::slotFor),
                            status = long(Telephony.Sms.STATUS)?.toInt() ?: -1,
                        ),
                    )
                }
            }
        }
        return messages to starred
    }

    /** Puts the entries' messages back as they were. Returns how many; 0 when Clean SMS isn't the default SMS app. */
    fun restore(context: Context, entryIds: Collection<Long>): Int {
        // Android pretends to accept writes from other apps, and we'd drop the only copy
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return 0
        val db = db(context)
        val resolver = context.contentResolver
        var restored = 0
        val batchRows = mutableListOf<Long>()
        val batch = mutableListOf<ContentValues>()
        fun flush() {
            if (batch.isEmpty()) return
            val inserted = resolver.bulkInsert(Telephony.Sms.CONTENT_URI, batch.toTypedArray())
            restored += inserted
            // Short of all of them we can't tell which are missing: better a duplicate later than a lost message
            if (inserted == batch.size) deleteRows(db, batchRows)
            batch.clear()
            batchRows.clear()
        }
        try {
            entryIds.forEach { entry ->
                db.query(TABLE, null, "$ENTRY = $entry", null, null, null, "${Telephony.Sms.DATE} ASC").use { c ->
                    while (c.moveToNext()) {
                        val row = c.getLong(c.getColumnIndexOrThrow("_id"))
                        if (c.getInt(c.getColumnIndexOrThrow(STARRED)) == 1) {
                            // Inserted alone, so its new id can be starred again
                            val id = resolver.insert(Telephony.Sms.CONTENT_URI, smsValues(c))?.lastPathSegment?.toLongOrNull() ?: continue
                            StarredMessages.toggle(context, id)
                            deleteRows(db, listOf(row))
                            restored++
                        } else {
                            batch += smsValues(c)
                            batchRows += row
                            if (batch.size >= BATCH) flush()
                        }
                    }
                }
            }
            flush()
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't restore: ${e.javaClass.simpleName}")
        } catch (e: SQLiteException) {
            Log.w(TAG, "Couldn't restore: ${e.javaClass.simpleName}")
        }
        return restored
    }

    fun deleteForever(context: Context, entryIds: Collection<Long>) {
        entryIds.chunked(BATCH).forEach { db(context).delete(TABLE, "$ENTRY IN (${it.joinToString(",")})", null) }
    }

    /** Drops what has been here for 30 days. */
    fun purge(context: Context, now: Long = System.currentTimeMillis()) {
        db(context).delete(TABLE, "$TRASHED_AT <= ${now - KEEP_MS}", null)
    }

    private fun deleteRows(db: SQLiteDatabase, rows: Collection<Long>) =
        rows.chunked(BATCH).forEach { db.delete(TABLE, "_id IN (${it.joinToString(",")})", null) }

    private fun smsValues(c: Cursor) = ContentValues().apply {
        smsColumns.forEach { column ->
            val i = c.getColumnIndexOrThrow(column)
            when {
                c.isNull(i) -> putNull(column)
                column in textColumns -> put(column, c.getString(i))
                else -> put(column, c.getLong(i))
            }
        }
    }
}

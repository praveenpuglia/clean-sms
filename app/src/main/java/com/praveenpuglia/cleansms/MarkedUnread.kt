package com.praveenpuglia.cleansms

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import android.util.Log
import androidx.core.content.edit

/**
 * "Mark as unread" for messages already seen. Android only knows read and unread, so the ids are kept here too:
 * those conversations look unread, but don't count the message as a new one.
 */
object MarkedUnread {
    private const val PREFS = "marked_unread"
    private const val KEY_IDS = "ids"
    private const val TAG = "MarkedUnread"

    fun ids(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_IDS, emptySet()).orEmpty().mapNotNull(String::toLongOrNull).toSet()

    /**
     * Marks the received ones of [messageIds], and the last received message of each of [conversations] (one row's
     * thread ids each). Returns whether any changed. Blocking: call off the main thread.
     */
    fun mark(context: Context, conversations: Collection<Collection<Long>>, messageIds: Collection<Long>): Boolean = try {
        val chosen = messageIds + conversations.mapNotNull { threads ->
            query(context, "${Telephony.Sms.THREAD_ID} IN (${threads.joinToString(",")})").firstOrNull()
        }
        val changed = chosen.distinct().chunked(200).flatMap { chunk ->
            val received = query(context, "${Telephony.Sms._ID} IN (${chunk.joinToString(",")}) AND ${Telephony.Sms.READ} = 1")
            if (received.isNotEmpty()) {
                context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    ContentValues().apply { put(Telephony.Sms.READ, 0) },
                    "${Telephony.Sms._ID} IN (${received.joinToString(",")})",
                    null,
                )
            }
            received
        }
        // Forget the ones read or deleted since
        val still = ids(context).chunked(200).flatMap { query(context, "${Telephony.Sms._ID} IN (${it.joinToString(",")}) AND ${Telephony.Sms.READ} = 0") }
        prefs(context).edit { putStringSet(KEY_IDS, (still + changed).mapTo(HashSet(), Long::toString)) }
        changed.isNotEmpty()
    } catch (error: SecurityException) {
        Log.w(TAG, "Can't mark unread: ${error.javaClass.simpleName}")
        false
    }

    /** Received messages only: opening a conversation never marks sent ones read. Newest first. */
    private fun query(context: Context, selection: String): List<Long> =
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID), selection, null, "${Telephony.Sms.DATE} DESC",
        )?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }.orEmpty()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

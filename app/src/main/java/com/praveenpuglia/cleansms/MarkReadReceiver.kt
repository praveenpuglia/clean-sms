package com.praveenpuglia.cleansms

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** "Mark as read" on an SMS notification: marks the sender's whole thread read and dismisses it. */
open class MarkReadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1))
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        if (threadId < 0) return
        val pending = goAsync() // provider write off the main thread
        val appContext = context.applicationContext
        scope.launch {
            try {
                markThreadRead(appContext, threadId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        private const val TAG = "MarkRead"
        private val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
                Log.e(TAG, "Mark read failed: ${e.javaClass.simpleName}")
            },
        )

        /** Marks every unread message in [threadId] read. Blocking: call off the main thread. */
        fun markThreadRead(context: Context, threadId: Long) {
            try {
                context.contentResolver.update(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    ContentValues().apply { put(Telephony.Sms.READ, 1) },
                    "thread_id = ? AND read = 0",
                    arrayOf(threadId.toString()),
                )
            } catch (error: RuntimeException) {
                Log.w(TAG, "Failed to mark thread read: ${error.javaClass.simpleName}")
            }
            dismissSettledNotifications(context)
        }

        /**
         * Dismisses message notifications whose thread has no unread SMS left, after the messages
         * were read or deleted in the app. Blocking: call off the main thread.
         */
        fun dismissSettledNotifications(context: Context) {
            val notifications = context.getSystemService(NotificationManager::class.java) ?: return
            notifications.activeNotifications.forEach { posted ->
                val threadId = posted.notification.extras.getLong(EXTRA_THREAD_ID, -1L)
                if (threadId >= 0 && !hasUnread(context, threadId)) notifications.cancel(posted.tag, posted.id)
            }
        }

        private fun hasUnread(context: Context, threadId: Long): Boolean = try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "thread_id = ? AND read = 0",
                arrayOf(threadId.toString()),
                null,
            )?.use { it.moveToFirst() } ?: true
        } catch (error: SecurityException) {
            true // can't tell, so keep the notification
        }
    }
}

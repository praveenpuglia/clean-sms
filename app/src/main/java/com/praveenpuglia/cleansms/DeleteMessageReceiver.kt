package com.praveenpuglia.cleansms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Delete" on an SMS notification: moves the message it shows to Trash, then dismisses it. */
class DeleteMessageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L)
        if (messageId < 0) return
        val notificationId = intent.getIntExtra(MarkReadReceiver.EXTRA_NOTIFICATION_ID, -1)
        val pending = goAsync() // provider and database writes off the main thread
        val appContext = context.applicationContext
        scope.launch {
            try {
                val deleted = Trash.moveMessages(appContext, listOf(messageId)).isNotEmpty()
                // If it failed, the notification stays, so the message isn't missed
                if (deleted) NotificationManagerCompat.from(appContext).cancel(notificationId)
                withContext(Dispatchers.Main) {
                    val text = if (deleted) R.string.toast_messages_deleted else R.string.toast_messages_delete_failed
                    Toast.makeText(appContext, text, Toast.LENGTH_SHORT).show()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        private const val TAG = "DeleteMessage"
        private val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
                Log.e(TAG, "Delete failed: ${e.javaClass.simpleName}")
            },
        )
    }
}

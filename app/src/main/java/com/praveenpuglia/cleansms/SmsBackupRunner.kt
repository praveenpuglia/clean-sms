package com.praveenpuglia.cleansms

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Runs one export or import at a time, for the life of the process, so it carries on if Settings is
 * closed. [progress] and [outcome] are Compose state for the Backup section.
 */
object SmsBackupRunner {
    data class Progress(val importing: Boolean, val done: Int, val total: Int)

    sealed interface Outcome {
        data class Exported(val messages: Int) : Outcome
        data class Imported(val result: SmsBackup.ImportResult) : Outcome
        data object NotDefaultSmsApp : Outcome
        data object Failed : Outcome
    }

    private const val TAG = "SmsBackup"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var progress by mutableStateOf<Progress?>(null)
        private set
    var outcome by mutableStateOf<Outcome?>(null)
        private set

    fun export(context: Context, to: Uri) = run(importing = false) {
        val app = context.applicationContext
        val out = app.contentResolver.openOutputStream(to, "wt") ?: throw IOException("can't open the file")
        out.use { Outcome.Exported(SmsBackup.export(app, it) { done, total -> progress = Progress(false, done, total) }) }
    }

    fun import(context: Context, from: Uri) = run(importing = true) {
        val app = context.applicationContext
        val input = app.contentResolver.openInputStream(from) ?: throw IOException("can't open the file")
        input.use { Outcome.Imported(SmsBackup.import(app, it) { done, total -> progress = Progress(true, done, total) }) }
    }

    private fun run(importing: Boolean, work: () -> Outcome) {
        if (progress != null) return
        outcome = null
        progress = Progress(importing, 0, 0)
        scope.launch {
            outcome = try {
                work()
            } catch (e: SmsBackup.NotDefaultSmsApp) {
                Outcome.NotDefaultSmsApp
            } catch (e: IOException) {
                Log.w(TAG, "Backup file failed: ${e.javaClass.simpleName}")
                Outcome.Failed
            } catch (e: SecurityException) {
                Log.w(TAG, "No permission for the backup file or messages")
                Outcome.Failed
            } catch (e: org.xmlpull.v1.XmlPullParserException) {
                Log.w(TAG, "Not a readable backup file")
                Outcome.Failed
            } finally {
                progress = null
            }
        }
    }
}

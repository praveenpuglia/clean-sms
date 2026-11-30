package com.praveenpuglia.cleansms.highlights

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The money entries, shared by every screen for the life of the process: each SMS is parsed once, and
 * a refresh only reads messages that arrived since. The last result stays on screen while it runs.
 * ponytail: memory only, so a cold start parses everything again; persist [parsed] if that gets slow.
 */
object MoneyStore {
    var entries by mutableStateOf<List<MoneyEntry>?>(null)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    private val parsed = HashMap<Long, MoneyEntry?>()
    private val lock = Mutex()

    suspend fun refresh(context: Context) = lock.withLock {
        try {
            entries = withContext(Dispatchers.IO) { MoneyLedger.load(context.applicationContext, parsed) }
            loadFailed = false
        } catch (e: SecurityException) {
            Log.w(TAG, "Can't read SMS for Highlights")
            loadFailed = true
        }
    }

    private const val TAG = "Highlights"
}

/** Highlights state for one screen, backed by [MoneyStore]. */
class HighlightsViewModel(application: Application) : AndroidViewModel(application) {
    val entries: List<MoneyEntry>? get() = MoneyStore.entries
    val loadFailed: Boolean get() = MoneyStore.loadFailed

    fun reload() {
        viewModelScope.launch { MoneyStore.refresh(getApplication()) }
    }

    /** Opens the SMS [entry] was read from. */
    fun openSource(entry: MoneyEntry, start: (android.content.Intent) -> Unit) {
        viewModelScope.launch {
            start(withContext(Dispatchers.IO) { sourceMessageIntent(getApplication(), entry.threadId, entry.address, entry.messageId) })
        }
    }
}

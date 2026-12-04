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
import java.time.LocalDate

/**
 * The money entries, bills and train trips, shared by every screen for the life of the process: each SMS is parsed once, and
 * a refresh only reads messages that arrived since. The last result stays on screen while it runs.
 * ponytail: memory only, so a cold start parses everything again; persist [parsed] if that gets slow.
 */
object MoneyStore {
    var entries by mutableStateOf<List<MoneyEntry>?>(null)
        private set
    /** The bills that need attention now (Highlights), and every bill found (the Bills screen). */
    var bills by mutableStateOf<List<BillEntry>?>(null)
        private set
    var billHistory by mutableStateOf<List<BillEntry>?>(null)
        private set
    /** Every train trip found, latest journey first (the Travel screen); Highlights shows the upcoming ones. */
    var trips by mutableStateOf<List<TrainTrip>?>(null)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    private val parsed = HashMap<Long, MoneyEntry?>()
    private val parsedBills = HashMap<Long, BillEntry?>()
    private val parsedTrains = HashMap<Long, TravelBook.Found?>()
    private val lock = Mutex()

    suspend fun refresh(context: Context) = lock.withLock {
        try {
            val (money, found, train) = withContext(Dispatchers.IO) {
                val app = context.applicationContext
                Triple(MoneyLedger.load(app, parsed), BillBook.load(app, parsedBills), TravelBook.load(app, parsedTrains))
            }
            val today = LocalDate.now()
            entries = money
            bills = BillBook.current(found, money, today)
            billHistory = BillBook.history(found, money, today)
            trips = TravelBook.trips(train)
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
    val bills: List<BillEntry>? get() = MoneyStore.bills
    val billHistory: List<BillEntry>? get() = MoneyStore.billHistory
    val trips: List<TrainTrip>? get() = MoneyStore.trips
    val loadFailed: Boolean get() = MoneyStore.loadFailed

    fun reload() {
        viewModelScope.launch { MoneyStore.refresh(getApplication()) }
    }

    /** Opens the SMS [entry] was read from. */
    fun openSource(entry: MoneyEntry, start: (android.content.Intent) -> Unit) = open(entry.threadId, entry.address, entry.messageId, start)

    /** Opens one of the messages [trip] was put together from. */
    fun openTripMessage(message: TripMessage, start: (android.content.Intent) -> Unit) = open(message.threadId, message.address, message.messageId, start)

    /** Opens the SMS [bill] was read from. */
    fun openBill(bill: BillEntry, start: (android.content.Intent) -> Unit) = open(bill.threadId, bill.address, bill.messageId, start)

    private fun open(threadId: Long, address: String, messageId: Long, start: (android.content.Intent) -> Unit) {
        viewModelScope.launch {
            start(withContext(Dispatchers.IO) { sourceMessageIntent(getApplication(), threadId, address, messageId) })
        }
    }
}

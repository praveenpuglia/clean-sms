package com.praveenpuglia.cleansms.highlights

import android.content.Context
import android.provider.Telephony
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class TripStatus { CONFIRMED, RAC, WAITLISTED, CANCELLED }

/** A message a trip was put together from, to open again. */
data class TripMessage(val messageId: Long, val threadId: Long, val address: String, val date: Long, val kind: TrainUpdateKind)

/** One train ticket (PNR), from its booking, chart, status, running-late and cancellation messages. */
data class TrainTrip(
    val pnr: String,
    val trainNumber: String?,
    val date: LocalDate,
    val from: String?,
    val to: String?,
    val travelClass: String?,
    val departure: LocalTime?,
    /** The latest seats or waiting-list positions, one per passenger. */
    val seats: List<String>,
    val farePaise: Long?,
    val status: TripStatus,
    val chartPrepared: Boolean,
    /** "01:20" from the latest running-late alert. */
    val lateBy: String?,
    /** Oldest first. */
    val messages: List<TripMessage>,
)

/** Train trips from IRCTC and Indian Railways messages. Reads only the SMS provider; nothing is stored or sent. */
object TravelBook {
    private const val ID_BATCH = 500
    private val pnr = Regex("""(?i)\bPNR\b""")

    /** One parsed message: what it says, and where it is. */
    data class Found(val update: TrainUpdate, val message: TripMessage)

    /**
     * Every train message, parsed. Blocking; call off the main thread. [parsed] remembers each message id's
     * result (null: not a train message) so a reload parses only new messages.
     */
    fun load(context: Context, parsed: MutableMap<Long, Found?>): List<Found> {
        data class Meta(val threadId: Long, val address: String, val date: Long)

        val metas = linkedMapOf<Long, Meta>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE),
            null, null, null,
        )?.use { c ->
            val id = c.getColumnIndex(Telephony.Sms._ID)
            val thread = c.getColumnIndex(Telephony.Sms.THREAD_ID)
            val address = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val date = c.getColumnIndex(Telephony.Sms.DATE)
            if (listOf(id, thread, address, date).any { it < 0 }) return emptyList()
            while (c.moveToNext()) {
                val from = c.getString(address) ?: continue
                if (TravelSenders.institutionFor(context, from) == null) continue
                metas[c.getLong(id)] = Meta(c.getLong(thread), from, c.getLong(date))
            }
        }
        parsed.keys.retainAll(metas.keys)

        metas.keys.filter { it !in parsed }.chunked(ID_BATCH).forEach { ids ->
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY),
                "${Telephony.Sms._ID} IN (${ids.joinToString(",") { "?" }})",
                ids.map { it.toString() }.toTypedArray(),
                null,
            )?.use { c ->
                val id = c.getColumnIndex(Telephony.Sms._ID)
                val body = c.getColumnIndex(Telephony.Sms.BODY)
                if (id < 0 || body < 0) return@use
                while (c.moveToNext()) {
                    val messageId = c.getLong(id)
                    val meta = metas[messageId] ?: continue
                    val update = c.getString(body)?.takeIf { pnr.containsMatchIn(it) }?.let { TrainParser.parse(it, meta.date.toLocalDate()) }
                    parsed[messageId] = update?.let { Found(it, TripMessage(messageId, meta.threadId, meta.address, meta.date, it.kind)) }
                }
            }
        }
        return metas.keys.mapNotNull { parsed[it] }
    }

    /** Every trip with a known journey date, latest journey first. */
    fun trips(found: List<Found>): List<TrainTrip> = found
        .groupBy { it.update.pnr }
        .mapNotNull { (pnr, forPnr) -> trip(pnr, forPnr.sortedBy { it.message.date }) }
        .sortedWith(compareByDescending<TrainTrip> { it.date }.thenByDescending { it.departure })

    /** Trips from today on, soonest first: the Highlights card. */
    fun upcoming(trips: List<TrainTrip>, today: LocalDate): List<TrainTrip> =
        trips.filter { it.date >= today }.sortedWith(compareBy<TrainTrip> { it.date }.thenBy { it.departure })

    private fun trip(pnr: String, found: List<Found>): TrainTrip? {
        val updates = found.map { it.update }
        // A boarding-station change moves the start of the journey; the newest message wins for each field
        val details = updates.filter { it.kind != TrainUpdateKind.LATE && it.kind != TrainUpdateKind.CANCELLED }
        fun <T> latest(field: (TrainUpdate) -> T?): T? = details.asReversed().firstNotNullOfOrNull(field)
        val date = latest { it.date } ?: return null
        val seats = details.lastOrNull { it.seats.isNotEmpty() }?.seats.orEmpty()
        val status = when {
            updates.any { it.kind == TrainUpdateKind.CANCELLED } -> TripStatus.CANCELLED
            seats.any { "WL" in it } -> TripStatus.WAITLISTED
            seats.any { it.startsWith("RAC") } -> TripStatus.RAC
            else -> TripStatus.CONFIRMED
        }
        return TrainTrip(
            pnr = pnr,
            trainNumber = latest { it.trainNumber } ?: updates.firstNotNullOfOrNull { it.trainNumber },
            date = date,
            from = latest { it.from },
            to = latest { it.to },
            travelClass = latest { it.travelClass },
            departure = latest { it.departure },
            seats = seats,
            farePaise = updates.firstNotNullOfOrNull { it.farePaise },
            status = status,
            chartPrepared = updates.any { it.kind == TrainUpdateKind.CHART },
            lateBy = updates.lastOrNull { it.kind == TrainUpdateKind.LATE }?.lateBy,
            messages = found.map { it.message },
        )
    }

    private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
}

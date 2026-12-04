package com.praveenpuglia.cleansms.highlights

import java.time.LocalDate
import java.time.LocalTime

/** What one train message says about a PNR. */
enum class TrainUpdateKind { BOOKED, CHART, STATUS, BOARDING, LATE, CANCELLED }

/**
 * One IRCTC or Indian Railways message about a ticket. Fields a message doesn't carry are null; a trip
 * is put together from every message with the same PNR.
 */
data class TrainUpdate(
    val pnr: String,
    val kind: TrainUpdateKind,
    val trainNumber: String? = null,
    val date: LocalDate? = null,
    /** Station codes: "SBC", "MAS". */
    val from: String? = null,
    val to: String? = null,
    /** "SL", "3A", "CC"… */
    val travelClass: String? = null,
    val departure: LocalTime? = null,
    /** One per passenger: "B4 32", "WL 12", "RAC 5". Names are never kept. */
    val seats: List<String> = emptyList(),
    val farePaise: Long? = null,
    /** "01:20" (hours:minutes) when the train is running late. */
    val lateBy: String? = null,
)

/**
 * Reads IRCTC booking and cancellation messages and Indian Railways chart, status and running-late
 * alerts. Their formats are fixed by the Railways, so the rules are strict: a message is read only
 * when it has a PNR in a known layout. Only call it for registered IRCTC or Indian Railways senders.
 */
object TrainParser {

    fun parse(body: String, receivedOn: LocalDate): TrainUpdate? {
        val text = body.replace(Regex("""\r\n?"""), "\n")
        cancelled.find(text)?.let { m -> return TrainUpdate(m.groupValues.drop(1).first { it.isNotEmpty() }, TrainUpdateKind.CANCELLED) }
        late.find(text)?.let { m ->
            return TrainUpdate(m.groupValues[1], TrainUpdateKind.LATE, trainNumber = m.groupValues[2], lateBy = m.groupValues[3])
        }
        boarding.find(text)?.let { m ->
            return TrainUpdate(
                m.groupValues[1], TrainUpdateKind.BOARDING, from = m.groupValues[2].uppercase(),
                date = BillParser.toDate(m.groupValues[3], receivedOn), departure = time(m.groupValues[4]),
            )
        }
        booking.find(text)?.let { m -> return booked(m, text, receivedOn) }
        chart.find(text)?.let { m -> return charted(m, text, receivedOn) }
        return null
    }

    private const val STATION = """([A-Za-z]{2,5})"""
    private const val CLASS = """([0-9A-Za-z]{1,3})"""
    private const val DAY = """(\d{1,2}-\d{1,2}-\d{2,4})"""

    // "PNR:1234567890,TRN:12951,DOJ:12-12-26,3A,SBC-MAS,DP:06:40,Boarding at SBC only,\n[name]+1,B4 32,B4 33,\nFare:2450,C Fee:17.7+PG"
    private val booking = Regex(
        """(?i)\bPNR\s*:\s*(\d{10})\s*,\s*TRN\s*:\s*(\d{4,5})\s*,\s*DOJ\s*:\s*$DAY\s*,\s*$CLASS\s*,\s*$STATION\s*-\s*$STATION\s*,\s*DP\s*:\s*(\d{1,2}:\d{2}|N\.?\s*A\.?)""",
    )

    // "PNR-1234567890\nTrn:12951\nDt:12-12-26 Dep.Time-06:40 Hrs.\nFrm SBC to MAS\nCls:3A\nP1-B4,32\nP2-B4,33\nBoarding at SBC only\nChart Prepared"
    private val chart = Regex(
        """(?i)\bPNR\s*-\s*(\d{10})\s+Trn\s*:\s*(\d{4,5})\s+Dt\s*:\s*$DAY(?:\s*Dep\.?\s*Time\s*-\s*(\d{1,2}:\d{2})\s*Hrs\.?)?\s+(?:Fro?m\s+)?$STATION\s+to\s+$STATION\s+Cls\s*:\s*$CLASS""",
    )
    private val passenger = Regex("""(?im)^\s*P\d+\s*-\s*([A-Za-z0-9]+)\s*,?\s*(\d+)?\s*$""")
    private val chartPrepared = Regex("""(?i)\bchart prepared\b""")

    // "PNR:1234567890,Trn: 12951 is running late by 01:20 hrs at XYZ."
    private val late = Regex("""(?i)\bPNR\s*:\s*(\d{10})\s*,\s*Trn\s*:\s*(\d{4,5})\s+is\s+(?:running\s+)?late\s+by\s+(\d{1,2}:\d{2})\s*hrs""")

    // "PNR 1234567890 ticket cancelled. Amt 1,234 will be refunded…", "Your Ticket Cancelled. PNR,\n1234567890, No Amount…"
    private val cancelled = Regex("""(?i)\bPNR\s*[:,]?\s*(\d{10})\s*,?\s*ticket\s+cancelled\b|\bticket\s+cancelled\.?\s*PNR\s*[:,]?\s*(\d{10})\b""")

    // "Boarding Station for PNR 1234567890 has been changed successfully. Your new Boarding Station KSR BENGALURU - SBC. Your new Boarding Date 12-Dec-26 06:40"
    private val boarding = Regex(
        """(?i)\bBoarding Station for PNR\s*(\d{10})\s+has been \w+ successfully\.\s*Your \w+ Boarding Station\b[^\n]{0,60}?-\s*$STATION\s*\.\s*Your \w+ Boarding Date\s+(\d{1,2}-[A-Za-z]{3,9}-\d{2,4})(?:\s+(\d{1,2}:\d{2}))?""",
    )

    private val fare = Regex("""(?i)\bFare\s*:\s*(\d[\d,]*(?:\.\d{1,2})?)""")
    // A seat or a waiting-list position: "B4 32", "S10 7", "WL 12", "RAC 5", "RLWL 3", "CNF"
    private val seat = Regex("""(?i)^(?:[A-Z]{1,2}\d{1,2}\s+\d{1,3}|[A-Z]{0,4}WL\s*\d{1,4}|RAC\s*\d{1,4}|CNF|RQWL\s*\d{1,4})$""")

    private fun booked(m: MatchResult, text: String, receivedOn: LocalDate): TrainUpdate {
        val (pnr, train, day, cls, from, to, dp) = m.destructured
        // The passengers line follows "Boarding at …," and ends before "Fare:": "[name]+1,B4 32,B4 33,"
        val afterBoarding = text.substring(m.range.last + 1).substringAfter('\n', "").substringBefore("Fare", "").substringBefore("fare")
        val seats = afterBoarding.split(',', '\n').map { it.trim() }.filter { seat.matches(it) }.map { it.uppercase().replace(Regex("""\s+"""), " ") }
        return TrainUpdate(
            pnr, TrainUpdateKind.BOOKED, train, BillParser.toDate(day, receivedOn), from.uppercase(), to.uppercase(), cls.uppercase(),
            time(dp), seats, fare.find(text)?.let { MoneyParser.toPaise(it.groupValues[1]) },
        )
    }

    private fun charted(m: MatchResult, text: String, receivedOn: LocalDate): TrainUpdate {
        val pnr = m.groupValues[1]
        val seats = passenger.findAll(text.substring(m.range.last + 1)).map { p ->
            listOf(p.groupValues[1], p.groupValues[2]).filter { it.isNotEmpty() }.joinToString(" ").uppercase()
        }.toList()
        return TrainUpdate(
            pnr, if (chartPrepared.containsMatchIn(text)) TrainUpdateKind.CHART else TrainUpdateKind.STATUS,
            m.groupValues[2], BillParser.toDate(m.groupValues[3], receivedOn), m.groupValues[5].uppercase(), m.groupValues[6].uppercase(),
            m.groupValues[7].uppercase(), time(m.groupValues[4]), seats,
        )
    }

    private fun time(raw: String): LocalTime? = Regex("""(\d{1,2}):(\d{2})""").matchEntire(raw.trim())?.let {
        runCatching { LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }.getOrNull()
    }
}

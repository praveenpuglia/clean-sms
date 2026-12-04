package com.praveenpuglia.cleansms.highlights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** IRCTC and Indian Railways message shapes, with every PNR, train, name and amount made up. */
class TrainParserTest {
    private val received = LocalDate.of(2026, 11, 20)
    private val journey = LocalDate.of(2026, 12, 12)

    private fun parse(body: String) = TrainParser.parse(body, received)

    @Test
    fun readsBookings() {
        assertEquals(
            TrainUpdate("4512345678", TrainUpdateKind.BOOKED, "12951", journey, "SBC", "MAS", "3A", LocalTime.of(6, 40), listOf("B4 32", "B4 33"), 2_450_00),
            parse("PNR:4512345678,TRN:12951,DOJ:12-12-26,3A,SBC-MAS,DP:06:40,Boarding at SBC only,\nAsha Rao+1,B4 32,B4 33,\nFare:2450,C Fee:17.7+PG.-IRCTC"),
        )
        assertEquals(
            listOf("WL 12", "WL 13"),
            parse("PNR:4512345678,Trn:12951,DOJ:12-12-26,CC,SBC-MAS,Dp:06:40,Boarding at SBC only,\nAsha Rao+1,WL 12,WL 13,\nFare:1450,C Fee:17.7+PG\n-IRCTC")?.seats,
        )
        val rac = parse("PNR:4512345678,Trn:12951,DOJ:12-12-26,3A,SBC-MAS,Dp:N.A.,Boarding at SBC only,\nAsha Rao,RAC 5,\nFare:1450,C Fee:17.7+PG.\n-IRCTC")
        assertEquals(listOf(null, listOf("RAC 5")), listOf(rac?.departure, rac?.seats))
    }

    @Test
    fun readsChartsStatusLateAndCancellations() {
        assertEquals(
            TrainUpdate("4512345678", TrainUpdateKind.CHART, "12951", journey, "SBC", "MAS", "3A", LocalTime.of(6, 40), listOf("B4 32", "B4 33")),
            parse(
                "PNR-4512345678\nTrn:12951\nDt:12-12-26 Dep.Time-06:40 Hrs.\nFrm SBC to MAS\nCls:3A\nP1-B4,32\nP2-B4,33\nBoarding at SBC only\nChart Prepared\n" +
                    "Rate for coach cleanliness: https://example.in/c?u=ab\nFor Help call 139 IR-CRIS",
            ),
        )
        val status = parse("PNR-4512345678\nTrn:12951\nDt:12-12-26\nSBC to MAS\nCls:CC\nP1-WL,12\nCurrent status may change after chart preparation\nFor Help call 139 IR-CRIS")
        assertEquals(listOf(TrainUpdateKind.STATUS, listOf("WL 12")), listOf(status?.kind, status?.seats))
        assertEquals(
            TrainUpdate("4512345678", TrainUpdateKind.LATE, trainNumber = "12951", lateBy = "01:20"),
            parse("PNR:4512345678,Trn: 12951 is running late by 01:20 hrs at KPD.It may arrive at MAS at 11:40. Check status at https://example.in or call 139.IR-CRIS"),
        )
        listOf(
            "PNR 4512345678 ticket cancelled. Amt 1,234 will be refunded within 5-7 days. Please check your account/card from which this ticket was booked.-IRCTC",
            "Your Ticket Cancelled. PNR,\n4512345678, No Amount will be refunded.-IRCTC",
        ).forEach { assertEquals(it, TrainUpdate("4512345678", TrainUpdateKind.CANCELLED), parse(it)) }
    }

    @Test
    fun aBoardingStationChangeMovesTheStartOfTheTrip() {
        val change = parse("Boarding Station for PNR 4512345678 has been changed successfully. Your new Boarding Station KRISHNARAJAPURM - KJM. Your new Boarding Date 12-Dec-26 06:58-IRCTC")
        assertEquals(TrainUpdate("4512345678", TrainUpdateKind.BOARDING, from = "KJM", date = journey, departure = LocalTime.of(6, 58)), change)
        val booking = parse("PNR:4512345678,TRN:12951,DOJ:12-12-26,3A,SBC-MAS,DP:06:40,Boarding at SBC only,\nAsha Rao,B4 32,\nFare:2450,C Fee:17.7+PG.-IRCTC")!!
        val trip = TravelBook.trips(
            listOf(
                TravelBook.Found(booking, TripMessage(1, 1, "JD-IRCTCi-S", 1, booking.kind)),
                TravelBook.Found(change!!, TripMessage(2, 1, "JD-IRCTCi-S", 2, change.kind)),
            ),
        ).single()
        assertEquals(listOf("KJM", "MAS", LocalTime.of(6, 58)), listOf(trip.from, trip.to, trip.departure))
    }

    @Test
    fun ignoresMessagesThatOnlyMentionAPnr() {
        listOf(
            "Dear Customer, PNR 4512345678; TI Insurance Policy issued; Premium Rs. 0.45. For policy visit https://example.in -Acme General",
            "Dear Asha Rao, Your meal plan booked for your journey with PNR 4512345678 is - Passengers 2,2-No Meal. Have a happy journey. -IRCTC",
            "Dear Asha Rao,Don't forget to order food for your train journey - click https://example.in/ab/4512345678 to order.-IRCTC",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun aTripIsEveryMessageForItsPnr() {
        fun found(id: Long, date: Long, body: String) = parse(body)!!.let { TravelBook.Found(it, TripMessage(id, 1, "JD-IRCTCi-S", date, it.kind)) }
        val booking = found(1, 1, "PNR:4512345678,TRN:12951,DOJ:12-12-26,3A,SBC-MAS,DP:06:40,Boarding at SBC only,\nAsha Rao+1,WL 3,WL 4,\nFare:2450,C Fee:17.7+PG.-IRCTC")
        val chart = found(2, 2, "PNR-4512345678\nTrn:12951\nDt:12-12-26 Dep.Time-06:40 Hrs.\nSBC to MAS\nCls:3A\nP1-B4,32\nP2-B4,33\nChart Prepared")
        val late = found(3, 3, "PNR:4512345678,Trn: 12951 is running late by 01:20 hrs at KPD.")
        val trip = TravelBook.trips(listOf(booking, chart, late)).single()
        assertEquals(listOf(TripStatus.CONFIRMED, listOf("B4 32", "B4 33"), true, "01:20", 2_450_00L, 3), listOf(trip.status, trip.seats, trip.chartPrepared, trip.lateBy, trip.farePaise, trip.messages.size))
        // Waitlisted before the chart; cancelled overrides everything
        assertEquals(TripStatus.WAITLISTED, TravelBook.trips(listOf(booking)).single().status)
        val cancelled = found(4, 4, "PNR 4512345678 ticket cancelled. Amt 2,450 will be refunded within 5-7 days.-IRCTC")
        assertEquals(TripStatus.CANCELLED, TravelBook.trips(listOf(booking, cancelled)).single().status)
        // Upcoming: from today, soonest first
        assertEquals(1, TravelBook.upcoming(listOf(trip), LocalDate.of(2026, 12, 12)).size)
        assertEquals(0, TravelBook.upcoming(listOf(trip), LocalDate.of(2026, 12, 13)).size)
    }
}

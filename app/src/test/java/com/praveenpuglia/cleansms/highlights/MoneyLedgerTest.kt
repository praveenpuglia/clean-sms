package com.praveenpuglia.cleansms.highlights

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyLedgerTest {
    private val hdfc = Institution("hdfc", "HDFC Bank")
    private val day = 24 * 60 * 60 * 1000L

    private fun entry(
        id: Long, date: Long, direction: Direction, rupees: Long, instrument: Instrument,
        bill: Boolean = false, balance: Long? = null, tail: String = if (instrument == Instrument.CARD) "4521" else "1234",
        topUp: Boolean = false,
    ) = MoneyEntry(
        messageId = id, threadId = 1, address = "AD-HDFCBK-S", institution = hdfc, date = date,
        txn = MoneyTxn(direction, rupees * 100, instrument, tail, null, balance?.times(100), null, null, bill, topUp),
    )

    @Test
    fun aShortTailJoinsTheOneAccountItCanBelongTo() {
        val merged = MoneyLedger.mergeShortTails(
            listOf(
                entry(1, day, Direction.DEBIT, 1, Instrument.ACCOUNT, tail = "9001"),
                entry(2, day, Direction.DEBIT, 1, Instrument.ACCOUNT, tail = "001"), // joins 9001
                entry(3, day, Direction.DEBIT, 1, Instrument.ACCOUNT, tail = "7002"),
                entry(4, day, Direction.DEBIT, 1, Instrument.ACCOUNT, tail = "8002"),
                entry(5, day, Direction.DEBIT, 1, Instrument.ACCOUNT, tail = "002"), // 7002 or 8002: stays
                entry(6, day, Direction.DEBIT, 1, Instrument.CARD, tail = "001"), // a card, not the account
            ),
        )
        assertEquals(listOf("9001", "9001", "7002", "8002", "002", "001"), merged.map { it.txn.accountTail })
    }

    @Test
    fun aCardBillPaymentAndTheDebitThatPaidItAreNotSpending() {
        val linked = MoneyLedger.linkOwnTransfers(
            listOf(
                entry(1, 10 * day, Direction.CREDIT, 18_420, Instrument.CARD, bill = true),
                entry(2, 9 * day, Direction.DEBIT, 18_420, Instrument.ACCOUNT), // paid it
                entry(3, 2 * day, Direction.DEBIT, 18_420, Instrument.ACCOUNT), // same amount, too early
                entry(4, 10 * day, Direction.DEBIT, 486, Instrument.ACCOUNT),
                entry(5, 10 * day, Direction.DEBIT, 2_150, Instrument.CARD), // a card spend is spending
            ),
        )
        assertEquals(listOf(1L, 2L), linked.filter { it.ownTransfer }.map { it.messageId })
        // 18,420 (the unmatched early debit) + 486 + 2,150 spent; the card payment is no income
        assertEquals(21_056L * 100 to 0L, MoneyLedger.totals(linked, 0, 11 * day))
    }

    @Test
    fun totalsCountOnlyTheWindowAndLeaveOutOwnTransfers() {
        val entries = MoneyLedger.linkOwnTransfers(
            listOf(
                entry(1, 5 * day, Direction.DEBIT, 486, Instrument.ACCOUNT),
                entry(2, 6 * day, Direction.CREDIT, 1_05_000, Instrument.ACCOUNT),
                entry(3, 6 * day, Direction.DEBIT, 5_000, Instrument.ACCOUNT, bill = true),
                entry(4, 40 * day, Direction.DEBIT, 999, Instrument.ACCOUNT),
            ),
        )
        assertEquals(486L * 100 to 1_05_000L * 100, MoneyLedger.totals(entries, 0, 30 * day))
    }

    @Test
    fun balancesTakeTheNewestAlertPerAccount() {
        val balances = MoneyLedger.balances(
            listOf(
                entry(1, 5 * day, Direction.DEBIT, 486, Instrument.ACCOUNT, balance = 50_000),
                entry(2, 7 * day, Direction.DEBIT, 100, Instrument.ACCOUNT, balance = 49_900),
                entry(3, 8 * day, Direction.DEBIT, 100, Instrument.CARD),
            ),
        )
        assertEquals(listOf(49_900L * 100), balances.map { it.balancePaise })
    }

    @Test
    fun topUpsAreNotSpendingAndWalletsHaveBalances() {
        val wallet = MoneyEntry(
            messageId = 9, threadId = 1, address = "AD-iPaytm-S", institution = Institution("paytm", "Paytm", walletOnly = true), date = day,
            txn = MoneyTxn(Direction.CREDIT, 500 * 100, Instrument.WALLET, "", null, 850 * 100, null, null, topUp = true),
        )
        val bankSide = entry(10, day, Direction.DEBIT, 500, Instrument.ACCOUNT, topUp = true)
        assertEquals(0L to 0L, MoneyLedger.totals(listOf(wallet, bankSide), 0, 2 * day))
        assertEquals(listOf(Instrument.WALLET to 850L * 100), MoneyLedger.balances(listOf(wallet)).map { it.instrument to it.balancePaise })
        // A wallet with no digits never joins another wallet's tail
        assertEquals("", MoneyLedger.mergeShortTails(listOf(wallet, wallet.copy(messageId = 11, txn = wallet.txn.copy(accountTail = "4521")))).first().txn.accountTail)
    }

    @Test
    fun aCollectedCardPaymentJoinsTheBanksOnlyCardPairsWithTheDebitAndYieldsToTheBanksOwnAlert() {
        val icici = Institution("icici_bank", "ICICI Bank")
        fun collected(id: Long, date: Long) = MoneyEntry(
            id, 1, "AX-AXISBK-S", icici, date,
            MoneyTxn(Direction.CREDIT, 4_120 * 100, Instrument.CARD, "", null, null, null, null, cardBillPayment = true, cardIssuer = "ICICI"),
        )
        val iciciCard = entry(2, day, Direction.DEBIT, 300, Instrument.CARD, tail = "7731").copy(institution = icici)
        val merged = MoneyLedger.mergeShortTails(listOf(collected(1, 5 * day), iciciCard))
        assertEquals("7731", merged.first().txn.accountTail)
        // The HDFC debit that paid it pairs with it: neither is spending
        val linked = MoneyLedger.linkOwnTransfers(merged + entry(3, 5 * day, Direction.DEBIT, 4_120, Instrument.ACCOUNT))
        assertEquals(0L to 0L, MoneyLedger.totals(linked.filter { it.messageId != 2L }, 0, 10 * day))
        // ICICI's own "payment received" for the same payment wins over the collector's copy
        val own = entry(4, 5 * day + 60_000, Direction.CREDIT, 4_120, Instrument.CARD, bill = true, tail = "7731").copy(institution = icici)
        assertEquals(listOf(4L), MoneyLedger.withoutRepeatedPayments(listOf(collected(1, 5 * day), own)).map { it.messageId })
    }

    @Test
    fun aCardPaidBeforeItsStatementSmsArrivedIsPaid() {
        val today = java.time.LocalDate.of(1970, 1, 28)
        // Statement SMS on day 18, due on the 30th; paid on day 12 from the bank's app, by another bank's collection
        val statement = billEntry(1, 18 * day, BillKind.CARD, 4_120, java.time.LocalDate.of(1970, 1, 30), "5512")
        val payment = MoneyEntry(
            2, 1, "AX-AXISBK-S", hdfc, 12 * day,
            MoneyTxn(Direction.CREDIT, 4_120 * 100, Instrument.CARD, "", null, null, null, null, cardBillPayment = true, cardIssuer = "HDFC"),
        )
        assertEquals(BillStatus.PAID, BillBook.withStatus(statement, listOf(payment), today).status)
        // Last month's payment, well before this cycle, doesn't count
        val lastMonth = entry(3, 1 * day - 20 * day, Direction.CREDIT, 4_120, Instrument.CARD, bill = true, tail = "5512")
        assertEquals(BillStatus.DUE, BillBook.withStatus(statement, listOf(lastMonth), today).status)
    }

    private fun billEntry(id: Long, date: Long, kind: BillKind, totalRupees: Long, due: java.time.LocalDate, tail: String) = BillEntry(
        messageId = id, threadId = 1, address = "AD-HDFCBK-S", sourceId = "hdfc", sourceName = "HDFC Bank", logo = null, date = date,
        bill = Bill(kind, totalRupees * 100, null, due, tail),
    )

    @Test
    fun billsArePaidFromCardPaymentsAfterTheStatementAndOverdueOtherwise() {
        val today = java.time.LocalDate.of(1970, 1, 20)
        val statement = billEntry(1, 5 * day, BillKind.CARD, 18_000, java.time.LocalDate.of(1970, 1, 25), "4521")
        val earlyPayment = entry(2, -30 * day, Direction.CREDIT, 18_000, Instrument.CARD, bill = true) // a cycle earlier: last month's
        assertEquals(BillStatus.DUE, BillBook.withStatus(statement, listOf(earlyPayment), today).status)
        val part = entry(3, 8 * day, Direction.CREDIT, 10_000, Instrument.CARD, bill = true)
        assertEquals(BillStatus.PARTLY_PAID, BillBook.withStatus(statement, listOf(part), today).status)
        val rest = entry(4, 9 * day, Direction.CREDIT, 8_000, Instrument.CARD, bill = true)
        val paid = BillBook.withStatus(statement, listOf(part, rest), today)
        assertEquals(BillStatus.PAID, paid.status)
        // The payments behind "paid" are kept, oldest first, so their messages can be opened
        assertEquals(listOf(3L, 4L), paid.payments.map { it.messageId })
        assertEquals(BillStatus.OVERDUE, BillBook.withStatus(statement, emptyList(), today.plusDays(10)).status)
        // A phone bill has no payment alert: past its date it's "passed", not overdue
        val phone = billEntry(5, 5 * day, BillKind.PHONE, 1_180, java.time.LocalDate.of(1970, 1, 10), "3210")
        assertEquals(BillStatus.PASSED, BillBook.withStatus(phone, emptyList(), today).status)
    }

    @Test
    fun remindersCountOnceAndGiveWayToTheCardsOwnStatement() {
        val today = java.time.LocalDate.of(1970, 1, 20)
        fun reminder(id: Long, rupees: Long, due: java.time.LocalDate) =
            billEntry(id, 10 * day, BillKind.CARD, rupees, due, "").let { it.copy(bill = it.bill.copy(issuer = "HDFC BANK")) }
        val jan25 = java.time.LocalDate.of(1970, 1, 25)
        val shown = BillBook.current(
            listOf(
                reminder(1, 18_000, jan25), reminder(2, 18_000, jan25), // the same bill reminded twice
                reminder(3, 9_000, java.time.LocalDate.of(1970, 1, 28)), // another card's bill
                reminder(4, 5_000, java.time.LocalDate.of(1970, 1, 30)),
                billEntry(5, 6 * day, BillKind.CARD, 5_000, java.time.LocalDate.of(1970, 1, 30), "4521"), // its statement
            ),
            listOf(entry(6, 12 * day, Direction.CREDIT, 9_000, Instrument.CARD, bill = true, tail = "6644")), // paid the 9,000
            today,
        )
        assertEquals(
            listOf(18_000L * 100 to BillStatus.DUE, 5_000L * 100 to BillStatus.DUE, 9_000L * 100 to BillStatus.PAID),
            shown.map { it.bill.totalPaise to it.status },
        )
    }

    @Test
    fun onePlanIsOneRowAndBillsDropOffByHowSureWeAreTheyrePaid() {
        val today = java.time.LocalDate.of(1970, 2, 15)
        fun phone(id: Long, due: java.time.LocalDate, tail: String, plan: String?) =
            billEntry(id, day, BillKind.PHONE, 2_499, due, tail).let { it.copy(bill = it.bill.copy(plan = plan)) }
        val shown = BillBook.current(
            listOf(
                phone(1, java.time.LocalDate.of(1970, 1, 20), "1207", "Airtel Black"), // last month, by account number
                phone(2, java.time.LocalDate.of(1970, 2, 20), "5531", "Airtel Black"), // this month, by mobile number
                phone(3, java.time.LocalDate.of(1970, 2, 5), "1111", null), // an unnamed connection, 10 days past: over a week
                billEntry(4, day, BillKind.CARD, 500, java.time.LocalDate.of(1970, 2, 10), "4521"), // paid, date passed
                billEntry(5, day, BillKind.CARD, 900, java.time.LocalDate.of(1970, 2, 10), "7731"), // unpaid, date passed
            ),
            listOf(entry(6, 2 * day, Direction.CREDIT, 500, Instrument.CARD, bill = true, tail = "4521")),
            today,
        )
        assertEquals(listOf(5L to BillStatus.OVERDUE, 2L to BillStatus.DUE), shown.map { it.messageId to it.status })
    }

    @Test
    fun historyHasEveryBillOnceNewestFirst() {
        val today = java.time.LocalDate.of(1970, 3, 1)
        val history = BillBook.history(
            listOf(
                billEntry(1, 1 * day, BillKind.CARD, 100, java.time.LocalDate.of(1970, 1, 20), "4521"),
                billEntry(2, 2 * day, BillKind.CARD, 100, java.time.LocalDate.of(1970, 1, 20), "4521"), // the same statement again
                billEntry(3, 31 * day, BillKind.CARD, 200, java.time.LocalDate.of(1970, 2, 20), "4521"),
                billEntry(4, 31 * day, BillKind.LOAN, 400, java.time.LocalDate.of(1970, 2, 5), "4419"),
            ),
            listOf(entry(5, 15 * day, Direction.CREDIT, 100, Instrument.CARD, bill = true, tail = "4521")),
            today,
        )
        assertEquals(listOf(3L, 4L, 2L), history.map { it.messageId })
        assertEquals(listOf(BillStatus.OVERDUE, BillStatus.OVERDUE, BillStatus.PAID), history.map { it.status })
    }

    @Test
    fun onlyTheLatestBillPerCardShowsAndStaleOnesDrop() {
        val today = java.time.LocalDate.of(1970, 3, 1)
        val bills = listOf(
            billEntry(1, 1 * day, BillKind.CARD, 100, java.time.LocalDate.of(1970, 1, 20), "4521"),
            billEntry(2, 31 * day, BillKind.CARD, 200, java.time.LocalDate.of(1970, 2, 20), "4521"),
            billEntry(3, 31 * day, BillKind.CARD, 300, java.time.LocalDate.of(1970, 3, 10), "7731"),
            billEntry(4, 1 * day, BillKind.LOAN, 400, java.time.LocalDate.of(1970, 1, 5), "4419"), // over 30 days past due
        )
        val shown = BillBook.current(bills, emptyList(), today)
        assertEquals(listOf(200L * 100, 300L * 100), shown.map { it.bill.totalPaise })
        assertEquals(listOf(BillStatus.OVERDUE, BillStatus.DUE), shown.map { it.status })
    }

    @Test
    fun rupeesShowPaiseOnlyWhenThereAreSome() {
        // Lakh grouping ("₹1,05,000") comes from Android's ICU; the JVM groups by thousands, so only paise are checked here
        assertEquals("₹486", formatRupees(48_600))
        assertEquals("₹486.50", formatRupees(48_650))
    }
}

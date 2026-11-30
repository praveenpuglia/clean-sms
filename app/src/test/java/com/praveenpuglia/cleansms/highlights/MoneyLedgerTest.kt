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
    fun rupeesShowPaiseOnlyWhenThereAreSome() {
        // Lakh grouping ("₹1,05,000") comes from Android's ICU; the JVM groups by thousands, so only paise are checked here
        assertEquals("₹486", formatRupees(48_600))
        assertEquals("₹486.50", formatRupees(48_650))
    }
}

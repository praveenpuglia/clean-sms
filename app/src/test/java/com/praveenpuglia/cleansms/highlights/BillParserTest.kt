package com.praveenpuglia.cleansms.highlights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Bill shapes seen on real phones, with banks' wording kept and every number, name and link made up. */
class BillParserTest {
    private val received = LocalDate.of(2026, 11, 20)

    private fun bill(body: String, telco: Boolean = false) = BillParser.parse(body, received, telco)

    @Test
    fun readsCardStatements() {
        assertEquals(
            Bill(BillKind.CARD, 12_480_00, 620_00, LocalDate.of(2026, 12, 5), "4521"),
            bill("HDFC Bank Credit Card XX4521 Statement:\nTotal due: Rs.12,480.00\nMin.due: Rs.620.00\nPay by 05-12-2026\nView: https://hdfcbk.io/HDFCBK/s/AbC1"),
        )
        assertEquals(
            Bill(BillKind.CARD, 4_120_50, 210_00, LocalDate.of(2026, 11, 12), "7731"),
            bill("ICICI Bank Credit Card XX7731 Statement is sent to ab*****yz@example.com. Total of Rs 4,120.50 or minimum of Rs 210.00 is due by 12-NOV-26."),
        )
        assertEquals(
            Bill(BillKind.CARD, 18_240_50, 912_00, LocalDate.of(2026, 12, 12), "8821"),
            bill("Your Club Acme: Credit Card XX8821 bill due by 12 Dec, 2026\nTotal Due: INR 18240.50\nMin Due: INR 912.00\nPay: https://idfcfr.in/IDFCFB/AbC1\nIDFC FIRST Bank"),
        )
        assertEquals(
            Bill(BillKind.CARD, 8_240_00, 412_00, LocalDate.of(2026, 12, 5), "4410"),
            bill("Statement for BOBCARD **4410 for NOV26 is generated. Pay Total: Rs 8240.00 or Min Due: Rs 412 by 05-12-26. View/Download Statement on Mobile App. Know more: bobcard.io/Pymt."),
        )
    }

    @Test
    fun readsLoanEmisAndPhoneBills() {
        assertEquals(
            Bill(BillKind.LOAN, 12_500_00, null, LocalDate.of(2026, 12, 5), "4419"),
            bill("Loan A/c *4419,Instalment Rs.12500 due on 05-12-26. Pl pay before due date to avoid overdue & penal charges.Ignore if paid-IndianBank"),
        )
        assertEquals(
            Bill(BillKind.PHONE, 1_180_00, null, LocalDate.of(2026, 12, 5), "3210", plan = "Airtel Postpaid"),
            bill(
                "Hi Asha, Airtel Postpaid bill for your registered number 9876543210 dated 12-Nov-2026 has been generated.\n\nTotal Payable Amount: Rs 1180.00 (Inclusive of tax)\nDue By: 05-Dec-26",
                telco = true,
            ),
        )
        assertEquals(
            Bill(BillKind.PHONE, 1_179_82, null, LocalDate.of(2026, 12, 21), "4321", plan = "Airtel Xstream"),
            bill("Airtel Xstream Bill: Your bill for 12345678904321 dated 01-Dec-2026 is ready.\n\nBill Amount: Rs. 1179.82 (incl. tax) | Due By: 21-Dec-2026", telco = true),
        )
    }

    @Test
    fun readsRemindersAboutAnotherBanksCardWithoutDigits() {
        val due = LocalDate.of(2026, 12, 12)
        listOf(
            "Alert! Your bill of Rs 18,240.50 for HDFC BANK CREDIT CARD is due on 12-12-2026. Ignore if already paid. Team IDFC FIRST Bank",
            "HDFC BANK CREDIT CARD bill of INR 18240.50 for consumer no. XX1234567890 is due on 12-12-2026. Pay on https://ccm.axis.bank.in/Ab/cd and get cashback - Axis Bank",
            "HDFC BANK CREDIT CARD bill of INR 18240.50 due on 12-12-26. Pay on https://ccm.axis.bank.in/Ab/cd and get cashback - Axis Bank",
        ).forEach { message ->
            assertEquals(message, Bill(BillKind.CARD, 18_240_50, null, due, tail = "", issuer = "HDFC BANK"), bill(message))
        }
    }

    @Test
    fun leavesOutChargesAndAlertsThatOnlyMentionDue() {
        listOf(
            // Spends, refunds, declines, AutoPay and fees
            "HSBC Credit Card xx4410 used at ACME STORE for INR 1299.00 on 21/11/26. Avl limit INR 245000.00; due INR 18000.00. Call +911234567890 to report fraud.",
            "AMAZON PAY IN E refund of Rs 499.00 credited to ICICI Bank Credit Card XX7731 on 18-NOV-26. Your total due Rs 3,621.50, minimum due Rs 180.00",
            "Your last ATM txn for card ending with ****4521 declined due to Insufficient Funds. Not you? SMS BLOCK to 9876543210 - Acme Bank",
            "AutoPay (E-mandate) Alert!\nFor:Acme Postpaid\nAmt Due: Rs.1180.00\nDate:05/12/2026\nVia: HDFC Bank CC 4521",
            "Annual fee for your Acme Bank Debit Card XX4521 due on 05-12-2026 for INR 590 will be debited from your account.",
            "123456 is your OTP for HDFC Bank NetBanking. OTP Expires at 10:42:10. NEVER share OTP.",
            // A telco message with no due date
            "Your plan Expired on 12-Aug-26 23:59 Hrs! Plan: Rs 349. Recharge now to keep using Jio.",
        ).forEach { message ->
            assertNull(message, bill(message, telco = message.contains("Jio")))
        }
    }

    @Test
    fun aPlanNamesTheSameAccountAcrossTemplates() {
        val byMobile = bill(
            "Hi Asha, Airtel Black bill for your registered number 9876543210 dated 12-Nov-2026 has been generated.\n\nTotal Payable Amount: Rs 2499.00\nDue By: 05-Dec-26",
            telco = true,
        )
        val byAccount = bill("Airtel Black Bill: Your bill for 12345678901207 dated 12-Oct-2026 is ready.\n\nBill Amount: Rs. 2499.00 | Due By: 05-Nov-2026", telco = true)
        assertEquals(listOf("Airtel Black", "Airtel Black"), listOf(byMobile?.plan, byAccount?.plan))
        // "Your Airtel bill" names no plan
        assertEquals(null, bill("Your Airtel bill for number 9876543210 is ready. Bill Amount: Rs. 499.00 | Due By: 05-Dec-2026", telco = true)?.plan)
    }

    @Test
    fun aDateWithoutAYearIsTheNextOneAfterTheMessage() {
        assertEquals(LocalDate.of(2026, 12, 5), BillParser.toDate("05 Dec", received))
        assertEquals(LocalDate.of(2027, 1, 5), BillParser.toDate("05-JAN", received))
        assertEquals(LocalDate.of(2026, 12, 12), BillParser.toDate("Dec 12, 2026", received))
        assertEquals(LocalDate.of(2026, 12, 12), BillParser.toDate("12DEC26", received))
    }
}

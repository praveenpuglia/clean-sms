package com.praveenpuglia.cleansms.highlights

import com.praveenpuglia.cleansms.highlights.Direction.CREDIT
import com.praveenpuglia.cleansms.highlights.Direction.DEBIT
import com.praveenpuglia.cleansms.highlights.Instrument.ACCOUNT
import com.praveenpuglia.cleansms.highlights.Instrument.CARD
import com.praveenpuglia.cleansms.highlights.Instrument.FASTAG
import com.praveenpuglia.cleansms.highlights.Instrument.WALLET
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Alerts in the formats Indian banks and card issuers send, with names, numbers and references made
 * up. Every expected field is checked, so a parser change that drifts on any one of them fails here.
 */
class MoneyParserTest {
    @Test
    fun aCardPaymentAnotherBankCollectedBelongsToTheNamedCardsBank() {
        val txn = (
            MoneyParser.parse(
                "Bill payment of INR 4,120.50 for ICICI Credit card and ref no. Q1234567890123 was received on Axis Bank InstaCollect. The BBPS reference no. is AB12CD34EF56.",
            ) as MoneyParse.Transaction
            ).txn
        assertEquals(listOf(CREDIT, 412_050L, CARD, "", true, "ICICI"), listOf(txn.direction, txn.amountPaise, txn.instrument, txn.accountTail, txn.cardBillPayment, txn.cardIssuer))
    }


    private data class Expect(
        val body: String,
        val direction: Direction,
        val rupees: String,
        val instrument: Instrument,
        val tail: String,
        val counterparty: String? = null,
        val balance: String? = null,
        val channel: Channel? = null,
        val reference: String? = null,
        val cardBillPayment: Boolean = false,
        val topUp: Boolean = false,
    )

    private val transactions = listOf(
        // HDFC Bank
        Expect(
            "Sent Rs.486.00\nFrom HDFC Bank A/C *4521\nTo SWIGGY\nOn 30/11/26\nRef 433512345678\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808",
            DEBIT, "486.00", ACCOUNT, "4521", "SWIGGY", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Update! INR 2,150.00 debited from HDFC Bank XX4521 on 26-NOV-26. Info: BPCL PETROL PUMP. Avl bal:INR 56,690.18",
            DEBIT, "2150.00", ACCOUNT, "4521", "BPCL PETROL PUMP", balance = "56690.18",
        ),
        Expect(
            "Credit Alert!\nRs.1,05,000.00 credited to HDFC Bank A/c XX4521 on 27-11-26 from VPA acme@hdfcbank (UPI 433598765432)",
            CREDIT, "105000.00", ACCOUNT, "4521", "acme@hdfcbank", channel = Channel.UPI, reference = "433598765432",
        ),
        Expect(
            "Rs.1,250.00 credited to A/c XX1234 by UPI from ANANYA R. Avl Bal: Rs.27,840.50",
            CREDIT, "1250.00", ACCOUNT, "1234", "ANANYA R", balance = "27840.50", channel = Channel.UPI,
        ),
        Expect(
            "Txn Rs.2150.00\nOn HDFC Bank Card 4521\nAt BPCL\nby UPI 433512345678\nOn 26-11\nNot You?\nCall 18002586161/SMS BLOCK CC 4521 to 7308080808",
            DEBIT, "2150.00", CARD, "4521", "BPCL", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Thank you for using your HDFC Bank Credit Card ending 4521 for Rs 8,740.00 at AMAZON on 2026-11-25:14:02:33. Avl bal: Rs 1,11,260.00",
            DEBIT, "8740.00", CARD, "4521", "AMAZON", channel = Channel.CARD,
        ),
        Expect(
            "Rs.5000.00 withdrawn from A/c XX4521 on 26-11-26 at ATM AMEERPET HYD. Avl Bal Rs.51,690.18",
            DEBIT, "5000.00", ACCOUNT, "4521", balance = "51690.18", channel = Channel.ATM,
        ),
        Expect(
            "Money Transfer:Rs 25,000.00 from HDFC Bank A/c **4521 on 27-11-26 to RAMESH K IMPS: 633112345678 Not you? Call 18002586161",
            DEBIT, "25000.00", ACCOUNT, "4521", "RAMESH K", channel = Channel.IMPS, reference = "633112345678",
        ),
        Expect(
            "Update! INR 1,05,000.00 deposited in HDFC Bank A/c XX4521 on 27-NOV-26 for NEFT Cr-CITI0000001-ACME PVT LTD-RAHUL-CITIN52026112712345.Avl bal INR 1,61,204.18. Cheque deposits in A/C are subject to clearing",
            CREDIT, "105000.00", ACCOUNT, "4521", balance = "161204.18", channel = Channel.NEFT,
        ),
        Expect(
            "Refund of Rs 486.00 for your SWIGGY transaction has been credited to your HDFC Bank A/c XX4521 on 01-12-26.",
            CREDIT, "486.00", ACCOUNT, "4521",
        ),
        Expect(
            "Payment of Rs.18,420.00 received towards your HDFC Bank Credit Card ending 4521 on 02-12-2026. Thank you.",
            CREDIT, "18420.00", CARD, "4521", channel = Channel.CARD, cardBillPayment = true,
        ),
        // Who a credit came from, in the shapes banks name the payer
        Expect(
            "Money Received - INR 500.00 in HDFC Bank A/c xx1234 on 01-12-26 by A/c linked to VPA john.d@okaxis (UPI Ref No 433512345678).",
            CREDIT, "500.00", ACCOUNT, "1234", "john.d@okaxis", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Your A/C XXXXX1234 Credited INR 2,000.00 on 01/12/26 -Deposit by transfer from RAVI KUMAR. Avl Bal INR 12,000.00-SBI",
            CREDIT, "2000.00", ACCOUNT, "1234", "RAVI KUMAR", balance = "12000.00",
        ),
        Expect(
            "Rs 3,000.00 credited to your A/c XX1234 from A/c XX5678 via IMPS on 01-12-26. Ref 433512345678",
            CREDIT, "3000.00", ACCOUNT, "1234", "A/c ••5678", channel = Channel.IMPS, reference = "433512345678",
        ),
        // Same account, the formats HSBC and others mix: every one is ••9001
        Expect(
            "Your A/c 123-456789-001 is credited with INR 1,500.00 on 01DEC26 from NEHA S. Avl Bal INR 40,000.00",
            CREDIT, "1500.00", ACCOUNT, "9001", "NEHA S", balance = "40000.00",
        ),
        Expect(
            "INR 450.00 debited from your A/c xxx-xxx789-001 on 01DEC26 to CITY MART. Avl Bal INR 39,550.00",
            DEBIT, "450.00", ACCOUNT, "9001", "CITY MART", balance = "39550.00",
        ),
        Expect(
            "INR 120.00 debited from A/c 123456789001 on 01-12-26 to TEA STALL. Avl Bal INR 39,430.00",
            DEBIT, "120.00", ACCOUNT, "9001", "TEA STALL", balance = "39430.00",
        ),
        // Shapes from a real phone (names, numbers and merchants made up)
        Expect(
            "HSBC Credit Card xx4410 used at AMZ*Amazon Pay for INR 1299.00 on 21/11/26. Avl limit INR 245000.00; due INR 18000.00. Call +911234567890 to report fraud.",
            DEBIT, "1299.00", CARD, "4410", "AMZ*Amazon Pay", channel = Channel.CARD,
        ),
        Expect(
            "HSBC: A/c 112-458***-008 is debited with INR 25,000.00- on 21OCT with UTR HSBCN52026102112345678 by NEFT via Online to SBIN A/c ***6612 RAVI KUMAR . Avl Bal is INR 1,20,000.00 . Report fraud 18002673456/914061268001.",
            DEBIT, "25000.00", ACCOUNT, "008", "RAVI KUMAR", balance = "120000.00", channel = Channel.NEFT,
        ),
        Expect(
            "HSBC: Your A/c 112-458***-008 is credited with INR 5.00+ on 21NOV at 13:45:10 with UTR 433512345678 by IMPS from SBIN A/c of NEHA S RAO . Your Avl Bal is INR 95,000.00 .",
            CREDIT, "5.00", ACCOUNT, "008", "NEHA S RAO", balance = "95000.00", channel = Channel.IMPS, reference = "433512345678",
        ),
        Expect(
            "HSBC: Dear Customer, your HSBC A/c 112-458***-008 has been debited with INR 18,000.00- on 02NOV by payment towards card ending with 4410 . Your avl Bal is 77,000.00 .",
            DEBIT, "18000.00", ACCOUNT, "008", balance = "77000.00", cardBillPayment = true,
        ),
        Expect(
            "INR 999.00 is paid from HSBC account XXXXXX5008 to CARE HEALTH on 20-Nov-26 with ref 433512345678. If this is not done by you, call 18002673456 to report.",
            DEBIT, "999.00", ACCOUNT, "5008", "CARE HEALTH", reference = "433512345678",
        ),
        Expect(
            "INR 2,499.00 spent using ICICI Bank Card XX7731 on 12-Apr-26 on AMAZON PAY IN E. Avl Limit: INR 45,000.00. If not you, call 1800 2662/SMS BLOCK 7731 to 9215676766.",
            DEBIT, "2499.00", CARD, "7731", "AMAZON PAY IN E", channel = Channel.CARD,
        ),
        // FASTag: no account or card, a vehicle number
        Expect(
            "Rs.250.00 paid at ATTINGAL TOLL PLAZA for KA01AB1234 on 30-11-26 with ICICI Bank FASTag. Bal Rs.1,234.00. Call 18002100104 for dispute",
            DEBIT, "250.00", FASTAG, "1234", "ATTINGAL TOLL PLAZA", balance = "1234.00",
        ),
        Expect(
            "Your ICICI Bank FASTag for vehicle KA01AB1234 has been recharged with Rs.500.00 on 29-11-26. Available balance is Rs.1,484.00.",
            CREDIT, "500.00", FASTAG, "1234", balance = "1484.00", topUp = true,
        ),
        // Wallets
        Expect(
            "Paid Rs.150 to CHAI POINT from Paytm Wallet. Updated Balance: Rs.350.00",
            DEBIT, "150.00", WALLET, "", "CHAI POINT", balance = "350.00",
        ),
        Expect(
            "Rs.500 added to your MobiKwik wallet. Wallet balance Rs.850.00",
            CREDIT, "500.00", WALLET, "", balance = "850.00", topUp = true,
        ),
        // The bank side of a top-up: money moving to the user's own wallet
        Expect(
            "Rs.500.00 debited from A/c XX1234 to PAYTM WALLET on 29-11-26. Avl Bal Rs.9,500.00",
            DEBIT, "500.00", ACCOUNT, "1234", "PAYTM WALLET", balance = "9500.00", topUp = true,
        ),
        // "Dr." and "Cr." (Bank of Baroda, Canara)
        Expect(
            "Rs.250.00 Dr. from A/C XXXXXX1234 and Cr. to 9876543210@ybl. Ref:433512345678. AvlBal:Rs12,345.67(2026:11:30 18:22:01). Not you? Call 18005700/5000-BOB",
            DEBIT, "250.00", ACCOUNT, "1234", "9876543210@ybl", balance = "12345.67", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Dear Customer, Acct XXX730 Cr. INR 10,000.00 on 29/11/26 from ACME TRADERS; UPI: 433512345678; Bal INR 83,495.88.-CanaraBank",
            CREDIT, "10000.00", ACCOUNT, "730", "ACME TRADERS", balance = "83495.88", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Rs.5000 transferred from A/c ...1234 to:UPI/433512345678. Total Bal:Rs.20000.00CR. Avlbl Amt:Rs.20000.00(30-11-2026 18:22:01) - Bank of Baroda",
            DEBIT, "5000.00", ACCOUNT, "1234", balance = "20000.00", channel = Channel.UPI, reference = "433512345678",
        ),
        // HDFC NetBanking payments name no debit verb
        Expect(
            "Payment Successful!\nRs. 1,250.00 from A/c XX1234 to ACME POWER LTD via HDFC Bank NetBanking.\nNot you?Call 18002586161",
            DEBIT, "1250.00", ACCOUNT, "1234", "ACME POWER LTD",
        ),
        // A card called "CC": "Via:HDFC Bank CC 3307"
        Expect(
            "AutoPay (E-mandate) Success!\nFor Acme Streaming\nTxn Amt:INR129.00\nDt:20-11-26\nVia:HDFC Bank CC 3307\nSI Hub ID: Y12ab34\nTnC",
            DEBIT, "129.00", CARD, "3307", channel = Channel.AUTO_DEBIT,
        ),
        // A card bill paid, in the card's words
        Expect(
            "Thank you for payment of INR 25,000.00 towards your IDFC FIRST Bank Credit Card XX8821 on 20-NOV-2026. IDFC FIRST Bank",
            CREDIT, "25000.00", CARD, "8821", channel = Channel.CARD, cardBillPayment = true,
        ),
        // "to the credit of" names the other account; it isn't a credit to this one
        Expect(
            "Your A/c XXXXXX4419 is debited for Rs. 5,000.00 to the credit of A/c XXXXXX5678 thru Mobile Banking - ref: 433512345678 - IMPS - Indian Bank",
            DEBIT, "5000.00", ACCOUNT, "4419", "A/c ••5678", channel = Channel.IMPS, reference = "433512345678",
        ),
        Expect(
            "Dear Customer, Your a/c XXXXX123456 is debited by Rs 590.00 towards Debit Card Annual Fee on 29/11/26. Available balance is Rs 12,345.67. To know more about charges applicable, click here: https://idfcfr.in/IDFCFB/abc. Team IDFC FIRST Bank.",
            DEBIT, "590.00", ACCOUNT, "3456", "Debit Card Annual Fee", balance = "12345.67",
        ),
        Expect(
            "ALERT: INR 1,234.00 is spent on your BOBCARD ending 4521 at SWIGGY on 29-11-2026. Available credit limit is Rs 50,000.00, Current outstanding is Rs 2,000.00. Not you? Call 18001234567 (toll-free)",
            DEBIT, "1234.00", CARD, "4521", "SWIGGY", channel = Channel.CARD,
        ),
        Expect(
            "Spent Rs.499 On HDFC Bank Card 1188 At RSP*INSTAMOJO On 2026-11-20:18:22:01.Not You? To Block+Reissue Call 18002586161/SMS BLOCK CC 1188 to 7308080808",
            DEBIT, "499.00", CARD, "1188", "RSP*INSTAMOJO", channel = Channel.CARD,
        ),
        Expect(
            "Received!\nINR 25,000.00 in HDFC Bank A/c xx4730\nOn 20-11-26\nFor IMPS -RAVI KUMAR- 433512345678\nAvl bal INR 1,25,000.00",
            CREDIT, "25000.00", ACCOUNT, "4730", "RAVI KUMAR", balance = "125000.00", channel = Channel.IMPS,
        ),
        Expect(
            "Update! INR 1,05,000.00 deposited in HDFC Bank A/c XX4730 on 01-NOV-26 for NE123456789012-ACME0001-ACME SOFTWARE PVT LIMITED.Avl bal INR 1,30,000.00. Cheque deposits in A/C are subject to clearing",
            CREDIT, "105000.00", ACCOUNT, "4730", "ACME SOFTWARE PVT LIMITED", balance = "130000.00",
        ),
        Expect(
            "PAYMENT ALERT! \nINR 1500.00 deducted from HDFC Bank A/C No 4730 towards ACME MUTUAL FUND LTD UMRN: HDFC0000123456789012",
            DEBIT, "1500.00", ACCOUNT, "4730", "ACME MUTUAL FUND LTD",
        ),
        Expect(
            "Deposited! INR 20,000.00 in HDFC Bank A/c XX4730 On 20/11/26 10:12:13 At KORAMANGALA Via Cash Deposit Machine Bal: INR 1,50,000.00",
            CREDIT, "20000.00", ACCOUNT, "4730", "Cash deposit", balance = "150000.00",
        ),
        Expect(
            "Your a/c. XXXXXXXX6612 is credited by Rs. 10000.00 on 20-11-26 by a/c linked to mobile 9XXXXXX123 (IMPS Ref no. 433512345678). -IDFC FIRST Bank",
            CREDIT, "10000.00", ACCOUNT, "6612", "Mobile ••123", channel = Channel.IMPS, reference = "433512345678",
        ),
        // Card bill payments seen from the bank account, and card credits that are not bill payments
        Expect(
            "Rs.18,420.00 debited from A/c XX1234 towards HDFC Bank Credit Card XX4521 on 02-12-26. Avl bal: Rs.38,600.00",
            DEBIT, "18420.00", ACCOUNT, "1234", balance = "38600.00", cardBillPayment = true,
        ),
        Expect(
            "INR 12,340.00 debited from your A/c XX0912 on 05-12-26. Info: CC PAYMENT 7710. Avl Bal INR 81,200.00",
            DEBIT, "12340.00", ACCOUNT, "0912", "CC PAYMENT 7710", balance = "81200.00", cardBillPayment = true,
        ),
        Expect(
            "Refund of Rs 899.00 from AMAZON has been credited to your HDFC Bank Credit Card ending 4521 on 03-12-26.",
            CREDIT, "899.00", CARD, "4521", channel = Channel.CARD,
        ),
        Expect(
            "Rs.649.00 debited from A/c XX4521 towards NACH/ECS mandate for NETFLIX on 28-11-26. Avl bal: Rs.9,699.40",
            DEBIT, "649.00", ACCOUNT, "4521", balance = "9699.40", channel = Channel.AUTO_DEBIT,
        ),
        Expect(
            "Rs.10,000.00 deposited in cash to A/c XX4521 on 29-11-26 at HDFC BANK AMEERPET. Avl bal: Rs.66,204.18",
            CREDIT, "10000.00", ACCOUNT, "4521", balance = "66204.18",
        ),
        // State Bank of India and SBI Card
        Expect(
            "Dear UPI user A/C X0912 debited by 486.0 on date 30Nov26 trf to SWIGGY Refno 433512345678. If not u? call 1800111109. -SBI",
            DEBIT, "486.00", ACCOUNT, "0912", "SWIGGY", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Dear SBI UPI User, ur A/cX0912 credited by Rs500 on 29Nov26 by  (Ref no 433598761234)",
            CREDIT, "500.00", ACCOUNT, "0912", channel = Channel.UPI, reference = "433598761234",
        ),
        Expect(
            "Your A/C XXXXX0912 Credited INR 1,05,000.00 on 27/11/26 -Deposit by transfer from ACME PVT LTD. Avl Bal INR 1,24,880.00-SBI",
            CREDIT, "105000.00", ACCOUNT, "0912", "ACME PVT LTD", balance = "124880.00",
        ),
        Expect(
            "Your a/c no. XXXXXXXX0912 is debited for Rs.25000.00 on 27-11-26 and a/c XXXXXXXX7788 credited (IMPS Ref no 633112345678). -SBI",
            DEBIT, "25000.00", ACCOUNT, "0912", channel = Channel.IMPS, reference = "633112345678",
        ),
        Expect(
            "Dear Customer, Your A/C XXXXX0912 has a debit by ATM withdrawal of Rs 5,000.00 on 26Nov26. Avl Bal Rs 1,19,880.00.-SBI",
            DEBIT, "5000.00", ACCOUNT, "0912", balance = "119880.00", channel = Channel.ATM,
        ),
        Expect(
            "INR 342.00 credited to your A/c XX0912 on 30-11-26 towards interest. -SBI",
            CREDIT, "342.00", ACCOUNT, "0912",
        ),
        Expect(
            "Rs.2,150.00 spent on your SBI Credit Card ending 7710 at BPCL on 26/11/26. Trxn. not done by you? Report at https://sbicard.com/Dispute",
            DEBIT, "2150.00", CARD, "7710", "BPCL", channel = Channel.CARD,
        ),
        // ICICI Bank
        Expect(
            "ICICI Bank Acct XX123 debited for Rs 486.00 on 30-Nov-26; SWIGGY credited. UPI:433512345678. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766",
            DEBIT, "486.00", ACCOUNT, "123", "SWIGGY", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Dear Customer, Acct XX123 is credited with Rs 500.00 on 29-Nov-26 from RAHUL SHARMA. UPI:433598761234-ICICI Bank.",
            CREDIT, "500.00", ACCOUNT, "123", "RAHUL SHARMA", channel = Channel.UPI, reference = "433598761234",
        ),
        Expect(
            "INR 2,150.00 spent using ICICI Bank Card XX9001 on 26-Nov-26 on BPCL. Avl Limit: INR 1,20,000.00. If not you, call 1800 2662/SMS BLOCK 9001 to 9215676766",
            DEBIT, "2150.00", CARD, "9001", "BPCL", channel = Channel.CARD,
        ),
        Expect(
            "ICICI Bank Account XX123 credited:Rs. 1,05,000.00 on 27-Nov-26. Info NEFT-HDFCN52026112712345-ACME PVT LTD. Available Balance is Rs. 1,62,300.50.",
            CREDIT, "105000.00", ACCOUNT, "123", "ACME PVT LTD", balance = "162300.50", channel = Channel.NEFT,
        ),
        // Axis Bank
        Expect(
            "INR 486.00 debited\nA/c no. XX4521\n30-11-26, 09:12:33\nUPI/P2M/433512345678/SWIGGY\nNot you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank",
            DEBIT, "486.00", ACCOUNT, "4521", "SWIGGY", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "INR 500.00 credited\nA/c no. XX4521\n29-11-26, 18:01:10\nUPI/P2A/433598761234/RAHUL SHA\nNot you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank",
            CREDIT, "500.00", ACCOUNT, "4521", "RAHUL SHA", channel = Channel.UPI, reference = "433598761234",
        ),
        Expect(
            "Spent\nCard no. XX7788\nINR 1212\n30-11-26 08:40:11\nZEPTO\nAvl Lmt INR 98788\nSMS BLOCK 7788 to 919951860002, if not you - Axis Bank",
            DEBIT, "1212.00", CARD, "7788", channel = Channel.CARD,
        ),
        // Kotak Mahindra Bank
        Expect(
            "Sent Rs.486.00 from Kotak Bank AC X4521 to swiggy@icici on 30-11-26.UPI Ref 433512345678. Not you, https://kotak.com/KBANKT/Fraud",
            DEBIT, "486.00", ACCOUNT, "4521", "swiggy@icici", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "Received Rs.500.00 in your Kotak Bank AC X4521 from rahul@okaxis on 29-11-26.UPI Ref:433598761234.",
            CREDIT, "500.00", ACCOUNT, "4521", "rahul@okaxis", channel = Channel.UPI, reference = "433598761234",
        ),
        Expect(
            "Rs.2150.00 spent on Kotak credit card x6655 at BPCL on 26/11/2026. Avl limit Rs.97850.00. Not you? Call 18602662666",
            DEBIT, "2150.00", CARD, "6655", "BPCL", channel = Channel.CARD,
        ),
        // Other banks and card issuers
        Expect(
            "Rs 486.00 debited from your A/c XX8812 to VPA swiggy@icici on 30-11-2026 10:12:33. Bal: Rs 12,310.50 -Federal Bank",
            DEBIT, "486.00", ACCOUNT, "8812", "swiggy@icici", balance = "12310.50", channel = Channel.UPI,
        ),
        Expect(
            "A/c XX9900 debited INR 1,500.00 Dt 28-11-26 14:22:10 thru UPI:433511112222.Bal INR 8,450.75 Not you? Fwd this SMS to 9264092640 to block UPI-PNB",
            DEBIT, "1500.00", ACCOUNT, "9900", balance = "8450.75", channel = Channel.UPI, reference = "433511112222",
        ),
        Expect(
            "Rs.700.00 Credited to A/c ...2211 thru UPI/433598760000 by rahul@okaxis. Total Bal:Rs.15,700.00CR. Avlbl Amt:Rs.15,700.00(28-11-2026 10:15:01) - Bank of Baroda",
            CREDIT, "700.00", ACCOUNT, "2211", "rahul@okaxis", balance = "15700.00", channel = Channel.UPI, reference = "433598760000",
        ),
        Expect(
            "An amount of INR 486.00 has been DEBITED to your account XXX4521 on 30/11/2026 towards UPI/433512345678/SWIGGY. Total Avail.bal INR 9,213.40. - Canara Bank",
            DEBIT, "486.00", ACCOUNT, "4521", "SWIGGY", balance = "9213.40", channel = Channel.UPI, reference = "433512345678",
        ),
        Expect(
            "A/c *4521 Debited for Rs:486.00 on 30-11-2026 10:12:33 by Mob Bk ref no 433512345678 Avl Bal Rs:9,213.40.If not you, Call 1800222243 -Union Bank of India",
            DEBIT, "486.00", ACCOUNT, "4521", balance = "9213.40", reference = "433512345678",
        ),
        Expect(
            "Your A/C XXXXXXX4521 has been debited by INR 486.00 on 30/11/2026 10:12. New balance is INR 9,213.40. If not done by you, call 18004194332",
            DEBIT, "486.00", ACCOUNT, "4521", balance = "9213.40",
        ),
        Expect(
            "Debit INR 1,500.00 A/c no. XX5566 28-11-26 14:22:10 UPI/P2A/433511112222/RAMESH K Bal INR 8,450.75 - AU Small Finance Bank",
            DEBIT, "1500.00", ACCOUNT, "5566", "RAMESH K", balance = "8450.75", channel = Channel.UPI, reference = "433511112222",
        ),
        Expect(
            "Rs. 1,500.00 has been reversed to your A/c XX9900 for failed transaction ref 433511112222 -PNB",
            CREDIT, "1500.00", ACCOUNT, "9900", reference = "433511112222",
        ),
        Expect(
            "INR 1,212.00 spent on YES BANK Card X3344 @ZEPTO 30-11-2026 08:40:11 PM. Avl Lmt INR 1,23,456.00. SMS BLKCC 3344 to 9840909000 if not you.",
            DEBIT, "1212.00", CARD, "3344", channel = Channel.CARD,
        ),
        Expect(
            "Alert: You've spent INR 3,920.00 on your AMEX card ** 31009 at SWIGGY on 25 November 2026 at 07:41 PM IST.",
            DEBIT, "3920.00", CARD, "1009", "SWIGGY", channel = Channel.CARD,
        ),
        Expect(
            "Rs. 899 spent on your OneCard Credit Card ending XX0420 at AMAZON PAY on 25-Nov-26. Available limit: Rs. 49,101",
            DEBIT, "899.00", CARD, "0420", "AMAZON PAY", channel = Channel.CARD,
        ),
        Expect(
            "Dear Customer, your Kotak Credit Card ending 8821 has been used for Rs.1,899 at BIGBASKET on 19-May. If not you, block via Kotak811.",
            DEBIT, "1899.00", CARD, "8821", "BIGBASKET", channel = Channel.CARD,
        ),
        Expect(
            "Dear Customer, your IndusInd Bank Credit Card XX4410 has been used for INR 3,240.00 at ACME FUEL on 08-10-2026. Avl limit INR 1,42,760.00",
            DEBIT, "3240.00", CARD, "4410", "ACME FUEL", channel = Channel.CARD,
        ),
        // From the debug seed data
        Expect(
            "Rs.4,500.00 debited from A/c XX1234 on 19-May-26 to UPI/john@okhdfcbank. Avl Bal: Rs.27,840.50. Not you? Call 18002586161. -HDFC Bank",
            DEBIT, "4500.00", ACCOUNT, "1234", "john@okhdfcbank", balance = "27840.50", channel = Channel.UPI,
        ),
        Expect(
            "Rs.1,250.00 credited to A/c XX1234 by NEFT from RAVI KUMAR on 19-May-26 13:42. Bal: Rs.29,090.50. -HDFC Bank",
            CREDIT, "1250.00", ACCOUNT, "1234", "RAVI KUMAR", balance = "29090.50", channel = Channel.NEFT,
        ),
        Expect(
            "Rs.50,000 has been credited to your account XX1234 by NEFT on 17-May-26. Bal: Rs.79,840. -HDFC Bank",
            CREDIT, "50000.00", ACCOUNT, "1234", balance = "79840.00", channel = Channel.NEFT,
        ),
        Expect(
            "ICICI Bank: Rs.850 debited from Acct XX9876 by Card XX4521 at SWIGGY on 19-May-26. Bal: Rs.45,890. SMS BLOCK 4521 to 9215676766 if not you.",
            DEBIT, "850.00", ACCOUNT, "9876", "SWIGGY", balance = "45890.00",
        ),
        Expect(
            "Dear Customer, your A/c XXXXXX5678 has been debited with INR 12,500.00 on 18May26 by transfer to ELECTRICITY BD MAH. Avl Bal INR 33,420.55 -SBI",
            DEBIT, "12500.00", ACCOUNT, "5678", "ELECTRICITY BD MAH", balance = "33420.55",
        ),
        Expect(
            "Rs.2,150.00 spent on your AU Bank Debit Card XX3307 at CITY MART on 08-10-26. Avl bal Rs.18,402.11. Not you? Call 1800 1200 1200 -AU Bank",
            DEBIT, "2150.00", CARD, "3307", "CITY MART", channel = Channel.CARD,
        ),
        Expect(
            "Rs.780.00 transferred from A/c ...6612 to VPA asha.m@acmebank (UPI Ref No 628104773921). Not you? Call 18005700 -BOB",
            DEBIT, "780.00", ACCOUNT, "6612", "asha.m@acmebank", channel = Channel.UPI, reference = "628104773921",
        ),
        Expect(
            "BOI: Your A/c XX0041 is credited with INR 15,000.00 on 07-10-26 by NEFT from ACME PAYROLL. Avl Bal INR 41,227.30",
            CREDIT, "15000.00", ACCOUNT, "0041", "ACME PAYROLL", balance = "41227.30", channel = Channel.NEFT,
        ),
        Expect(
            "An amount of INR 499.00 has been DEBITED to your account XXX2219 on 06/10/2026 towards Acme Streaming autopay. Total Avail.bal INR 9,120.44 - Canara Bank",
            DEBIT, "499.00", ACCOUNT, "2219", "Acme Streaming", balance = "9120.44", channel = Channel.AUTO_DEBIT,
        ),
        Expect(
            "Your IDFC FIRST Bank A/C XX9087 has been credited with INR 1,200.00 on 08-OCT-2026 by UPI from neha.s@acme. Avl Bal INR 6,511.25",
            CREDIT, "1200.00", ACCOUNT, "9087", "neha.s@acme", balance = "6511.25", channel = Channel.UPI,
        ),
        Expect(
            "Your a/c XX7731 is debited for Rs.4,500.00 on 07-10-2026 and credited to a/c XX0099 (IMPS Ref no 628011420931). -PNB",
            DEBIT, "4500.00", ACCOUNT, "7731", "A/c ••0099", channel = Channel.IMPS, reference = "628011420931",
        ),
        Expect(
            "A/c *8890 Debited for Rs:1,999.00 on 05-10-2026 by Mob Bk ref no 527841920113 Avl Bal Rs:22,180.07. Never share OTP/PIN. -Union Bank of India",
            DEBIT, "1999.00", ACCOUNT, "8890", balance = "22180.07", reference = "527841920113",
        ),
        Expect(
            "HSBC: INR 2,450.00 spent on your credit card ending 7720 at CITY MART on 09-10-26. Avl limit INR 1,48,210.",
            DEBIT, "2450.00", CARD, "7720", "CITY MART", channel = Channel.CARD,
        ),
        Expect(
            "Your A/c XX4419 is credited with Rs.3,000.00 on 09-10-2026 by UPI. Avl Bal Rs.11,207.80 -Indian Bank",
            CREDIT, "3000.00", ACCOUNT, "4419", balance = "11207.80", channel = Channel.UPI,
        ),
        Expect(
            "₹486 debited from your a/c **4521 for UPI txn to swiggy@icici. UPI Ref No 433512345678",
            DEBIT, "486.00", ACCOUNT, "4521", "swiggy@icici", channel = Channel.UPI, reference = "433512345678",
        ),
    )

    @Test
    fun readsEveryFieldOfKnownAlertFormats() {
        val failures = transactions.mapNotNull { expect ->
            val parsed = MoneyParser.parse(expect.body)
            val txn = (parsed as? MoneyParse.Transaction)?.txn ?: return@mapNotNull "$parsed\n    for: ${expect.body}"
            val wanted = MoneyTxn(
                direction = expect.direction,
                amountPaise = paise(expect.rupees),
                instrument = expect.instrument,
                accountTail = expect.tail,
                counterparty = expect.counterparty,
                balancePaise = expect.balance?.let(::paise),
                channel = expect.channel,
                reference = expect.reference,
                cardBillPayment = expect.cardBillPayment,
                topUp = expect.topUp,
            )
            if (txn == wanted) null else "got  $txn\n    want $wanted\n    for: ${expect.body}"
        }
        if (failures.isNotEmpty()) fail("${failures.size} of ${transactions.size} misread:\n" + failures.joinToString("\n"))
    }

    private val ignored = listOf(
        SkipReason.OTP to "OTP is 482913 for txn of INR 2,150.00 at BPCL on HDFC Bank card ending 4521. Valid till 10:15. Do not share OTP for security reasons",
        SkipReason.OTP to "482913 is the OTP to complete your transaction of Rs 486.00 at SWIGGY using ICICI Bank Card XX9001. Never share it with anyone.",
        SkipReason.SCHEDULED to "Your A/c XX4521 will be debited with Rs 649.00 on 05-12-2026 towards mandate for NETFLIX. To cancel, visit netbanking",
        SkipReason.SCHEDULED to "E-mandate of Rs 649.00 for NETFLIX registered successfully on your HDFC Bank Card 4521. Max amount Rs 1,000.00",
        SkipReason.SCHEDULED to "Rs 500 will be credited to your A/c XX4521 within 7 days as cashback",
        SkipReason.BILL to "Rs.920.00 is the minimum amount due on your HDFC Bank Credit Card ending 4521. Total amount due: Rs.18,420.00. Pay by 03-12-2026",
        SkipReason.BILL to "Your SBI Card statement for card ending 7710 is generated. Total Amt Due Rs 12,340.00; Min Amt Due Rs 620.00; Due by 08-12-26.",
        SkipReason.BILL to "Reminder: EMI of Rs 12,500 is due on 05-12-2026 for loan a/c XX8899. Please maintain sufficient balance.",
        SkipReason.FAILED to "Your transaction of Rs 486.00 on A/c XX4521 has failed due to technical reasons. Amount if debited will be reversed in 3 working days.",
        SkipReason.FAILED to "Txn of Rs 2,150.00 on HDFC Bank Card 4521 at BPCL declined due to incorrect PIN.",
        SkipReason.FAILED to "Txn of Rs 2,150.00 could not be processed on A/c XX4521 due to insufficient balance",
        SkipReason.REQUEST to "RAHUL SHARMA has requested money from you on Google Pay. On approving, Rs 500.00 will be debited from your A/c XX4521",
        SkipReason.REQUEST to "You have received a collect request of Rs 1,200.00 from merchant@upi. Approve in your UPI app",
        SkipReason.OFFER to "Congratulations! You are eligible for a pre-approved Personal Loan of Rs 5,00,000 on your A/c XX4521. Apply now",
        SkipReason.OFFER to "Good news! Your credit limit on HDFC Bank Credit Card ending 4521 has been increased to Rs 2,50,000.",
        SkipReason.OFFER to "Get flat Rs 100 cashback on your next UPI payment via HDFC Bank. T&C apply",
        SkipReason.OFFER to "Use your HDFC Bank Debit Card ending 4521 and get 10% off up to Rs 500 at Swiggy",
        SkipReason.TRANSFER_RECEIPT to "HSBC: Dear HSBC Customer, your NEFT transaction with reference number HSBCN52026112012 for INR 25,000.00 has been credited to the Payee A/c XXXX6612 of RAVI KUMAR on 20-11-2026 at 10:15:00 .",
        SkipReason.BALANCE_ONLY to "Available balance in your A/c XX4521 is Rs 56,204.18 as on 30-11-26.",
        SkipReason.NO_AMOUNT to "Your HDFC Bank Debit Card ending 4521 has been blocked as requested.",
        SkipReason.NO_AMOUNT to "Your credit score has been updated. Check it on the app.",
        // From the debug seed data
        SkipReason.BILL to "Your Federal Bank Credit Card ending 8814 statement is generated. Total due Rs.12,480.00, minimum due Rs.624.00. Pay by 15-10-2026 to avoid charges.",
        SkipReason.BILL to "Your BOBCARD statement is ready. Total due Rs.8,912.00, minimum due Rs.446.00, payment due date 20-10-2026.",
        SkipReason.OTP to "OTP for txn of Rs.2,500 to AMAZON on card ending 4521 is 458291. Valid for 5 min. Do not share. -Axis Bank",
        SkipReason.OTP to "582913 is the OTP for INR 2,499.00 txn at CITY MART on YES BANK card ending 4521. Valid for 10 mins. Do not share it with anyone.",
    )

    @Test
    fun skipsMessagesThatAreNotCompletedTransactions() {
        val failures = ignored.mapNotNull { (reason, body) ->
            val parsed = MoneyParser.parse(body)
            if (parsed == MoneyParse.Ignored(reason)) null else "want Ignored($reason), got $parsed\n    for: $body"
        }
        if (failures.isNotEmpty()) fail("${failures.size} of ${ignored.size} wrong:\n" + failures.joinToString("\n"))
    }

    @Test
    fun aNeverShareOtpFooterDoesNotHideADebit() {
        val parsed = MoneyParser.parse(
            "Rs 486.00 debited from A/c XX4521 to swiggy@icici on 30-11-26. Never share your OTP, PIN or CVV with anyone. -Bank",
        )
        assertTrue(parsed.toString(), parsed is MoneyParse.Transaction)
    }

    @Test
    fun doesNotGuessWithoutAnAccount() {
        assertEquals(
            MoneyParse.Unrecognised(SkipReason.NO_ACCOUNT),
            MoneyParser.parse("Rs 486.00 debited towards your SWIGGY order on 30-11-26."),
        )
    }

    @Test
    fun doesNotGuessWithoutAVerb() {
        assertEquals(
            MoneyParse.Unrecognised(SkipReason.NO_DIRECTION),
            MoneyParser.parse("A/c XX4521: Rs 486.00 SWIGGY 30-11-26"),
        )
    }

    @Test
    fun aCardNumberIsNeverTakenFromAHelplineNumber() {
        val parsed = MoneyParser.parse("Rs 486.00 spent on your card. Call 18002586161 if not you.")
        assertFalse(parsed.toString(), parsed is MoneyParse.Transaction)
    }

    @Test
    fun convertsIndianGroupedAmountsToPaise() {
        assertEquals(10_500_000L, MoneyParser.toPaise("1,05,000.00"))
        assertEquals(48_600L, MoneyParser.toPaise("486.0"))
        assertEquals(48_605L, MoneyParser.toPaise("486.05"))
        assertEquals(50_000L, MoneyParser.toPaise("500"))
    }

    private fun paise(rupees: String): Long = MoneyParser.toPaise(rupees)!!
}

package com.praveenpuglia.cleansms.highlights

import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** What a bill is for. */
enum class BillKind { CARD, LOAN, PHONE }

/** A bill as one SMS states it: how much, by when, and for which card, loan or connection. Amounts in paise. */
data class Bill(
    val kind: BillKind,
    val totalPaise: Long,
    /** The minimum due, when the bill gives one (cards). */
    val minimumPaise: Long?,
    val dueDate: LocalDate,
    /** Last digits of the card, loan account or phone/broadband number; empty for a reminder that gives none. */
    val tail: String,
    /** For a reminder from another company ("bill of Rs … for HDFC BANK CREDIT CARD"): the card's bank as written. */
    val issuer: String? = null,
    /**
     * For a phone or broadband bill, the plan it names ("Airtel Black"). One account's bills can name it by
     * mobile number in one template and by account number in another; the plan names it the same way.
     */
    val plan: String? = null,
)

/**
 * Reads bills from card statements, loan EMI reminders and phone/broadband bills. Precision first, like
 * [MoneyParser]: a message is a bill only with an amount, a due date and a card, loan or (for telco
 * senders) a connection it's for. Reminders that one company sends about another's bill ("HDFC BANK
 * CREDIT CARD bill … due on" from Axis) are left out: the card's own statement is the bill, and both
 * would show the same bill twice. Only call it for registered bank, card or telco senders.
 * Reminders another bank sends about a card ("Your bill of Rs … for HDFC BANK CREDIT CARD is due on …")
 * come back with [Bill.issuer] set and no tail, for when the card's own bank sends no statement by SMS.
 */
object BillParser {

    /** [receivedOn] fills in a year the message leaves out ("due on 12 Dec"); [fromTelco] marks Airtel, Jio, Vi or BSNL. */
    fun parse(body: String, receivedOn: LocalDate, fromTelco: Boolean): Bill? {
        val text = body.replace(Regex("""[   \t]"""), " ").replace(Regex("""\r\n?"""), "\n")
        if (notABill.containsMatchIn(text)) return null
        reminder(text, receivedOn)?.let { return it }

        val total = totalPatterns.firstNotNullOfOrNull { it.find(text) }?.let { MoneyParser.toPaise(it.groupValues[1]) } ?: return null
        if (total <= 0) return null
        val due = dueDate.findAll(text).firstNotNullOfOrNull { toDate(it.groupValues[1], receivedOn) } ?: return null
        val minimum = minimumPatterns.firstNotNullOfOrNull { it.find(text) }?.let { MoneyParser.toPaise(it.groupValues[1]) }

        val named = MoneyParser.namedAccount(text)
        return when {
            fromTelco -> {
                val number = connection.find(text)?.groupValues?.get(1) ?: return null
                val plan = planName.find(text)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")
                Bill(BillKind.PHONE, total, null, due, number.takeLast(4), plan = plan)
            }
            loanWords.containsMatchIn(text) && named?.first == Instrument.ACCOUNT -> Bill(BillKind.LOAN, total, null, due, named.second)
            cardWords.containsMatchIn(text) && named?.first == Instrument.CARD -> Bill(BillKind.CARD, total, minimum, due, named.second)
            else -> null
        }
    }

    private const val MONEY = """(?:rs\.?|inr|₹)\s*[:.]?\s*(\d[\d,]*(?:\.\d{1,2})?)"""

    private val totalPatterns = listOf(
        Regex("""(?i)\btotal\s*(?:amount\s*|amt\.?\s*)?due\s*[:\-]?\s*$MONEY"""), // "Total due: Rs.12,480.00"
        Regex("""(?i)\btotal\s+of\s+$MONEY"""), // "Total of Rs 4,120.50 or minimum of Rs 210"
        Regex("""(?i)\bpay\s+total\s*[:\-]?\s*$MONEY"""), // "Pay Total: Rs 8,240.00 or Min Due"
        Regex("""(?i)\b(?:bill|payable)\s+amount\s*[:\-]?\s*$MONEY"""), // "Bill Amount: Rs. 1,180.00"
        Regex("""(?i)\binstal+ment\s*(?:of\s*)?$MONEY"""), // "Instalment Rs.12500 due on"
        Regex("""(?i)\bemi\s+(?:of\s+|amount\s*[:\-]?\s*)?$MONEY"""), // "EMI of Rs 12,500 is due"
    )
    private val minimumPatterns = listOf(
        Regex("""(?i)\bmin(?:imum)?\.?\s*(?:amount\s*|amt\.?\s*)?due\s*[:\-]?\s*$MONEY"""),
        Regex("""(?i)\bminimum\s+of\s+$MONEY"""),
    )

    // "12-12-2026", "12/12/26", "12.12.2026", "12-DEC-26", "12 Dec, 2026", "12DEC26", "Dec 12, 2026", "2026-12-12", "12 Dec"
    private const val DATE = """(\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}|\d{4}-\d{2}-\d{2}|\d{1,2}[-\s]?[A-Za-z]{3,9}[-,\s]*(?:\d{4}|\d{2}(?!\d))?|[A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4})"""
    private val dueDate = Regex("""(?i)\b(?:pay\s+by|due\s+(?:on|by)|due\s+date|due\s*by|due|by)\s*[:\-]?\s*$DATE""")

    private val cardWords = Regex("""(?i)\bcredit\s*card\b|\bstatement\b|\bcard\b""")
    private val loanWords = Regex("""(?i)\bloan\b|\binstal+ment\b|\bemi\b""")
    // "Airtel Black bill for…", "Airtel Black Bill: Your bill for…", "Jio Postpaid Plus bill": the telco and a plan name
    private val planName = Regex("""(?i)\b((?:airtel|jio|vi|bsnl)(?:\s+[a-z]+){1,2}?)\s+bill\b""")
    // The number a phone or broadband bill is for: "registered number 9876543210", "bill for 12345678901234"
    private val connection = Regex("""(?i)\b(?:number|no\.?|for|id)\s*[:\-]?\s*(\d{8,16})\b""")

    private val notABill = Regex(
        """(?i)\botp\b|\bdeclined\b|\bfailed\b|\brefund|\brevers|\bauto\s*pay\b|\bmandate\b|\bsi hub\b|will be debited|""" +
            """\bexpir""",
    )

    // "Your bill of Rs 18,240.50 for HDFC BANK CREDIT CARD is due on 12-12-2026" (IDFC FIRST),
    // "HDFC BANK CREDIT CARD bill of INR 18240.50 for consumer no. XX… is due on 12-12-2026" (Axis)
    private val reminderPatterns = listOf(
        Regex("""(?i)\bbill\s+of\s+$MONEY\s+for\s+([a-z][a-z ]{1,40}?)\s+credit\s*card\b[^\n]{0,80}?\bdue\s+(?:on|by)\s*$DATE""") to (1 to 2),
        Regex("""(?i)(?:^|[.!:]\s*)([a-z][a-z ]{1,40}?)\s+credit\s*card\s+bill\s+of\s+$MONEY[^\n]{0,60}?\bdue\s+(?:on|by)\s*$DATE""") to (2 to 1),
    )

    private fun reminder(text: String, receivedOn: LocalDate): Bill? = reminderPatterns.firstNotNullOfOrNull { (pattern, groups) ->
        val match = pattern.find(text) ?: return@firstNotNullOfOrNull null
        val total = MoneyParser.toPaise(match.groupValues[groups.first])?.takeIf { it > 0 } ?: return@firstNotNullOfOrNull null
        val due = toDate(match.groupValues[3], receivedOn) ?: return@firstNotNullOfOrNull null
        Bill(BillKind.CARD, total, null, due, tail = "", issuer = match.groupValues[groups.second].trim())
    }

    internal fun toDate(raw: String, receivedOn: LocalDate): LocalDate? {
        val parts = raw.trim().split(Regex("""[-/.,\s]+""")).filter { it.isNotEmpty() }
        val glued = Regex("""(?i)^(\d{1,2})([a-z]{3,9})(\d{2,4})?$""").find(raw.trim())
        val (dayText, monthText, yearText) = when {
            glued != null -> Triple(glued.groupValues[1], glued.groupValues[2], glued.groupValues[3].ifEmpty { null })
            parts.size >= 3 && parts[0].length == 4 -> Triple(parts[2], parts[1], parts[0]) // 2026-12-12
            parts.size >= 2 && parts[0].first().isLetter() -> Triple(parts[1], parts[0], parts.getOrNull(2)) // Dec 12, 2026
            parts.size >= 2 -> Triple(parts[0], parts[1], parts.getOrNull(2))
            else -> return null
        }
        val day = dayText.toIntOrNull() ?: return null
        val month = monthText.toIntOrNull() ?: monthOf(monthText) ?: return null
        val year = yearText?.toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        return runCatching {
            if (year != null) {
                LocalDate.of(year, month, day)
            } else {
                // No year: the first such date after the message arrived, give or take a month
                LocalDate.of(receivedOn.year, month, day).let { if (it < receivedOn.minusMonths(1)) it.plusYears(1) else it }
            }
        }.getOrNull()
    }

    private val months = Month.entries.associateBy { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() }

    private fun monthOf(name: String): Int? = months[name.lowercase().take(3)]?.value
}

package com.praveenpuglia.cleansms.highlights

import android.content.Context
import android.provider.Telephony
import com.praveenpuglia.cleansms.SenderBrands
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class BillStatus { OVERDUE, DUE, PARTLY_PAID, PASSED, PAID }

/** One bill as read from an SMS, with what's needed to open that SMS again. */
data class BillEntry(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    /** The bank, card issuer or telco: its id ("hdfc_bank", "airtel") and name. */
    val sourceId: String,
    val sourceName: String,
    val logo: String?,
    val date: Long,
    val bill: Bill,
    val status: BillStatus = BillStatus.DUE,
    /** Card or loan payments seen since the bill, in paise. */
    val paidPaise: Long = 0,
    /** The money entries that make up [paidPaise], so anyone can check the messages behind "paid". */
    val payments: List<MoneyEntry> = emptyList(),
)

/**
 * The latest bill for each card, loan and phone or broadband connection, with whether it's been paid.
 * Card bills count as paid from the card's own "payment received" alerts since the statement, loan EMIs
 * from credits to the loan account; phone bills have no payment alert to go by. Reads only the SMS
 * provider; nothing is stored or sent anywhere.
 */
object BillBook {
    private const val ID_BATCH = 500
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    // How long a bill stays after its due date: an unpaid one keeps nagging for a month; a phone bill we
    // can't check stays a week; a paid one goes once its date has passed
    private const val UNPAID_DAYS = 30L
    private const val UNCHECKED_DAYS = 7L
    // Brand ids whose registered senders send phone and broadband bills, with the name shown for them
    private val TELCOS = mapOf("airtel" to "Airtel", "jio" to "Jio", "vi" to "Vi", "bsnl" to "BSNL")
    // Cheap check before parsing a body
    private val billLike = Regex("""(?i)\bdue\b""")

    /**
     * Every bill in the messages, before statuses ([current] and [history] work those out). Blocking; call off
     * the main thread. [parsed] remembers each message id's bill (null: not a bill) so a reload parses only
     * new messages.
     */
    fun load(context: Context, parsed: MutableMap<Long, BillEntry?>): List<BillEntry> {
        data class Meta(val threadId: Long, val address: String, val sourceId: String, val sourceName: String, val telco: Boolean, val date: Long)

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
                val institution = MoneySenders.institutionFor(context, from)?.takeUnless { it.walletOnly }
                val telco = if (institution == null) SenderBrands.brandFor(context, from)?.takeIf { it in TELCOS } else null
                val meta = when {
                    institution != null -> Meta(c.getLong(thread), from, institution.id, institution.name, false, c.getLong(date))
                    telco != null && MoneySenders.readsSuffix(SenderBrands.suffixOf(from)) -> Meta(c.getLong(thread), from, telco, TELCOS.getValue(telco), true, c.getLong(date))
                    else -> continue
                }
                metas[c.getLong(id)] = meta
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
                    val text = c.getString(body)
                    val bill = text?.takeIf { billLike.containsMatchIn(it) }?.let { BillParser.parse(it, meta.date.toLocalDate(), meta.telco) }
                    // A reminder from another bank is filed under the card's own bank, with that bank's logo
                    val source = bill?.issuer?.let { MoneySenders.institutionNamed(context, it) }
                    parsed[messageId] = when {
                        bill == null -> null
                        bill.issuer == null -> BillEntry(messageId, meta.threadId, meta.address, meta.sourceId, meta.sourceName, SenderBrands.logoUri(context, meta.address), meta.date, bill)
                        source == null || source.walletOnly -> null
                        else -> BillEntry(messageId, meta.threadId, meta.address, source.id, source.name, null, meta.date, bill)
                    }
                }
            }
        }
        val logos = metas.values.groupBy { it.sourceId }.mapValues { (_, list) -> SenderBrands.logoUri(context, list.first().address) }
        return metas.keys.mapNotNull { parsed[it] }.map { if (it.logo == null) it.copy(logo = logos[it.sourceId]) else it }
    }

    /**
     * Each bill once: a card's statement and a repeat of it count once, and reminders (no card digits) count
     * once per bank, due date and amount, and not at all when the card's own statement shows the same bill.
     */
    private fun distinct(bills: List<BillEntry>): List<BillEntry> {
        val (reminders, statements) = bills.partition { it.bill.issuer != null }
        val unique = statements
            .groupBy { listOf(it.sourceId, it.bill.kind, key(it), it.bill.dueDate) }
            .values
            .map { same -> same.maxBy { it.date } }
        val remindersOnly = reminders
            .groupBy { Triple(it.sourceId, it.bill.dueDate, it.bill.totalPaise) }
            .values
            .map { same -> same.maxBy { it.date } }
            .filter { reminder ->
                statements.none { it.sourceId == reminder.sourceId && (it.bill.dueDate == reminder.bill.dueDate || it.bill.totalPaise == reminder.bill.totalPaise) }
            }
        return unique + remindersOnly
    }

    /** What a bill is for: a phone plan by name ("Airtel Black"), anything else by its last digits. */
    private fun key(entry: BillEntry): String = entry.bill.plan?.lowercase() ?: entry.bill.tail

    /** Every bill found, with its status, latest due date first: the Bills screen. */
    fun history(bills: List<BillEntry>, money: List<MoneyEntry>, today: LocalDate): List<BillEntry> =
        distinct(bills).map { withStatus(it, money, today) }.sortedWith(compareByDescending<BillEntry> { it.bill.dueDate }.thenByDescending { it.date })

    /** The latest bill per card, loan and connection, with its status; ones done with dropped, most urgent first: the Highlights card. */
    fun current(bills: List<BillEntry>, money: List<MoneyEntry>, today: LocalDate): List<BillEntry> {
        val (reminders, statements) = distinct(bills).partition { it.bill.issuer != null }
        val latest = statements
            .groupBy { Triple(it.sourceId, it.bill.kind, key(it)) }
            .values
            .map { forSource -> forSource.maxWith(compareBy({ it.bill.dueDate }, { it.date })) }
        return (latest + reminders)
            .map { withStatus(it, money, today) }
            .filter {
                it.bill.dueDate >= today.minusDays(
                    when (it.status) {
                        BillStatus.PAID -> 0
                        BillStatus.PASSED -> UNCHECKED_DAYS
                        else -> UNPAID_DAYS
                    },
                )
            }
            .sortedWith(compareBy({ it.status.ordinal }, { if (it.status <= BillStatus.DUE) it.bill.dueDate.toEpochDay() else -it.bill.dueDate.toEpochDay() }))
    }

    internal fun withStatus(entry: BillEntry, money: List<MoneyEntry>, today: LocalDate): BillEntry {
        val bill = entry.bill
        val payments = when (bill.kind) {
            // A reminder names no card: one payment of the bill's amount to any card of that bank, from about
            // when the statement would have come (cards give 3-4 weeks between statement and due date)
            BillKind.CARD if bill.tail.isEmpty() -> money.filter {
                it.institution.id == entry.sourceId && it.txn.instrument == Instrument.CARD && it.txn.direction == Direction.CREDIT &&
                    it.txn.cardBillPayment && it.txn.amountPaise >= bill.totalPaise - 100 && it.date >= cycleStart(bill)
            }.take(1)
            // The card's payments from a little before its due date's cycle: a statement SMS can arrive days
            // after the statement, and people pay as soon as they see it in the bank's app. A payment that names
            // no card (collected by another bank) counts when it covers the bill on its own.
            BillKind.CARD -> money.filter {
                it.institution.id == entry.sourceId && it.txn.instrument == Instrument.CARD && it.txn.direction == Direction.CREDIT &&
                    it.txn.cardBillPayment && it.date >= minOf(entry.date, cycleStart(bill)) &&
                    (tailsMatch(it.txn.accountTail, bill.tail) || (it.txn.accountTail.isEmpty() && it.txn.amountPaise >= bill.totalPaise - 100))
            }
            // An EMI can be collected just before its reminder arrives
            BillKind.LOAN -> money.filter {
                it.institution.id == entry.sourceId && it.txn.instrument == Instrument.ACCOUNT && it.txn.direction == Direction.CREDIT &&
                    tailsMatch(it.txn.accountTail, bill.tail) && it.date >= entry.date - 3 * DAY_MS
            }
            BillKind.PHONE -> emptyList()
        }.sortedBy { it.date }
        val paid = payments.sumOf { it.txn.amountPaise }
        val status = when {
            paid >= bill.totalPaise - 100 -> BillStatus.PAID // a rupee of rounding
            paid > 0 -> BillStatus.PARTLY_PAID
            bill.dueDate >= today -> BillStatus.DUE
            bill.kind == BillKind.PHONE -> BillStatus.PASSED // no payment alert to tell paid from unpaid
            else -> BillStatus.OVERDUE
        }
        return entry.copy(status = status, paidPaise = paid, payments = payments)
    }

    /** About when this bill's statement was made: cards give 3-4 weeks between statement and due date. */
    private fun cycleStart(bill: Bill): Long = bill.dueDate.minusDays(25).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun tailsMatch(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && (a.endsWith(b) || b.endsWith(a))

    private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
}

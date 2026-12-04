package com.praveenpuglia.cleansms.highlights

import android.content.Context
import android.provider.Telephony
import com.praveenpuglia.cleansms.SenderBrands
import kotlin.math.abs

/** A transaction read from one SMS, with what's needed to open that SMS again. */
data class MoneyEntry(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val institution: Institution,
    val date: Long,
    val txn: MoneyTxn,
    /** The sender's logo, when it has one and logos are on. */
    val logo: String? = null,
    /** Money moving between the user's own accounts (a card bill payment, a wallet top-up): not spent or received. */
    val ownTransfer: Boolean = txn.cardBillPayment || txn.topUp,
)

/** The latest balance a bank alert gave for one account. */
data class AccountBalance(val institution: Institution, val instrument: Instrument, val accountTail: String, val balancePaise: Long, val asOf: Long)

/**
 * Every transaction in the bank and card alerts on this phone, newest first. Reads only from the SMS
 * provider; nothing is stored or sent anywhere.
 */
object MoneyLedger {
    private const val LINK_WINDOW_MS = 3 * 24 * 60 * 60 * 1000L
    private const val ID_BATCH = 500
    private val BANK_INSTRUMENTS = setOf(Instrument.ACCOUNT, Instrument.CARD)

    /**
     * Blocking; call off the main thread. Throws SecurityException without READ_SMS. [parsed] remembers
     * what each message id parsed to (null: not a transaction) so a reload reads only new bodies.
     */
    fun load(context: Context, parsed: MutableMap<Long, MoneyEntry?> = HashMap()): List<MoneyEntry> {
        data class Meta(val threadId: Long, val address: String, val institution: Institution, val date: Long)

        // Pass 1: addresses only, so bodies are read just for registered bank and card senders
        val metas = linkedMapOf<Long, Meta>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE),
            null, null, "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            val id = c.getColumnIndex(Telephony.Sms._ID)
            val thread = c.getColumnIndex(Telephony.Sms.THREAD_ID)
            val address = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val date = c.getColumnIndex(Telephony.Sms.DATE)
            if (listOf(id, thread, address, date).any { it < 0 }) return emptyList()
            while (c.moveToNext()) {
                val from = c.getString(address) ?: continue
                val institution = MoneySenders.institutionFor(context, from) ?: continue
                metas[c.getLong(id)] = Meta(c.getLong(thread), from, institution, c.getLong(date))
            }
        }
        parsed.keys.retainAll(metas.keys) // deleted messages

        // Pass 2: bodies of messages not parsed before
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
                    val txn = (MoneyParser.parse(c.getString(body) ?: "") as? MoneyParse.Transaction)?.txn
                        // A wallet company's "paid from your bank account" repeats the bank's own alert
                        ?.takeUnless { meta.institution.walletOnly && it.instrument in BANK_INSTRUMENTS }
                    // A card payment another bank collected belongs to the card's bank
                    val institution = if (txn?.cardIssuer != null) MoneySenders.institutionNamed(context, txn.cardIssuer) else meta.institution
                    parsed[messageId] = if (txn == null || institution == null) null else {
                        MoneyEntry(messageId, meta.threadId, meta.address, institution, meta.date, txn, SenderBrands.logoUri(context, meta.address))
                    }
                }
            }
        }
        val entries = metas.keys.mapNotNull { parsed[it] }
        return linkOwnTransfers(withoutRepeatedPayments(mergeShortTails(entries))).sortedByDescending { it.date }
    }

    /**
     * A card's "payment received" and the bank debit that paid it are one move between the user's own
     * accounts. The bank side often doesn't say so ("debited to VPA cc…"), so it's matched by the same
     * amount within a few days of the card credit, closest first, each debit used once.
     */
    internal fun linkOwnTransfers(entries: List<MoneyEntry>): List<MoneyEntry> {
        val linked = mutableSetOf<Long>()
        entries.filter { it.txn.instrument == Instrument.CARD && it.txn.direction == Direction.CREDIT && it.txn.cardBillPayment }
            .forEach { payment ->
                entries.filter {
                    it.txn.instrument == Instrument.ACCOUNT && it.txn.direction == Direction.DEBIT &&
                        it.txn.amountPaise == payment.txn.amountPaise &&
                        abs(it.date - payment.date) <= LINK_WINDOW_MS && it.messageId !in linked
                }.minByOrNull { abs(it.date - payment.date) }?.let { linked += it.messageId }
            }
        return entries.map { if (it.messageId in linked) it.copy(ownTransfer = true) else it }
    }

    /**
     * Some alerts show only 3 digits ("A/c XX001") where others show 4 ("XXXX9001"). A short tail joins
     * the one longer tail of the same bank that ends with it; with two candidates it stays apart.
     */
    internal fun mergeShortTails(entries: List<MoneyEntry>): List<MoneyEntry> {
        val tails = entries.groupBy({ it.institution.id to it.txn.instrument }, { it.txn.accountTail }).mapValues { it.value.toSet() }
        return entries.map { entry ->
            val tail = entry.txn.accountTail
            // A wallet has no digits; a card payment another bank collected joins the bank's only card, if one
            if (tail.isEmpty() && entry.txn.instrument !in BANK_INSTRUMENTS) return@map entry
            val longer = tails.getValue(entry.institution.id to entry.txn.instrument).filter { it.length > tail.length && it.endsWith(tail) }
            if (longer.size == 1) entry.copy(txn = entry.txn.copy(accountTail = longer.single())) else entry
        }
    }

    /**
     * The card's own bank and the bank that collected the payment can both report the same card payment.
     * The collector's copy goes when the card's bank shows one of the same amount within a few days.
     */
    internal fun withoutRepeatedPayments(entries: List<MoneyEntry>): List<MoneyEntry> {
        val own = entries.filter { it.txn.cardBillPayment && it.txn.instrument == Instrument.CARD && it.txn.direction == Direction.CREDIT && it.txn.cardIssuer == null }
        return entries.filterNot { collected ->
            collected.txn.cardIssuer != null && own.any {
                it.institution.id == collected.institution.id && it.txn.amountPaise == collected.txn.amountPaise && abs(it.date - collected.date) <= LINK_WINDOW_MS
            }
        }
    }

    /** Spent and received between [from] (inclusive) and [until] (exclusive), own transfers left out. */
    fun totals(entries: List<MoneyEntry>, from: Long, until: Long): Pair<Long, Long> {
        val counted = entries.filter { it.date in from until until && !it.ownTransfer }
        return counted.filter { it.txn.direction == Direction.DEBIT }.sumOf { it.txn.amountPaise } to
            counted.filter { it.txn.direction == Direction.CREDIT }.sumOf { it.txn.amountPaise }
    }

    /** The newest balance each account, FASTag or wallet reported, most recently updated first. */
    fun balances(entries: List<MoneyEntry>): List<AccountBalance> = entries
        .filter { it.txn.instrument != Instrument.CARD && it.txn.balancePaise != null }
        .sortedByDescending { it.date }
        .distinctBy { Triple(it.institution.id, it.txn.instrument, it.txn.accountTail) }
        .map { AccountBalance(it.institution, it.txn.instrument, it.txn.accountTail, it.txn.balancePaise!!, it.date) }
}

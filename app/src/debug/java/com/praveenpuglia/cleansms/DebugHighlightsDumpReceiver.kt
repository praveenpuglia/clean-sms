package com.praveenpuglia.cleansms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.praveenpuglia.cleansms.highlights.BillBook
import com.praveenpuglia.cleansms.highlights.BillParser
import com.praveenpuglia.cleansms.highlights.MoneyLedger
import com.praveenpuglia.cleansms.highlights.MoneyParse
import com.praveenpuglia.cleansms.highlights.MoneyParser
import com.praveenpuglia.cleansms.highlights.MoneySenders
import com.praveenpuglia.cleansms.training.TemplateExport
import java.io.File
import java.time.LocalDate

/**
 * Debug builds only. Writes the *shape* of bank alerts the parser gets wrong, so formats can be fixed
 * without anyone reading the messages: every word outside a fixed banking vocabulary becomes "Xxxx"
 * and every digit becomes 9 (the account tail the parser picked shows as <tail>).
 *
 *   adb shell am broadcast -p com.praveenpuglia.cleansms.debug -a com.praveenpuglia.cleansms.DEBUG_HIGHLIGHTS_DUMP --es bank hsbc
 *   adb shell cat /sdcard/Android/data/com.praveenpuglia.cleansms.debug/files/highlights-templates.txt
 */
class DebugHighlightsDumpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val bank = intent.getStringExtra("bank")?.lowercase()
        val pending = goAsync()
        Thread {
            try {
                val file = File(context.getExternalFilesDir(null), "highlights-templates.txt")
                file.writeText(
                    if (intent.getBooleanExtra("travel", false)) travel(context)
                    else if (intent.getBooleanExtra("bills", false)) bills(context)
                    else summary(context) + "\n" + accounts(context) + "\n\n" + dump(context, bank),
                )
                Log.i(TAG, "Wrote ${file.path}")
            } catch (e: SecurityException) {
                Log.w(TAG, "No SMS permission")
            } finally {
                pending.finish()
            }
        }.start()
    }

    /** How every bank alert parsed: transaction, ignored or unrecognised, with reasons. No message text. */
    private fun summary(context: Context): String {
        val outcomes = mutableListOf<String>()
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                MoneySenders.institutionFor(context, c.getString(0) ?: continue) ?: continue
                outcomes += when (val p = MoneyParser.parse(c.getString(1) ?: continue)) {
                    is MoneyParse.Transaction -> "transaction"
                    is MoneyParse.Ignored -> "ignored ${p.reason.name.lowercase()}"
                    is MoneyParse.Unrecognised -> "unrecognised ${p.reason.name.lowercase()}"
                }
            }
        }
        return outcomes.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.joinToString("\n") { "[summary] ${it.key} ×${it.value}" }
    }

    /**
     * Bill-like messages from any business sender (not just banks), redacted: the sender header, whether
     * it's a registered bank or card sender, and the message shape. For designing the Bills parser.
     *   adb shell am broadcast -p com.praveenpuglia.cleansms.debug -a com.praveenpuglia.cleansms.DEBUG_HIGHLIGHTS_DUMP --ez bills true
     */
    private fun bills(context: Context): String {
        val lines = mutableListOf<String>()
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(0) ?: continue
                val header = SenderBrands.headerOf(address) ?: continue // business senders only, never people
                val body = c.getString(1) ?: continue
                if (!billLike.containsMatchIn(body)) continue
                val institution = MoneySenders.institutionFor(context, address)
                val telco = SenderBrands.brandFor(context, address) in setOf("airtel", "jio", "vi", "bsnl")
                val trusted = institution != null || telco
                val result = if (!trusted) "untrusted" else BillParser.parse(body, LocalDate.now(), telco && institution == null)
                    ?.let { "${it.kind} ••${it.tail}" } ?: "not a bill"
                lines += "[bill] $header (${institution?.id ?: "-"}) $result | ${redact(body)}"
            }
        }
        val shown = MoneyStoreDump.bills(context).joinToString("\n") {
            "[shown] ${it.sourceId} ${it.bill.kind} ${it.bill.plan ?: ""} ••${it.bill.tail}${if (it.bill.issuer != null) " (reminder)" else ""} ${it.status} due in ${it.bill.dueDate.toEpochDay() - LocalDate.now().toEpochDay()}d"
        }
        val history = MoneyStoreDump.history(context).joinToString("\n") {
            "[history] ${it.bill.dueDate.withDayOfMonth(1)} ${it.sourceId} ${it.bill.kind} ${it.bill.plan ?: ""} ••${it.bill.tail}${if (it.bill.issuer != null) " (reminder)" else ""} ${it.status} payments=${it.payments.size}"
        }
        return shown + "\n\n" + history + "\n\n" + lines.groupingBy { it }.eachCount().entries
            .sortedWith(compareBy({ it.key.substringBefore(" |") }, { -it.value }))
            .joinToString("\n") { "${it.value}× ${it.key}" }
    }

    /** What the Bills card would show right now. */
    private object MoneyStoreDump {
        fun bills(context: Context) = BillBook.current(BillBook.load(context, HashMap()), MoneyLedger.load(context), LocalDate.now())
        fun history(context: Context) = BillBook.history(BillBook.load(context, HashMap()), MoneyLedger.load(context), LocalDate.now())
    }

    /**
     * Travel-like messages from any business sender, redacted: the sender header, its brand if it has one,
     * and the message shape. For designing the Travel parser.
     *   adb shell am broadcast -p com.praveenpuglia.cleansms.debug -a com.praveenpuglia.cleansms.DEBUG_HIGHLIGHTS_DUMP --ez travel true
     */
    private fun travel(context: Context): String {
        val lines = mutableListOf<String>()
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(0) ?: continue
                val header = SenderBrands.headerOf(address) ?: continue
                val body = c.getString(1) ?: continue
                if (!travelLike.containsMatchIn(body)) continue
                lines += "[travel] $header (${SenderBrands.brandFor(context, address) ?: "-"}) | ${redact(body)}"
            }
        }
        val found = com.praveenpuglia.cleansms.highlights.TravelBook.load(context, HashMap())
        val trips = com.praveenpuglia.cleansms.highlights.TravelBook.trips(found).joinToString("\n") { t ->
            "[trip] ${t.date} ${t.from}-${t.to} ${t.travelClass} ${t.status} chart=${t.chartPrepared} seats=${t.seats.size} late=${t.lateBy} from ${t.messages.map { it.kind }}"
        }
        val parsedIds = found.map { it.message.messageId }.toSet()
        val missed = mutableListOf<String>()
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(1) ?: continue
                if (com.praveenpuglia.cleansms.highlights.TravelSenders.institutionFor(context, address) == null) continue
                val body = c.getString(2) ?: continue
                if (c.getLong(0) in parsedIds || !Regex("""(?i)\bPNR\b""").containsMatchIn(body)) continue
                missed += "[missed] ${SenderBrands.headerOf(address)} | ${redact(body)}"
            }
        }
        return trips + "\n\n" + missed.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.joinToString("\n") { "${it.value}× ${it.key}" } +
            "\n\n" + lines.groupingBy { it }.eachCount().entries
            .sortedWith(compareBy({ it.key.substringBefore(" |") }, { -it.value }))
            .joinToString("\n") { "${it.value}× ${it.key}" }
    }

    private val travelLike = Regex("""(?i)\bpnr\b|\bflight\b|\bboarding\b|\bdeparture\b|\btrain\b|\bberth\b|\bcoach\b|\bjourney\b|\bdoj\b|\bterminal\b|\bweb check|\bbus\b|\bpickup\b|\bitinerary\b""")

    private val billLike = Regex("""(?i)\bdue\b|\bstatement\b|\bpremium\b|\bemi\b|\binstal+ment\b|\brenew|\bbill\b|\boverdue\b|\bexpir""")

    /** The account filter pills Money would show: bank, card or account, last digits, how many entries. */
    private fun accounts(context: Context): String = MoneyLedger.load(context)
        .groupingBy { "${it.institution.id} ${it.txn.instrument} ••${it.txn.accountTail}" }.eachCount()
        .entries.sortedBy { it.key }.joinToString("\n") { "[accounts] ${it.key} ×${it.value}" }

    private fun dump(context: Context, bank: String?): String {
        val lines = mutableListOf<String>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(0) ?: continue
                val institution = MoneySenders.institutionFor(context, address) ?: continue
                val body = c.getString(1) ?: continue
                val parsed = MoneyParser.parse(body)
                val txn = (parsed as? MoneyParse.Transaction)?.txn
                val junkName = txn?.counterparty?.let { name -> words.findAll(name).all { it.value.lowercase() in TemplateExport.VOCABULARY } } == true
                val section = when {
                    bank != null && institution.id.contains(bank) -> "${institution.id} all"
                    junkName -> "counterparty is only common words"
                    txn != null && txn.counterparty == null -> "no counterparty ${txn.direction}"
                    else -> continue
                }
                val result = when (parsed) {
                    is MoneyParse.Transaction -> with(parsed.txn) {
                        "$direction $instrument ••$accountTail who=${counterparty?.let(::redact)} ${channel ?: ""}${if (cardBillPayment) " bill" else ""}"
                    }
                    is MoneyParse.Ignored -> "ignored ${parsed.reason}"
                    is MoneyParse.Unrecognised -> "unrecognised ${parsed.reason}"
                }
                lines += "[$section] ${institution.id} | $result\n    ${redact(body, txn?.accountTail)}"
            }
        }
        return lines.groupingBy { it }.eachCount().entries
            .sortedWith(compareBy({ it.key.substringBefore(']') }, { -it.value }))
            .joinToString("\n") { "${it.value}× ${it.key}" }
    }

    private val tokens = Regex("""[A-Za-z]+|\d+""")
    private val words = Regex("""[A-Za-z]+""")

    private fun redact(text: String, tail: String? = null): String = tokens.replace(text.replace('\n', '⏎')) { m ->
        val t = m.value
        when {
            t[0].isDigit() && tail != null && t.endsWith(tail.takeLast(minOf(3, t.length))) && t.length <= 6 -> "<tail:${"9".repeat(t.length)}>"
            t[0].isDigit() -> "9".repeat(t.length)
            t.lowercase() in TemplateExport.VOCABULARY -> t
            t[0].isUpperCase() -> "X" + "x".repeat((t.length - 1).coerceAtMost(3))
            else -> "x".repeat(t.length.coerceAtMost(4))
        }
    }

    private companion object {
        const val TAG = "HighlightsDump"
        const val ACTION = "com.praveenpuglia.cleansms.DEBUG_HIGHLIGHTS_DUMP"

    }
}

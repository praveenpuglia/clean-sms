package com.praveenpuglia.cleansms.training

import com.praveenpuglia.cleansms.highlights.MoneyParse
import com.praveenpuglia.cleansms.highlights.MoneyParser

/** One bank alert going into template mining. */
internal class Sample(val institution: String, val body: String, val parse: MoneyParse) {
    /** Templates are only merged within one parse outcome, so "debited" and "credited" never blur into one. */
    val kind: String = when (parse) {
        is MoneyParse.Transaction -> with(parse.txn) { "transaction ${direction.name.lowercase()} ${instrument.name.lowercase()}${if (cardBillPayment) " bill" else ""}" }
        is MoneyParse.Ignored -> "ignored ${parse.reason.name.lowercase()}"
        is MoneyParse.Unrecognised -> "unrecognised ${parse.reason.name.lowercase()}"
    }
}

/** [sep] is the whitespace before the token: "", " " or "\n". Numbers and the parsed counterparty are [variable]. */
internal class Token(val text: String, val sep: String, val start: Int, val end: Int, val variable: Boolean)

internal sealed interface Part {
    val sep: String

    data class Fixed(val text: String, override val sep: String) : Part
    data class Slot(override val sep: String) : Part
}

/** What a slot holds, by majority over the template's messages: [agree] is that majority's share. */
internal data class SlotInfo(val label: String, val agree: Double, val shape: String)

internal class Template(val institution: String, val kind: String, val parts: List<Part>, val messages: Int, val slots: List<SlotInfo>)

/**
 * Recovers a bank's SMS templates from the messages themselves: messages of one bank and one parse
 * outcome are grouped by how much fixed text they share, and whatever differs between them becomes a
 * slot. Each slot is then named by what the parser read from it (amount, account, counterparty…) or,
 * failing that, by its shape (date, time, number…). Only fixed text and slot names come out; slot
 * values stay behind.
 */
internal object TemplateMiner {
    // A date with a month name ("19-May-26") is one token, so it varies as a whole
    private val tokenPattern = Regex("""\d{1,2}[-/. ]?[A-Za-z]{3}[-/. ]?\d{2,4}\b|\d[\d,.:/-]*\d|\d|[A-Za-z]+|[^\sA-Za-z\d]""")
    // "29-11-26", "2026/11/29", "19-May-26", "19 May 2026", "29.11.26", optionally with a time; not "500.00"
    private val date = Regex("""(?:\d{1,4}[-/](?:\d{1,2}|[A-Za-z]{3,9})(?:[-/]\d{2,4})?|\d{1,2}[ ]?[A-Za-z]{3,9}[ ,]*\d{2,4}|\d{1,2}\.\d{1,2}\.\d{2,4})(?:[ :,]+\d{1,2}:\d{2}(?::\d{2})?)?""")
    private val time = Regex("""\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AaPp][Mm])?""")
    private const val SAME_TEMPLATE = 0.7
    private val currency = Regex("""(?i)^(?:rs\.?|inr|₹)\s*""")
    // A bank sometimes writes the owner's email into a template ("Statement is sent to pr****@…"): always a slot
    private val email = Regex("""[\w.*+-]+@[\w-]+(?:\.[\w-]+)+""")

    private class Cluster(var parts: List<Part>, val members: MutableList<Pair<Sample, List<Token>>>)

    // ponytail: compares each message with every template of its bank (O(messages × templates × tokens²));
    // a few seconds for a few thousand alerts, bucket by first words if it gets slow
    fun mine(samples: List<Sample>): List<Template> = samples.groupBy { it.institution to it.kind }.flatMap { (key, group) ->
        val clusters = mutableListOf<Cluster>()
        group.forEach { sample ->
            val tokens = tokenize(sample)
            val best = clusters.map { it to align(it.parts, tokens) }.maxByOrNull { (c, pairs) -> similarity(c.parts, tokens, pairs) }
            if (best != null && similarity(best.first.parts, tokens, best.second) >= SAME_TEMPLATE) {
                best.first.parts = merge(best.first.parts, tokens, best.second)
                best.first.members += sample to tokens
            } else {
                clusters += Cluster(merge(emptyList(), tokens, emptyList()), mutableListOf(sample to tokens))
            }
        }
        clusters.map { c -> Template(key.first, key.second, c.parts, c.members.size, label(c)) }
    }.sortedWith(compareBy({ it.institution }, { -it.messages }))

    internal fun tokenize(sample: Sample): List<Token> {
        val body = sample.body
        val name = (sample.parse as? MoneyParse.Transaction)?.txn?.counterparty
        val nameRange = name?.let { body.indexOf(it, ignoreCase = true) }?.takeIf { it >= 0 }?.let { it until it + name.length }
        val emails = email.findAll(body).map { it.range }.toList()
        var previousEnd = 0
        return tokenPattern.findAll(body).map { m ->
            val gap = body.substring(previousEnd, m.range.first)
            previousEnd = m.range.last + 1
            val sep = when {
                '\n' in gap -> "\n"
                gap.isNotEmpty() -> " "
                else -> ""
            }
            val variable = m.value[0].isDigit() || nameRange?.contains(m.range.first) == true || emails.any { m.range.first in it }
            Token(m.value, sep, m.range.first, m.range.last + 1, variable)
        }.toList()
    }

    /** Pairs of (template part index, message token index): the template's fixed text found in order in the message. */
    private fun align(parts: List<Part>, tokens: List<Token>): List<Pair<Int, Int>> {
        val fixed = parts.indices.filter { parts[it] is Part.Fixed }
        fun matches(i: Int, j: Int) = !tokens[j].variable && (parts[fixed[i]] as Part.Fixed).text.equals(tokens[j].text, ignoreCase = true)
        val lcs = Array(fixed.size + 1) { IntArray(tokens.size + 1) }
        for (i in fixed.indices.reversed()) {
            for (j in tokens.indices.reversed()) {
                lcs[i][j] = if (matches(i, j)) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
            }
        }
        val pairs = mutableListOf<Pair<Int, Int>>()
        var i = 0
        var j = 0
        while (i < fixed.size && j < tokens.size) {
            when {
                matches(i, j) -> pairs += fixed[i++] to j++
                lcs[i + 1][j] >= lcs[i][j + 1] -> i++
                else -> j++
            }
        }
        return pairs
    }

    private fun similarity(parts: List<Part>, tokens: List<Token>, pairs: List<Pair<Int, Int>>): Double {
        val total = parts.count { it is Part.Fixed } + tokens.count { !it.variable }
        return if (total == 0) 0.0 else 2.0 * pairs.size / total
    }

    /** The template's matched fixed text stays; everything else between two matches collapses into one slot. */
    private fun merge(parts: List<Part>, tokens: List<Token>, pairs: List<Pair<Int, Int>>): List<Part> {
        if (parts.isEmpty()) {
            return tokens.fold(mutableListOf()) { out, t ->
                when {
                    !t.variable -> out += Part.Fixed(t.text, t.sep)
                    out.lastOrNull() !is Part.Slot -> out += Part.Slot(t.sep)
                }
                out
            }
        }
        val out = mutableListOf<Part>()
        var p = 0
        var t = 0
        for ((pi, ti) in pairs + (parts.size to tokens.size)) {
            if (p < pi || t < ti) out += Part.Slot(if (p < pi) parts[p].sep else tokens[t].sep)
            if (pi < parts.size) out += parts[pi]
            p = pi + 1
            t = ti + 1
        }
        return out
    }

    /** Each member's text for each slot, in order. */
    internal fun slotTexts(parts: List<Part>, sample: Sample, tokens: List<Token>): List<String> {
        val texts = mutableListOf<String>()
        var p = 0
        var t = 0
        for ((pi, ti) in align(parts, tokens) + (parts.size to tokens.size)) {
            val slots = (p until pi).count { parts[it] is Part.Slot }
            repeat(slots) { n -> texts += if (n == 0 && t < ti) sample.body.substring(tokens[t].start, tokens[ti - 1].end) else "" }
            p = pi + 1
            t = ti + 1
        }
        return texts
    }

    private fun label(cluster: Cluster): List<SlotInfo> {
        val perMember = cluster.members.map { (sample, tokens) ->
            slotTexts(cluster.parts, sample, tokens).map { labelOf(it.trim(), sample.parse) to shapeOf(it.trim()) }
        }
        val slotCount = cluster.parts.count { it is Part.Slot }
        return (0 until slotCount).map { i ->
            val seen = perMember.mapNotNull { it.getOrNull(i) }
            val (label, votes) = seen.groupingBy { it.first }.eachCount().maxBy { it.value }
            SlotInfo(label, votes.toDouble() / seen.size, seen.groupingBy { it.second }.eachCount().maxBy { it.value }.key)
        }
    }

    internal fun labelOf(text: String, parse: MoneyParse): String {
        val txn = (parse as? MoneyParse.Transaction)?.txn
        if (txn != null) {
            val paise = MoneyParser.toPaise(text.replace(currency, ""))
            val digits = text.filter(Char::isDigit)
            val name = txn.counterparty
            when {
                paise == txn.amountPaise -> return "amount"
                paise != null && paise == txn.balancePaise -> return "balance"
                name != null && text.length >= 2 && (text.contains(name, true) || name.contains(text, true)) -> return "counterparty"
                txn.reference != null && txn.reference in text -> return "reference"
                digits.isNotEmpty() && digits.length <= 6 && digits.endsWith(txn.accountTail) -> return "account"
            }
        }
        return when {
            text.isEmpty() -> "empty"
            time.matches(text) -> "time"
            date.matches(text) -> "date"
            email.matches(text) -> "email"
            '@' in text -> "vpa"
            text.all { it.isDigit() || it in ",." } -> "number"
            text.any(Char::isDigit) -> "code"
            else -> "text"
        }
    }

    /** "29-Nov-26" → "99-Xxx-99": lengths and punctuation only. */
    private fun shapeOf(text: String): String = text.take(24).map { c ->
        when {
            c.isDigit() -> '9'
            c.isUpperCase() -> 'X'
            c.isLetter() -> 'x'
            else -> c
        }
    }.joinToString("")
}

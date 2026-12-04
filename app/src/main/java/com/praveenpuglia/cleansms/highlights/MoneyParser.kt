package com.praveenpuglia.cleansms.highlights

import com.praveenpuglia.cleansms.CategoryClassifier

enum class Direction { DEBIT, CREDIT }

/**
 * What the alert is about: a bank account, a card (credit or debit), a FASTag, or a wallet (Paytm,
 * Amazon Pay, a bank's own wallet). FASTags and wallets are only used when no account or card is named.
 */
enum class Instrument { ACCOUNT, CARD, FASTAG, WALLET }

enum class Channel { UPI, IMPS, NEFT, RTGS, ATM, AUTO_DEBIT, CARD }

/** One money movement read from a bank or card alert. Amounts are in paise. */
data class MoneyTxn(
    val direction: Direction,
    val amountPaise: Long,
    val instrument: Instrument,
    /** The last (up to 4) digits the alert shows: "4521" for "A/c XX4521", "9001" for "A/c 123-456789-001". */
    val accountTail: String,
    val counterparty: String?,
    /** Available balance after the transaction, when the alert gives one (accounts only). */
    val balancePaise: Long?,
    val channel: Channel?,
    /** UPI/IMPS/NEFT reference, for matching the same payment across alerts. */
    val reference: String?,
    /**
     * A credit card bill being paid: the card's "payment received" credit, or a bank debit that says
     * it went to a credit card. Money moving between the user's own accounts, not spending or income.
     */
    val cardBillPayment: Boolean = false,
    /** Money into a FASTag or wallet ("recharged", "added to your wallet"), or the debit that paid for it. */
    val topUp: Boolean = false,
    /**
     * A payment to a card another bank collected ("Bill payment of INR … for ICICI Credit card … was received
     * on Axis Bank InstaCollect"): the card's bank as written. The entry belongs to that bank, not the sender.
     */
    val cardIssuer: String? = null,
)

enum class SkipReason {
    // Ignored: understood, and not a completed transaction
    OTP, REQUEST, FAILED, SCHEDULED, BILL, OFFER, BALANCE_ONLY, NO_AMOUNT,
    // "Your NEFT transaction … has been credited to the payee's A/c": the receiving end of a transfer
    // whose debit alert is already counted
    TRANSFER_RECEIPT,
    // Unrecognised: has an amount but the parser can't tell what happened, so it guesses nothing
    NO_DIRECTION, AMBIGUOUS_DIRECTION, NO_ACCOUNT,
}

sealed interface MoneyParse {
    data class Transaction(val txn: MoneyTxn) : MoneyParse
    data class Ignored(val reason: SkipReason) : MoneyParse
    data class Unrecognised(val reason: SkipReason) : MoneyParse
}

/**
 * Reads debits and credits from Indian bank and card alerts. Precision over recall: a message is a
 * transaction only when it has a completed-sounding verb next to an amount and a masked account or
 * card. Anything in doubt comes back [MoneyParse.Unrecognised], never guessed. Only call it for
 * messages from [MoneySenders]: the text alone can't tell a real bank from an impersonator.
 */
object MoneyParser {

    fun parse(body: String): MoneyParse {
        val text = body.replace(horizontalSpace, " ").replace(lineBreaks, "\n").trim()

        rejectReason(text)?.let { return MoneyParse.Ignored(it) }
        collectedCardPayment(text)?.let { return MoneyParse.Transaction(it) }

        val amounts = findAmounts(text)
        if (amounts.isEmpty()) return MoneyParse.Ignored(SkipReason.NO_AMOUNT)
        val candidates = amounts.filter { it.role == Role.TXN }
        if (candidates.isEmpty()) {
            return MoneyParse.Ignored(if (amounts.any { it.role == Role.BALANCE }) SkipReason.BALANCE_ONLY else SkipReason.NO_AMOUNT)
        }

        val pick = pickDirection(text, candidates) ?: return MoneyParse.Unrecognised(SkipReason.NO_DIRECTION)
        if (pick.ambiguous) return MoneyParse.Unrecognised(SkipReason.AMBIGUOUS_DIRECTION)
        val account = findAccount(text) ?: findWallet(text) ?: return MoneyParse.Unrecognised(SkipReason.NO_ACCOUNT)

        val balance = if (account.instrument != Instrument.CARD) {
            amounts.firstOrNull { it.role == Role.BALANCE && it.start > pick.amount.start }?.paise
                ?: amounts.firstOrNull { it.role == Role.BALANCE }?.paise
        } else {
            null
        }
        return MoneyParse.Transaction(
            MoneyTxn(
                direction = pick.direction,
                amountPaise = pick.amount.paise,
                instrument = account.instrument,
                accountTail = account.tail,
                counterparty = counterparty(text, pick.direction, account.tail),
                balancePaise = balance,
                channel = channel(text, account.instrument),
                reference = reference(text),
                cardBillPayment = isCardBillPayment(beforeFooter(text), pick.direction, account.instrument),
                topUp = isTopUp(beforeFooter(text), pick.direction, account.instrument),
            ),
        )
    }

    // ---- Card bill payments ----

    // "Bill payment of INR 13,712.77 for ICICI Credit card and ref no. Q… was received on Axis Bank InstaCollect"
    private val collectedPayment = Regex(
        """(?i)\bbill payment of (?:rs\.?|inr|₹)\s*(\d[\d,]*(?:\.\d{1,2})?)\s+for\s+([a-z][a-z ]{1,40}?)\s+credit\s*card\b[^\n]{0,100}?\b(?:was|has been|is)\s+received\b""",
    )

    /** A card bill paid through another bank's collection service: a payment to the named bank's card, digits unknown. */
    private fun collectedCardPayment(text: String): MoneyTxn? {
        val match = collectedPayment.find(text) ?: return null
        val paise = toPaise(match.groupValues[1])?.takeIf { it > 0 } ?: return null
        return MoneyTxn(
            Direction.CREDIT, paise, Instrument.CARD, accountTail = "", counterparty = null, balancePaise = null, channel = null,
            reference = reference(text), cardBillPayment = true, cardIssuer = match.groupValues[2].trim(),
        )
    }

    private val paymentWord = Regex("""(?i)\bpayment\b|\bpaid\b""")
    private val refundWord = Regex("""(?i)\brefund|\brevers|\bcash\s*back\b""")
    private val cardBill = Regex("""(?i)\b(?:credit\s*card|cc|card)\s*(?:bill|payment|dues?)\b|\b(?:towards|for)\b[^.\n]{0,30}\bcredit\s*card\b|\bpayment towards (?:your )?(?:credit )?card\b""")

    private fun isCardBillPayment(text: String, direction: Direction, instrument: Instrument): Boolean = when {
        refundWord.containsMatchIn(text) -> false
        instrument == Instrument.CARD && direction == Direction.CREDIT -> paymentWord.containsMatchIn(text)
        instrument == Instrument.ACCOUNT && direction == Direction.DEBIT -> cardBill.containsMatchIn(text)
        else -> false
    }

    // ---- FASTags and wallets ----

    private val fastag = Regex("""(?i)\bfastag\b""")
    private val wallet = Regex("""(?i)\bwallet\b|\b(?:amazon pay|paytm|mobikwik|freecharge|ola money|phonepe)\s+balance\b""")
    // "KA01AB1234", "MH 12 DE 4567": a FASTag is told apart by its vehicle's last 4 digits
    private val vehicle = Regex("""\b[A-Z]{2}\s?\d{1,2}\s?[A-Z]{0,3}\s?(\d{4})\b""")
    private val topUpWord = Regex("""(?i)\brecharg|\btop[\s-]?up|\btopped up\b|\bloaded\b|\badd(?:ed)? money\b|\badded to\b""")

    /** Only when no bank account or card is named: a FASTag, else a wallet. */
    private fun findWallet(text: String): Account? = when {
        fastag.containsMatchIn(text) -> Account(0, vehicle.find(text)?.groupValues?.get(1).orEmpty(), Instrument.FASTAG)
        wallet.containsMatchIn(text) -> Account(0, "", Instrument.WALLET)
        else -> null
    }

    /** Money moving into the user's own FASTag or wallet: the top-up itself, or the bank/card debit that paid for it. */
    private fun isTopUp(text: String, direction: Direction, instrument: Instrument): Boolean = when {
        refundWord.containsMatchIn(text) -> false
        instrument == Instrument.FASTAG || instrument == Instrument.WALLET -> direction == Direction.CREDIT && topUpWord.containsMatchIn(text)
        else -> direction == Direction.DEBIT && (fastag.containsMatchIn(text) || wallet.containsMatchIn(text))
    }

    // ---- Messages that mention money but aren't a completed transaction ----

    private fun rejectReason(text: String): SkipReason? = when {
        // A real code plus an OTP word; a "never share your OTP" footer on a debit alert has no code
        otpWords.containsMatchIn(text) && CategoryClassifier.extractHighPrecisionOtp(text) != null -> SkipReason.OTP
        requestWords.containsMatchIn(text) -> SkipReason.REQUEST
        transferReceipt.containsMatchIn(text) -> SkipReason.TRANSFER_RECEIPT
        failedWords.containsMatchIn(text) && !settledRefund.containsMatchIn(text) -> SkipReason.FAILED
        scheduledWords.containsMatchIn(text) -> SkipReason.SCHEDULED
        billWords.containsMatchIn(text) -> SkipReason.BILL
        offerWords.containsMatchIn(text) -> SkipReason.OFFER
        else -> null
    }

    private val otpWords = Regex("""(?i)\botp\b|one[\s-]?time\s+pass|verification code|authori[sz]ation code|\bauth code|security code""")
    private val requestWords = Regex("""(?i)collect request|has requested|requested (?:money|payment|rs|inr|₹)|payment request|request(?:ed)? (?:of|for) (?:rs|inr|₹)""")
    private val transferReceipt = Regex("""(?i)\byour (?:neft|imps|rtgs) transaction\b[^\n]{0,160}?\bcredited to the\b""")
    private val failedWords = Regex("""(?i)\b(?:failed|declined|unsuccessful|rejected|could not be (?:processed|completed)|not been processed|insufficient (?:funds|balance))\b""")
    private val settledRefund = Regex("""(?i)\b(?:has been|have been|is|was)\s+(?:reversed|refunded|credited)\b|\breversed to\b|\brefund of\b""")
    private val scheduledWords = Regex(
        """(?i)\bwill be (?:auto[\s-]?)?(?:debited|credited|deducted|charged|reversed|refunded|processed|paid)\b|\bto be (?:debited|credited)\b""" +
            """|\bscheduled\b|\bregistered successfully\b|\b(?:mandate|autopay|standing instruction)\b[^.\n]{0,60}\b(?:registered|created|set up|activated)\b""",
    )
    private val billWords = Regex(
        """(?i)\bmin(?:imum)?\.?\s*(?:amt|amount)?\.?\s*due\b|\btotal\s*(?:amt|amount)?\.?\s*due\b|\bamount due\b|\bpayment due\b|\bis due\b|\bdue (?:on|by|date)\b|\bstatement\b""",
    )
    private val offerWords = Regex(
        """(?i)\bpre[\s-]?approved\b|\beligible for\b|\bapply now\b|\boffers?\b|\bget (?:flat |up to |upto )?(?:\d+\s?%|rs|inr|₹)|\blimit (?:has been )?(?:increased|enhanced)\b|\bincreased to\b""",
    )

    // ---- Amounts ----

    private enum class Role { TXN, BALANCE, LIMIT, OTHER }

    private data class Amount(val start: Int, val end: Int, val paise: Long, val role: Role)

    // ₹486 · Rs.486.00 · Rs 1,05,000 · Rs:486 · INR1,212 · Rs500
    private val currencyAmount = Regex("""(?i)(?:₹|\brs(?![a-z])\.?|\binr(?![a-z]))\s*[:.]?\s*(\d[\d,]*(?:\.\d{1,2})?)""")
    // "debited by 486.0": some banks drop the currency right after the verb
    // "Your avl Bal is 77,000.00": HSBC drops the currency on balances
    private val bareBalance = Regex("""(?i)\bbal(?:ance)?\s*(?:is\s*)?[:.]?\s*(\d[\d,]*\.\d{2})(?![\d,])""")
    private val bareAmount = Regex("""(?i)\b(?:debited|credited)\s+(?:by|for|with)\s+(\d[\d,]*(?:\.\d{1,2})?)(?![\d,])""")
    private val limitWords = Regex("""(?i)\b(?:limit|lmt)\b""")
    private val balanceWords = Regex("""(?i)\b(?:bal|balance|avl|avlbl|avail|available|avlbal)\b""")
    private val dueWords = Regex("""(?i)\bdue\b""")

    private fun findAmounts(text: String): List<Amount> {
        val raw = (currencyAmount.findAll(text) + bareAmount.findAll(text) + bareBalance.findAll(text))
            .mapNotNull { m -> m.groups[1]?.let { g -> Triple(m.range.first, g.range.last + 1, toPaise(g.value)) } }
            .filter { (_, _, paise) -> paise != null && paise > 0 }
            .distinctBy { it.second }
            .sortedBy { it.first }
            .toList()
        var previousEnd = 0
        return raw.map { (start, end, paise) ->
            Amount(start, end, paise!!, roleOf(text, start, previousEnd)).also { previousEnd = end }
        }
    }

    /** What the words just before an amount (same sentence, after the previous amount) say it is. */
    private fun roleOf(text: String, start: Int, previousEnd: Int): Role {
        val sentence = maxOf(text.lastIndexOf(". ", start - 1) + 2, text.lastIndexOf('\n', start - 1) + 1)
        val prefix = text.substring(maxOf(previousEnd, start - 40, sentence, 0).coerceAtMost(start), start)
        return when {
            limitWords.containsMatchIn(prefix) -> Role.LIMIT
            balanceWords.containsMatchIn(prefix) -> Role.BALANCE
            dueWords.containsMatchIn(prefix) -> Role.OTHER
            else -> Role.TXN
        }
    }

    internal fun toPaise(number: String): Long? {
        val parts = number.replace(",", "").split('.')
        val rupees = parts[0].toLongOrNull() ?: return null
        val fraction = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0
        if (rupees > MAX_RUPEES) return null
        return rupees * 100 + fraction
    }

    private const val MAX_RUPEES = 1_000_000_000L

    // ---- Direction ----

    private val strongDebit = Regex("""(?i)\b(?:debited|debit(?!\s*card)|spent|withdrawn|withdrawal|deducted|paid|sent|purchased?|charged|used (?:for|at)|payment successful)\b""")
    private val strongCredit = Regex("""(?i)\b(?:credited|credit(?!\s*(?:card|limit|score|report|line|of))|received|deposited|deposit|refund(?:ed)?|reversed|reversal|thank you for (?:your )?payment(?=[^\n]{0,80}?\bcredit card\b)|(?:fastag|wallet)\b[^.\n]{0,60}?\b(?:recharged|topped up|loaded)|added to (?:your )?[\w ]{0,20}?wallet)\b""")
    // Only when no strong verb is near: "Txn Rs.2150 On HDFC Bank Card", "Thank you for using your card for Rs"
    private val weakDebit = Regex("""(?i)\b(?:txn|transaction|using|transfer(?:red)?)\b""")
    private const val VERB_WINDOW = 60
    private const val AMBIGUITY_MARGIN = 5

    private data class Pick(val amount: Amount, val direction: Direction, val ambiguous: Boolean)

    // "Rs.250.00 Dr. from A/C", "Acct XXX730 Cr. INR 500": only before from/to/a currency, so a
    // "Total Bal:Rs.999.99CR. Avlbl" balance marker or "Dr. Sharma" never counts
    private val drCr = Regex("""(?i)\b(dr|cr)\.?(?=\s*(?:from|to|inr|rs\b|₹))""")

    private fun pickDirection(text: String, candidates: List<Amount>): Pick? {
        val strong = strongDebit.findAll(text).map { it.range to Direction.DEBIT } +
            strongCredit.findAll(text).map { it.range to Direction.CREDIT } +
            drCr.findAll(text).map { it.range to if (it.groupValues[1].equals("dr", true)) Direction.DEBIT else Direction.CREDIT }
        return nearest(candidates, strong.toList())
            ?: nearest(candidates, weakDebit.findAll(text).map { it.range to Direction.DEBIT }.toList())
    }

    private fun nearest(candidates: List<Amount>, verbs: List<Pair<IntRange, Direction>>): Pick? {
        val scored = candidates.flatMap { amount ->
            verbs.map { (range, direction) -> Triple(amount, direction, gap(range, amount)) }
        }.filter { it.third <= VERB_WINDOW }
        val best = scored.minByOrNull { it.third } ?: return null
        val ambiguous = scored.any { it.first == best.first && it.second != best.second && it.third <= best.third + AMBIGUITY_MARGIN }
        return Pick(best.first, best.second, ambiguous)
    }

    private fun gap(verb: IntRange, amount: Amount): Int = when {
        verb.last < amount.start -> amount.start - verb.last - 1
        verb.first >= amount.end -> verb.first - amount.end
        else -> 0
    }

    // ---- Account or card ----

    private data class Account(val start: Int, val tail: String, val instrument: Instrument)

    private const val KEYWORDS = """(?:\s*(?:no\.?|number|ending|with|is))*\s*[:.\-]?\s*"""
    // "XX", "xxx-xxx", "**", "..."
    private const val MASK = """(?:[x*]+(?:[-\s]?[x*]+)*[-\s]?|\.{2,}\s?)?"""
    // "4521", "123-456789-001", "112-458***-008", or a full unmasked number
    private const val ACCOUNT_DIGITS = """(\d{2,6}(?:[-*]+\d{2,8}){1,3}|\d{3,18})(?!\d)"""
    private val accountMask = Regex("""(?i)(?<![a-z])(?:a/c|acct|account|ac)$KEYWORDS$MASK$ACCOUNT_DIGITS""")
    // "Card", brand names that end in it ("BOBCARD ending 4521"), and "CC 4521"
    private val cardMask = Regex("""(?i)(?:(?:\b|(?<=[a-z]))card|\bcc)$KEYWORDS$MASK(\d{4,6})(?!\d)""")
    private val bareMask = Regex("""(?i)(?<![a-z0-9])(?:[x*]{2,}|\.{3,})\s?(\d{3,6})(?!\d)""")
    private val cardBefore = Regex("""(?i)\bcard\b[^\n]{0,20}$""")
    private val yoursBefore = Regex("""(?i)\b(?:your|ur)\b[^\n]{0,20}$""")
    // "linked to mobile XXXXXX798" is a phone number, not an account
    private val mobileBefore = Regex("""(?i)\b(?:mobile|mob|phone)\b\W*$""")

    /** The account the alert is about: the one called "your", else the first one named. */
    /** The card or account an alert names ("Credit Card XX4521" → CARD to "4521"), for the bills parser. */
    internal fun namedAccount(text: String): Pair<Instrument, String>? = findAccount(text)?.let { it.instrument to it.tail }

    private fun findAccount(text: String): Account? {
        val found = (
            accountMask.findAll(text).map { Account(it.range.first, tailOf(it.groupValues[1]), Instrument.ACCOUNT) } +
                cardMask.findAll(text).map { Account(it.range.first, tailOf(it.groupValues[1]), Instrument.CARD) } +
                bareMask.findAll(text).filterNot { mobileBefore.containsMatchIn(text.substring(maxOf(0, it.range.first - 12), it.range.first)) }.map { m ->
                    val card = cardBefore.containsMatchIn(text.substring(maxOf(0, m.range.first - 20), m.range.first))
                    Account(m.range.first, tailOf(m.groupValues[1]), if (card) Instrument.CARD else Instrument.ACCOUNT)
                }
            ).sortedBy { it.start }.distinctBy { it.tail to it.instrument }.toList()
        return found.firstOrNull { yoursBefore.containsMatchIn(text.substring(maxOf(0, it.start - 25), it.start)) }
            ?: found.firstOrNull()
    }

    /**
     * Banks show 3 to 6 trailing digits, or the whole number; the last 4 identify the account across
     * formats. With a mask in the middle ("112-458***-008") only the digits after it are the tail.
     */
    private fun tailOf(raw: String): String {
        val afterMask = raw.substringAfterLast('*')
        return afterMask.filter(Char::isDigit).takeLast(4)
    }

    // ---- Counterparty (best effort; null rather than a wrong name). Names start with a letter and never
    // carry a phone or reference number, which keeps "SMS BLOCK to 9840909000" footers out. ----

    private const val STOP = """(?=\s+(?:on|via|ref|refno|upi|imps|neft|rtgs|thru|not|avl|bal|from|for|dt|by|umrn)\b|\s*\(|[.,;:](?:\s|$)|\n|$)"""
    // Merchant names carry "*" ("AMZ*Amazon Pay") and "&"
    private const val NAME = """(?!(?:on|via|by|at|for|from|to|towards|is|has|was|with|in|and)\b)([a-z][\w@&.'* /-]{1,40}?)"""
    private val upiPath = Regex("""(?i)\bupi/(?:p2[am]/)?\d{6,}/([a-z][a-z0-9 &'.-]*?)(?=\s+(?:bal|avl|avail|not|total)\b|\s+-|\n|$|\.\s|\.$)""")
    private val payeeCredited = Regex("""(?i);\s*([a-z][\w &.'-]{1,40}?)\s+credited\b""")
    private val info = Regex("""(?i)\binfo[:.]?\s*([^\n]+?)(?=\.\s|\.$|\n|$)""")
    private val toOrAt = Regex("""(?i)\b(?:to|at)\s+(?:vpa\s+)?$NAME$STOP""")
    private val fromOrBy = Regex("""(?i)\b(?:from|by)\s+(?:vpa\s+)?$NAME$STOP""")
    private val towards = Regex("""(?i)\btowards\s+$NAME$STOP""")
    // "For IMPS -RAVI KUMAR- 433512345678"
    private val transferFor = Regex("""(?i)\bfor\s+(?:imps|neft|rtgs|upi)\s*-\s*([a-z][\w .&'*]{1,40}?)\s*-""")
    // "from SBIN A/c of RAVI KUMAR ."
    private val accountOf = Regex("""(?i)\ba/c\s+(?:[x*]*\w*\s+)?of\s+$NAME(?=\s*\.(?:\s|$)|\s*\n|\s*$)""")
    // "to SBIN A/c ***1234 RAVI KUMAR ."
    private val accountThenName = Regex("""(?i)\b(?:to|from)\s+(?:\w+\s+)?a/c\s+[x*]+\d+\s+$NAME(?=\s*\.(?:\s|$)|\s*\n|\s*$)""")
    // "for NE12345-HDFC1234-ACME PVT LTD." (salary and NEFT credits)
    private val creditFor = Regex("""(?i)\bfor\s+(\w*\d\w*-[^\n]+?)(?=\.(?:\s|$|[A-Z])|\n|$)""")
    // ICICI: "spent using ICICI Bank Card XX7731 on 12-Apr-26 on AMAZON PAY IN E."
    private val dateThenOn = Regex("""(?i)\bon\s+\d{1,2}[-/ ][a-z]{3}[-/ ]\d{2,4}\s+on\s+$NAME(?=\.\s|\.$|\s+avl\b|\n|$)""")
    private val linkedMobile = Regex("""(?i)\blinked to mobile\s*[x*\d]*?(\d{3,4})\b""")
    private val cashDeposit = Regex("""(?i)\bcash deposit""")
    private val notAName = Regex(
        """(?i)^(?:a/c|ac|acct|account|your|ur|the|you|upi|imps|neft|rtgs|transfer|mob|mobile|cash|atm|rs|inr|card|nach|ecs|e-?mandate|mandate|report|fraud|dispute|block|call|sms|helpline)\b|^(?:rs|inr)\s*\d|\d{6,}|\ba/c\b|\bcredit card\b""",
    )

    // Where an alert's "if this wasn't you" footer starts; payees are never named after it
    private val footer = Regex(
        """(?i)\bnot (?:you|u)\b|\bif not\b|\bnot done by\b|\bif this (?:is|was) not\b|\bsms\s*bl(?:oc)?k|\bcall\s*(?:us\s*)?(?:on\s*)?\+?\d|\breport(?: fraud)? at\b|\breport fraud\b|\bfor dispute\b|\bfwd this\b|\b(?:to )?know more\b|\bclick\b""",
    )

    private fun beforeFooter(text: String): String = footer.find(text)?.let { text.substring(0, it.range.first) } ?: text

    private fun counterparty(fullText: String, direction: Direction, ownTail: String): String? {
        val text = beforeFooter(fullText)
        upiPath.find(text)?.let { clean(it.groupValues[1]) }?.let { return it }
        if (direction == Direction.DEBIT) payeeCredited.find(text)?.let { clean(it.groupValues[1]) }?.let { return it }
        info.find(text)?.let { fromInfo(it.groupValues[1]) }?.let { return it }
        transferFor.find(text)?.let { clean(it.groupValues[1]) }?.let { return it }
        accountOf.find(text)?.let { clean(it.groupValues[1]) }?.let { return it }
        accountThenName.find(text)?.let { clean(it.groupValues[1]) }?.let { return it }
        dateThenOn.find(text)?.let { clean(it.groupValues[1]) }?.let { return it }
        if (direction == Direction.CREDIT) creditFor.find(text)?.let { fromInfo(it.groupValues[1]) }?.let { return it }
        val preposition = if (direction == Direction.DEBIT) toOrAt else fromOrBy
        preposition.findAll(text).firstNotNullOfOrNull { clean(it.groupValues[1]) }?.let { return it }
        if (direction == Direction.DEBIT) towards.findAll(text).firstNotNullOfOrNull { clean(it.groupValues[1]) }?.let { return it }
        if (cashDeposit.containsMatchIn(text)) return "Cash deposit"
        linkedMobile.find(text)?.let { return "Mobile ••${it.groupValues[1]}" }
        // "by A/c linked to VPA john@okaxis": the UPI ID, wherever it is
        vpa.findAll(text).firstOrNull { !yoursBefore.containsMatchIn(text.substring(maxOf(0, it.range.first - 25), it.range.first)) }
            ?.let { return it.value }
        // "from A/c XX5678": the other account, when it isn't the user's own
        val other = if (direction == Direction.DEBIT) toAccount else fromAccount
        return other.findAll(text).map { tailOf(it.groupValues[1]) }.firstOrNull { it != ownTail }?.let { "A/c ••$it" }
    }

    private val vpa = Regex("""(?i)(?<![\w.-])[a-z0-9][\w.-]{1,60}@[a-z][a-z0-9]{1,30}(?![\w@]|\.[a-z])""")
    private val fromAccount = Regex("""(?i)\b(?:from|by)\s+(?:a/c|acct|account|ac)$KEYWORDS$MASK$ACCOUNT_DIGITS""")
    private val toAccount = Regex("""(?i)\bto\s+(?:the credit of\s+)?(?:a/c|acct|account|ac)$KEYWORDS$MASK$ACCOUNT_DIGITS""")

    /** "NEFT-HDFCN52026112712345-ACME PVT LTD" → "ACME PVT LTD"; "BPCL PETROL PUMP" stays. */
    private fun fromInfo(value: String): String? = value.split('-', '/')
        .map { it.trim() }
        .lastOrNull { segment -> segment.count(Char::isLetter) >= 3 && segment.count(Char::isDigit) < 6 && !channelWord.matches(segment) }
        ?.let(::clean)

    private val channelWord = Regex("""(?i)upi|imps|neft|rtgs|p2[am]|cr|dr|mb|ib""")

    private fun clean(raw: String): String? {
        val name = raw.trim().removePrefixIgnoringCase("upi/").trimEnd('.', ',', ';', ':', '-', '/', '*', ' ').replace(Regex("""\s{2,}"""), " ")
            .replace(trailingMandate, "")
        if (name.length < 2 || name.length > 40 || notAName.containsMatchIn(name)) return null
        return name
    }

    private val trailingMandate = Regex("""(?i)\s+(?:autopay|auto pay|e-?mandate|mandate|nach|si)$""")

    private fun String.removePrefixIgnoringCase(prefix: String) = if (startsWith(prefix, ignoreCase = true)) substring(prefix.length) else this

    // ---- Channel and reference ----

    private val channels = listOf(
        Channel.ATM to Regex("""(?i)\batm\b|\bwithdrawn\b|\bwithdrawal\b"""),
        Channel.AUTO_DEBIT to Regex("""(?i)\b(?:nach|ecs|e-?mandate|mandate|auto[\s-]?debit|autopay|standing instruction)\b"""),
        Channel.NEFT to Regex("""(?i)\bneft\b"""),
        Channel.RTGS to Regex("""(?i)\brtgs\b"""),
        Channel.IMPS to Regex("""(?i)\bimps\b"""),
        Channel.UPI to Regex("""(?i)\bupi\b|\bvpa\b|[a-z0-9._-]+@[a-z]{2,}"""),
    )

    private fun channel(text: String, instrument: Instrument): Channel? =
        channels.firstOrNull { (_, regex) -> regex.containsMatchIn(text) }?.first
            ?: if (instrument == Instrument.CARD) Channel.CARD else null

    private val referencePatterns = listOf(
        Regex("""(?i)\bupi/(?:p2[am]/)?(\d{9,18})\b"""),
        Regex("""(?i)\b(?:upi(?:\s*ref)?(?:\s*no)?|ref(?:erence)?(?:\s*no)?|refno|rrn|utr|imps(?:\s*ref)?)\s*[:.#]?\s*(\d{9,18})\b"""),
    )

    private fun reference(text: String): String? = referencePatterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }

    private val horizontalSpace = Regex("""[ \t\u000B\f\r ]+""")
    private val lineBreaks = Regex(""" ?\n[ \n]*""")
}

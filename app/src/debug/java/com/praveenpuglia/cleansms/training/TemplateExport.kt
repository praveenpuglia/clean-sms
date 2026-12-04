package com.praveenpuglia.cleansms.training

import org.json.JSONArray
import org.json.JSONObject

/**
 * Turns mined templates into the training export. Digits never leave (they're always slots). A fixed
 * word outside [VOCABULARY] leaves only from a template seen at least [MIN_MESSAGES] times and only if
 * the person didn't hide it on review; from rarer templates such words are hidden without asking,
 * since one or two messages can't tell a template's words from the values in them.
 */
internal object TemplateExport {
    const val MIN_MESSAGES = 3

    // Masks like "XXXXXX" in "XXXXXX1234" are template text, not personal
    private fun unknown(word: String) = word[0].isLetter() && word.lowercase() !in VOCABULARY && !word.all { it == 'x' || it == 'X' }

    /** Words to review, most widely used first, with how many templates use each. */
    fun wordsToReview(templates: List<Template>): List<Pair<String, Int>> = templates
        .filter { it.messages >= MIN_MESSAGES }
        .flatMap { t -> t.parts.filterIsInstance<Part.Fixed>().map { it.text.lowercase() }.filter(::unknown).distinct() }
        .groupingBy { it }.eachCount()
        .entries.sortedWith(compareBy({ -it.value }, { it.key })).map { it.key to it.value }

    fun isHidden(template: Template, part: Part.Fixed, hidden: Set<String>): Boolean =
        unknown(part.text) && (template.messages < MIN_MESSAGES || part.text.lowercase() in hidden)

    /** "Spent Rs.{amount} On HDFC Bank Card {account} At {counterparty}", hidden words as ▇▇▇. */
    fun preview(template: Template, hidden: Set<String>): String {
        var slot = 0
        return template.parts.joinToString("") { part ->
            part.sep + when (part) {
                is Part.Fixed -> if (isHidden(template, part, hidden)) "▇▇▇" else part.text
                is Part.Slot -> "{${template.slots[slot++].label}}"
            }
        }.trim()
    }

    fun json(templates: List<Template>, hidden: Set<String>): String {
        val list = JSONArray()
        templates.forEach { t ->
            var slot = 0
            val parts = JSONArray()
            t.parts.forEach { part ->
                parts.put(
                    when {
                        part is Part.Slot -> t.slots[slot++].let {
                            JSONObject().put("sep", part.sep).put("slot", it.label).put("agree", "%.2f".format(it.agree).toDouble()).put("shape", it.shape)
                        }
                        isHidden(t, part as Part.Fixed, hidden) -> JSONObject().put("sep", part.sep).put("slot", "hidden")
                        else -> JSONObject().put("sep", part.sep).put("text", part.text)
                    },
                )
            }
            list.put(JSONObject().put("institution", t.institution).put("kind", t.kind).put("messages", t.messages).put("parts", parts))
        }
        return JSONObject().put("version", 1).put("templates", list).toString(1)
    }

    /** Words common in Indian bank alerts, safe to export without review. */
    val VOCABULARY = """
        a an the of to from for by at on in with via is was has have been be your ur you u we our us it its
        dear customer user sir madam hi hello thank thanks thankyou welcome please kindly alert update info
        rs inr amount amt balance bal avl avlbl avbl avail available total limit lmt credit debit credited debited
        spent paid sent received deposit deposited withdrawn withdrawal transfer transferred transaction
        txn trxn trx txns tran payment payments purchase purchased charged used using refund refunded reversed
        reversal cashback account acct ac acc a c card cards no number ending ends end xx x
        bank banking hsbc india limited ltd sbi hdfc icici axis kotak yes idfc first au pnb bob canara union
        indusind federal rbl bandhan idbi baroda dbs citi amex american express standard chartered sc boi
        upi imps neft rtgs nach ecs mandate emandate autopay auto vpa ref refno reference rrn utr id
        date time ist am pm on dt jan feb mar apr may jun jul aug sep oct nov dec
        not if this was done call report fraud dispute block blocked sms helpline care contact visit
        immediately now app net mobile online netbanking login www http https com in co
        merchant towards toward value pos ecom atm cash branch international domestic
        successfully success initiated processed completed failed declined due
        and or any other details click link know more t tc apply
        beneficiary payee recipient remitter linked deducted umrn
        statement bill generated minimum min outstanding pay before by
        otp code do share never anyone valid mins minutes
        reissue lost stolen register registered verify
        ready generated spent sms dated your
        bill bills electricity power gas water broadband internet fiber postpaid prepaid premium policy insurance
        emi instalment installment renewal renew renewed expiry expire expires expired overdue late fee fees penalty
        consumer connection plan pack subscription pay payable generated unpaid avoid disconnection service
        pnr flight flights train trains coach berth seat seats journey doj boarding departure departs arrival arrives
        gate terminal checkin web class passenger passengers ticket tickets booked booking confirmed cancelled waitlist
        wl rac cnf chart prepared platform bus pickup drop route sleeper sl cc ee dep arr sch quota gen tatkal
        delayed delay rescheduled schedule status trip itinerary airport station hrs min fare total
    """.trim().split(Regex("""\s+""")).toSet()
}

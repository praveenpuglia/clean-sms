package com.praveenpuglia.cleansms.training

import com.praveenpuglia.cleansms.highlights.MoneyParser
import org.junit.Assert.assertEquals
import org.junit.Test

class TemplateMinerTest {
    private fun sample(body: String, bank: String = "hdfc_bank") = Sample(bank, body, MoneyParser.parse(body))

    private val cardSpends = listOf(
        "Spent Rs.499 On HDFC Bank Card 1188 At RSP*INSTAMOJO On 2026-11-20:18:22:01.Not You? To Block+Reissue Call 18002586161/SMS BLOCK CC 1188 to 7308080808",
        "Spent Rs.1,250.50 On HDFC Bank Card 1188 At SWIGGY On 2026-11-21:09:02:11.Not You? To Block+Reissue Call 18002586161/SMS BLOCK CC 1188 to 7308080808",
        "Spent Rs.86 On HDFC Bank Card 3307 At AMAZON PAY IN E On 2026-11-22:21:40:00.Not You? To Block+Reissue Call 18002586161/SMS BLOCK CC 3307 to 7308080808",
    )
    private val credit = "Rs.1,250.00 credited to A/c XX1234 by NEFT from RAVI KUMAR on 19-May-26 13:42. Bal: Rs.29,090.50. -HDFC Bank"

    @Test
    fun alertsOfOneLayoutBecomeOneTemplateWithNamedSlots() {
        val templates = TemplateMiner.mine((cardSpends + credit).map(::sample))
        assertEquals(2, templates.size)
        val spend = templates.first { it.messages == 3 }
        assertEquals(
            "Spent Rs.{amount} On HDFC Bank Card {account} At {counterparty} On {date}.Not You? To Block+Reissue Call {number}/SMS BLOCK CC {account} to {number}",
            TemplateExport.preview(spend, emptySet()),
        )
        assertEquals("transaction debit card", spend.kind)
    }

    @Test
    fun slotsAreNamedByWhatTheParserReadOrByShape() {
        val credit = sample(credit)
        assertEquals("date", TemplateMiner.labelOf("19-May-26 13:42", credit.parse))
        assertEquals("number", TemplateMiner.labelOf("500.00", credit.parse))
        assertEquals("balance", TemplateMiner.labelOf("29,090.50", credit.parse))
        assertEquals("time", TemplateMiner.labelOf("13:42", credit.parse))
        assertEquals("amount", TemplateMiner.labelOf("Rs.1,250.00", credit.parse))
        val statement = TemplateMiner.mine(listOf(sample("Card XX1234 statement is sent to an*****ya@example.com. Total due Rs 500.")))
        assertEquals("Card XX{number} statement is sent to {email}. Total due Rs {number}.", TemplateExport.preview(statement.single(), emptySet()))
    }

    @Test
    fun aMerchantSeenEveryTimeIsStillASlotNotFixedText() {
        val same = cardSpends.map { it.replace(Regex("At .*? On"), "At NETFLIX On") }
        val template = TemplateMiner.mine(same.map(::sample)).single()
        assertEquals("counterparty", template.slots[2].label)
    }

    @Test
    fun unusualWordsAreHiddenUnlessReviewedAndTemplatesSeenOnceHideThemAll() {
        val greeting = (1..3).map { "Dear PRIYA, Rs.${it}00 credited to A/c XX1234 by UPI. Avl Bal Rs.5,000.00" }
        val templates = TemplateMiner.mine((greeting + credit).map(::sample))
        assertEquals(listOf("priya" to 1), TemplateExport.wordsToReview(templates))
        val greetingTemplate = templates.first { it.messages == 3 }
        assertEquals("Dear ▇▇▇, Rs.{amount} credited to A/c XX{account} by UPI. Avl Bal Rs.{balance}", TemplateExport.preview(greetingTemplate, setOf("priya")))
        // Seen once: RAVI KUMAR is a slot already, and words like "Rs" or "HDFC" are vocabulary
        assertEquals("Rs.{amount} credited to A/c XX{account} by NEFT from {counterparty} on {date}. Bal: Rs.{balance}. -HDFC Bank", TemplateExport.preview(templates.first { it.messages == 1 }, emptySet()))
        val masked = TemplateMiner.mine(listOf(sample("Rs.500.00 debited from A/c XXXXXX1234 on 29-11-26. -Bank")))
        assertEquals("Rs.{amount} debited from A/c XXXXXX{account} on {date}. -Bank", TemplateExport.preview(masked.single(), emptySet()))
    }
}

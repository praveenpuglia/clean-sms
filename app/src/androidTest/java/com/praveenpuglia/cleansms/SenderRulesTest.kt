package com.praveenpuglia.cleansms

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasAnyAncestor
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.praveenpuglia.cleansms.ui.SenderMenuTestTags
import com.praveenpuglia.cleansms.ui.blocked.BlockedTestTags
import com.praveenpuglia.cleansms.ui.inbox.MainInboxTestTags
import com.praveenpuglia.cleansms.ui.thread.ThreadDetailTestTags
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pin, mute and block, from the inbox and from a conversation. */
@RunWith(AndroidJUnit4::class)
class SenderRulesTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Before
    fun setUp() {
        listOf(
            "cmd role add-role-holder android.app.role.SMS ${context.packageName} 0",
            "dumpsys deviceidle whitelist +${context.packageName}",
        ).forEach { command ->
            ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
        }
        AppSettings.setOnboardingCompleted(context)
        AppSettings.setAllTabEnabled(context, false)
        AppSettings.setDefaultTab(context, AppSettings.DefaultTab.PERSONAL)
        AppSettings.setTabOrder(context, emptyList())
        AppSettings.setTabReorderHintSeen(context)
        cleanUp()
        insert(OLDER, "Older", System.currentTimeMillis() - 60_000)
        insert(NEWER, "Newer", System.currentTimeMillis())
    }

    @After
    fun cleanUp() {
        AppSettings.setGroupSenders(context, true)
        SenderRule.entries.forEach { SenderRules.set(context, it, listOf(OLDER, NEWER, GROUP_A, GROUP_B, GROUP_OTHER_ROUTE), on = false) }
        listOf(OLDER, NEWER, GROUP_A, GROUP_B, GROUP_OTHER_ROUTE).forEach { context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(it)) }
    }

    @Test
    fun rulesCoverTheExactSenderIdAndAPhoneNumberInAnyFormat() {
        assertNotEquals("another operator's variant", SenderRules.keyFor("VM-HDFCBK-P"), SenderRules.keyFor("JD-HDFCBK-P"))
        assertNotEquals("promotions and alerts are separate", SenderRules.keyFor("VM-HDFCBK-P"), SenderRules.keyFor("VM-HDFCBK-S"))
        assertEquals(SenderRules.keyFor("+1 555-010-0051"), SenderRules.keyFor("+15550100051"))
        assertNotEquals("names aren't dialled as numbers", SenderRules.keyFor("ABC"), SenderRules.keyFor("222"))
        listOf("VM-HDFCBK-P", "+15550100051", "HDFCBK").forEach { assertEquals("a key is its own key", SenderRules.keyFor(it), SenderRules.keyFor(SenderRules.keyFor(it))) }
    }

    @Test
    fun pinningFromTheInboxKeepsAConversationAboveNewerOnes() {
        val older = threadId(OLDER)
        val newer = threadId(NEWER)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.thread(older))
            assertTrue(top(newer) < top(older))
            select(older, SenderRule.PINNED)
            composeRule.waitUntil(5_000) { top(older) < top(newer) }

            select(older, SenderRule.PINNED) // now unpins
            composeRule.waitUntil(5_000) { top(newer) < top(older) }
        }
    }

    @Test
    fun pinningFromAMessageTabPinsItsConversationAndMarksTheMessage() {
        AppSettings.setAllTabEnabled(context, true)
        AppSettings.setDefaultTab(context, AppSettings.DefaultTab.ALL)
        val message = context.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID), "${Telephony.Sms.ADDRESS} = ?", arrayOf(OLDER), null)!!
            .use { it.moveToFirst(); it.getLong(0) }
        fun shows(description: String) = composeRule.onAllNodes(hasContentDescription(description) and hasAnyAncestor(hasTestTag(MainInboxTestTags.message(message))), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.message(message))
            listOf(SenderRule.PINNED to "Pinned", SenderRule.MUTED to "Muted").forEach { (rule, description) ->
                composeRule.onNodeWithTag(MainInboxTestTags.message(message)).performSemanticsAction(SemanticsActions.OnLongClick)
                choose(rule)
                composeRule.waitUntil(5_000) { shows(description) }
            }
            assertEquals(setOf(SenderRule.PINNED, SenderRule.MUTED), SenderRules.of(context, OLDER))
        }
    }

    @Test
    fun blockingMovesAConversationToBlockedAndUnblockingBringsItBack() {
        val thread = threadId(NEWER)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.thread(thread))
            select(thread, SenderRule.BLOCKED)
            composeRule.onNodeWithTag(SenderMenuTestTags.BLOCK_CONFIRM).performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(MainInboxTestTags.thread(thread)).fetchSemanticsNodes().isEmpty() }

            composeRule.onNodeWithTag(MainInboxTestTags.MORE).performClick()
            composeRule.onNodeWithTag(MainInboxTestTags.BLOCKED).performClick()
            waitForTag(BlockedTestTags.row(NEWER))
            composeRule.onNodeWithTag(BlockedTestTags.unblock(NEWER)).performClick()
            waitForText("Nobody's blocked")
            assertTrue(SenderRules.of(context, NEWER).isEmpty())
        }
        ActivityScenario.launch(MainActivity::class.java).use { waitForTag(MainInboxTestTags.thread(thread)) }
    }

    @Test
    fun aBlockedSenderWithoutMessagesCanStillBeUnblocked() {
        context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(NEWER))
        SenderRules.set(context, SenderRule.BLOCKED, listOf(NEWER), on = true)
        ActivityScenario.launch<Activity>(Intent(context, BlockedActivity::class.java)).use {
            waitForTag(BlockedTestTags.unblock(NEWER))
            composeRule.onNodeWithTag(BlockedTestTags.unblock(NEWER)).performClick()
            waitForText("Nobody's blocked")
        }
    }

    @Test
    fun aConversationsOwnMenuMutesAndBlocks() {
        val intent = ThreadDetailActivity.intent(context, threadId(NEWER), NEWER, null, null, null, MessageCategory.PERSONAL)
        ActivityScenario.launch<Activity>(intent).use { scenario ->
            waitForTag(ThreadDetailTestTags.BACK)
            choose(SenderRule.MUTED)
            composeRule.waitForIdle()
            assertEquals(setOf(SenderRule.MUTED), SenderRules.of(context, NEWER))
            choose(SenderRule.MUTED)
            composeRule.waitForIdle()
            assertTrue(SenderRules.of(context, NEWER).isEmpty())

            choose(SenderRule.BLOCKED)
            composeRule.onNodeWithTag(SenderMenuTestTags.BLOCK_CONFIRM).performClick()
            composeRule.waitUntil(5_000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
            assertEquals(setOf(SenderRule.BLOCKED), SenderRules.of(context, NEWER))
        }
    }

    @Test
    fun markingAReadConversationUnreadShowsItUnreadWithoutACountUntilSomethingNewArrives() {
        val thread = threadId(OLDER)
        fun has(tag: String) = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.thread(thread))
            assertFalse(has(MainInboxTestTags.threadUnread(thread)))
            composeRule.onNodeWithTag(MainInboxTestTags.thread(thread)).performSemanticsAction(SemanticsActions.OnLongClick)
            composeRule.onNodeWithContentDescription("Mark selected conversations or messages as unread").performClick()
            composeRule.waitUntil(5_000) { has(MainInboxTestTags.threadUnread(thread)) }
            assertFalse("already seen, so no count", has(MainInboxTestTags.unreadBadge(thread)))
            assertEquals(1, unread(OLDER))

            insert(OLDER, "Brand new", System.currentTimeMillis(), read = 0)
            composeRule.waitUntil(5_000) { has(MainInboxTestTags.unreadBadge(thread)) }
            composeRule.onNodeWithTag(MainInboxTestTags.unreadBadge(thread), useUnmergedTree = true).assert(hasAnyDescendant(hasText("1")))

            composeRule.onNodeWithTag(MainInboxTestTags.thread(thread)).performSemanticsAction(SemanticsActions.OnLongClick)
            composeRule.onNodeWithContentDescription("Mark selected conversations or messages as read").performClick()
            composeRule.waitUntil(5_000) { !has(MainInboxTestTags.threadUnread(thread)) }
            assertEquals(0, unread(OLDER))
        }
    }

    @Test
    fun rulesCoverTheWholeGroupOnlyWhileGrouping() {
        AppSettings.setGroupSenders(context, false)
        SenderRules.set(context, SenderRule.MUTED, listOf(GROUP_A), on = true)
        assertTrue(SenderRules.of(context, GROUP_B).isEmpty())

        AppSettings.setGroupSenders(context, true)
        assertEquals("even an ID that has never written before", setOf(SenderRule.MUTED), SenderRules.of(context, GROUP_B))
        assertTrue(SenderRules.of(context, GROUP_OTHER_ROUTE).isEmpty())

        AppSettings.setGroupSenders(context, false)
        assertTrue("back to the exact ID", SenderRules.of(context, GROUP_B).isEmpty())

        AppSettings.setGroupSenders(context, true)
        SenderRules.set(context, SenderRule.MUTED, listOf(GROUP_B), on = false)
        assertTrue("unmuting the group unmutes all of it", SenderRules.of(context, GROUP_A).isEmpty())
    }

    @Test
    fun theUpdateNoteAboutGroupingShowsOnceAndOnlyWithSomethingGrouped() {
        val prefs = context.getSharedPreferences("CleanSmsPrefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().remove("group_senders_notice_seen").commit()
        AppSettings.setDefaultTab(context, AppSettings.DefaultTab.GOVERNMENT)
        insert(GROUP_A, "From operator A", System.currentTimeMillis() - 1_000)
        insert(GROUP_B, "From operator B", System.currentTimeMillis())
        val row = minOf(threadId(GROUP_A), threadId(GROUP_B))
        fun shown() = composeRule.onAllNodesWithTag(MainInboxTestTags.GROUP_NOTICE).fetchSemanticsNodes().isNotEmpty()

        AppSettings.setGroupSenders(context, false)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.thread(row))
            assertFalse(shown())
        }
        AppSettings.setGroupSenders(context, true)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.GROUP_NOTICE)
            composeRule.onNodeWithText("Got it").performClick()
            composeRule.waitUntil(5_000) { !shown() }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag(MainInboxTestTags.thread(row))
            assertFalse(shown())
        }
    }

    @Test
    fun aGroupIsOneConversationToOpenReadAndDelete() {
        val now = System.currentTimeMillis()
        insert(GROUP_A, "From operator A", now - 2_000, read = 0)
        insert(GROUP_B, "From operator B", now - 1_000, read = 0)
        insert(GROUP_OTHER_ROUTE, "Another category", now, read = 0)
        val row = minOf(threadId(GROUP_A), threadId(GROUP_B))
        val hidden = maxOf(threadId(GROUP_A), threadId(GROUP_B))
        AppSettings.setGroupSenders(context, true)
        AppSettings.setDefaultTab(context, AppSettings.DefaultTab.GOVERNMENT)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForTag(MainInboxTestTags.thread(row))
                composeRule.onNodeWithTag(MainInboxTestTags.thread(hidden)).assertDoesNotExist()
                composeRule.onNodeWithTag(MainInboxTestTags.unreadBadge(row), useUnmergedTree = true).assert(hasAnyDescendant(hasText("2")))
                composeRule.onNodeWithTag(MainInboxTestTags.thread(row)).performClick()
                waitForText("From operator A")
                waitForText("From operator B")
                composeRule.onNodeWithText("Another category").assertDoesNotExist()
                composeRule.waitUntil(5_000) { unread(GROUP_A) + unread(GROUP_B) == 0 }
                assertEquals("another category isn't part of the group", 1, unread(GROUP_OTHER_ROUTE))
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForTag(MainInboxTestTags.thread(row))
                composeRule.onNodeWithTag(MainInboxTestTags.thread(row)).performSemanticsAction(SemanticsActions.OnLongClick)
                composeRule.onNodeWithContentDescription("Delete selected conversations or messages").performClick()
                composeRule.onNodeWithText("Delete").performClick()
                composeRule.waitUntil(5_000) { count(GROUP_A) + count(GROUP_B) == 0 }
                assertEquals(1, count(GROUP_OTHER_ROUTE))
                val trashed = Trash.entries(context).single { it.address in setOf(GROUP_A, GROUP_B) }
                assertEquals("one conversation, one entry", 2, trashed.count)
                assertEquals(2, Trash.restore(context, listOf(trashed.id)))
                assertEquals("each back under its own sender ID", listOf(1, 1), listOf(count(GROUP_A), count(GROUP_B)))
            }
        } finally {
            Trash.deleteForever(context, Trash.entries(context).filter { it.address in setOf(GROUP_A, GROUP_B) }.map { it.id })
        }
    }

    private fun count(address: String, extra: String = "") =
        context.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID), "${Telephony.Sms.ADDRESS} = ?$extra", arrayOf(address), null)!!.use { it.count }

    private fun unread(address: String) = count(address, " AND ${Telephony.Sms.READ} = 0")

    private fun select(thread: Long, rule: SenderRule) {
        composeRule.onNodeWithTag(MainInboxTestTags.thread(thread)).performSemanticsAction(SemanticsActions.OnLongClick)
        choose(rule)
    }

    private fun choose(rule: SenderRule) {
        composeRule.onNodeWithTag(SenderMenuTestTags.MENU).performClick()
        composeRule.onNodeWithTag(SenderMenuTestTags.rule(rule)).performClick()
    }

    private fun top(thread: Long) = composeRule.onNodeWithTag(MainInboxTestTags.thread(thread)).getBoundsInRoot().top

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForText(text: String) = composeRule.waitUntil(5_000) {
        runCatching { composeRule.onNodeWithText(text).fetchSemanticsNode() }.isSuccess
    }

    private fun insert(address: String, body: String, date: Long, read: Int = 1) {
        context.contentResolver.insert(
            Telephony.Sms.Inbox.CONTENT_URI,
            ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, date)
                put(Telephony.Sms.READ, read)
            },
        )
    }

    private fun threadId(address: String) = Telephony.Threads.getOrCreateThreadId(context, setOf(address))

    private companion object {
        const val OLDER = "+15550100051"
        const val NEWER = "+15550100052"
        const val GROUP_A = "VM-TSTGRP-G"
        const val GROUP_B = "JD-TSTGRP-G"
        const val GROUP_OTHER_ROUTE = "JD-TSTGRP-S"
    }
}

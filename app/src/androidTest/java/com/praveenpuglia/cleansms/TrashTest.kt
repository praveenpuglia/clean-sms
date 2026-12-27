package com.praveenpuglia.cleansms

import android.content.ContentValues
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.praveenpuglia.cleansms.ui.trash.TrashTestTags
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Deleting keeps a full copy, and restoring gives the same messages back, on a real SMS provider. */
@RunWith(AndroidJUnit4::class)
class TrashTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver

    // Everything but the id and thread, which Android assigns
    private val columns = arrayOf(
        Telephony.Sms.ADDRESS, Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.SEEN, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT,
        Telephony.Sms.BODY, Telephony.Sms.LOCKED, Telephony.Sms.STATUS, Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.SERVICE_CENTER,
        Telephony.Sms.SUBJECT, Telephony.Sms.PROTOCOL, Telephony.Sms.ERROR_CODE, Telephony.Sms.REPLY_PATH_PRESENT,
    )

    @Before
    fun setUp() {
        shell("cmd role add-role-holder android.app.role.SMS ${context.packageName} 0")
        shell("dumpsys deviceidle whitelist +${context.packageName}")
        cleanUp()
    }

    @After
    fun cleanUp() {
        resolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(ADDRESS))
        Trash.deleteForever(context, trashed().map(TrashEntry::id))
        StarredMessages.prune(context)
    }

    @Test
    fun aRestoredConversationIsExactlyAsItWas() {
        insert("Unread one", 1_764_400_000_000, read = 0)
        val starred = insert("Read, starred\nand locked 😀", 1_764_400_060_000, locked = 1)
        insert("My reply", 1_764_400_120_000, type = Telephony.Sms.MESSAGE_TYPE_SENT, status = 0)
        StarredMessages.toggle(context, starred)
        val before = rows()
        val thread = Telephony.Threads.getOrCreateThreadId(context, setOf(ADDRESS))

        assertEquals(3, Trash.moveConversations(context, listOf(listOf(thread))).size)
        assertEquals(emptyList<Any>(), rows())
        assertFalse(starred in StarredMessages.ids(context))
        val entry = trashed().single()
        assertEquals(listOf(true, 3, "My reply", true, 30), listOf(entry.isConversation, entry.count, entry.snippet, entry.hasUnread, entry.daysLeft(entry.trashedAt)))

        assertEquals(3, Trash.restore(context, listOf(entry.id)))
        assertEquals(before, rows())
        assertEquals(setOf("Read, starred\nand locked 😀"), idsToBodies().filterKeys { it in StarredMessages.ids(context) }.values.toSet())
        assertEquals(emptyList<TrashEntry>(), trashed())
        // One conversation again, not one per message
        assertEquals(1, resolver.query(Telephony.Sms.CONTENT_URI, arrayOf("DISTINCT ${Telephony.Sms.THREAD_ID}"), "${Telephony.Sms.ADDRESS} = ?", arrayOf(ADDRESS), null)!!.use { it.count })
    }

    @Test
    fun aSingleMessageGoesBackIntoItsConversation() {
        insert("First", 1_764_400_000_000)
        val middle = insert("Middle", 1_764_400_060_000, read = 0)
        insert("Last", 1_764_400_120_000)
        val before = rows()

        assertEquals(setOf(middle), Trash.moveMessages(context, listOf(middle)))
        assertEquals(listOf("First", "Last"), idsToBodies().values.toList())
        assertFalse(trashed().single().isConversation)
        Trash.restore(context, trashed().map(TrashEntry::id))
        assertEquals(before, rows())
    }

    @Test
    fun entriesAreDroppedAfterThirtyDays() {
        Trash.moveMessages(context, listOf(insert("Old", 1_764_400_000_000)))
        val at = trashed().single().trashedAt
        Trash.purge(context, now = at + Trash.KEEP_MS - 1)
        assertEquals(1, trashed().size)
        Trash.purge(context, now = at + Trash.KEEP_MS)
        assertEquals(0, trashed().size)
    }

    @Test
    fun trashStaysOutOfCloudBackups() {
        Trash.entries(context)
        assertTrue(context.noBackupFilesDir.resolve("trash.db").exists())
    }

    @Test
    fun entriesCanBeRestoredAndDeletedForeverFromTheTrashScreen() {
        val restore = insert("Bring me back", 1_764_400_000_000)
        val gone = insert("Forget me", 1_764_400_060_000)
        Trash.moveMessages(context, listOf(restore, gone))
        val ids = trashed().associate { it.snippet to it.id }
        ActivityScenario.launch(TrashActivity::class.java).use {
            waitFor(TrashTestTags.entry(ids.getValue("Forget me")))
            composeRule.onNodeWithTag(TrashTestTags.entry(ids.getValue("Forget me"))).performTouchInput { longClick() }
            composeRule.onNodeWithText("1 selected").assertIsDisplayed()
            composeRule.onNodeWithTag(TrashTestTags.DELETE).performClick()
            composeRule.onNodeWithTag(TrashTestTags.DELETE_CONFIRM).performClick()
            composeRule.waitUntil(5_000) { trashed().map(TrashEntry::snippet) == listOf("Bring me back") }

            composeRule.onNodeWithTag(TrashTestTags.entry(ids.getValue("Bring me back"))).performClick()
            waitFor(TrashTestTags.PREVIEW)
            composeRule.onNodeWithTag(TrashTestTags.PREVIEW_RESTORE).performClick()
            composeRule.waitUntil(5_000) { trashed().isEmpty() }
            assertEquals(listOf("Bring me back"), idsToBodies().values.toList())
        }
    }

    @Test
    fun tappingAConversationShowsItsMessagesAndHoldingSelectsIt() {
        repeat(40) { insert("Message $it", 1_764_400_000_000 + it * 60_000) }
        Trash.moveConversations(context, listOf(listOf(Telephony.Threads.getOrCreateThreadId(context, setOf(ADDRESS)))))
        ActivityScenario.launch(TrashActivity::class.java).use {
            val tag = TrashTestTags.entry(trashed().single().id)
            waitFor(tag)
            composeRule.onNodeWithTag(tag).performClick()
            waitFor(TrashTestTags.PREVIEW)
            // Opens at the newest, scrolls to the oldest, and the buttons never leave the screen
            composeRule.onNode(hasText("Message 39") and hasAnyAncestor(hasTestTag(TrashTestTags.PREVIEW))).assertIsDisplayed()
            composeRule.onNodeWithTag(TrashTestTags.PREVIEW).performScrollToNode(hasText("Message 0"))
            composeRule.onNodeWithText("Message 0").assertIsDisplayed()
            composeRule.onNodeWithTag(TrashTestTags.PREVIEW_RESTORE).assertIsDisplayed()

            // Changing your mind about deleting keeps everything
            composeRule.onNodeWithTag(TrashTestTags.PREVIEW_DELETE).performClick()
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.onNodeWithTag(TrashTestTags.PREVIEW).assertIsDisplayed()
            assertEquals(40, trashed().single().count)

            composeRule.onNodeWithTag(TrashTestTags.PREVIEW_DELETE).performClick()
            composeRule.onNodeWithTag(TrashTestTags.DELETE_CONFIRM).performClick()
            composeRule.waitUntil(5_000) { trashed().isEmpty() }
            composeRule.onNodeWithTag(TrashTestTags.PREVIEW).assertDoesNotExist()
            assertEquals(emptyList<String>(), idsToBodies().values.toList())
        }
    }

    private fun waitFor(tag: String) = composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun trashed() = Trash.entries(context).filter { it.address == ADDRESS }

    private fun insert(body: String, date: Long, type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX, read: Int = 1, locked: Int = 0, status: Int = -1): Long =
        resolver.insert(Telephony.Sms.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, ADDRESS)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.DATE_SENT, date - 5_000)
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.READ, read)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.LOCKED, locked)
            put(Telephony.Sms.STATUS, status)
            put(Telephony.Sms.SUBSCRIPTION_ID, 1)
            put(Telephony.Sms.SERVICE_CENTER, "+919800000000")
        })!!.lastPathSegment!!.toLong()

    private fun rows(): List<List<String?>> = resolver.query(Telephony.Sms.CONTENT_URI, columns, "${Telephony.Sms.ADDRESS} = ?", arrayOf(ADDRESS), "${Telephony.Sms.DATE} ASC")!!
        .use { c -> buildList { while (c.moveToNext()) add(columns.indices.map(c::getString)) } }

    private fun idsToBodies(): Map<Long, String> = resolver.query(
        Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY), "${Telephony.Sms.ADDRESS} = ?", arrayOf(ADDRESS), "${Telephony.Sms.DATE} ASC",
    )!!.use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getString(1)) } }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private companion object {
        const val ADDRESS = "+919000033344" // made up, only these test rows use it
    }
}

package com.praveenpuglia.cleansms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import com.praveenpuglia.cleansms.ui.thread.ThreadDetailScreen
import com.praveenpuglia.cleansms.ui.thread.ThreadDetailTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ThreadDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun personalThreadRendersBothDirectionsComposerAndTargetHighlight() {
        var highlightFinished = false
        var draft by mutableStateOf("")
        val messages = listOf(
            message(1, "Hello", type = 1),
            message(2, "On my way", type = 2),
        )
        composeRule.setContent {
            CleanSmsTheme {
                ThreadDetailScreen(
                    contactName = "Mom",
                    contactAddress = "+919876543210",
                    contactPhotoUri = null,
                    category = MessageCategory.PERSONAL,
                    messages = messages,
                    messageText = draft,
                    showComposer = true,
                    selectedSimNumber = 2,
                    showSimSelector = true,
                    highlightedMessageId = 1,
                    scrollRequest = 1,
                    starredIds = emptySet(),
                    onBack = {},
                    onAvatarClick = {},
                    onCall = {},
                    onMessageChange = {},
                    onSimToggle = {},
                    onSend = {},
                    onHighlightFinished = { highlightFinished = true },
                    onToggleStar = {},
                    onReportSpam = {},
                    onDelete = {},
                    onForward = {},
                    onCopy = {},
                )
            }
        }

        composeRule.onNodeWithTag(ThreadDetailTestTags.CONTACT_NAME).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Call").assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Send using SIM 2").assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadDetailTestTags.message(1)).assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadDetailTestTags.message(2)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sent").assertIsDisplayed()
        // The SMS counter appears once there's text, and shows the SMS count for long messages
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER_COUNTER).assertDoesNotExist()
        draft = "Reply"
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER_COUNTER).assertTextEquals("5 / 160")
        draft = "a".repeat(200)
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER_PARTS).assertTextEquals("2 SMS")
        // Highlight is ~800ms of animation on the test clock; advance it instead of waiting on wall time.
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        assertTrue(highlightFinished)
    }

    @Test
    fun serviceSpamThreadHasBadgeAndNoReplyActions() {
        val body = "Airtel Warning: SPAM | Visit https://example.com now"
        composeRule.setContent {
            CleanSmsTheme {
                ThreadDetailScreen(
                    contactName = null,
                    contactAddress = "VM-SPAM-S",
                    contactPhotoUri = null,
                    category = MessageCategory.SERVICE,
                    messages = listOf(message(3, body, type = 1)),
                    messageText = "",
                    showComposer = false,
                    selectedSimNumber = null,
                    showSimSelector = false,
                    highlightedMessageId = null,
                    scrollRequest = 0,
                    starredIds = emptySet(),
                    onBack = {},
                    onAvatarClick = {},
                    onCall = {},
                    onMessageChange = {},
                    onSimToggle = {},
                    onSend = {},
                    onHighlightFinished = {},
                    onToggleStar = {},
                    onReportSpam = {},
                    onDelete = {},
                    onForward = {},
                    onCopy = {},
                )
            }
        }

        composeRule.onNodeWithText(body).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Spam warning").assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Call").assertDoesNotExist()
    }

    @Test
    fun outgoingMessagesShowTheirSendState() {
        composeRule.setContent {
            CleanSmsTheme {
                ThreadDetailScreen(
                    contactName = "Mom",
                    contactAddress = "+919876543210",
                    contactPhotoUri = null,
                    category = MessageCategory.PERSONAL,
                    messages = listOf(
                        message(1, "Queued", type = 4),
                        message(2, "Sent", type = 2),
                        message(3, "Bounced", type = 5),
                        message(4, "Arrived", type = 2, status = 0),
                    ),
                    messageText = "",
                    showComposer = true,
                    selectedSimNumber = null,
                    showSimSelector = false,
                    highlightedMessageId = null,
                    scrollRequest = 0,
                    starredIds = emptySet(),
                    onBack = {},
                    onAvatarClick = {},
                    onCall = {},
                    onMessageChange = {},
                    onSimToggle = {},
                    onSend = {},
                    onHighlightFinished = {},
                    onToggleStar = {},
                    onReportSpam = {},
                    onDelete = {},
                    onForward = {},
                    onCopy = {},
                )
            }
        }

        // Sent gets a tick, a delivery report a double tick; the failed one says so; the queued one shows neither.
        composeRule.onAllNodesWithContentDescription("Sent", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Delivered", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("Not sent", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNode(hasText("Not sent") and hasAnyAncestor(hasTestTag(ThreadDetailTestTags.message(3))), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun selectingSwapsTheHeaderAndComposerWithoutMovingTheMessages() {
        var starred = emptyList<Long>()
        thread(listOf(message(1, "Hello", type = 1), message(2, "On my way", type = 2)), showComposer = true, onToggleStar = { starred = it.map(Message::id) })
        val header = composeRule.onNodeWithTag(ThreadDetailTestTags.HEADER)
        val idleHeader = header.getBoundsInRoot()
        // The text, not the row: the row's bounds take in its outer padding once it's toggleable
        val text = composeRule.onNodeWithText("On my way", useUnmergedTree = true)
        val idleMessage = text.getBoundsInRoot()

        messageRow(2).performTouchInput { longClick() }
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        messageRow(2).assertIsOn()
        messageRow(1).assertIsOff()
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER).assertDoesNotExist()
        assertEquals(idleHeader.bottom.value, header.getBoundsInRoot().bottom.value, 0.5f)
        assertEquals(idleMessage.top.value, text.getBoundsInRoot().top.value, 0.5f)

        messageRow(1).performClick()
        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Deselect all items").assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadDetailTestTags.SELECTION_STAR).performClick()
        assertEquals(listOf(1L, 2L), starred)
        composeRule.onNodeWithTag(ThreadDetailTestTags.CONTACT_NAME).assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadDetailTestTags.COMPOSER).assertIsDisplayed()
        assertEquals(idleMessage.top.value, text.getBoundsInRoot().top.value, 0.5f)
    }

    @Test
    fun holdingALinkSelectsItsMessageInsteadOfOpeningIt() {
        val opened = mutableListOf<String>()
        val url = "https://example.com/a/long/link/that/fills/the/whole/bubble"
        thread(listOf(message(1, url, type = 1)), uriHandler = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        })
        // The link really is under the finger: a tap opens it
        composeRule.onNodeWithText(url).performTouchInput { click(Offset(20f, 10f)) }
        composeRule.runOnIdle { assertEquals(1, opened.size) }

        composeRule.onNodeWithText(url).performTouchInput { longClick(Offset(20f, 10f)) }
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        // While selecting, a tap on it deselects, and the last deselect leaves selection
        composeRule.onNodeWithText(url, useUnmergedTree = true).performTouchInput { click(Offset(20f, 10f)) }
        composeRule.onNodeWithText("1 selected").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, opened.size) }
    }

    @Test
    fun selectingInALongThreadWithoutAComposerMovesNothingButLetsYouScrollPastTheToolbar() {
        thread((1L..40L).map { message(it, "Offer number $it", type = 1) }, scrollRequest = 1)
        val text = composeRule.onNodeWithText("Offer number 40", useUnmergedTree = true)
        val idle = text.getBoundsInRoot()
        messageRow(40).performTouchInput { longClick() }
        assertEquals(idle.top.value, text.getBoundsInRoot().top.value, 0.5f)

        composeRule.onNodeWithTag(ThreadDetailTestTags.MESSAGE_LIST).performTouchInput { swipeUp() }
        val toolbar = composeRule.onNodeWithTag(ThreadDetailTestTags.SELECTION_DELETE).getBoundsInRoot()
        assertTrue(text.getBoundsInRoot().bottom <= toolbar.top)
    }

    @Test
    fun selectingInAShortThreadWithoutAComposerMovesNothing() {
        thread(listOf(message(1, "First offer", type = 1), message(2, "Second offer", type = 1)))
        val text = composeRule.onNodeWithText("Second offer", useUnmergedTree = true)
        val idle = text.getBoundsInRoot()
        messageRow(1).performTouchInput { longClick() }
        assertEquals(idle.top.value, text.getBoundsInRoot().top.value, 0.5f)
    }

    @Test
    fun checksLineUpAtTheScreenEdgesWhateverTheBubbleWidths() {
        val long = "A much longer message that wraps onto a second line and fills the whole width of its bubble"
        thread(listOf(message(1, "Ok", 1), message(2, long, 1), message(3, "Ok", 2), message(4, long, 2)))
        messageRow(1).performTouchInput { longClick() }
        (2L..4L).forEach { messageRow(it).performClick() }
        val checks = (1L..4L).map { composeRule.onNodeWithTag(ThreadDetailTestTags.check(it), useUnmergedTree = true).getBoundsInRoot() }
        assertEquals(checks[0].left.value, checks[1].left.value, 0.5f)
        assertEquals(checks[2].right.value, checks[3].right.value, 0.5f)
        val screen = composeRule.onNodeWithTag(ThreadDetailTestTags.MESSAGE_LIST).getBoundsInRoot()
        assertEquals("same distance from both edges", (checks[0].left - screen.left).value, (screen.right - checks[2].right).value, 0.5f)
        assertTrue(checks[0].left >= screen.left)
    }

    private fun messageRow(id: Long) = composeRule.onNodeWithTag(ThreadDetailTestTags.message(id))

    private fun thread(
        messages: List<Message>,
        showComposer: Boolean = false,
        scrollRequest: Int = 0,
        uriHandler: UriHandler? = null,
        onToggleStar: (List<Message>) -> Unit = {},
    ) = composeRule.setContent {
        CleanSmsTheme {
            CompositionLocalProvider(LocalUriHandler provides (uriHandler ?: LocalUriHandler.current)) {
                ThreadDetailScreen(
                    contactName = "Mom", contactAddress = "+919876543210", contactPhotoUri = null, category = MessageCategory.PERSONAL,
                    messages = messages, messageText = "", showComposer = showComposer, selectedSimNumber = null, showSimSelector = false,
                    highlightedMessageId = null, scrollRequest = scrollRequest, starredIds = emptySet(),
                    onBack = {}, onAvatarClick = {}, onCall = {}, onMessageChange = {}, onSimToggle = {}, onSend = {}, onHighlightFinished = {},
                    onToggleStar = onToggleStar, onReportSpam = {}, onDelete = {}, onForward = {}, onCopy = {},
                )
            }
        }
    }

    private fun message(id: Long, body: String, type: Int, status: Int = -1) = Message(
        id = id,
        threadId = 10,
        address = "+919876543210",
        body = body,
        date = System.currentTimeMillis(),
        type = type,
        simSlot = 1,
        status = status,
    )
}

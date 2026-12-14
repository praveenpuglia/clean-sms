package com.praveenpuglia.cleansms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.ui.OpenOrigin
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ThreadDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun avatarAndNameFlyFromTheTappedRowIntoTheHeader() {
        // As if tapped in an inbox row far down the screen (window pixels)
        val origin = OpenOrigin(10, avatar = Rect(60f, 1600f, 204f, 1744f), name = Rect(240f, 1610f, 600f, 1658f))
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CleanSmsTheme {
                ThreadDetailScreen(
                    openOrigin = origin,
                    contactName = "Mom", contactAddress = "+919876543210", contactPhotoUri = null,
                    category = MessageCategory.PERSONAL, messages = listOf(message(1, "Hello", type = 1)), messageText = "",
                    showComposer = true, selectedSimNumber = null, showSimSelector = false,
                    highlightedMessageId = null, scrollRequest = 0, starredIds = emptySet(),
                    onBack = {}, onAvatarClick = {}, onCall = {}, onMessageChange = {}, onSimToggle = {}, onSend = {},
                    onHighlightFinished = {}, onToggleStar = {}, onReportSpam = {}, onDelete = {}, onForward = {}, onCopy = {},
                )
            }
        }
        val density = composeRule.density
        fun nameTopPx() = with(density) { composeRule.onNodeWithTag(ThreadDetailTestTags.CONTACT_NAME).getBoundsInRoot().top.toPx() }

        composeRule.mainClock.advanceTimeBy(64) // the first layout, then the flight's first frames
        composeRule.onNodeWithTag(ThreadDetailTestTags.CONTACT_NAME).assertIsDisplayed()
        assertTrue("name should start near the tapped row, was at ${nameTopPx()}px", nameTopPx() > 1000f)

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue("name should land in the header, was at ${nameTopPx()}px", nameTopPx() < with(density) { 120.dp.toPx() })
    }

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

package com.praveenpuglia.cleansms

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.test.espresso.Espresso
import com.praveenpuglia.cleansms.ui.inbox.FireworkButton
import com.praveenpuglia.cleansms.ui.inbox.NewYearShow
import com.praveenpuglia.cleansms.ui.inbox.NewYearTestTags
import com.praveenpuglia.cleansms.ui.inbox.TAPS_TO_LAUNCH
import com.praveenpuglia.cleansms.ui.inbox.newYearAround
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class NewYearTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsOnlyAroundNewYear() {
        assertNull(newYearAround(LocalDate.of(2026, 12, 25)))
        assertEquals(2027, newYearAround(LocalDate.of(2026, 12, 26)))
        assertEquals(2027, newYearAround(LocalDate.of(2027, 1, 7)))
        assertNull(newYearAround(LocalDate.of(2027, 1, 8)))
    }

    @Test
    fun aFewTapsLaunchAFullScreenShowThatTurnsTheYearAndEnds() {
        var show by mutableStateOf(false)
        composeRule.setContent {
            CleanSmsTheme {
                FireworkButton(flying = show, onLaunch = { show = true })
                if (show) NewYearShow(2027, Offset(300f, 200f), onEnd = { show = false })
            }
        }
        repeat(TAPS_TO_LAUNCH - 1) { composeRule.onNodeWithTag(NewYearTestTags.FIREWORK).performClick() }
        composeRule.runOnIdle { assertFalse("one tap too few", show) }

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(NewYearTestTags.FIREWORK).performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithContentDescription("2026").assertExists()
        val size = composeRule.onNodeWithTag(NewYearTestTags.SHOW).fetchSemanticsNode().size
        val screen = composeRule.activity.windowManager.currentWindowMetrics.bounds
        assertEquals("covers the whole screen", IntSize(screen.width(), screen.height()), size)
        composeRule.mainClock.advanceTimeBy(5_000)
        composeRule.onNodeWithContentDescription("2027").assertExists()
        composeRule.onNodeWithText("Happy New Year!").assertExists()

        composeRule.mainClock.autoAdvance = true
        composeRule.waitUntil(20_000) { !show }
    }

    @Test
    fun tapsDuringTheShowNeverCloseItButBackDoes() {
        var show by mutableStateOf(true)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { CleanSmsTheme { if (show) NewYearShow(2027, Offset(300f, 200f), onEnd = { show = false }) } }
        composeRule.mainClock.advanceTimeBy(300)
        repeat(6) {
            composeRule.onNodeWithTag(NewYearTestTags.SHOW).performClick()
            composeRule.mainClock.advanceTimeBy(200)
        }
        assertTrue(show)
        composeRule.onNodeWithTag(NewYearTestTags.SHOW).assertExists()
        Espresso.pressBackUnconditionally()
        composeRule.mainClock.advanceTimeBy(100)
        assertFalse(show)
    }
}

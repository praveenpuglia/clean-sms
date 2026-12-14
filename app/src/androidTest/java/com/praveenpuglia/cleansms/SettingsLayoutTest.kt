package com.praveenpuglia.cleansms

import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsLayoutTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun themeAndFontSegmentedRowsHaveTheSameHeight() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            val theme = composeRule.onNodeWithText("Light").getBoundsInRoot()
            val font = composeRule.onAllNodesWithText("Hello!").onFirst().getBoundsInRoot()
            assertEquals((theme.bottom - theme.top).value, (font.bottom - font.top).value, 0.5f)
        }
    }

    @Test
    fun tipShowsTheUpiQrCodeAndCopiesTheUpiId() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            composeRule.onNodeWithText("Support Clean SMS").performScrollTo().performClick()
            composeRule.onNodeWithContentDescription("UPI QR code for cleansms@axl").assertIsDisplayed()

            composeRule.onNodeWithText("Copy UPI ID").performClick()
            composeRule.onNodeWithContentDescription("UPI QR code for cleansms@axl").assertDoesNotExist()
            scenario.onActivity { activity ->
                val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip
                assertEquals("cleansms@axl", clip?.getItemAt(0)?.text?.toString())
            }
        }
    }
}

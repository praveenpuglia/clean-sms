package com.praveenpuglia.cleansms

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import com.praveenpuglia.cleansms.ui.theme.GoogleSansFlex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeFontsTest {
    @get:Rule
    val composeRule = createComposeRule()

    /**
     * Real bold glyphs from the variable font's weight axis are wider than regular ones; Android's synthesized
     * (fake) bold keeps the regular advance widths. So a wider word proves the weight axis is driven.
     */
    @Test
    fun boldUsesTheVariableFontsRealWeight() {
        var regular = 0
        var bold = 0
        composeRule.setContent {
            val measurer = rememberTextMeasurer()
            regular = measurer.measure("Messages", TextStyle(fontFamily = GoogleSansFlex, fontWeight = FontWeight.Normal)).size.width
            bold = measurer.measure("Messages", TextStyle(fontFamily = GoogleSansFlex, fontWeight = FontWeight.Bold)).size.width
        }
        composeRule.waitForIdle()
        assertTrue("bold $bold should be wider than regular $regular", bold > regular)
    }

    @Test
    fun titlesNamesAndTotalsAreBold() {
        lateinit var typography: androidx.compose.material3.Typography
        composeRule.setContent { CleanSmsTheme { typography = MaterialTheme.typography } }
        composeRule.waitForIdle()
        // Emphasized styles must really be heavier than their regular ones (a plain Typography() leaves them equal)
        assertEquals(FontWeight.Bold, typography.headlineMediumEmphasized.fontWeight)
        assertEquals(FontWeight.Bold, typography.titleLargeEmphasized.fontWeight)
        assertEquals(FontWeight.Bold, typography.titleMediumEmphasized.fontWeight)
        assertEquals(FontWeight.Bold, typography.labelSmallEmphasized.fontWeight)
        assertEquals(FontWeight.SemiBold, typography.bodyLargeEmphasized.fontWeight)
        assertEquals(typography.headlineMedium.fontSize, typography.headlineMediumEmphasized.fontSize)
    }
}

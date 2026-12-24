package com.praveenpuglia.cleansms

import com.praveenpuglia.cleansms.ui.WithBackgroundAccessBanner
import com.praveenpuglia.cleansms.ui.useSlideTransitions
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.praveenpuglia.cleansms.highlights.AmountPrivacy
import com.praveenpuglia.cleansms.highlights.HighlightsViewModel
import com.praveenpuglia.cleansms.ui.highlights.MoneyScreen
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme

/** Highlights › Money: every transaction read from bank and card alerts, a month at a time. */
class MoneyActivity : AppCompatActivity() {
    private val highlights: HighlightsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        useSlideTransitions()
        AmountPrivacy.load(this) // before the first frame, so a hidden amount never flashes
        setContent {
            CleanSmsTheme {
                WithBackgroundAccessBanner {
                    MoneyScreen(
                        entries = highlights.entries,
                        loadFailed = highlights.loadFailed,
                        onBack = { onBackPressedDispatcher.onBackPressed() },
                        onOpenEntry = { highlights.openSource(it, ::startActivity) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        highlights.reload() // only reads messages that arrived since the last load
    }
}

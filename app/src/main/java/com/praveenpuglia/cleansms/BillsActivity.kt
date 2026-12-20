package com.praveenpuglia.cleansms

import com.praveenpuglia.cleansms.ui.useSharedAxisTransitions
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.praveenpuglia.cleansms.highlights.AmountPrivacy
import com.praveenpuglia.cleansms.highlights.HighlightsViewModel
import com.praveenpuglia.cleansms.ui.highlights.BillsScreen
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme

/** Highlights › Bills: every card statement, loan EMI and phone bill read from messages. */
class BillsActivity : AppCompatActivity() {
    private val highlights: HighlightsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        useSharedAxisTransitions()
        AmountPrivacy.load(this) // before the first frame, so a hidden amount never flashes
        setContent {
            CleanSmsTheme {
                BillsScreen(
                    bills = highlights.billHistory,
                    loadFailed = highlights.loadFailed,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onOpenBill = { highlights.openBill(it, ::startActivity) },
                    onOpenPayment = { highlights.openSource(it, ::startActivity) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        highlights.reload() // only reads messages that arrived since the last load
    }
}

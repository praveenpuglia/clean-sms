package com.praveenpuglia.cleansms

import com.praveenpuglia.cleansms.ui.useSharedAxisTransitions
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.praveenpuglia.cleansms.highlights.AmountPrivacy
import com.praveenpuglia.cleansms.highlights.HighlightsViewModel
import com.praveenpuglia.cleansms.ui.highlights.TravelScreen
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme

/** Highlights › Travel: every train trip read from IRCTC and Indian Railways messages. */
class TravelActivity : AppCompatActivity() {
    private val highlights: HighlightsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        useSharedAxisTransitions()
        AmountPrivacy.load(this) // before the first frame, so a hidden amount never flashes
        setContent {
            CleanSmsTheme {
                TravelScreen(
                    trips = highlights.trips,
                    loadFailed = highlights.loadFailed,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onOpenMessage = { highlights.openTripMessage(it, ::startActivity) },
                    onAction = { action, trip -> TripActions.run(this, action, trip) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        highlights.reload() // only reads messages that arrived since the last load
    }
}

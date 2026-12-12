package com.praveenpuglia.cleansms.highlights

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.praveenpuglia.cleansms.AppSettings

/**
 * Highlights' privacy mode, shared by every Highlights screen and kept across launches. While on, every
 * amount shows as [MASK]: the same for every number, so its length gives nothing away.
 */
object AmountPrivacy {
    const val MASK = "₹•••••"

    var hidden by mutableStateOf(false)
        private set
    private var loaded = false

    /** Reads the saved choice once; screens call it before showing amounts. */
    fun load(context: Context) {
        if (loaded) return
        hidden = AppSettings.getHideAmounts(context)
        loaded = true
    }

    fun toggle(context: Context) {
        hidden = !hidden
        AppSettings.setHideAmounts(context, hidden)
    }

    /** "₹1,05,000", or [MASK] while amounts are hidden. */
    fun rupees(paise: Long): String = if (hidden) MASK else formatRupees(paise)
}

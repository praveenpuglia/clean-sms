package com.praveenpuglia.cleansms

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether this version's "What's new" is still unread. After an update a dot leads from the ⋮ menu to
 * Settings to What's new; opening it clears every dot. A fresh install starts with nothing to announce.
 */
object WhatsNew {
    var unseen by mutableStateOf(false)
        private set

    /** Call before the first frame, so the dot doesn't pop in. */
    fun load(context: Context) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (AppSettings.getWhatsNewSeen(context) == 0L && info.firstInstallTime == info.lastUpdateTime) {
            AppSettings.setWhatsNewSeen(context, info.longVersionCode)
            AppSettings.setGroupSendersNoticeSeen(context) // never knew it ungrouped
        }
        unseen = AppSettings.getWhatsNewSeen(context) < info.longVersionCode
    }

    fun markSeen(context: Context) {
        AppSettings.setWhatsNewSeen(context, context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode)
        unseen = false
    }
}

package com.praveenpuglia.cleansms

import androidx.annotation.StringRes

/**
 * Features people can switch off under Settings > Experimental, which lists every entry here. To add one, add an
 * entry and check [AppSettings.isFeatureEnabled] where the feature appears. [key] is stored: never change it.
 */
enum class ExperimentalFeature(val key: String, @param:StringRes val title: Int, @param:StringRes val description: Int) {
    HIGHLIGHTS("highlights", R.string.nav_highlights, R.string.settings_highlights_subtitle),
}

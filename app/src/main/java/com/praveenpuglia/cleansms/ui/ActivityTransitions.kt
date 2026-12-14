package com.praveenpuglia.cleansms.ui

import android.app.Activity
import android.os.Build
import com.praveenpuglia.cleansms.R

/**
 * Material shared-axis (X) transitions for a screen opened on top of another: it slides in from the end
 * while the one underneath eases back, and the reverse on close. Android 14+ also plays these with the
 * predictive back gesture; Android 13 keeps the system default.
 */
fun Activity.useSharedAxisTransitions() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, R.anim.shared_axis_open_enter, R.anim.shared_axis_open_exit)
    overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, R.anim.shared_axis_close_enter, R.anim.shared_axis_close_exit)
}

/** For a conversation opened from a tapped row: a quick fade over the still inbox, so the avatar and name can fly. */
fun Activity.useFlyInOpenTransition() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, R.anim.fade_in_fast, R.anim.hold)
}

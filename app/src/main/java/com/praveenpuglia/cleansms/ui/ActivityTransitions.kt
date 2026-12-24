package com.praveenpuglia.cleansms.ui

import android.app.Activity
import android.os.Build
import com.praveenpuglia.cleansms.R

/**
 * Forward and backward transitions for a screen opened on top of another: it slides in over the one
 * underneath, which drifts back a little, and the reverse on close. Android 14+ also plays these with the
 * predictive back gesture; Android 13 keeps the system default.
 */
fun Activity.useSlideTransitions() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, R.anim.screen_open_enter, R.anim.screen_open_exit)
    overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, R.anim.screen_close_enter, R.anim.screen_close_exit)
}

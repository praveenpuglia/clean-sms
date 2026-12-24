package com.praveenpuglia.cleansms

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri

/** The battery optimization exemption, which keeps some phones from holding back messages while the app is closed. */
object BackgroundAccess {
    fun isAllowed(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    // Product decision (2026-10): keep the one-tap exemption. Stock Android delivers SMS to the default app in
    // Doze without it (verified on API 37), so it's offered, not required; revisit if Play review objects.
    @SuppressLint("BatteryLife")
    fun request(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
        } catch (e: RuntimeException) {
            Log.w("BackgroundAccess", "Request failed: ${e.javaClass.simpleName}")
            Toast.makeText(context, R.string.toast_battery_optimization_settings, Toast.LENGTH_LONG).show()
        }
    }
}

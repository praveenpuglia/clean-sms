package com.praveenpuglia.cleansms.highlights

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.praveenpuglia.cleansms.AppSettings
import com.praveenpuglia.cleansms.R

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

    /**
     * Hiding is instant. Showing asks for the phone's own lock first (fingerprint, face, PIN, pattern or
     * password, whichever the user set up), through Android's prompt; with no screen lock there's nothing to ask.
     */
    fun toggle(context: Context) {
        if (!hidden) return set(context, true)
        if (context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure != true) return set(context, false)
        BiometricPrompt.Builder(context)
            .setTitle(context.getString(R.string.highlights_show_amounts))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(CancellationSignal(), context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = set(context, false)
            })
    }

    private fun set(context: Context, hide: Boolean) {
        hidden = hide
        AppSettings.setHideAmounts(context, hide)
    }

    /** "₹1,05,000", or [MASK] while amounts are hidden. */
    fun rupees(paise: Long): String = if (hidden) MASK else formatRupees(paise)
}

package com.praveenpuglia.cleansms

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.praveenpuglia.cleansms.highlights.TrainTrip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the "Before you travel" buttons on a trip do. */
enum class TripAction { PNR_STATUS, RUNNING_STATUS, CHART_VACANCY, FOOD }

/**
 * Runs a trip action from any screen that shows trips. NTES, IRCTC's charts and eCatering take no number
 * in a link (checked Dec 2026), so they open with the number they'll ask for already copied.
 */
object TripActions {
    // Indian Railways' enquiry number: "PNR <10 digits>" by SMS gets the current status back
    private const val ENQUIRY = "139"
    private const val NTES = "https://enquiry.indianrail.gov.in/mntes/"
    private const val CHARTS = "https://www.irctc.co.in/online-charts/"
    private const val ECATERING = "https://www.ecatering.irctc.co.in/"

    /** The text [TripAction.PNR_STATUS] sends; shown in its confirmation first. */
    fun pnrQuery(trip: TrainTrip) = "PNR ${trip.pnr}"

    fun run(activity: ComponentActivity, action: TripAction, trip: TrainTrip) {
        when (action) {
            TripAction.PNR_STATUS -> sendPnrQuery(activity, trip)
            TripAction.RUNNING_STATUS -> trip.trainNumber?.let { openWithCopied(activity, NTES, it) }
            TripAction.CHART_VACANCY -> trip.trainNumber?.let { openWithCopied(activity, CHARTS, it) }
            TripAction.FOOD -> openWithCopied(activity, ECATERING, trip.pnr)
        }
    }

    /** Sent from the default SIM, in the background; the reply arrives as a message and updates the trip. */
    private fun sendPnrQuery(activity: ComponentActivity, trip: TrainTrip) {
        if (ActivityCompat.checkSelfPermission(activity, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(activity, R.string.toast_sms_permission_required, Toast.LENGTH_SHORT).show()
            return
        }
        activity.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { SmsSender.send(activity, ENQUIRY, pnrQuery(trip)) }
                Toast.makeText(activity, R.string.toast_pnr_query_sent, Toast.LENGTH_SHORT).show()
            } catch (error: RuntimeException) {
                Toast.makeText(activity, activity.getString(R.string.toast_message_send_failed, error.message.orEmpty()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Android shows its own "copied" confirmation, so there's no toast. */
    private fun openWithCopied(activity: ComponentActivity, url: String, text: String) {
        activity.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(text, text))
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.toast_no_browser, Toast.LENGTH_SHORT).show()
        }
    }
}

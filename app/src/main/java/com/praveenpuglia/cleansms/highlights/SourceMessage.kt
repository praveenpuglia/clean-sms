package com.praveenpuglia.cleansms.highlights

import android.content.Context
import android.content.Intent
import com.praveenpuglia.cleansms.CategoryClassifier
import com.praveenpuglia.cleansms.SenderBrands
import com.praveenpuglia.cleansms.ThreadDetailActivity
import java.text.NumberFormat
import java.util.Locale

/**
 * Opens the SMS a highlight was read from: its thread, scrolled to that message and highlighted, so
 * anyone can check what the parser made of it. Reads the logo map: call off the main thread.
 */
fun sourceMessageIntent(context: Context, threadId: Long, address: String, messageId: Long): Intent =
    ThreadDetailActivity.intent(
        context = context,
        threadId = threadId,
        address = address,
        contactName = null,
        photoUri = SenderBrands.logoUri(context, address),
        lookupUri = null,
        category = CategoryClassifier.categorizeAddress(address),
        targetMessageId = messageId,
    )

private val rupees = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))

/** "₹1,05,000" or "₹486.50" (Indian digit grouping; paise only when there are some). */
fun formatRupees(paise: Long): String = synchronized(rupees) {
    rupees.minimumFractionDigits = if (paise % 100 == 0L) 0 else 2
    rupees.format(paise / 100.0)
}

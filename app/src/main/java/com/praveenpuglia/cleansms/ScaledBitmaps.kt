package com.praveenpuglia.cleansms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri

/**
 * Decodes contact photos and sender logos no larger than they're shown: the image's size is read first,
 * then it's decoded at a power-of-two reduction, so a multi-megapixel photo never loads in full for a
 * 48dp avatar. Blocking: call off the main thread. Throws what opening [uri] throws.
 */
object ScaledBitmaps {
    fun decode(context: Context, uri: Uri, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null; it fills in outWidth and outHeight instead
        (context.contentResolver.openInputStream(uri) ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxPx) }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    /** The largest power of two that keeps the longer side at or above [maxPx], so it still looks sharp. */
    internal fun sampleSize(width: Int, height: Int, maxPx: Int): Int {
        val longer = maxOf(width, height)
        var sample = 1
        while (longer / (sample * 2) >= maxPx) sample *= 2
        return sample
    }
}

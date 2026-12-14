package com.praveenpuglia.cleansms.ui

import androidx.core.net.toUri
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.praveenpuglia.cleansms.ScaledBitmaps
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ContactAvatar(
    label: String,
    photoUri: String?,
    size: Dp,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, photoUri, sizePx) {
        value = photoUri?.let { photo ->
            withContext(Dispatchers.IO) {
                runCatching { ScaledBitmaps.decode(context, photo.toUri(), sizePx)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    Box(
        // Clipped before the caller's modifier so a click ripple stays circular, and again after it so content
        // the caller scales (the inbox's selection animation) stays a circle too
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .then(modifier)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                painter = BitmapPainter(bitmap!!),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                label.firstOrNull { it.isLetter() }?.uppercaseChar()?.toString() ?: "#",
                color = foreground,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

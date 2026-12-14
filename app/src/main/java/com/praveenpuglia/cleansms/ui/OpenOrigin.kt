package com.praveenpuglia.cleansms.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Where a tapped row's avatar and name sat on screen, so the conversation screen (its own Activity) can fly them
 * from there into its header: a shared-element transition across Activities, which Compose can't do itself.
 */
class OpenOrigin(val threadId: Long, val avatar: Rect, val name: Rect) {
    fun putInto(intent: Intent): Intent = intent
        .putExtra(EXTRA_AVATAR, avatar.toArray())
        .putExtra(EXTRA_NAME, name.toArray())

    companion object {
        private const val EXTRA_AVATAR = "OPEN_ORIGIN_AVATAR"
        private const val EXTRA_NAME = "OPEN_ORIGIN_NAME"
        private var pending: OpenOrigin? = null

        /** A row records itself as it's tapped; taps that don't open a conversation (selection) just get replaced. */
        fun capture(threadId: Long, tracker: OriginTracker) {
            pending = if (tracker.avatar.isEmpty || tracker.name.isEmpty) null else OpenOrigin(threadId, tracker.avatar, tracker.name)
        }

        /** The tapped row's origin if it was for this conversation; cleared either way. */
        fun take(threadId: Long): OpenOrigin? = pending?.takeIf { it.threadId == threadId }.also { pending = null }

        fun from(intent: Intent): OpenOrigin? {
            val avatar = intent.getFloatArrayExtra(EXTRA_AVATAR)?.toRect() ?: return null
            val name = intent.getFloatArrayExtra(EXTRA_NAME)?.toRect() ?: return null
            return OpenOrigin(-1, avatar, name)
        }

        private fun Rect.toArray() = floatArrayOf(left, top, right, bottom)
        private fun FloatArray.toRect() = takeIf { it.size == 4 }?.let { Rect(it[0], it[1], it[2], it[3]) }
    }
}

/** Last on-screen bounds of a row's avatar and name. Plain fields, not state: scrolling must not recompose rows. */
class OriginTracker {
    var avatar = Rect.Zero
    var name = Rect.Zero
}

fun Modifier.trackAvatar(tracker: OriginTracker) = onGloballyPositioned { tracker.avatar = it.boundsInWindow() }
fun Modifier.trackName(tracker: OriginTracker) = onGloballyPositioned { tracker.name = it.boundsInWindow() }

/**
 * Draws this element starting at [from] (window coordinates) and moving into its own place as [progress] goes
 * 0 to 1. Scales uniformly by height, so text keeps its proportions while it grows. Hidden until laid out.
 */
@Composable
fun Modifier.flyFrom(from: Rect?, progress: () -> Float): Modifier {
    // State, so the layer re-runs once the landing spot is known (it's set once, on the first layout)
    var target by remember { mutableStateOf<Rect?>(null) }
    if (from == null) return this
    // Measured outside the layer, so the layer's own transform doesn't feed back into the target
    return onGloballyPositioned { if (target == null) target = it.boundsInWindow() }
        .graphicsLayer {
            val p = progress() // read first: the layer must follow the animation even before it can place itself
            val to = target
            if (to == null || to.height == 0f) {
                alpha = 0f
                return@graphicsLayer
            }
            val scale = from.height / to.height
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale + (1f - scale) * p
            scaleY = scaleX
            translationX = (from.left - to.left) * (1f - p)
            translationY = (from.top - to.top) * (1f - p)
        }
}

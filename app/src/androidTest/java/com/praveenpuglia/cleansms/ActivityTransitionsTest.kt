package com.praveenpuglia.cleansms

import android.graphics.Matrix
import android.view.animation.AnimationUtils
import android.view.animation.Transformation
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTransitionsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun screensStaySolidAndLeaveNoGapWhileSliding() {
        // The screen on top slides across the one underneath
        listOf(
            R.anim.screen_open_enter to R.anim.screen_open_exit,
            R.anim.screen_close_exit to R.anim.screen_close_enter,
        ).forEach { (top, underneath) ->
            frames(top).zip(frames(underneath)).forEachIndexed { ms, (above, below) ->
                assertEquals("faded at ${ms}ms", 1f, minOf(above.alpha, below.alpha), 0f)
                assertTrue("background shows at ${ms}ms", above.x <= below.x + WIDTH)
            }
        }
    }

    private class Frame(val x: Float, val alpha: Float)

    private fun frames(animation: Int): List<Frame> = AnimationUtils.loadAnimation(context, animation).run {
        initialize(WIDTH, 2400, WIDTH, 2400)
        startTime = 1_000
        (0L until duration).map { ms ->
            val frame = Transformation().also { getTransformation(1_000 + ms, it) }
            Frame(FloatArray(9).also(frame.matrix::getValues)[Matrix.MTRANS_X], frame.alpha)
        }
    }

    private companion object {
        const val WIDTH = 1080
    }
}

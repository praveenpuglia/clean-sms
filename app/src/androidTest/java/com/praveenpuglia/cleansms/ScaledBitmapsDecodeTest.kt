package com.praveenpuglia.cleansms

import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Decodes a real bundled sender logo the way avatars do, so a decode that always yields nothing can't slip through. */
@RunWith(AndroidJUnit4::class)
class ScaledBitmapsDecodeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun decodesABundledLogoNoSmallerThanAsked() {
        val uri = "android.resource://${context.packageName}/drawable/brand_airtel".toUri()
        val bitmap = ScaledBitmaps.decode(context, uri, 126)
        assertNotNull("logo decoded", bitmap)
        assertTrue("at least as big as the avatar: ${bitmap!!.width}", maxOf(bitmap.width, bitmap.height) >= 126)
    }
}

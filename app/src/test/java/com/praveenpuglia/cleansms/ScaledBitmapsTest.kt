package com.praveenpuglia.cleansms

import org.junit.Assert.assertEquals
import org.junit.Test

class ScaledBitmapsTest {
    @Test
    fun decodesNoLargerThanShownButNeverBlurrier() {
        assertEquals(16, ScaledBitmaps.sampleSize(3000, 4000, 168)) // a phone photo for a 48dp avatar: 250px long side
        assertEquals(2, ScaledBitmaps.sampleSize(512, 512, 168)) // a 512px logo: 256px is still at least 168
        assertEquals(1, ScaledBitmaps.sampleSize(100, 100, 168)) // already smaller: as is
        assertEquals(1, ScaledBitmaps.sampleSize(168, 168, 168))
    }
}

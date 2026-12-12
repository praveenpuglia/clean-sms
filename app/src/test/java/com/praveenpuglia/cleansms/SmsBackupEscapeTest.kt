package com.praveenpuglia.cleansms

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsBackupEscapeTest {
    @Test
    fun escapesAttributesAsSmsBackupAndRestoreDoes() {
        assertEquals("Rs.500 &amp; &lt;b&gt; &quot;hi&quot;&#10;line two&#9;tab 😀 ₹", SmsBackup.escape("Rs.500 & <b> \"hi\"\nline two\ttab 😀 ₹"))
        assertEquals("bell&#7;", SmsBackup.escape("bell\u0007"))
    }
}

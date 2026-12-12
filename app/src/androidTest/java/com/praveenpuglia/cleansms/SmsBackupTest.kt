package com.praveenpuglia.cleansms

import android.content.ContentValues
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** Export then import on a real SMS provider gives the same messages back, without duplicates. */
@RunWith(AndroidJUnit4::class)
class SmsBackupTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver
    private val address = "+919990001122" // made up, only these test rows use it

    private data class Row(val type: Int, val read: Int, val seen: Int, val date: Long, val dateSent: Long, val body: String, val locked: Int, val status: Int)

    private val originals = listOf(
        Row(Telephony.Sms.MESSAGE_TYPE_INBOX, 0, 1, 1_764_400_000_000, 1_764_399_990_000, "Unread & <tagged> \"quoted\"\nsecond line 😀 ₹500", 0, -1),
        Row(Telephony.Sms.MESSAGE_TYPE_INBOX, 1, 1, 1_764_400_060_000, 1_764_400_050_000, "Read, with a bell\u0007 and a tab\there", 1, -1),
        Row(Telephony.Sms.MESSAGE_TYPE_SENT, 1, 1, 1_764_400_120_000, 0, "Sent reply", 0, 0),
        Row(Telephony.Sms.MESSAGE_TYPE_DRAFT, 1, 1, 1_764_400_180_000, 0, "A draft", 0, -1),
    )

    @Before
    fun setUp() {
        shell("cmd role add-role-holder android.app.role.SMS ${context.packageName} 0")
        deleteTestRows()
    }

    @After
    fun tearDown() = deleteTestRows()

    @Test
    fun exportThenImportGivesTheSameMessagesBackOnce() {
        val ids = originals.map { row ->
            resolver.insert(Telephony.Sms.CONTENT_URI, ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.TYPE, row.type)
                put(Telephony.Sms.READ, row.read)
                put(Telephony.Sms.SEEN, row.seen)
                put(Telephony.Sms.DATE, row.date)
                put(Telephony.Sms.DATE_SENT, row.dateSent)
                put(Telephony.Sms.BODY, row.body)
                put(Telephony.Sms.LOCKED, row.locked)
                put(Telephony.Sms.STATUS, row.status)
            })!!.lastPathSegment!!.toLong()
        }
        StarredMessages.toggle(context, ids[2]) // the sent reply is starred

        val file = ByteArrayOutputStream().also { SmsBackup.export(context, it) { _, _ -> } }.toByteArray()
        deleteTestRows()

        val first = SmsBackup.import(context, file.inputStream()) { _, _ -> }
        assertTrue("imported ${first.imported}", first.imported >= originals.size)
        assertEquals(originals, testRows().map { it.second })
        val restoredSent = testRows().single { it.second.type == Telephony.Sms.MESSAGE_TYPE_SENT }.first
        assertTrue("the starred message is starred again", restoredSent in StarredMessages.ids(context))

        // A second import of the same file adds nothing
        val second = SmsBackup.import(context, file.inputStream()) { _, _ -> }
        assertEquals(0, second.imported)
        assertEquals(originals.size, testRows().size)
    }

    @Test
    fun readsAFileWrittenBySmsBackupAndRestore() {
        // Their layout: optional readable_date and contact_name, an MMS (skipped), and an emoji written the way
        // older versions did, as two surrogate character references
        val file = """
            <?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
            <!--File Created By SMS Backup & Restore v10.05.602 on 01/12/2026 10:00:00-->
            <smses count="2" backup_set="0b8b3b5e-0000-4000-8000-000000000000" backup_date="1764560000000" type="full">
              <sms protocol="0" address="$address" date="1764400000000" type="1" subject="null" body="Hello &#55357;&#56832;&#10;bye" toa="null" sc_toa="null" service_center="+919800000000" read="0" status="-1" locked="0" date_sent="1764399990000" sub_id="1" readable_date="29 Nov 2026 10:13:20 am" contact_name="(Unknown)" />
              <mms date="1764400100000" msg_box="1" address="$address" m_type="132" read="1"><parts><part seq="0" ct="text/plain" text="pic" /></parts><addrs><addr address="$address" type="137" charset="106" /></addrs></mms>
            </smses>
        """.trimIndent().toByteArray()
        val result = SmsBackup.import(context, file.inputStream()) { _, _ -> }
        assertEquals(listOf(1, 1), listOf(result.imported, result.skippedMms))
        val row = testRows().single().second
        assertEquals(listOf("Hello 😀\nbye", 0, 1764399990000L), listOf(row.body, row.read, row.dateSent))
    }

    private fun testRows(): List<Pair<Long, Row>> = resolver.query(
        Telephony.Sms.CONTENT_URI,
        arrayOf(
            Telephony.Sms._ID, Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.SEEN, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT,
            Telephony.Sms.BODY, Telephony.Sms.LOCKED, Telephony.Sms.STATUS,
        ),
        "${Telephony.Sms.ADDRESS} = ?", arrayOf(address), "${Telephony.Sms.DATE} ASC",
    )!!.use { c ->
        generateSequence { if (c.moveToNext()) c else null }.map {
            it.getLong(0) to Row(it.getInt(1), it.getInt(2), it.getInt(3), it.getLong(4), it.getLong(5), it.getString(6), it.getInt(7), it.getInt(8))
        }.toList()
    }

    private fun deleteTestRows() {
        StarredMessages.remove(context, testRows().map { it.first })
        resolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(address))
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }
}

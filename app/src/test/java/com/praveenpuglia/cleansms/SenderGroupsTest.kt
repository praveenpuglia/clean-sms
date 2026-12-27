package com.praveenpuglia.cleansms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SenderGroupsTest {
    private fun thread(id: Long, address: String, category: MessageCategory, unread: Int = 0) =
        ThreadItem(id, address, date = id, snippet = "from $id", category = category, unreadCount = unread)

    @Test
    fun onlyTheOperatorIsIgnored() {
        assertEquals(SenderGroups.keyFor("VM-HDFCBK-T"), SenderGroups.keyFor("JD-HDFCBK-t"))
        assertEquals(3, setOf("VM-HDFCBK-T", "VM-HDFCBK-P", "VM-hdfcbk-T").map(SenderGroups::keyFor).toSet().size)
        assertNull(SenderGroups.keyFor("+919876543210"))
        assertNull(SenderGroups.keyFor("56161"))
    }

    @Test
    fun oneRowPerBusinessAndCategoryInNewestFirstOrder() {
        val rows = groupBySender(
            listOf(
                thread(9, "JD-NDMAEW-G", MessageCategory.GOVERNMENT, unread = 1),
                thread(8, "+919876543210", MessageCategory.PERSONAL),
                thread(7, "VM-NDMAEW-G", MessageCategory.GOVERNMENT, unread = 2),
                thread(6, "VM-NDMAEW-S", MessageCategory.SERVICE),
                thread(5, "+919876543211", MessageCategory.PERSONAL),
            ),
        )
        assertEquals(listOf("NDMAEW", "+919876543210", "NDMAEW", "+919876543211"), rows.map { it.displayName })
        val group = rows.first()
        assertEquals(listOf(9L, 7L), group.threadIds)
        assertEquals("a stable id, whichever wrote last", 7L, group.threadId)
        assertEquals("from 9", group.snippet)
        assertEquals(3, group.unreadCount)
        assertEquals(listOf("JD-NDMAEW-G", "VM-NDMAEW-G"), group.addresses)
    }
}

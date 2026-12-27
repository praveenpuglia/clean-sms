package com.praveenpuglia.cleansms

import android.content.Context
import android.provider.Telephony

/**
 * Shows a business's sender IDs ("VM-HDFCBK-T", "JD-HDFCBK-T") as one conversation per category.
 * It only changes what's shown: messages stay in their own conversations, so switching it off in Settings undoes it.
 */
object SenderGroups {
    fun enabled(context: Context) = AppSettings.getGroupSenders(context)

    /**
     * What a business's sender IDs share: the header and the category suffix, without the operator. Case stays, as
     * headers differing only in case can be different companies. Null for people and short codes, which never group.
     */
    fun keyFor(address: String): String? =
        SenderBrands.headerOf(address)?.let { header -> SenderBrands.suffixOf(address)?.let { "$header-$it" } ?: header }

    /** All the conversations shown together with [threadId], itself included. Blocking: call off the main thread. */
    fun threadIds(context: Context, threadId: Long, address: String?): Set<Long> {
        val key = address?.let(::keyFor)
        if (key == null || !enabled(context)) return setOf(threadId)
        val category = CategoryStorage.getCategoryOrCompute(context, address, threadId)
        val ids = hashSetOf(threadId)
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS),
            "${Telephony.Sms.ADDRESS} LIKE ?", // the header is letters and digits only, so nothing to escape
            arrayOf("__-${SenderBrands.headerOf(address)}%"),
            null,
        )?.use { c ->
            val seen = hashSetOf(threadId)
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val other = c.getString(1) ?: continue
                if (seen.add(id) && keyFor(other) == key && CategoryStorage.getCategoryOrCompute(context, other, id) == category) ids += id
            }
        }
        return ids
    }
}

/** Merges [threads], newest first, into one row per business and category. The rest stay as they are. */
fun groupBySender(threads: List<ThreadItem>): List<ThreadItem> =
    threads.groupBy { thread -> SenderGroups.keyFor(thread.nameOrAddress)?.let { it to thread.category } ?: thread.threadId }
        .values.map { group ->
            val newest = group.first()
            if (SenderGroups.keyFor(newest.nameOrAddress) == null) return@map newest
            newest.copy(
                threadId = group.minOf { it.threadId }, // stays the same when another of its sender IDs writes next
                threadIds = group.map { it.threadId },
                addresses = group.map { it.nameOrAddress },
                groupName = SenderBrands.headerOf(newest.nameOrAddress),
                unreadCount = group.sumOf { it.unreadCount },
                markedUnread = group.any { it.markedUnread },
                hasSpam = group.any { it.hasSpam },
            )
        }

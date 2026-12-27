package com.praveenpuglia.cleansms

data class ThreadItem(
    val threadId: Long,
    val nameOrAddress: String,
    val date: Long,
    val snippet: String,
    val contactName: String? = null,
    val contactPhotoUri: String? = null,
    val contactLookupUri: String? = null,
    val category: MessageCategory = MessageCategory.UNKNOWN,
    /** New messages, not counting any the user marked unread again. */
    val unreadCount: Int = 0,
    val markedUnread: Boolean = false,
    val hasSpam: Boolean = false,
    val rules: Set<SenderRule> = emptySet(),
    /** Every conversation this row stands for: its own, or all those [groupBySender] merged. */
    val threadIds: List<Long> = listOf(threadId),
    val addresses: List<String> = listOf(nameOrAddress),
    /** The business a grouped row shows ("HDFCBK") instead of one of its sender IDs. */
    val groupName: String? = null,
) {
    val displayName: String
        get() = contactName ?: groupName ?: nameOrAddress
    val hasUnread: Boolean
        get() = unreadCount > 0 || markedUnread
    val hasSavedContact: Boolean
        get() = !contactLookupUri.isNullOrBlank()
}

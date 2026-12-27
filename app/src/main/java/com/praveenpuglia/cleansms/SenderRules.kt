package com.praveenpuglia.cleansms

import android.content.Context
import androidx.core.content.edit

enum class SenderRule {
    /** Its conversations stay on top of their tab. */
    PINNED,

    /** No notifications, except for OTPs. */
    MUTED,

    /** No notifications at all, and its messages show only on the Blocked screen. */
    BLOCKED,
}

/** What the user chose for each sender: pin, mute, block. Kept by sender, so it outlives the conversation. */
object SenderRules {
    private const val PREFS = "sender_rules"

    /**
     * The exact sender ID ("VM-HDFCBK-P"), which is what's stored; [matcher] widens it to the whole business while
     * those are grouped. Phone numbers match in any format.
     */
    fun keyFor(address: String): String {
        val sender = address.trim()
        if (sender.any(Char::isLetter)) return sender
        return ContactDirectory.candidateKeys(sender).firstOrNull() ?: sender // the full number, country code included
    }

    /** How senders are told apart now: by exact ID, or by business while those are grouped. */
    fun matcher(context: Context): (String) -> String =
        if (SenderGroups.enabled(context)) { address -> SenderGroups.keyFor(address) ?: keyFor(address) } else ::keyFor

    fun senders(context: Context, rule: SenderRule): Set<String> = prefs(context).getStringSet(rule.name, emptySet()).orEmpty()

    /** The rules read once, to look up many addresses. */
    fun lookup(context: Context): (String) -> Set<SenderRule> {
        val match = matcher(context)
        val rules = SenderRule.entries.associateWith { senders(context, it).mapTo(HashSet(), match) }.filterValues { it.isNotEmpty() }
        if (rules.isEmpty()) return { emptySet() }
        return { address ->
            val key = match(address)
            rules.filterValues { key in it }.keys
        }
    }

    fun of(context: Context, address: String): Set<SenderRule> = lookup(context)(address)

    @Synchronized
    fun set(context: Context, rule: SenderRule, addresses: Collection<String>, on: Boolean) {
        val senders = senders(context, rule)
        // Exact IDs are stored even while grouping, so switching that off never widens a rule
        val changed = if (on) senders + addresses.map(::keyFor) else {
            val match = matcher(context)
            val removed = addresses.mapTo(HashSet(), match)
            senders.filterTo(HashSet()) { match(it) !in removed }
        }
        prefs(context).edit { putStringSet(rule.name, changed) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** What to tell the user once [SenderRules.set] is done. */
fun SenderRule.confirmation(on: Boolean): Int = when (this) {
    SenderRule.PINNED -> if (on) R.string.toast_sender_pinned else R.string.toast_sender_unpinned
    SenderRule.MUTED -> if (on) R.string.toast_sender_muted else R.string.toast_sender_unmuted
    SenderRule.BLOCKED -> if (on) R.string.toast_sender_blocked else R.string.toast_sender_unblocked
}

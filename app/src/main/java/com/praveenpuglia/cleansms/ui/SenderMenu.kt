package com.praveenpuglia.cleansms.ui

import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.SenderRule

object SenderMenuTestTags {
    const val MENU = "sender_menu"
    const val BLOCK_CONFIRM = "sender_block_confirm"
    fun rule(rule: SenderRule) = "sender_rule_${rule.name}"
}

/** Small icons after a sender's name for what's set on it. Blocked needs none: it shows only on its own screen. */
@Composable
fun SenderRuleIcons(rules: Set<SenderRule>) {
    if (SenderRule.PINNED in rules) RuleIcon(R.drawable.ic_pin, R.string.sender_pinned)
    if (SenderRule.MUTED in rules) RuleIcon(R.drawable.ic_notifications_off, R.string.sender_muted)
}

@Composable
private fun RuleIcon(@DrawableRes icon: Int, @StringRes description: Int) = Icon(
    painterResource(icon),
    contentDescription = stringResource(description),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 6.dp).size(16.dp),
)

/** The ⋮ button that pins, mutes or blocks senders, or undoes it for the ones in [active]. Blocking asks first. */
@Composable
fun SenderMenu(
    active: Set<SenderRule>,
    onChange: (SenderRule, Boolean) -> Unit,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag(SenderMenuTestTags.MENU)) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.main_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SenderRule.entries.forEach { rule ->
                val on = rule in active
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                when (rule) {
                                    SenderRule.PINNED -> if (on) R.string.sender_unpin else R.string.sender_pin
                                    SenderRule.MUTED -> if (on) R.string.sender_unmute else R.string.sender_mute
                                    SenderRule.BLOCKED -> if (on) R.string.sender_unblock else R.string.sender_block
                                },
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(
                                when (rule) {
                                    SenderRule.PINNED -> if (on) R.drawable.ic_unpin else R.drawable.ic_pin
                                    SenderRule.MUTED -> if (on) R.drawable.ic_notifications else R.drawable.ic_notifications_off
                                    SenderRule.BLOCKED -> R.drawable.ic_block
                                },
                            ),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        expanded = false
                        if (rule == SenderRule.BLOCKED && !on) confirmBlock = true else onChange(rule, !on)
                    },
                    modifier = Modifier.testTag(SenderMenuTestTags.rule(rule)),
                )
            }
        }
    }
    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text(stringResource(R.string.sender_block_title)) },
            text = { Text(stringResource(R.string.sender_block_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmBlock = false
                        onChange(SenderRule.BLOCKED, true)
                    },
                    modifier = Modifier.testTag(SenderMenuTestTags.BLOCK_CONFIRM),
                ) { Text(stringResource(R.string.sender_block)) }
            },
            dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text(stringResource(R.string.dialog_delete_negative)) } },
        )
    }
}

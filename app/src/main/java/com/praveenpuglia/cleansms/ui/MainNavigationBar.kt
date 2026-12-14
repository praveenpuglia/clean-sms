package com.praveenpuglia.cleansms.ui

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.praveenpuglia.cleansms.R

enum class MainTab { MESSAGES, HIGHLIGHTS }

@Composable
fun MainNavigationBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    ShortNavigationBar {
        ShortNavigationBarItem(
            selected = selected == MainTab.MESSAGES,
            onClick = { onSelect(MainTab.MESSAGES) },
            icon = {
                Icon(painterResource(if (selected == MainTab.MESSAGES) R.drawable.ic_chat_filled else R.drawable.ic_chat), contentDescription = null)
            },
            label = { Text(stringResource(R.string.nav_messages)) },
        )
        ShortNavigationBarItem(
            selected = selected == MainTab.HIGHLIGHTS,
            onClick = { onSelect(MainTab.HIGHLIGHTS) },
            icon = {
                BadgedBox(badge = { Badge { Text(stringResource(R.string.highlights_experimental)) } }) {
                    Icon(
                        painterResource(if (selected == MainTab.HIGHLIGHTS) R.drawable.ic_lightbulb_filled else R.drawable.ic_lightbulb),
                        contentDescription = null,
                    )
                }
            },
            label = { Text(stringResource(R.string.nav_highlights)) },
        )
    }
}

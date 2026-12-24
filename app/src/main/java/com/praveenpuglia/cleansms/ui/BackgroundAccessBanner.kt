package com.praveenpuglia.cleansms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.praveenpuglia.cleansms.BackgroundAccess
import com.praveenpuglia.cleansms.R

const val BACKGROUND_BANNER_TAG = "background_access_banner"

/** Every screen's content, under a banner asking for background access until it's granted. */
@Composable
fun WithBackgroundAccessBanner(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(BackgroundAccess.isAllowed(context)) }
    // Android's prompt, and its settings, pause the screen; look again on the way back
    LifecycleResumeEffect(Unit) {
        allowed = BackgroundAccess.isAllowed(context)
        onPauseOrDispose {}
    }
    Column {
        if (!allowed) {
            Surface(
                onClick = { BackgroundAccess.request(context) },
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth().semantics { role = Role.Button }.testTag(BACKGROUND_BANNER_TAG),
            ) {
                Row(
                    // The colour runs up behind the status bar
                    modifier = Modifier.statusBarsPadding().heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
                    Text(stringResource(R.string.background_banner), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
                }
            }
        }
        // The banner already clears the status bar, so the screen below mustn't pad for it again
        Box(Modifier.weight(1f).consumeWindowInsets(if (allowed) WindowInsets(0) else WindowInsets.statusBars)) { content() }
    }
}

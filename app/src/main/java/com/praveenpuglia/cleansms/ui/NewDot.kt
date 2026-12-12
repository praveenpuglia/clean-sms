package com.praveenpuglia.cleansms.ui

import androidx.compose.material3.Badge
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.praveenpuglia.cleansms.R

/** M3's small badge: the 6dp dot that points the way to something new. TalkBack reads it as "New". */
@Composable
fun NewDot(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.whats_new_dot)
    Badge(modifier.semantics { contentDescription = description })
}

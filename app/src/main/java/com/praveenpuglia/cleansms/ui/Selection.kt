package com.praveenpuglia.cleansms.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R

/**
 * A header row's content: [title] and [actions], which selecting swaps for "3 selected" and a close button.
 * Entering or leaving selection fades through: the old title fades out as the new one fades in, growing
 * from 92% at its start edge. Within selection the count rolls like an odometer.
 */
@Composable
fun RowScope.SelectionHeader(
    selectionCount: Int,
    onExitSelection: () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val roll = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val grow = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    fun fadeThroughEnter(fromStart: Boolean) =
        fadeIn(fadeInSpec) + scaleIn(grow, initialScale = 0.92f, transformOrigin = TransformOrigin(if (fromStart) 0f else 1f, 0.5f))
    AnimatedContent(
        targetState = selectionCount,
        transitionSpec = {
            if (initialState > 0 && targetState > 0) {
                val up = targetState > initialState
                (slideInVertically(roll) { if (up) it else -it } + fadeIn(fadeOutSpec))
                    .togetherWith(slideOutVertically(roll) { if (up) -it else it } + fadeOut(fadeOutSpec))
            } else {
                fadeThroughEnter(fromStart = true).togetherWith(fadeOut(fadeOutSpec))
            }.using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier.weight(1f),
        label = "headerTitle",
    ) { count ->
        if (count > 0) {
            Text(
                pluralStringResource(R.plurals.selection_count, count, count),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                modifier = Modifier.padding(start = 8.dp),
            )
        } else {
            title()
        }
    }
    AnimatedContent(
        targetState = selectionCount > 0,
        transitionSpec = { fadeThroughEnter(fromStart = false).togetherWith(fadeOut(fadeOutSpec)).using(SizeTransform(clip = false)) },
        contentAlignment = Alignment.CenterEnd,
        label = "headerActions",
    ) { selecting ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                IconButton(onClick = onExitSelection, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.main_exit_selection))
                }
            } else {
                actions()
            }
        }
    }
}

/**
 * Selection actions float over the list, where the thumb already is, instead of crowding the header.
 * Select all comes first; [actions] follow it.
 */
@Composable
fun SelectionToolbar(
    visible: Boolean,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it * 2 } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it * 2 } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = modifier,
    ) {
        HorizontalFloatingToolbar(expanded = true, colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()) {
            // Once everything is selected the same button deselects: it fills in and swaps to the deselect icon
            IconToggleButton(checked = allSelected, onCheckedChange = { onSelectAll() }, shapes = IconButtonDefaults.toggleableShapes()) {
                Crossfade(allSelected, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "selectAll") { all ->
                    Icon(
                        painterResource(if (all) R.drawable.ic_deselect else R.drawable.ic_select_all),
                        contentDescription = stringResource(if (all) R.string.deselect_all_content_description else R.string.select_all_content_description),
                    )
                }
            }
            actions()
        }
    }
}

/** A selected row fills with a soft rounded container that fades in, instead of snapping to a flat colour. */
@Composable
fun SelectableRowSurface(
    selected: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable () -> Unit,
) {
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f),
        MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "rowSelection",
    )
    Surface(modifier = modifier, color = color, shape = shape, content = content)
}

/** The selected check. Spins and springs in with [progress] (overshooting a little), so selecting feels like a stamp. */
@Composable
fun SelectionCheck(progress: Float, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    if (progress <= 0.01f) return
    Surface(
        color = MaterialTheme.colorScheme.primary,
        shape = MaterialShapes.Cookie9Sided.toShape(),
        modifier = modifier.graphicsLayer {
            scaleX = progress
            scaleY = progress
            rotationZ = (1f - progress) * -120f
        },
    ) {
        Icon(
            painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.wrapContentSize().size(iconSize),
        )
    }
}

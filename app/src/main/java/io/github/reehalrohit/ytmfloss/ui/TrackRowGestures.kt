package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Wraps a track row so users can swipe right for "Play Next" or swipe left for "Add to Queue"
 * with subtle haptic confirmation and rounded glass reveal styling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableTrackRow(
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (onPlayNext == null && onAddToQueue == null) {
        content()
        return
    }
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPlayNext?.invoke()
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddToQueue?.invoke()
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // bounce back smoothly after triggering queue action
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.24f }
    )
    val startBrush = remember(YtmAccent) {
        Brush.horizontalGradient(listOf(YtmAccent.copy(alpha = 0.36f), YtmAccent.copy(alpha = 0.12f)))
    }
    val endBrush = remember(YtmChipBg, YtmHairlineStrong) {
        Brush.horizontalGradient(listOf(YtmChipBg, YtmHairlineStrong))
    }
    val emptyBrush = remember {
        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val targetValue = dismissState.targetValue
    LaunchedEffect(targetValue) {
        if (targetValue != SwipeToDismissBoxValue.Settled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = onPlayNext != null,
        enableDismissFromEndToStart = onAddToQueue != null,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgBrush = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> startBrush
                SwipeToDismissBoxValue.EndToStart -> endBrush
                SwipeToDismissBoxValue.Settled -> emptyBrush
            }
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgBrush)
                    .padding(horizontal = 18.dp),
                contentAlignment = alignment
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = YtmOnSurface)
                        Text("Play Next", color = YtmOnSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Add to Queue", color = YtmOnSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = YtmOnSurface)
                    }
                }
            }
        }
    ) {
        content()
    }
}

/**
 * Drag handle for live queue reordering inside a LazyColumn with tactile haptic ticks.
 */
@Composable
fun QueueDragHandle(
    index: Int,
    itemCount: Int,
    rowHeightPx: Float,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val currentIndex by rememberUpdatedState(index)
    val currentCount by rememberUpdatedState(itemCount)
    val currentOnMove by rememberUpdatedState(onMove)
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(36.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        accumulatedDrag = 0f
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragEnd = { accumulatedDrag = 0f },
                    onDragCancel = { accumulatedDrag = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDrag += dragAmount.y
                        val threshold = rowHeightPx.coerceAtLeast(48f)
                        if (accumulatedDrag >= threshold && currentIndex < currentCount - 1) {
                            accumulatedDrag -= threshold
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnMove(currentIndex, currentIndex + 1)
                        } else if (accumulatedDrag <= -threshold && currentIndex > 0) {
                            accumulatedDrag += threshold
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnMove(currentIndex, currentIndex - 1)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.DragHandle,
            contentDescription = "Drag to reorder",
            tint = YtmSubtext,
            modifier = Modifier.size(20.dp)
        )
    }
}

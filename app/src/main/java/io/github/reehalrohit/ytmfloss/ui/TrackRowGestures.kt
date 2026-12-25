package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Wraps a track row so users can swipe right for "Play Next" or swipe left for "Add to Queue"
 * without permanently dismissing the row from the list.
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
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onPlayNext?.invoke()
                SwipeToDismissBoxValue.EndToStart -> onAddToQueue?.invoke()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // bounce back after triggering queue action
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.28f }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = onPlayNext != null,
        enableDismissFromEndToStart = onAddToQueue != null,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> YtmAccent.copy(alpha = 0.28f)
                SwipeToDismissBoxValue.EndToStart -> Color.White.copy(alpha = 0.14f)
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color.White)
                        Text("Play Next", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Queue", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }
    ) {
        content()
    }
}

/**
 * Drag handle for live queue reordering inside a LazyColumn.
 */
@Composable
fun QueueDragHandle(
    index: Int,
    itemCount: Int,
    rowHeightPx: Float,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentIndex by rememberUpdatedState(index)
    val currentCount by rememberUpdatedState(itemCount)
    val currentOnMove by rememberUpdatedState(onMove)
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(36.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { accumulatedDrag = 0f },
                    onDragEnd = { accumulatedDrag = 0f },
                    onDragCancel = { accumulatedDrag = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDrag += dragAmount.y
                        val threshold = rowHeightPx.coerceAtLeast(48f)
                        if (accumulatedDrag >= threshold && currentIndex < currentCount - 1) {
                            accumulatedDrag -= threshold
                            currentOnMove(currentIndex, currentIndex + 1)
                        } else if (accumulatedDrag <= -threshold && currentIndex > 0) {
                            accumulatedDrag += threshold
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

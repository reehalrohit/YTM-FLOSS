package io.github.reehalrohit.ytmfloss.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.player.PlaybackPosition
import io.github.reehalrohit.ytmfloss.player.PlayerUiState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel
import io.github.reehalrohit.ytmfloss.player.VideoSurfaceHost
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun PlayerLowerSheet(
    track: TrackItem,
    state: PlayerUiState,
    positionState: StateFlow<PlaybackPosition>,
    selectedSection: Int,
    onSelectSection: (Int) -> Unit,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    accentColor: Color,
    vm: PlayerViewModel,
    onOpenEditLyrics: () -> Unit,
    onOpenStatsForNerds: () -> Unit,
    onRequestSaveQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var tabDragX by remember { mutableFloatStateOf(0f) }
    var sheetDragY by remember { mutableFloatStateOf(0f) }

    Surface(
        color = YtmSurface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Drag / tap handle to expand or collapse lower sheet
    val sheetDensity = androidx.compose.ui.platform.LocalDensity.current.density
    Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleExpanded()
                        }
                    )
                    .pointerInput(isExpanded, sheetDensity) {
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                sheetDragY = 0f
                                tracker.resetTracking()
                            },
                            onDragCancel = { sheetDragY = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                sheetDragY += dragAmount
                            },
                            onDragEnd = {
                                val velY = runCatching { tracker.calculateVelocity().y }.getOrDefault(0f)
                                val dir = GestureMath.resolveSwipeDirection(
                                    deltaPx = sheetDragY,
                                    velocityPxPerSec = velY,
                                    density = sheetDensity,
                                    distanceThresholdDp = GestureMath.SHEET_TOGGLE_DISTANCE_DP,
                                    flickDistanceDp = GestureMath.SHEET_TOGGLE_FLICK_DISTANCE_DP
                                )
                                if ((!isExpanded && dir == -1) || (isExpanded && dir == 1)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleExpanded()
                                }
                                sheetDragY = 0f
                            }
                        )
                    }
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isExpanded) accentColor.copy(alpha = 0.72f) else YtmHairlineStrong)
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                        contentDescription = if (isExpanded) "Collapse sheet" else "Expand sheet",
                        tint = YtmSubtext.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Swipeable tab bar: UP NEXT | LYRICS | DETAILS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(selectedSection, sheetDensity) {
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                tabDragX = 0f
                                tracker.resetTracking()
                            },
                            onDragCancel = { tabDragX = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                tabDragX += dragAmount
                            },
                            onDragEnd = {
                                val velX = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
                                val dir = GestureMath.resolveSwipeDirection(
                                    deltaPx = tabDragX,
                                    velocityPxPerSec = velX,
                                    density = sheetDensity,
                                    distanceThresholdDp = GestureMath.TAB_SWIPE_DISTANCE_DP,
                                    flickDistanceDp = GestureMath.TAB_SWIPE_FLICK_DISTANCE_DP
                                )
                                if (dir == -1 && selectedSection < 2) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSection(selectedSection + 1)
                                } else if (dir == 1 && selectedSection > 0) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSection(selectedSection - 1)
                                }
                                tabDragX = 0f
                            }
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayerSectionTab(
                    label = stringResource(R.string.player_tab_up_next),
                    selected = selectedSection == 0,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f)
                ) { onSelectSection(0) }
                PlayerSectionTab(
                    label = stringResource(R.string.player_tab_lyrics),
                    selected = selectedSection == 1,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f)
                ) { onSelectSection(1) }
                PlayerSectionTab(
                    label = stringResource(R.string.player_tab_details),
                    selected = selectedSection == 2,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f)
                ) { onSelectSection(2) }
            }

            when (selectedSection) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (state.queue.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${state.queue.size} track${if (state.queue.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = YtmSubtext
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    TextButton(
                                        onClick = { vm.setAutomixEnabled(!state.settings.automixEnabled) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            null,
                                            tint = if (state.settings.automixEnabled) accentColor else YtmSubtext,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Automix",
                                            color = if (state.settings.automixEnabled) accentColor else YtmSubtext,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (state.settings.automixEnabled) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                    if (state.queue.size > 2) {
                                        TextButton(
                                            onClick = vm::applyDjMixQueue,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, null, tint = accentColor, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("DJ Mix", color = accentColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    IconButton(
                                        onClick = onRequestSaveQueue,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            contentDescription = "Save queue as playlist",
                                            tint = YtmSubtext,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (state.queue.size > 1) {
                                        IconButton(
                                            onClick = vm::clearUpcomingQueue,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ClearAll,
                                                contentDescription = "Clear upcoming queue",
                                                tint = YtmSubtext,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            itemsIndexed(
                                items = state.queue,
                                key = { _, item -> "up_${item.url}" }
                            ) { index, item ->
                                QueueTrackRow(
                                    track = item,
                                    index = index,
                                    itemCount = state.queue.size,
                                    isCurrent = state.currentTrack?.url == item.url,
                                    isPlaying = state.isPlaying,
                                    accentColor = accentColor,
                                    onClick = { vm.playTrack(item, state.queue, openPlayer = false) },
                                    onMove = { from, to -> vm.moveQueueItem(from, to) },
                                    onRemove = { vm.removeFromQueue(item.url) }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    val position by positionState.collectAsStateWithLifecycle()
                    LyricsPane(
                        lyrics = state.lyrics,
                        isLoading = state.isLyricsLoading,
                        currentPositionMs = position.positionMs,
                        onSeekTo = vm::seekTo,
                        onRetry = { vm.loadLyrics(track.title, track.artist) },
                        track = track,
                        accentColor = accentColor,
                        offsetMs = state.lyricsOffsetMs,
                        romanize = state.settings.romanizeLyrics,
                        trackDurationMs = position.durationMs,
                        onAdjustOffset = vm::adjustLyricsOffset,
                        onResetOffset = vm::resetLyricsOffset,
                        onOpenEditLyrics = onOpenEditLyrics
                    )
                }
                else -> SongDetailsPane(
                    track = track,
                    details = state.currentDetails,
                    onOpenStatsForNerds = onOpenStatsForNerds
                )
            }
        }
    }
}

@Composable
internal fun QueueTrackRow(
    track: TrackItem,
    index: Int,
    itemCount: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: () -> Unit
) {
    val rowHeightPx = with(LocalDensity.current) { 58.dp.toPx() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) accentColor.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QueueDragHandle(
            index = index,
            itemCount = itemCount,
            rowHeightPx = rowHeightPx,
            onMove = onMove
        )
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            ArtworkBox(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    PlayingEqualizerBars(isPlaying = isPlaying, color = Color.White, height = 14.dp)
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) accentColor else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!isCurrent) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_remove),
                    tint = YtmSubtext,
                    modifier = Modifier.size(17.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(34.dp))
        }
    }
}

@Composable
internal fun PlayerSectionTab(
    label: String,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentColor.copy(alpha = 0.22f) else Color.Transparent)
            .border(
                width = 0.75.dp,
                color = if (selected) accentColor.copy(alpha = 0.45f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else YtmSubtext
        )
    }
}

@Composable
internal fun ActionPill(
    text: String,
    icon: ImageVector,
    highlighted: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (highlighted) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            width = 0.9.dp,
            color = if (highlighted) accentColor.copy(alpha = 0.58f) else YtmHairlineStrong
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) accentColor else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) Color.White else Color.White.copy(alpha = 0.92f),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun SaveQueueAsPlaylistDialog(
    trackCount: Int,
    accentColor: Color,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text("Save Queue as Playlist", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Save all $trackCount queued track${if (trackCount == 1) "" else "s"} into a new playlist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmSubtext
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = YtmSubtext) }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(name.trim())
                    onDismiss()
                }
            ) {
                Text("Save", color = if (name.isNotBlank()) accentColor else YtmSubtext)
            }
        }
    )
}

@Composable
internal fun FullscreenVideoOverlay(
    track: TrackItem,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionState: StateFlow<PlaybackPosition>,
    accentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val videoAspect by VideoSurfaceHost.aspectRatio.collectAsStateWithLifecycle()
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(controlsVisible, isPlaying, interactionTick) {
        if (controlsVisible && isPlaying) {
            delay(3_200L)
            controlsVisible = false
        }
    }

    DisposableEffect(activity) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = prevOrientation
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    })
                }
        ) {
            var videoViewRef by remember { mutableStateOf<TextureView?>(null) }
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        videoViewRef = tv
                        VideoSurfaceHost.attach(tv)
                    }
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .aspectRatio(videoAspect.coerceIn(0.8f, 2.35f))
            )
            DisposableEffect(Unit) {
                onDispose {
                    videoViewRef?.let { VideoSurfaceHost.detach(it) }
                    videoViewRef = null
                }
            }

            if (isBuffering) {
                CircularProgressIndicator(
                    color = accentColor,
                    modifier = Modifier.size(38.dp).align(Alignment.Center)
                )
            }

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.72f),
                                0.35f to Color.Transparent,
                                0.65f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.82f)
                            )
                        )
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.FullscreenExit, "Exit fullscreen", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onSeekBy(-10_000L); interactionTick++ }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Rounded.Replay10, "Back 10 seconds", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f))
                                .clickable { onTogglePlayPause(); interactionTick++ },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        IconButton(onClick = { onSeekBy(10_000L); interactionTick++ }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Rounded.Forward10, "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                        PlayerSeekSection(
                            trackUrl = track.url,
                            positionState = positionState,
                            accentColor = accentColor,
                            onSeekTo = {
                                onSeekTo(it)
                                interactionTick++
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

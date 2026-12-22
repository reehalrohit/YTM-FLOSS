package com.musicplayer.app.ui

import android.content.Intent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.player.PlayerUiState
import com.musicplayer.app.player.PlayerViewModel
import java.util.Locale

val YtmBg = Color(0xFF0A0A0E)
val YtmSurface = Color(0xFF15151E)
val YtmSurfaceElevated = Color(0xFF21212E)
val YtmAccent = Color(0xFFFF2E55)
val YtmSubtext = Color(0xFFA2A2B5)

val YtmDarkScheme = darkColorScheme(
    primary = YtmAccent,
    onPrimary = Color.White,
    background = YtmBg,
    onBackground = Color.White,
    surface = YtmSurface,
    onSurface = Color.White,
    surfaceVariant = YtmSurfaceElevated,
    onSurfaceVariant = YtmSubtext
)

@Composable
fun TrackListRow(
    track: TrackItem,
    isCurrent: Boolean,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (isCurrent) YtmAccent.copy(alpha = 0.14f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(YtmSurfaceElevated)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) YtmAccent else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                append(track.artist)
                if (track.durationSeconds > 0) {
                    append(" • ")
                    append(formatTime(track.durationSeconds * 1000L))
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onToggleLike != null) {
            IconButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) YtmAccent else YtmSubtext,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    track: TrackItem,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isLiked: Boolean,
    positionMs: Long,
    durationMs: Long,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = YtmSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(YtmSurface)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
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
                IconButton(onClick = onToggleLike, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (isLiked) YtmAccent else YtmSubtext,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(22.dp),
                        strokeWidth = 2.dp,
                        color = YtmAccent
                    )
                } else {
                    IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play"
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = YtmAccent,
                trackColor = Color.White.copy(alpha = 0.12f)
            )
        }
    }
}

@Composable
fun FullScreenPlayer(
    track: TrackItem,
    state: PlayerUiState,
    vm: PlayerViewModel
) {
    val context = LocalContext.current
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Up Next, 1 = Lyrics, 2 = Details
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }

    val isLiked = state.likedUrls.contains(track.url)
    val playCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 20.dp else 32.dp,
        label = "playCorner"
    )

    val liveFraction = if (state.durationMs > 0L) {
        (state.currentPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val sliderValue = if (isDragging) dragFraction else liveFraction
    val displayedPositionMs = if (isDragging) {
        (dragFraction * state.durationMs).toLong()
    } else state.currentPositionMs

    val artworkUrl = state.currentDetails?.thumbnailUrl ?: track.thumbnailUrl

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YtmBg)
    ) {
        // Metrolist-style Blurred Album Artwork Backdrop
        AsyncImage(
            model = artworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(32.dp)
                .alpha(0.36f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.42f),
                            YtmBg.copy(alpha = 0.80f),
                            YtmBg
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = vm::collapsePlayer) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize",
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall,
                        color = YtmSubtext,
                        letterSpacing = 1.sp
                    )
                    state.currentDetails?.let { details ->
                        Text(
                            text = "${details.audioBitrateKbps} kbps • ${details.audioFormat}",
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmAccent
                        )
                    }
                }
                IconButton(onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}\n${track.url}")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Song"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share")
                }
            }

            // Artwork & Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(216.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(YtmSurfaceElevated)
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = YtmSubtext,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { vm.toggleLike(track) }) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isLiked) YtmAccent else Color.White
                        )
                    }
                }

                // Metrolist-style Quick Action Chips (Speed, Sleep Timer, Views)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionPill(
                        text = "${state.playbackSpeed}x",
                        highlighted = state.playbackSpeed != 1.0f,
                        onClick = { showSpeedDialog = true }
                    )
                    ActionPill(
                        text = state.sleepTimerRemainingSec?.let { formatTime(it * 1000L) } ?: "Timer",
                        highlighted = state.sleepTimerRemainingSec != null,
                        onClick = { showTimerDialog = true }
                    )
                    state.currentDetails?.takeIf { it.viewCount > 0 }?.let { details ->
                        ActionPill(
                            text = "${formatCount(details.viewCount)} views",
                            highlighted = false,
                            onClick = { selectedSection = 2 }
                        )
                    }
                }

                state.playerError?.let { err ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Interactive Seek Bar
                Slider(
                    value = sliderValue,
                    onValueChange = {
                        isDragging = true
                        dragFraction = it
                    },
                    onValueChangeFinished = {
                        isDragging = false
                        if (state.durationMs > 0L) {
                            vm.seekTo((dragFraction * state.durationMs).toLong())
                        }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatTime(displayedPositionMs), style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
                    Text(formatTime(state.durationMs), style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
                }

                // Transport Controls with M3 Expressive Morphing Play Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = vm::toggleShuffle) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.isShuffleEnabled) YtmAccent else YtmSubtext
                        )
                    }
                    IconButton(onClick = vm::playPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(34.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(playCorner))
                            .background(Color.White)
                            .clickable(onClick = vm::togglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), color = Color.Black, strokeWidth = 3.dp)
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    IconButton(onClick = { vm.playNext() }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = vm::toggleRepeatOne) {
                        Icon(
                            imageVector = if (state.isRepeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (state.isRepeatOne) YtmAccent else YtmSubtext
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3 Lower Tabs: UP NEXT | LYRICS | DETAILS
            Surface(
                color = YtmSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlayerSectionTab("UP NEXT", selectedSection == 0, Modifier.weight(1f)) { selectedSection = 0 }
                        PlayerSectionTab("LYRICS", selectedSection == 1, Modifier.weight(1f)) { selectedSection = 1 }
                        PlayerSectionTab("DETAILS", selectedSection == 2, Modifier.weight(1f)) { selectedSection = 2 }
                    }

                    when (selectedSection) {
                        0 -> {
                            val upNextList = remember(state.queue, state.relatedTracks) {
                                (state.queue + state.relatedTracks).distinctBy { it.url }
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                items(upNextList, key = { "up_${it.url}" }) { item ->
                                    TrackListRow(
                                        track = item,
                                        isCurrent = state.currentTrack?.url == item.url,
                                        isLiked = state.likedUrls.contains(item.url),
                                        onToggleLike = { vm.toggleLike(item) },
                                        onClick = { vm.playTrack(item, upNextList, openPlayer = false) }
                                    )
                                }
                            }
                        }
                        1 -> LyricsPane(
                            lyrics = state.lyrics,
                            isLoading = state.isLyricsLoading,
                            currentPositionMs = state.currentPositionMs,
                            onSeekTo = vm::seekTo,
                            onRetry = { vm.loadLyrics(track.title, track.artist) }
                        )
                        else -> SongDetailsPane(track = track, details = state.currentDetails)
                    }
                }
            }
        }
    }

    if (showTimerDialog) {
        SleepTimerDialog(
            remainingSec = state.sleepTimerRemainingSec,
            onSelectMinutes = vm::setSleepTimer,
            onDismiss = { showTimerDialog = false }
        )
    }
    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = vm::setPlaybackSpeed,
            onDismiss = { showSpeedDialog = false }
        )
    }
}

@Composable
private fun PlayerSectionTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) YtmSurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else YtmSubtext
        )
    }
}

@Composable
private fun ActionPill(text: String, highlighted: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) YtmAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.11f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) YtmAccent else Color.White.copy(alpha = 0.92f),
            maxLines = 1
        )
    }
}

fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun formatCount(count: Long): String = when {
    count >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", count / 1_000_000_000.0)
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

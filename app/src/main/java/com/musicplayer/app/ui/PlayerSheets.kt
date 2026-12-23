package com.musicplayer.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.app.data.LyricLine
import com.musicplayer.app.data.LyricsResult
import com.musicplayer.app.data.TrackDetails
import com.musicplayer.app.data.TrackItem
import kotlinx.coroutines.launch

@Composable
fun LyricsPane(
    lyrics: LyricsResult,
    isLoading: Boolean,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit,
    track: TrackItem? = null,
    accentColor: Color = YtmAccent
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = YtmAccent, strokeWidth = 2.5.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text("Searching synced lyrics...", color = YtmSubtext, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }

    if (lyrics.syncedLines.isNotEmpty()) {
        val listState = rememberLazyListState()
        val activeIndex = remember(currentPositionMs, lyrics.syncedLines) {
            findActiveLyricIndex(lyrics.syncedLines, currentPositionMs)
        }

        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0 && !listState.isScrollInProgress) {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (track != null || lyrics.source.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (lyrics.source.isNotBlank()) "Source: ${lyrics.source}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = YtmSubtext
                    )
                    if (track != null) {
                        TextButton(
                            onClick = {
                                val start = activeIndex.coerceAtLeast(0)
                                val snippet = lyrics.syncedLines
                                    .subList(start, (start + 3).coerceAtMost(lyrics.syncedLines.size))
                                    .map { it.text }
                                scope.launch {
                                    val ok = LyricsShareCard.shareLyricQuote(
                                        context = context,
                                        track = track,
                                        lines = snippet,
                                        accentColorArgb = accentColor.toArgb()
                                    )
                                    if (!ok) {
                                        Toast.makeText(context, "Could not create lyric card", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share Card", color = YtmAccent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(
                    items = lyrics.syncedLines,
                    key = { index, line -> "${index}_${line.timeMs}" }
                ) { index, line ->
                    val isActive = index == activeIndex
                    Text(
                        text = line.text,
                        fontSize = if (isActive) 20.sp else 16.sp,
                        lineHeight = if (isActive) 28.sp else 24.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.42f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { onSeekTo(line.timeMs) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
        return
    }

    if (!lyrics.plainLyrics.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            if (track != null || lyrics.source.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (lyrics.source.isNotBlank()) "Source: ${lyrics.source}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = YtmSubtext
                    )
                    if (track != null) {
                        TextButton(
                            onClick = {
                                val snippet = lyrics.plainLyrics.lineSequence()
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .take(4)
                                    .toList()
                                scope.launch {
                                    val ok = LyricsShareCard.shareLyricQuote(
                                        context = context,
                                        track = track,
                                        lines = snippet,
                                        accentColorArgb = accentColor.toArgb()
                                    )
                                    if (!ok) {
                                        Toast.makeText(context, "Could not create lyric card", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share Card", color = YtmAccent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Text(
                text = lyrics.plainLyrics,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 26.sp,
                color = Color.White.copy(alpha = 0.88f)
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = "No lyrics found for this track",
                style = MaterialTheme.typography.bodyMedium,
                color = YtmSubtext,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onRetry) {
                Text("Retry", color = Color.White)
            }
        }
    }
}

@Composable
fun SongDetailsPane(
    track: TrackItem,
    details: TrackDetails?,
    onOpenStatsForNerds: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onOpenStatsForNerds != null) {
            OutlinedButton(
                onClick = onOpenStatsForNerds,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Stats for Nerds", color = Color.White)
            }
        }
        if (details == null) {
            DetailRow("Title", track.title)
            DetailRow("Artist / Channel", track.artist)
            Text(
                text = "Loading full track details...",
                color = YtmSubtext,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            DetailRow("Title", details.title)
            DetailRow("Artist / Channel", details.artist)
            DetailRow("Duration", formatTime(details.durationSeconds * 1000L))
            if (details.viewCount > 0) DetailRow("Views", formatCount(details.viewCount))
            if (details.likeCount > 0) DetailRow("Likes", formatCount(details.likeCount))
            DetailRow("Published", details.uploadDate)
            DetailRow("Audio Stream", "${details.audioBitrateKbps} kbps (${details.audioFormat})")
            DetailRow("Source", details.url)

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Text(
                text = "Description",
                style = MaterialTheme.typography.labelMedium,
                color = YtmSubtext
            )
            Text(
                text = details.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SleepTimerDialog(
    remainingSec: Int?,
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(10, 15, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text("Sleep Timer", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (remainingSec != null) {
                    Text(
                        text = "Active: ${formatTime(remainingSec * 1000L)} remaining",
                        color = YtmAccent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                options.forEach { mins ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(YtmSurface)
                            .clickable(role = Role.Button) {
                                onSelectMinutes(mins)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text("$mins minutes", color = Color.White)
                    }
                }
            }
        },
        confirmButton = {
            if (remainingSec != null) {
                TextButton(onClick = {
                    onSelectMinutes(null)
                    onDismiss()
                }) {
                    Text("Turn Off", color = YtmAccent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = YtmSubtext)
            }
        }
    )
}

@Composable
fun PlaybackSpeedDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.75f, 0.9f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text("Playback Speed", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                speeds.forEach { speed ->
                    val selected = kotlin.math.abs(speed - currentSpeed) < 0.01f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                            .clickable(role = Role.Button) {
                                onSelectSpeed(speed)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = formatSpeed(speed) + if (kotlin.math.abs(speed - 1.0f) < 0.01f) " (Normal)" else "",
                            color = if (selected) YtmAccent else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = YtmSubtext)
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
}

internal fun findActiveLyricIndex(
    lines: List<LyricLine>,
    positionMs: Long,
    lookaheadMs: Long = 250L
): Int {
    if (lines.isEmpty()) return -1
    val target = positionMs + lookaheadMs
    var low = 0
    var high = lines.lastIndex
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timeMs <= target) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}

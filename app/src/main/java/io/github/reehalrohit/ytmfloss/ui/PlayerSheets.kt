package io.github.reehalrohit.ytmfloss.ui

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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.reehalrohit.ytmfloss.data.LyricLine
import io.github.reehalrohit.ytmfloss.data.LyricsExtrasCodec
import io.github.reehalrohit.ytmfloss.data.LyricsResult
import io.github.reehalrohit.ytmfloss.data.LyricsRomanizer
import io.github.reehalrohit.ytmfloss.data.TrackDetails
import io.github.reehalrohit.ytmfloss.data.TrackItem
import kotlinx.coroutines.launch

@Composable
fun LyricsPane(
    lyrics: LyricsResult,
    isLoading: Boolean,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit,
    track: TrackItem? = null,
    accentColor: Color = YtmAccent,
    offsetMs: Long = 0L,
    romanize: Boolean = false,
    trackDurationMs: Long = 0L,
    onAdjustOffset: ((Long) -> Unit)? = null,
    onResetOffset: (() -> Unit)? = null,
    onOpenEditLyrics: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showMismatchedAnyway by remember(track?.url, lyrics.syncedLines) { mutableStateOf(false) }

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
        val isMismatched = !showMismatchedAnyway && LockScreenLyricsSync.isLikelyMismatched(
            lines = lyrics.syncedLines,
            trackDurationMs = trackDurationMs,
            title = track?.title.orEmpty()
        )
        if (isMismatched) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Synced lyrics unavailable for full album / long mix",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = "The matched lyrics are much shorter than this track.",
                        color = YtmSubtext,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { showMismatchedAnyway = true }) {
                            Text("Show anyway", color = accentColor)
                        }
                        if (onOpenEditLyrics != null) {
                            TextButton(onClick = onOpenEditLyrics) {
                                Text("Paste custom", color = Color.White)
                            }
                        }
                    }
                }
            }
            return
        }

        val listState = rememberLazyListState()
        val effectivePos = LockScreenLyricsSync.effectivePositionMs(currentPositionMs, offsetMs)
        val isOutro = LockScreenLyricsSync.isPastFinalLyric(lyrics.syncedLines, effectivePos)
        val activeIndex = remember(effectivePos, lyrics.syncedLines) {
            findActiveLyricIndex(lyrics.syncedLines, effectivePos, lookaheadMs = 200L)
        }
        var translatedLines by remember(lyrics.syncedLines) { mutableStateOf<List<String>?>(null) }
        var showTranslation by remember(lyrics.syncedLines) { mutableStateOf(false) }
        var isTranslating by remember(lyrics.syncedLines) { mutableStateOf(false) }

        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0 && !listState.isScrollInProgress) {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (isOutro) {
                Text(
                    text = "♪ Instrumental outro",
                    color = accentColor.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (lyrics.source.isNotBlank()) "Source: ${lyrics.source}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = YtmSubtext
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = !isTranslating,
                        onClick = {
                            if (showTranslation) {
                                showTranslation = false
                            } else if (translatedLines != null) {
                                showTranslation = true
                            } else {
                                isTranslating = true
                                scope.launch {
                                    val result = io.github.reehalrohit.ytmfloss.data.LyricsTranslator
                                        .translateLines(lyrics.syncedLines.map { it.text })
                                    isTranslating = false
                                    if (result != null) {
                                        translatedLines = result
                                        showTranslation = true
                                    } else {
                                        Toast.makeText(context, "Translation unavailable offline", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when {
                                isTranslating -> "…"
                                showTranslation -> "Original"
                                else -> "Translate"
                            },
                            color = if (showTranslation) accentColor else YtmSubtext,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    if (onOpenEditLyrics != null) {
                        IconButton(onClick = onOpenEditLyrics, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit or import lyrics", tint = YtmSubtext, modifier = Modifier.size(16.dp))
                        }
                    }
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
                            Text("Share", color = YtmAccent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (onAdjustOffset != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Sync:", style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
                    TextButton(
                        onClick = { onAdjustOffset(-500L) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("−0.5s", style = MaterialTheme.typography.labelSmall, color = Color.White) }
                    Text(
                        text = LyricsExtrasCodec.formatOffsetLabel(offsetMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (offsetMs != 0L) YtmAccent else YtmSubtext,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = offsetMs != 0L && onResetOffset != null) {
                                onResetOffset?.invoke()
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    TextButton(
                        onClick = { onAdjustOffset(500L) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("+0.5s", style = MaterialTheme.typography.labelSmall, color = Color.White) }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = lyrics.syncedLines,
                    key = { index, line -> "${index}_${line.timeMs}" }
                ) { index, line ->
                    val isActive = index == activeIndex
                    val romanized = remember(line.text, romanize) {
                        if (romanize && LyricsRomanizer.hasNonLatinScript(line.text)) {
                            LyricsRomanizer.romanize(line.text)
                        } else null
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                onSeekTo((line.timeMs - offsetMs).coerceAtLeast(0L))
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = line.text,
                            fontSize = if (isActive) 20.sp else 16.sp,
                            lineHeight = if (isActive) 28.sp else 24.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) Color.White else Color.White.copy(alpha = 0.42f)
                        )
                        val translatedText = if (showTranslation) translatedLines?.getOrNull(index)?.takeIf { it.isNotBlank() && it != line.text } else null
                        if (translatedText != null) {
                            Text(
                                text = translatedText,
                                fontSize = if (isActive) 15.sp else 13.sp,
                                color = if (isActive) accentColor else Color.White.copy(alpha = 0.36f)
                            )
                        } else if (!romanized.isNullOrBlank()) {
                            Text(
                                text = romanized,
                                fontSize = if (isActive) 14.sp else 12.sp,
                                fontStyle = FontStyle.Italic,
                                color = if (isActive) YtmAccent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.3f)
                            )
                        }
                    }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenEditLyrics != null) {
                        IconButton(onClick = onOpenEditLyrics, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit or import lyrics", tint = YtmSubtext, modifier = Modifier.size(16.dp))
                        }
                    }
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
                            Text("Share", color = YtmAccent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            lyrics.plainLyrics.lineSequence().forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 26.sp,
                    color = Color.White.copy(alpha = 0.88f)
                )
                if (romanize && LyricsRomanizer.hasNonLatinScript(line)) {
                    Text(
                        text = LyricsRomanizer.romanize(line),
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = YtmAccent.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "No lyrics found for this track",
                style = MaterialTheme.typography.bodyMedium,
                color = YtmSubtext,
                textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRetry) {
                    Text("Retry", color = Color.White)
                }
                if (onOpenEditLyrics != null) {
                    OutlinedButton(onClick = onOpenEditLyrics) {
                        Text("Import .lrc", color = YtmAccent)
                    }
                }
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
    endOfTrack: Boolean = false,
    onSelectMinutes: (Int?) -> Unit,
    onSelectEndOfTrack: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val options = listOf(10, 15, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text("Sleep Timer", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (endOfTrack) {
                    Text(
                        text = "Active: Pauses at end of current track",
                        color = YtmAccent,
                        style = MaterialTheme.typography.labelLarge
                    )
                } else if (remainingSec != null) {
                    Text(
                        text = "Active: ${formatTime(remainingSec * 1000L)} remaining (10s fade-out)",
                        color = YtmAccent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (onSelectEndOfTrack != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (endOfTrack) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                            .clickable(role = Role.Button) {
                                onSelectEndOfTrack(!endOfTrack)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            "End of current track",
                            color = if (endOfTrack) YtmAccent else Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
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
            if (remainingSec != null || endOfTrack) {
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
    currentPitch: Float = 1.0f,
    onSelectPitch: ((Float) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val semitones = kotlin.math.round(12.0 * kotlin.math.ln(currentPitch.toDouble().coerceAtLeast(0.5)) / kotlin.math.ln(2.0)).toInt()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text(if (onSelectPitch != null) "Speed & Pitch" else "Playback Speed", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Speed", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Text(formatSpeed(currentSpeed), color = YtmAccent, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = currentSpeed.coerceIn(0.5f, 2.0f),
                        onValueChange = { onSelectSpeed(((it * 20).toInt() / 20f).coerceIn(0.5f, 2.0f)) },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = YtmAccent, activeTrackColor = YtmAccent)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { preset ->
                            val selected = kotlin.math.abs(preset - currentSpeed) < 0.02f
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSpeed(preset) },
                                label = { Text(formatSpeed(preset), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                if (onSelectPitch != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Pitch", color = Color.White, style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "${"%.2f".format(currentPitch)}× (${if (semitones >= 0) "+$semitones" else "$semitones"} st)",
                                color = YtmAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = currentPitch.coerceIn(0.5f, 1.5f),
                            onValueChange = { onSelectPitch(((it * 20).toInt() / 20f).coerceIn(0.5f, 1.5f)) },
                            valueRange = 0.5f..1.5f,
                            colors = SliderDefaults.colors(thumbColor = YtmAccent, activeTrackColor = YtmAccent)
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onSelectSpeed(1.0f)
                onSelectPitch?.invoke(1.0f)
            }) {
                Text("Reset", color = YtmSubtext)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = YtmAccent)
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

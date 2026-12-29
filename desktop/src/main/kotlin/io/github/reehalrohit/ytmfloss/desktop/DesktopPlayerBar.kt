package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun DesktopPlayerBar(
    track: DesktopTrack?,
    playback: DesktopPlaybackState,
    playbackMode: DesktopPlaybackMode,
    isResolving: Boolean,
    errorText: String?,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadPct: Int?,
    shuffleEnabled: Boolean,
    repeatMode: DesktopRepeatMode,
    sleepRemainingSec: Int,
    sleepEndOfTrack: Boolean,
    showRightPanel: Boolean,
    surfaceColor: Color,
    accentColor: Color,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onTogglePlaybackMode: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenStats: () -> Unit,
    onToggleRightPanel: () -> Unit,
    onOpenArtist: () -> Unit
) {
    val dur = playback.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    val posFraction = if (isDragging) dragFraction else (playback.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val subText = Color(0xFFAAAAAA)

    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    0f to accentColor.copy(alpha = 0.14f),
                    0.35f to surfaceColor,
                    1f to surfaceColor
                )
            )
    ) {
        HorizontalDivider(color = DesktopHairlineStrong, thickness = 0.75.dp)
        Row(
            Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: track info
            Row(Modifier.width(284.dp), verticalAlignment = Alignment.CenterVertically) {
                RemoteArtwork(track?.thumbnailUrl, Modifier.size(56.dp), 12)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        track?.title ?: "Nothing playing",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        errorText ?: track?.artist ?: "Select a song to start listening",
                        color = if (errorText != null) Color(0xFFFF8A80) else subText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = track?.uploaderUrl != null) { onOpenArtist() }
                    )
                }
                if (track != null) {
                    IconButton(onClick = onToggleLike, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            null,
                            tint = if (isLiked) accentColor else subText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!DesktopLocalAudio.isLocalUri(track.url)) {
                        when {
                            downloadPct != null -> Text(if (downloadPct < 0) "..." else "$downloadPct%", color = accentColor, fontSize = 10.sp)
                            isDownloaded -> Icon(Icons.Rounded.OfflinePin, null, tint = accentColor, modifier = Modifier.size(18.dp))
                            else -> IconButton(onClick = onDownload, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Download, null, tint = subText, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Center: transport & seekbar
            Column(Modifier.weight(1f).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Shuffle, null, tint = if (shuffleEnabled) accentColor else subText, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onPrev, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(accentColor).clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isResolving || playback.isBuffering) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (repeatMode == DesktopRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            null,
                            tint = if (repeatMode != DesktopRepeatMode.OFF) accentColor else subText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        DesktopFormat.time((posFraction * dur).toLong()),
                        color = subText,
                        fontSize = 11.sp,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.width(38.dp)
                    )
                    Slider(
                        value = posFraction,
                        onValueChange = { isDragging = true; dragFraction = it },
                        onValueChangeFinished = {
                            onSeek((dragFraction * dur).toLong())
                            isDragging = false
                        },
                        modifier = Modifier.weight(1f).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                    )
                    Text(
                        DesktopFormat.time(playback.durationMs),
                        color = subText,
                        fontSize = 11.sp,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.width(38.dp)
                    )
                }
            }

            // Right: audio/video toggle, speed, sleep, bitrate badge, volume, panel toggle
            Row(Modifier.width(356.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (playbackMode == DesktopPlaybackMode.VIDEO) accentColor.copy(alpha = 0.24f) else Color(0xFF282834))
                        .clickable { onTogglePlaybackMode() }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (playbackMode == DesktopPlaybackMode.VIDEO) Icons.Rounded.OndemandVideo else Icons.Rounded.MusicNote,
                        contentDescription = "Toggle Audio/Video playback",
                        tint = if (playbackMode == DesktopPlaybackMode.VIDEO) accentColor else subText,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        playbackMode.label,
                        color = if (playbackMode == DesktopPlaybackMode.VIDEO) Color.White else subText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    DesktopFormat.speed(playback.speed),
                    color = if (kotlin.math.abs(playback.speed - 1f) > 0.01f) accentColor else subText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenSpeed() }.padding(horizontal = 6.dp, vertical = 4.dp)
                )
                IconButton(onClick = onOpenSleep, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.Bedtime,
                        null,
                        tint = if (sleepRemainingSec > 0 || sleepEndOfTrack) accentColor else subText,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (playback.formatLabel.isNotBlank()) {
                    Text(
                        if (playback.bitrateKbps > 0) "${playback.formatLabel} ${playback.bitrateKbps}k" else playback.formatLabel,
                        color = subText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF282834))
                            .clickable { onOpenStats() }.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                IconButton(onClick = onToggleMute, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (playback.volume <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        null,
                        tint = subText,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Slider(
                    value = playback.volume,
                    onValueChange = onVolumeChange,
                    modifier = Modifier.width(68.dp).height(20.dp),
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                )
                IconButton(onClick = onToggleRightPanel, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        null,
                        tint = if (showRightPanel) accentColor else subText,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

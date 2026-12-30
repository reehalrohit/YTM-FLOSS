package io.github.reehalrohit.ytmfloss.ui

import android.content.Intent
import android.os.Build
import android.view.TextureView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.PlaybackMode
import io.github.reehalrohit.ytmfloss.data.TrackItem
import androidx.compose.ui.platform.LocalDensity
import io.github.reehalrohit.ytmfloss.player.PlaybackPosition
import io.github.reehalrohit.ytmfloss.player.PlayerUiState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel
import io.github.reehalrohit.ytmfloss.player.RepeatMode
import io.github.reehalrohit.ytmfloss.player.VideoSurfaceHost
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

private var activeResolvedPalette by mutableStateOf(
    ThemePaletteEngine.resolve(io.github.reehalrohit.ytmfloss.data.AppThemePreset.OBSIDIAN)
)

fun applyAppTheme(
    preset: io.github.reehalrohit.ytmfloss.data.AppThemePreset,
    amoledOverlay: Boolean = false,
    customAccentHex: Long = 0L
) {
    activeResolvedPalette = ThemePaletteEngine.resolve(
        preset = preset,
        amoledOverlay = amoledOverlay,
        customAccentHex = customAccentHex
    )
}

fun applyAmoledTheme(enabled: Boolean) {
    activeResolvedPalette = if (enabled) {
        activeResolvedPalette.copy(
            bgHex = ThemePaletteEngine.AMOLED_BG_HEX,
            surfaceHex = ThemePaletteEngine.AMOLED_SURFACE_HEX,
            elevatedHex = ThemePaletteEngine.AMOLED_ELEVATED_HEX
        )
    } else {
        ThemePaletteEngine.resolve(io.github.reehalrohit.ytmfloss.data.AppThemePreset.OBSIDIAN)
    }
}

val YtmBg: Color
    get() = Color(activeResolvedPalette.bgHex)

val YtmSurface: Color
    get() = Color(activeResolvedPalette.surfaceHex)

val YtmSurfaceElevated: Color
    get() = Color(activeResolvedPalette.elevatedHex)

val YtmAccent: Color
    get() = Color(activeResolvedPalette.accentHex)

val YtmOnAccent: Color
    get() = Color(activeResolvedPalette.onAccentHex)

val YtmOnBg: Color
    get() = Color(activeResolvedPalette.onBgHex)

val YtmOnSurface: Color
    get() = Color(activeResolvedPalette.onSurfaceHex)

val YtmIsLight: Boolean
    get() = activeResolvedPalette.isLight

val YtmSecondaryAccent: Color
    get() = Color(activeResolvedPalette.secondaryHex)

val YtmSubtext: Color
    get() = Color(activeResolvedPalette.subtextHex)

fun activeColorScheme(): ColorScheme = if (YtmIsLight) {
    lightColorScheme(
        primary = YtmAccent,
        onPrimary = YtmOnAccent,
        secondary = YtmSecondaryAccent,
        background = YtmBg,
        onBackground = YtmOnBg,
        surface = YtmSurface,
        onSurface = YtmOnSurface,
        surfaceVariant = YtmSurfaceElevated,
        onSurfaceVariant = YtmSubtext
    )
} else {
    darkColorScheme(
        primary = YtmAccent,
        onPrimary = YtmOnAccent,
        secondary = YtmSecondaryAccent,
        background = YtmBg,
        onBackground = YtmOnBg,
        surface = YtmSurface,
        onSurface = YtmOnSurface,
        surfaceVariant = YtmSurfaceElevated,
        onSurfaceVariant = YtmSubtext
    )
}

@Composable
fun rememberAnimatedColorScheme(): ColorScheme {
    val animSpec = remember { tween<Color>(durationMillis = 240) }
    val primary by animateColorAsState(YtmAccent, animationSpec = animSpec, label = "schemePrimary")
    val onPrimary by animateColorAsState(YtmOnAccent, animationSpec = animSpec, label = "schemeOnPrimary")
    val secondary by animateColorAsState(YtmSecondaryAccent, animationSpec = animSpec, label = "schemeSecondary")
    val background by animateColorAsState(YtmBg, animationSpec = animSpec, label = "schemeBg")
    val onBackground by animateColorAsState(YtmOnBg, animationSpec = animSpec, label = "schemeOnBg")
    val surface by animateColorAsState(YtmSurface, animationSpec = animSpec, label = "schemeSurface")
    val onSurface by animateColorAsState(YtmOnSurface, animationSpec = animSpec, label = "schemeOnSurface")
    val surfaceVariant by animateColorAsState(YtmSurfaceElevated, animationSpec = animSpec, label = "schemeSurfaceVar")
    val onSurfaceVariant by animateColorAsState(YtmSubtext, animationSpec = animSpec, label = "schemeOnSurfaceVar")
    return if (YtmIsLight) {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            secondary = secondary,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant
        )
    } else {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            secondary = secondary,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant
        )
    }
}

val YtmDarkScheme = darkColorScheme(
    primary = Color(0xFFFF2E55),
    onPrimary = Color.White,
    background = Color(0xFF0A0A0E),
    onBackground = Color.White,
    surface = Color(0xFF15151E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF21212E),
    onSurfaceVariant = Color(0xFFA2A2B5)
)

val YtmAmoledScheme = darkColorScheme(
    primary = Color(0xFFFF2E55),
    onPrimary = Color.White,
    background = Color(0xFF000000),
    onBackground = Color.White,
    surface = Color(0xFF0A0A0C),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF16161A),
    onSurfaceVariant = Color(0xFFA2A2B5)
)

@Composable
internal fun ArtworkBox(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholderBg: Color = YtmSurfaceElevated,
    targetSizePx: Int = 0
) {
    val context = LocalContext.current
    val request = remember(context, model, targetSizePx) {
        model?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .apply { if (targetSizePx > 0) size(targetSizePx) }
                .allowRgb565(true)
                .precision(Precision.INEXACT)
                .crossfade(90)
                .build()
        }
    }
    Box(
        modifier = modifier.background(placeholderBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = YtmSubtext.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.42f)
        )
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun TrackListRow(
    track: TrackItem,
    isCurrent: Boolean,
    isPlaying: Boolean = false,
    isLiked: Boolean = false,
    isDownloaded: Boolean = false,
    downloadProgress: Int? = null,
    onToggleLike: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    SwipeableTrackRow(
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue
    ) {
        val currentRowBg = if (isCurrent) {
            remember(YtmAccent) {
                Brush.horizontalGradient(listOf(YtmAccent.copy(alpha = 0.12f), Color.Transparent))
            }
        } else null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isCurrent) YtmAccent.copy(alpha = 0.14f) else YtmBg
                )
                .then(
                    if (currentRowBg != null) Modifier.background(currentRowBg) else Modifier
                )
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(11.dp))
        ) {
            ArtworkBox(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                targetSizePx = 160,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    PlayingEqualizerBars(isPlaying = isPlaying, color = Color.White, height = 16.dp)
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isCurrent) YtmAccent else YtmOnBg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = stringResource(R.string.player_downloaded),
                        tint = YtmAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                val meta = remember(track.artist, track.durationSeconds) {
                    buildString {
                        append(track.artist)
                        if (track.durationSeconds > 0) {
                            append(" • ")
                            append(formatTime(track.durationSeconds * 1000L))
                        }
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
        }
        if (downloadProgress != null) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                if (downloadProgress >= 0) {
                    CircularProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = YtmAccent
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = YtmAccent
                    )
                }
            }
        }
        if (onToggleLike != null) {
            IconButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(
                        if (isLiked) R.string.action_like_remove else R.string.action_like_add
                    ),
                    tint = if (isLiked) YtmAccent else YtmSubtext,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.action_more),
                    tint = YtmSubtext,
                    modifier = Modifier.size(20.dp)
                )
            }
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
    accentColor: Color = YtmAccent,
    positionState: StateFlow<PlaybackPosition>,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnClick by rememberUpdatedState(onClick)
    var swipeDelta by remember { mutableFloatStateOf(0f) }
    var verticalDelta by remember { mutableFloatStateOf(0f) }
    var crossedSkipThreshold by remember { mutableStateOf(false) }
    val animatedSwipeX by animateFloatAsState(
        targetValue = if (swipeDelta == 0f) 0f else GestureMath.rubberBandOffset(swipeDelta, 120f * density),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "miniSwipeX"
    )
    val miniGradient = remember(accentColor) {
        Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.16f), Color.Transparent))
    }

    Surface(
        color = YtmSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = accentColor.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .graphicsLayer {
                translationX = animatedSwipeX
                alpha = (1f - kotlin.math.abs(animatedSwipeX) / (260f * density)).coerceIn(0.72f, 1f)
            }
            .pointerInput(density) {
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        swipeDelta = 0f
                        crossedSkipThreshold = false
                        tracker.resetTracking()
                    },
                    onDragCancel = {
                        swipeDelta = 0f
                        crossedSkipThreshold = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        swipeDelta += dragAmount
                        val thresholdPx = GestureMath.MINI_SKIP_DISTANCE_DP * density
                        val nowCrossed = kotlin.math.abs(swipeDelta) >= thresholdPx
                        if (nowCrossed && !crossedSkipThreshold) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        crossedSkipThreshold = nowCrossed
                    },
                    onDragEnd = {
                        val velX = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
                        val dir = GestureMath.resolveSwipeDirection(
                            deltaPx = swipeDelta,
                            velocityPxPerSec = velX,
                            density = density,
                            distanceThresholdDp = GestureMath.MINI_SKIP_DISTANCE_DP,
                            flickDistanceDp = GestureMath.MINI_SKIP_FLICK_DISTANCE_DP
                        )
                        when (dir) {
                            -1 -> {
                                if (!crossedSkipThreshold) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnNext()
                            }
                            1 -> {
                                if (!crossedSkipThreshold) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnPrevious()
                            }
                        }
                        swipeDelta = 0f
                        crossedSkipThreshold = false
                    }
                )
            }
            .pointerInput(density) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDelta = 0f },
                    onDragCancel = { verticalDelta = 0f },
                    onVerticalDrag = { _, dragAmount -> verticalDelta += dragAmount },
                    onDragEnd = {
                        if (verticalDelta <= -GestureMath.MINI_EXPAND_DISTANCE_DP * density) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnClick()
                        }
                        verticalDelta = 0f
                    }
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(miniGradient)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkBox(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    placeholderBg = YtmSurface,
                    targetSizePx = 144,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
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
                IconButton(onClick = onToggleLike, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isLiked) R.string.action_like_remove else R.string.action_like_add
                        ),
                        tint = if (isLiked) accentColor else YtmSubtext,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                if (isBuffering) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(accentColor.copy(alpha = 0.22f))
                            .clickable(role = Role.Button, onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(24.dp))
                }
            }
            MiniProgressBar(positionState = positionState, accentColor = accentColor)
        }
    }
}

@Composable
private fun MiniProgressBar(
    positionState: StateFlow<PlaybackPosition>,
    accentColor: Color
) {
    val position by positionState.collectAsStateWithLifecycle()
    val progress = if (position.durationMs > 0L) {
        (position.positionMs.toFloat() / position.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp),
        color = accentColor,
        trackColor = YtmHairlineStrong
    )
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

fun formatSpeed(speed: Float): String {
    val formatted = String.format(Locale.US, "%.2f", speed)
        .trimEnd('0')
        .trimEnd('.')
    return "${formatted}x"
}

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

private var activeThemePreset by mutableStateOf(io.github.reehalrohit.ytmfloss.data.AppThemePreset.OBSIDIAN)

fun applyAppTheme(preset: io.github.reehalrohit.ytmfloss.data.AppThemePreset) {
    activeThemePreset = preset
}

fun applyAmoledTheme(enabled: Boolean) {
    if (enabled) {
        activeThemePreset = io.github.reehalrohit.ytmfloss.data.AppThemePreset.AMOLED
    } else if (activeThemePreset == io.github.reehalrohit.ytmfloss.data.AppThemePreset.AMOLED) {
        activeThemePreset = io.github.reehalrohit.ytmfloss.data.AppThemePreset.OBSIDIAN
    }
}

val YtmBg: Color
    get() = Color(activeThemePreset.bgHex)

val YtmSurface: Color
    get() = Color(activeThemePreset.surfaceHex)

val YtmSurfaceElevated: Color
    get() = Color(activeThemePreset.elevatedHex)

val YtmAccent: Color
    get() = Color(activeThemePreset.accentHex)

val YtmSecondaryAccent: Color
    get() = Color(activeThemePreset.secondaryHex)

val YtmSubtext: Color
    get() = Color(activeThemePreset.subtextHex)

fun activeColorScheme(): ColorScheme = darkColorScheme(
    primary = YtmAccent,
    onPrimary = Color.White,
    secondary = YtmSecondaryAccent,
    background = YtmBg,
    onBackground = Color.White,
    surface = YtmSurface,
    onSurface = Color.White,
    surfaceVariant = YtmSurfaceElevated,
    onSurfaceVariant = YtmSubtext
)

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
    placeholderBg: Color = YtmSurfaceElevated
) {
    val context = LocalContext.current
    val request = remember(context, model) {
        model?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .allowRgb565(true)
                .precision(Precision.INEXACT)
                .crossfade(120)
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
        val currentRowBg = remember(YtmAccent) {
            Brush.horizontalGradient(listOf(YtmAccent.copy(alpha = 0.12f), Color.Transparent))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isCurrent) YtmAccent.copy(alpha = 0.14f) else YtmBg
                )
                .then(
                    if (isCurrent) Modifier.background(currentRowBg) else Modifier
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
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) YtmAccent else Color.White,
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
private fun QueueTrackRow(
    track: TrackItem,
    index: Int,
    itemCount: Int,
    isCurrent: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: () -> Unit
) {
    val rowHeightPx = with(LocalDensity.current) { 58.dp.toPx() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .background(if (isCurrent) accentColor.copy(alpha = 0.16f) else Color.Transparent)
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QueueDragHandle(
            index = index,
            itemCount = itemCount,
            rowHeightPx = rowHeightPx,
            onMove = onMove
        )
        Spacer(modifier = Modifier.width(4.dp))
        ArtworkBox(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
        )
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
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_remove),
                    tint = YtmSubtext,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(36.dp))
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
    var swipeDelta by remember { mutableFloatStateOf(0f) }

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
            .pointerInput(onNext, onPrevious) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeDelta = 0f },
                    onDragCancel = { swipeDelta = 0f },
                    onHorizontalDrag = { _, dragAmount -> swipeDelta += dragAmount },
                    onDragEnd = {
                        when {
                            swipeDelta < -90f -> onNext()
                            swipeDelta > 90f -> onPrevious()
                        }
                        swipeDelta = 0f
                    }
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                )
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
        trackColor = Color.White.copy(alpha = 0.12f)
    )
}

@Composable
fun FullScreenPlayer(
    track: TrackItem,
    state: PlayerUiState,
    positionState: StateFlow<PlaybackPosition>,
    vm: PlayerViewModel
) {
    val context = LocalContext.current
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Up Next, 1 = Lyrics, 2 = Details
    var showTimerDialog by remember { mutableStateOf(false) }
    var showStatsForNerds by remember { mutableStateOf(false) }
    var showEditLyricsDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var artDragX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "dismissOffset"
    )
    val animatedArtX by animateFloatAsState(
        targetValue = artDragX.coerceIn(-220f, 220f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "artSwipeX"
    )

    val isLiked = state.likedUrls.contains(track.url)
    val playCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 20.dp else 34.dp,
        label = "playCorner"
    )
    val artworkUrl = state.currentDetails?.thumbnailUrl ?: track.thumbnailUrl
    val targetAccent = rememberArtworkAccentColor(
        artworkUrl = artworkUrl,
        enabled = state.settings.dynamicColors,
        fallback = YtmAccent
    )
    val accentColor by animateColorAsState(targetValue = targetAccent, label = "playerAccent")
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
            .background(YtmBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Blurred Album Artwork Backdrop (API 31+), subtle dimmed fallback on API 24-30
        val backdropRequest = remember(artworkUrl) {
            artworkUrl?.let { url ->
                ImageRequest.Builder(context)
                    .data(url)
                    .size(160)
                    .crossfade(true)
                    .build()
            }
        }
        AsyncImage(
            model = backdropRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(if (supportsNativeBlur) Modifier.blur(36.dp) else Modifier)
                .alpha(if (supportsNativeBlur) 0.40f else 0.16f)
        )
        // Layered slowly drifting dual-orb mesh glow (paused when stopped or in AMOLED mode)
        val animateMesh = state.isPlaying && !state.settings.amoledTheme
        val driftPhase = if (animateMesh) {
            val meshTransition = rememberInfiniteTransition(label = "meshDrift")
            meshTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 14_000, easing = LinearEasing),
                    repeatMode = AnimRepeatMode.Reverse
                ),
                label = "meshPhase"
            ).value
        } else {
            0.35f
        }
        val secondaryOrbBase = YtmSecondaryAccent
        val secondaryOrbColor = remember(accentColor, secondaryOrbBase, state.settings.dynamicColors) {
            if (!state.settings.dynamicColors) {
                secondaryOrbBase.copy(alpha = 0.28f)
            } else {
                Color(
                    red = (accentColor.red * 0.72f + 0.14f).coerceIn(0f, 1f),
                    green = (accentColor.green * 0.58f + 0.08f).coerceIn(0f, 1f),
                    blue = (accentColor.blue * 0.85f + 0.22f).coerceIn(0f, 1f),
                    alpha = 0.22f
                )
            }
        }
        if (!state.settings.amoledTheme) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val primaryCenter = Offset(
                    x = size.width * (0.22f + 0.52f * driftPhase),
                    y = size.height * (0.18f + 0.14f * driftPhase)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.30f), Color.Transparent),
                        center = primaryCenter,
                        radius = size.maxDimension * 0.62f
                    ),
                    center = primaryCenter,
                    radius = size.maxDimension * 0.62f
                )
                val secondaryCenter = Offset(
                    x = size.width * (0.82f - 0.50f * driftPhase),
                    y = size.height * (0.58f - 0.18f * driftPhase)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryOrbColor, Color.Transparent),
                        center = secondaryCenter,
                        radius = size.maxDimension * 0.55f
                    ),
                    center = secondaryCenter,
                    radius = size.maxDimension * 0.55f
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = if (supportsNativeBlur) 0.16f else 0.12f),
                            YtmBg.copy(alpha = if (supportsNativeBlur) 0.74f else 0.86f),
                            YtmBg
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isCompactHeight = maxHeight < 680.dp
            val artworkSize = when {
                maxHeight < 580.dp -> 132.dp
                maxHeight < 680.dp -> 170.dp
                maxHeight < 760.dp -> 208.dp
                else -> 236.dp
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar with swipe-down-to-collapse gesture
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY > 170f) {
                                        vm.collapsePlayer()
                                    }
                                    dragOffsetY = 0f
                                },
                                onDragCancel = { dragOffsetY = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    val next = dragOffsetY + dragAmount
                                    dragOffsetY = next.coerceAtLeast(0f)
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.30f))
                            .align(Alignment.CenterHorizontally)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassCircleBadge(size = 38.dp) {
                            IconButton(onClick = vm::collapsePlayer, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.player_minimize),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.player_now_playing).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = YtmSubtext,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            state.currentDetails?.let { details ->
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(accentColor.copy(alpha = 0.16f))
                                        .border(0.75.dp, accentColor.copy(alpha = 0.38f), RoundedCornerShape(50))
                                        .clickable(role = Role.Button) { showStatsForNerds = true }
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    val pillText = if (state.isVideoPlaying) {
                                        "VIDEO • ${details.videoQualityLabel ?: "MP4"} • ${details.audioBitrateKbps} kbps"
                                    } else {
                                        "${details.audioBitrateKbps} kbps • ${details.audioFormat}"
                                    }
                                    Text(
                                        text = pillText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        GlassCircleBadge(size = 38.dp) {
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}\n${track.url}")
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, context.getString(R.string.share_song_title))
                                    )
                                },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    // Audio / Video segmented switcher
                    val currentMode = state.settings.playbackMode
                    val canPlayVideo = state.currentDetails?.hasVideo == true
                    Row(
                        modifier = Modifier
                            .padding(top = 2.dp, bottom = 2.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlaybackMode.entries.forEach { mode ->
                            val selected = mode == currentMode
                            val label = if (mode == PlaybackMode.VIDEO && currentMode == PlaybackMode.VIDEO && !canPlayVideo && state.currentDetails != null) {
                                "Video (N/A)"
                            } else {
                                mode.label
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accentColor else Color.Transparent)
                                    .clickable(role = Role.Button) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.setPlaybackMode(mode)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (mode == PlaybackMode.VIDEO) Icons.Rounded.OndemandVideo else Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else YtmSubtext,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else YtmSubtext
                                )
                            }
                        }
                    }
                }

                // Artwork / Video & Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isCompactHeight) {
                                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val videoAspect by VideoSurfaceHost.aspectRatio.collectAsStateWithLifecycle()
                    val showVideoSurface = state.isVideoPlaying && state.settings.playbackMode == PlaybackMode.VIDEO
                    val mediaModifier = if (showVideoSurface) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = artworkSize)
                            .aspectRatio(videoAspect.coerceIn(0.8f, 2.2f))
                    } else {
                        Modifier.size(artworkSize)
                    }
                    // Swipeable Album Art / Video Surface: Left=Next, Right=Prev, Down=Collapse, Double-Tap=Like
                    Box(
                        modifier = mediaModifier
                            .pointerInput(track.url) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.toggleLike(track)
                                    }
                                )
                            }
                            .pointerInput(state.queue.size) {
                                detectHorizontalDragGestures(
                                    onDragStart = { artDragX = 0f },
                                    onDragCancel = { artDragX = 0f },
                                    onHorizontalDrag = { _, dragAmount -> artDragX += dragAmount },
                                    onDragEnd = {
                                        when {
                                            artDragX < -105f -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                vm.playNext()
                                            }
                                            artDragX > 105f -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                vm.playPrevious()
                                            }
                                        }
                                        artDragX = 0f
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (dragOffsetY > 170f) vm.collapsePlayer()
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = { dragOffsetY = 0f },
                                    onVerticalDrag = { _, dragAmount ->
                                        if (dragAmount > 0f || dragOffsetY > 0f) {
                                            dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                        }
                                    }
                                )
                            }
                            .graphicsLayer {
                                translationX = animatedArtX * 0.55f
                                rotationZ = if (showVideoSurface) 0f else (animatedArtX / 220f) * 5.5f
                                alpha = (1f - (kotlin.math.abs(animatedArtX) / 420f)).coerceIn(0.62f, 1f)
                                val scale = if (showVideoSurface || state.isPlaying) 1f else 0.94f
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(if (showVideoSurface) 18.dp else 26.dp))
                            .border(
                                1.dp,
                                accentColor.copy(alpha = 0.28f),
                                RoundedCornerShape(if (showVideoSurface) 18.dp else 26.dp)
                            )
                            .background(if (showVideoSurface) Color.Black else YtmSurfaceElevated)
                    ) {
                        if (showVideoSurface) {
                            var videoViewRef by remember { mutableStateOf<TextureView?>(null) }
                            AndroidView(
                                factory = { ctx ->
                                    TextureView(ctx).also { tv ->
                                        videoViewRef = tv
                                        VideoSurfaceHost.attach(tv)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            DisposableEffect(Unit) {
                                onDispose {
                                    videoViewRef?.let { VideoSurfaceHost.detach(it) }
                                    videoViewRef = null
                                }
                            }
                            if (state.isBuffering) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .align(Alignment.Center)
                                )
                            }
                        } else {
                            ArtworkBox(
                                model = artworkUrl,
                                contentDescription = track.title,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.72f to Color.Transparent,
                                            1f to accentColor.copy(alpha = 0.16f)
                                        )
                                    )
                            )
                            if (state.settings.playbackMode == PlaybackMode.VIDEO && state.currentDetails != null && state.currentDetails?.hasVideo != true) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Audio only",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (kotlin.math.abs(artDragX) > 40f) {
                            Box(
                                modifier = Modifier
                                    .align(if (artDragX < 0) Alignment.CenterEnd else Alignment.CenterStart)
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (artDragX < 0) "Next →" else "← Prev",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))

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
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable(role = Role.Button) {
                                    vm.openArtistForTrack(track)
                                }
                            )
                        }
                        IconButton(onClick = { vm.toggleLike(track) }) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(
                                    if (isLiked) R.string.action_like_remove else R.string.action_like_add
                                ),
                                tint = if (isLiked) accentColor else Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val isTrackDownloaded = state.downloadedUrls.contains(track.url)
                    val trackDlProgress = state.downloadingProgress[track.url]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionPill(
                            text = formatSpeed(state.playbackSpeed),
                            highlighted = kotlin.math.abs(state.playbackSpeed - 1.0f) >= 0.01f,
                            accentColor = accentColor,
                            onClick = { showSpeedDialog = true }
                        )
                        ActionPill(
                            text = when {
                                state.sleepTimerEndOfTrack -> "End"
                                state.sleepTimerRemainingSec != null -> formatTime(state.sleepTimerRemainingSec * 1000L)
                                else -> stringResource(R.string.player_timer)
                            },
                            highlighted = state.sleepTimerRemainingSec != null || state.sleepTimerEndOfTrack,
                            accentColor = accentColor,
                            onClick = { showTimerDialog = true }
                        )
                        ActionPill(
                            text = when {
                                isTrackDownloaded -> stringResource(R.string.player_downloaded)
                                trackDlProgress != null && trackDlProgress >= 0 -> "$trackDlProgress%"
                                trackDlProgress != null -> "…"
                                else -> stringResource(R.string.player_download)
                            },
                            highlighted = isTrackDownloaded || trackDlProgress != null,
                            accentColor = accentColor,
                            onClick = {
                                when {
                                    isTrackDownloaded -> vm.removeDownload(track.url)
                                    trackDlProgress != null -> vm.cancelDownload(track.url)
                                    else -> vm.downloadTrack(track)
                                }
                            }
                        )
                        state.currentDetails?.takeIf { it.viewCount > 0 }?.let { details ->
                            ActionPill(
                                text = formatCount(details.viewCount),
                                highlighted = false,
                                accentColor = accentColor,
                                onClick = { selectedSection = 2 }
                            )
                        }
                    }

                    state.playerError?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = vm::retryCurrentTrack,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(stringResource(R.string.player_retry), color = accentColor, style = MaterialTheme.typography.labelMedium)
                            }
                            if (state.queue.size > 1) {
                                TextButton(
                                    onClick = vm::playNext,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(stringResource(R.string.player_skip), color = Color.White, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    PlayerSeekSection(
                        trackUrl = track.url,
                        positionState = positionState,
                        accentColor = accentColor,
                        onSeekTo = vm::seekTo
                    )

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
                                contentDescription = if (state.isShuffleEnabled) "Disable shuffle" else "Enable shuffle",
                                tint = if (state.isShuffleEnabled) accentColor else YtmSubtext
                            )
                        }
                        GlassCircleBadge(size = 48.dp) {
                            IconButton(onClick = vm::playPrevious, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(28.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(playCorner + 4.dp))
                                .background(accentColor.copy(alpha = if (state.isPlaying) 0.24f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(playCorner))
                                    .background(Color.White)
                                    .clickable(role = Role.Button, onClick = vm::togglePlayPause),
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
                        }
                        GlassCircleBadge(size = 48.dp) {
                            IconButton(onClick = vm::playNext, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(28.dp))
                            }
                        }
                        IconButton(onClick = vm::cycleRepeatMode) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = when (state.repeatMode) {
                                    RepeatMode.OFF -> "Repeat off"
                                    RepeatMode.ALL -> "Repeat all"
                                    RepeatMode.ONE -> "Repeat one"
                                },
                                tint = if (state.repeatMode != RepeatMode.OFF) accentColor else YtmSubtext
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 3 Lower Tabs: UP NEXT | LYRICS | DETAILS (swipeable header bar!)
                var tabDragX by remember { mutableFloatStateOf(0f) }
                Surface(
                    color = YtmSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 180.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(selectedSection) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { tabDragX = 0f },
                                        onDragCancel = { tabDragX = 0f },
                                        onHorizontalDrag = { _, dragAmount -> tabDragX += dragAmount },
                                        onDragEnd = {
                                            if (tabDragX < -70f && selectedSection < 2) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedSection += 1
                                            } else if (tabDragX > 70f && selectedSection > 0) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedSection -= 1
                                            }
                                            tabDragX = 0f
                                        }
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlayerSectionTab(stringResource(R.string.player_tab_up_next), selectedSection == 0, Modifier.weight(1f)) { selectedSection = 0 }
                            PlayerSectionTab(stringResource(R.string.player_tab_lyrics), selectedSection == 1, Modifier.weight(1f)) { selectedSection = 1 }
                            PlayerSectionTab(stringResource(R.string.player_tab_details), selectedSection == 2, Modifier.weight(1f)) { selectedSection = 2 }
                        }

                        when (selectedSection) {
                            0 -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (state.queue.size > 2) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${state.queue.size} tracks in queue",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = YtmSubtext
                                            )
                                            TextButton(
                                                onClick = vm::applyDjMixQueue,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("DJ Mix", color = accentColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
                                    onAdjustOffset = vm::adjustLyricsOffset,
                                    onResetOffset = vm::resetLyricsOffset,
                                    onOpenEditLyrics = { showEditLyricsDialog = true }
                                )
                            }
                            else -> SongDetailsPane(
                                track = track,
                                details = state.currentDetails,
                                onOpenStatsForNerds = { showStatsForNerds = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditLyricsDialog) {
        CustomLyricsDialog(
            trackTitle = track.title,
            initialText = remember(track.url) { vm.getCustomLyricsRaw(track.url) },
            onSave = vm::saveCustomLyrics,
            onReset = vm::clearCustomLyrics,
            onDismiss = { showEditLyricsDialog = false }
        )
    }

    if (showStatsForNerds) {
        StatsForNerdsDialog(
            stats = state.pipelineStats,
            trackTitle = track.title,
            onDismiss = { showStatsForNerds = false }
        )
    }

    if (showTimerDialog) {
        SleepTimerDialog(
            remainingSec = state.sleepTimerRemainingSec,
            endOfTrack = state.sleepTimerEndOfTrack,
            onSelectMinutes = vm::setSleepTimer,
            onSelectEndOfTrack = vm::setSleepTimerEndOfTrack,
            onDismiss = { showTimerDialog = false }
        )
    }
    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = vm::setPlaybackSpeed,
            currentPitch = state.playbackPitch,
            onSelectPitch = vm::setPlaybackPitch,
            onDismiss = { showSpeedDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSeekSection(
    trackUrl: String,
    positionState: StateFlow<PlaybackPosition>,
    accentColor: Color,
    onSeekTo: (Long) -> Unit
) {
    val position by positionState.collectAsStateWithLifecycle()
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(trackUrl) {
        isDragging = false
        dragFraction = 0f
    }

    val liveFraction = if (position.durationMs > 0L) {
        (position.positionMs.toFloat() / position.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val sliderValue = if (isDragging) dragFraction else liveFraction
    val displayedPositionMs = if (isDragging) {
        (dragFraction * position.durationMs).toLong()
    } else position.positionMs

    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = accentColor,
        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
    )
    Slider(
        value = sliderValue,
        onValueChange = {
            isDragging = true
            dragFraction = it
        },
        onValueChangeFinished = {
            if (isDragging && position.durationMs > 0L) {
                onSeekTo((dragFraction * position.durationMs).toLong())
            }
            isDragging = false
        },
        colors = sliderColors,
        thumb = {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Color.White)
            )
        },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                colors = sliderColors,
                thumbTrackGapSize = 0.dp,
                drawStopIndicator = null,
                modifier = Modifier.height(4.dp)
            )
        }
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(formatTime(displayedPositionMs), style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
        Text(formatTime(position.durationMs), style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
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
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 9.dp),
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
private fun ActionPill(
    text: String,
    highlighted: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (highlighted) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (highlighted) accentColor.copy(alpha = 0.55f) else YtmHairline
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) Color.White else Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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

fun formatSpeed(speed: Float): String {
    val formatted = String.format(Locale.US, "%.2f", speed)
        .trimEnd('0')
        .trimEnd('.')
    return "${formatted}x"
}

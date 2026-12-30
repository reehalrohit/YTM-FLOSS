package io.github.reehalrohit.ytmfloss.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.PlaybackMode
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.player.PlaybackPosition
import io.github.reehalrohit.ytmfloss.player.PlayerUiState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel
import io.github.reehalrohit.ytmfloss.player.RepeatMode
import io.github.reehalrohit.ytmfloss.player.VideoSurfaceHost
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FullScreenPlayer(
    track: TrackItem,
    state: PlayerUiState,
    positionState: StateFlow<PlaybackPosition>,
    vm: PlayerViewModel,
    onOpenEqualizer: () -> Unit = {},
    onAddToPlaylist: (TrackItem) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Up Next, 1 = Lyrics, 2 = Details
    var isSheetExpanded by rememberSaveable { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showStatsForNerds by remember { mutableStateOf(false) }
    var showEditLyricsDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var showFullscreenVideo by remember { mutableStateOf(false) }
    var showHeartBurst by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var artDragX by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650L)
            showHeartBurst = false
        }
    }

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
    val currentMode = state.settings.playbackMode
    val canPlayVideo = state.currentDetails?.hasVideo == true
    val showVideoSurface = state.isVideoPlaying && currentMode == PlaybackMode.VIDEO && !showFullscreenVideo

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
        // Blurred Album Artwork Backdrop (paused/dimmed when sheet expanded to save GPU work)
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
                .then(if (supportsNativeBlur) Modifier.blur(38.dp) else Modifier)
                .alpha(if (supportsNativeBlur) (if (isSheetExpanded) 0.22f else 0.40f) else 0.14f)
        )

        // Drifting dual-orb ambient mesh (paused when stopped, sheet expanded, or AMOLED mode)
        val animateMesh = state.isPlaying && !state.settings.amoledTheme && !isSheetExpanded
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
                secondaryOrbBase.copy(alpha = 0.26f)
            } else {
                Color(
                    red = (accentColor.red * 0.72f + 0.14f).coerceIn(0f, 1f),
                    green = (accentColor.green * 0.58f + 0.08f).coerceIn(0f, 1f),
                    blue = (accentColor.blue * 0.85f + 0.22f).coerceIn(0f, 1f),
                    alpha = 0.20f
                )
            }
        }
        if (!state.settings.amoledTheme && !isSheetExpanded) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val primaryCenter = Offset(
                    x = size.width * (0.22f + 0.52f * driftPhase),
                    y = size.height * (0.18f + 0.14f * driftPhase)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent),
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
                            accentColor.copy(alpha = if (supportsNativeBlur) 0.14f else 0.10f),
                            YtmBg.copy(alpha = if (supportsNativeBlur) 0.72f else 0.86f),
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
            // Scale hero artwork generously from both width and height so large phones look balanced
            val artworkSize = min(
                maxWidth - 48.dp,
                when {
                    maxHeight < 580.dp -> 148.dp
                    maxHeight < 680.dp -> 196.dp
                    maxHeight < 760.dp -> 252.dp
                    else -> (maxHeight * 0.36f).coerceIn(258.dp, 316.dp)
                }
            )

            Column(modifier = Modifier.fillMaxSize()) {
                val gestureDensity = androidx.compose.ui.platform.LocalDensity.current.density
                // Unified Compact Top Bar (swipe down to collapse)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(gestureDensity) {
                            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking() },
                                onDragEnd = {
                                    val velY = runCatching { tracker.calculateVelocity().y }.getOrDefault(0f)
                                    val dir = GestureMath.resolveSwipeDirection(
                                        deltaPx = dragOffsetY,
                                        velocityPxPerSec = velY,
                                        density = gestureDensity,
                                        distanceThresholdDp = GestureMath.DISMISS_DISTANCE_DP,
                                        flickDistanceDp = GestureMath.DISMISS_FLICK_DISTANCE_DP
                                    )
                                    if (dir == 1) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.collapsePlayer()
                                    }
                                    dragOffsetY = 0f
                                },
                                onDragCancel = { dragOffsetY = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 2.dp)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                            .align(Alignment.CenterHorizontally)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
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

                        // Center: Audio | Video segmented toggle replaces redundant "NOW PLAYING" header
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Row(
                                modifier = Modifier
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

                    // Compact clickable quality / stats pill
                    state.currentDetails?.let { details ->
                        Box(
                            modifier = Modifier
                                .padding(bottom = 2.dp)
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(50))
                                .background(accentColor.copy(alpha = 0.14f))
                                .border(0.75.dp, accentColor.copy(alpha = 0.34f), RoundedCornerShape(50))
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
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = Color.White.copy(alpha = 0.94f),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Compact Mini-Header shown when the lower sheet is expanded
                AnimatedVisibility(
                    visible = isSheetExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.75.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                            .clickable { isSheetExpanded = false }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkBox(
                            model = artworkUrl,
                            contentDescription = track.title,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = YtmSubtext, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { vm.toggleLike(track) }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(if (isLiked) R.string.action_like_remove else R.string.action_like_add),
                                tint = if (isLiked) accentColor else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(role = Role.Button, onClick = vm::togglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Hero Artwork / Video & Primary Controls (smoothly hidden when sheet is expanded)
                AnimatedVisibility(
                    visible = !isSheetExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 10.dp))
                        val videoAspect by VideoSurfaceHost.aspectRatio.collectAsStateWithLifecycle()
                        val mediaShape = RoundedCornerShape(if (showVideoSurface) 18.dp else 26.dp)
                        val mediaModifier = if (showVideoSurface) {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = artworkSize)
                                .aspectRatio(videoAspect.coerceIn(0.8f, 2.2f))
                        } else {
                            Modifier.size(artworkSize)
                        }

                        // Swipeable Album Art / Video Surface
                        Box(
                            modifier = mediaModifier
                                .pointerInput(track.url) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            vm.toggleLike(track)
                                            showHeartBurst = true
                                        }
                                    )
                                }
                                .pointerInput(gestureDensity) {
                                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                                    var crossedSkip = false
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            artDragX = 0f
                                            crossedSkip = false
                                            tracker.resetTracking()
                                        },
                                        onDragCancel = {
                                            artDragX = 0f
                                            crossedSkip = false
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            tracker.addPosition(change.uptimeMillis, change.position)
                                            artDragX += dragAmount
                                            val thresholdPx = GestureMath.ART_SKIP_DISTANCE_DP * gestureDensity
                                            val nowCrossed = abs(artDragX) >= thresholdPx
                                            if (nowCrossed && !crossedSkip) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            crossedSkip = nowCrossed
                                        },
                                        onDragEnd = {
                                            val velX = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
                                            val dir = GestureMath.resolveSwipeDirection(
                                                deltaPx = artDragX,
                                                velocityPxPerSec = velX,
                                                density = gestureDensity,
                                                distanceThresholdDp = GestureMath.ART_SKIP_DISTANCE_DP,
                                                flickDistanceDp = GestureMath.ART_SKIP_FLICK_DISTANCE_DP
                                            )
                                            when (dir) {
                                                -1 -> {
                                                    if (!crossedSkip) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    vm.playNext()
                                                }
                                                1 -> {
                                                    if (!crossedSkip) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    vm.playPrevious()
                                                }
                                            }
                                            artDragX = 0f
                                            crossedSkip = false
                                        }
                                    )
                                }
                                .pointerInput(gestureDensity) {
                                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                                    detectVerticalDragGestures(
                                        onDragStart = { tracker.resetTracking() },
                                        onDragEnd = {
                                            val velY = runCatching { tracker.calculateVelocity().y }.getOrDefault(0f)
                                            val dir = GestureMath.resolveSwipeDirection(
                                                deltaPx = dragOffsetY,
                                                velocityPxPerSec = velY,
                                                density = gestureDensity,
                                                distanceThresholdDp = GestureMath.DISMISS_DISTANCE_DP,
                                                flickDistanceDp = GestureMath.DISMISS_FLICK_DISTANCE_DP
                                            )
                                            if (dir == 1) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                vm.collapsePlayer()
                                            }
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = { dragOffsetY = 0f },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            tracker.addPosition(change.uptimeMillis, change.position)
                                            if (dragAmount > 0f || dragOffsetY > 0f) {
                                                dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                            }
                                        }
                                    )
                                }
                                .graphicsLayer {
                                    val dampedX = GestureMath.rubberBandOffset(animatedArtX, 160f * gestureDensity)
                                    translationX = dampedX * 0.65f
                                    rotationZ = if (showVideoSurface) 0f else (dampedX / (160f * gestureDensity)) * 5.5f
                                    alpha = (1f - (abs(dampedX) / (340f * gestureDensity))).coerceIn(0.62f, 1f)
                                    val scale = if (showVideoSurface || state.isPlaying) 1f else 0.95f
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .shadow(
                                    elevation = if (state.settings.amoledTheme) 0.dp else 18.dp,
                                    shape = mediaShape,
                                    ambientColor = accentColor.copy(alpha = 0.55f),
                                    spotColor = accentColor.copy(alpha = 0.55f)
                                )
                                .clip(mediaShape)
                                .border(1.dp, accentColor.copy(alpha = 0.30f), mediaShape)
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
                                        modifier = Modifier.size(32.dp).align(Alignment.Center)
                                    )
                                }
                                // Fullscreen landscape video toggle button
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.68f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                        .clickable(role = Role.Button) { showFullscreenVideo = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = "Fullscreen video",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Crossfade(
                                    targetState = artworkUrl,
                                    animationSpec = tween(durationMillis = 320),
                                    label = "artworkCrossfade"
                                ) { url ->
                                    ArtworkBox(
                                        model = url,
                                        contentDescription = track.title,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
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
                                if (state.settings.playbackMode == PlaybackMode.VIDEO && state.currentDetails != null && !canPlayVideo) {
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

                            // Double-tap heart burst overlay
                            val heartScale by animateFloatAsState(
                                targetValue = if (showHeartBurst) 1.25f else 0.4f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                label = "heartBurstScale"
                            )
                            val heartAlpha by animateFloatAsState(
                                targetValue = if (showHeartBurst) 0.95f else 0f,
                                animationSpec = tween(durationMillis = if (showHeartBurst) 140 else 280),
                                label = "heartBurstAlpha"
                            )
                            if (heartAlpha > 0.01f) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isLiked) accentColor else Color.White,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .align(Alignment.Center)
                                        .graphicsLayer {
                                            scaleX = heartScale
                                            scaleY = heartScale
                                            alpha = heartAlpha
                                        }
                                )
                            }

                            if (abs(artDragX) > 40f) {
                                Box(
                                    modifier = Modifier
                                        .align(if (artDragX < 0) Alignment.CenterEnd else Alignment.CenterStart)
                                        .padding(12.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.74f))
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

                        // Title, Artist, Add to Playlist, Like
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable(role = Role.Button) {
                                        vm.openArtistForTrack(track)
                                    }
                                ) {
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = YtmSubtext,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = YtmSubtext.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onAddToPlaylist(track) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = "Add to playlist",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.toggleLike(track)
                                },
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = stringResource(
                                        if (isLiked) R.string.action_like_remove else R.string.action_like_add
                                    ),
                                    tint = if (isLiked) accentColor else Color.White,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Icon-backed Quick Action Strip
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
                                icon = Icons.Rounded.Speed,
                                highlighted = abs(state.playbackSpeed - 1.0f) >= 0.01f,
                                accentColor = accentColor,
                                onClick = { showSpeedDialog = true }
                            )
                            ActionPill(
                                text = if (state.audioFxSettings.enabled) state.audioFxSettings.preset.label else "EQ",
                                icon = Icons.Rounded.GraphicEq,
                                highlighted = state.audioFxSettings.enabled,
                                accentColor = accentColor,
                                onClick = onOpenEqualizer
                            )
                            ActionPill(
                                text = when {
                                    state.sleepTimerEndOfTrack -> "End"
                                    state.sleepTimerRemainingSec != null -> formatTime(state.sleepTimerRemainingSec * 1000L)
                                    else -> stringResource(R.string.player_timer)
                                },
                                icon = Icons.Rounded.Timer,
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
                                icon = if (isTrackDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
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
                            ActionPill(
                                text = "Float",
                                icon = Icons.Rounded.PictureInPictureAlt,
                                highlighted = state.settings.floatingLyricsEnabled,
                                accentColor = accentColor,
                                onClick = {
                                    val next = !state.settings.floatingLyricsEnabled
                                    if (next && !Settings.canDrawOverlays(context)) {
                                        Toast.makeText(context, "Allow 'Display over other apps' for Floating Lyrics", Toast.LENGTH_LONG).show()
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${context.packageName}")
                                                )
                                            )
                                        }
                                    } else {
                                        vm.setFloatingLyricsEnabled(next)
                                    }
                                }
                            )
                            state.currentDetails?.takeIf { it.viewCount > 0 }?.let { details ->
                                ActionPill(
                                    text = formatCount(details.viewCount),
                                    icon = Icons.Rounded.Visibility,
                                    highlighted = false,
                                    accentColor = accentColor,
                                    onClick = { selectedSection = 2 }
                                )
                            }
                        }

                        // Compact Rounded Error Banner
                        state.playerError?.let { err ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.42f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = err,
                                        color = Color.White.copy(alpha = 0.92f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = vm::retryCurrentTrack,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text(stringResource(R.string.player_retry), color = accentColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    if (state.queue.size > 1) {
                                        TextButton(
                                            onClick = vm::playNext,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text(stringResource(R.string.player_skip), color = Color.White, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        PlayerSeekSection(
                            trackUrl = track.url,
                            positionState = positionState,
                            accentColor = accentColor,
                            onSeekTo = vm::seekTo
                        )

                        // Refined Transport Row with active dots under Shuffle & Repeat
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = vm::toggleShuffle, modifier = Modifier.size(40.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = if (state.isShuffleEnabled) "Disable shuffle" else "Enable shuffle",
                                        tint = if (state.isShuffleEnabled) accentColor else YtmSubtext
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(if (state.isShuffleEnabled) accentColor else Color.Transparent)
                                )
                            }
                            GlassCircleBadge(size = 48.dp) {
                                IconButton(onClick = vm::playPrevious, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(28.dp))
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(playCorner + 4.dp))
                                    .background(accentColor.copy(alpha = if (state.isPlaying) 0.24f else 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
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
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = vm::cycleRepeatMode, modifier = Modifier.size(40.dp)) {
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
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(if (state.repeatMode != RepeatMode.OFF) accentColor else Color.Transparent)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                PlayerLowerSheet(
                    track = track,
                    state = state,
                    positionState = positionState,
                    selectedSection = selectedSection,
                    onSelectSection = { selectedSection = it },
                    isExpanded = isSheetExpanded,
                    onToggleExpanded = { isSheetExpanded = !isSheetExpanded },
                    accentColor = accentColor,
                    vm = vm,
                    onOpenEditLyrics = { showEditLyricsDialog = true },
                    onOpenStatsForNerds = { showStatsForNerds = true },
                    onRequestSaveQueue = { showSaveQueueDialog = true },
                    modifier = Modifier.weight(1f).heightIn(min = 140.dp)
                )
            }
        }
    }

    if (showFullscreenVideo) {
        FullscreenVideoOverlay(
            track = track,
            isPlaying = state.isPlaying,
            isBuffering = state.isBuffering,
            positionState = positionState,
            accentColor = accentColor,
            onTogglePlayPause = vm::togglePlayPause,
            onSeekBy = { delta ->
                val cur = positionState.value
                val target = (cur.positionMs + delta).coerceIn(0L, cur.durationMs.coerceAtLeast(0L))
                vm.seekTo(target)
            },
            onSeekTo = vm::seekTo,
            onDismiss = { showFullscreenVideo = false }
        )
    }

    if (showSaveQueueDialog) {
        SaveQueueAsPlaylistDialog(
            trackCount = state.queue.size,
            accentColor = accentColor,
            onSave = vm::saveQueueAsPlaylist,
            onDismiss = { showSaveQueueDialog = false }
        )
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
internal fun PlayerSeekSection(
    trackUrl: String,
    positionState: StateFlow<PlaybackPosition>,
    accentColor: Color,
    onSeekTo: (Long) -> Unit
) {
    val position by positionState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    LaunchedEffect(trackUrl) {
        isDragging = false
        dragFraction = 0f
        lastHapticBucket = -1
    }

    val liveFraction = if (position.durationMs > 0L) {
        (position.positionMs.toFloat() / position.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val bufferedFraction = if (position.durationMs > 0L) {
        (position.bufferedPositionMs.toFloat() / position.durationMs.toFloat()).coerceIn(liveFraction, 1f)
    } else 0f
    val sliderValue = if (isDragging) dragFraction else liveFraction
    val displayedPositionMs = if (isDragging) {
        (dragFraction * position.durationMs).toLong()
    } else position.positionMs

    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = accentColor,
        inactiveTrackColor = Color.White.copy(alpha = 0.20f)
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = sliderValue,
            onValueChange = {
                isDragging = true
                dragFraction = it
                val bucket = (it * 10f).toInt()
                if (bucket != lastHapticBucket) {
                    lastHapticBucket = bucket
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onValueChangeFinished = {
                if (isDragging && position.durationMs > 0L) {
                    onSeekTo((dragFraction * position.durationMs).toLong())
                }
                isDragging = false
                lastHapticBucket = -1
            },
            colors = sliderColors,
            modifier = Modifier.fillMaxWidth().height(26.dp),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(if (isDragging) 16.dp else 13.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            },
            track = {
                Canvas(modifier = Modifier.fillMaxWidth().height(4.dp)) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    // Unbuffered background track
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner
                    )
                    // Buffered range bar
                    if (bufferedFraction > 0f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.34f),
                            topLeft = Offset.Zero,
                            size = Size(size.width * bufferedFraction, size.height),
                            cornerRadius = corner
                        )
                    }
                    // Active playback bar
                    if (sliderValue > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset.Zero,
                            size = Size(size.width * sliderValue, size.height),
                            cornerRadius = corner
                        )
                    }
                }
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth().offset(y = (-2).dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                formatTime(displayedPositionMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = YtmSubtext
            )
            Text(
                formatTime(position.durationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = YtmSubtext
            )
        }
    }
}

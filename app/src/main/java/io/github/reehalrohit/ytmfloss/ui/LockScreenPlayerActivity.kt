package io.github.reehalrohit.ytmfloss.ui

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.common.util.concurrent.ListenableFuture
import io.github.reehalrohit.ytmfloss.MainActivity
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.LibraryStore
import io.github.reehalrohit.ytmfloss.data.LyricsExtrasStore
import io.github.reehalrohit.ytmfloss.data.LyricsRepository
import io.github.reehalrohit.ytmfloss.data.LyricsResult
import io.github.reehalrohit.ytmfloss.data.LyricsRomanizer
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.player.MusicPlaybackService
import io.github.reehalrohit.ytmfloss.player.PlaybackStore
import io.github.reehalrohit.ytmfloss.player.RepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen lock-screen music & live-lyrics player (opt-in via Settings -> Lock Screen Player).
 * Displays over the lock screen while music is actively playing, letting users control playback,
 * like tracks, toggle Shuffle/Repeat, and read synced lyrics without unlocking.
 */
class LockScreenPlayerActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val controllerFlow = MutableStateFlow<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        configureShowOnLockScreen()

        val token = SessionToken(this, ComponentName(this, MusicPlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener(
                {
                    val controller = runCatching { future.get() }.getOrNull()
                    mediaController = controller
                    controllerFlow.value = controller
                },
                ContextCompat.getMainExecutor(this)
            )
        }

        val settingsStore = SettingsStore.getInstance(this)
        val libraryStore = LibraryStore(this)
        val initialSettings = settingsStore.settings.value
        applyAppTheme(
            preset = initialSettings.effectiveThemePreset(),
            amoledOverlay = initialSettings.amoledTheme,
            customAccentHex = initialSettings.customAccentHex
        )

        setContent {
            val settings by settingsStore.settings.collectAsStateWithLifecycle()
            MaterialTheme(
                colorScheme = activeColorScheme(),
                typography = rememberAppTypography(settings.fontFamily)
            ) {
                val snap by PlaybackStore.state.collectAsStateWithLifecycle()
                val controller by controllerFlow.collectAsStateWithLifecycle()
                val likedTracks by libraryStore.likedTracksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val likedUrls = remember(likedTracks) { likedTracks.map { it.url }.toSet() }

                LaunchedEffect(settings.themePreset, settings.amoledTheme, settings.customAccentHex) {
                    applyAppTheme(
                        preset = settings.effectiveThemePreset(),
                        amoledOverlay = settings.amoledTheme,
                        customAccentHex = settings.customAccentHex
                    )
                }

                // Close cleanly if playback stops completely and there is no active track
                LaunchedEffect(snap.currentTrack) {
                    if (snap.currentTrack == null) finish()
                }

                LockScreenPlayerContent(
                    mediaController = controller,
                    isLiked = snap.currentTrack?.url?.let { it in likedUrls } == true,
                    automixEnabled = settings.automixEnabled,
                    dynamicColors = settings.dynamicColors,
                    amoled = settings.amoledTheme,
                    romanizeLyrics = settings.romanizeLyrics,
                    onTogglePlayPause = {
                        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    onPrevious = { sendCmd(PlaybackStore.CMD_PLAY_PREVIOUS) },
                    onNext = { sendCmd(PlaybackStore.CMD_PLAY_NEXT) },
                    onSeekTo = { ms ->
                        val clamped = ms.coerceAtLeast(0L)
                        mediaController?.let {
                            it.seekTo(clamped)
                            val dur = it.duration.takeIf { d -> d > 0L } ?: PlaybackStore.position.value.durationMs
                            val buf = it.bufferedPosition.coerceAtLeast(0L)
                            PlaybackStore.updatePosition(clamped, dur, buf)
                        }
                    },
                    onToggleLike = { sendCmd(PlaybackStore.CMD_TOGGLE_LIKE) },
                    onToggleShuffle = { sendCmd(PlaybackStore.CMD_TOGGLE_SHUFFLE) },
                    onCycleRepeat = { sendCmd(PlaybackStore.CMD_CYCLE_REPEAT) },
                    onOpenApp = {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            if (km?.isKeyguardLocked == true) {
                                km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                                    override fun onDismissSucceeded() {
                                        startActivity(openIntent)
                                        finish()
                                    }
                                })
                                return@LockScreenPlayerContent
                            }
                        }
                        startActivity(openIntent)
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    private fun configureShowOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun sendCmd(action: String) {
        mediaController?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), Bundle.EMPTY)
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        controllerFlow.value = null
        super.onDestroy()
    }
}

@Composable
private fun LockScreenPlayerContent(
    mediaController: MediaController?,
    isLiked: Boolean,
    automixEnabled: Boolean,
    dynamicColors: Boolean,
    amoled: Boolean,
    romanizeLyrics: Boolean,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val snap by PlaybackStore.state.collectAsStateWithLifecycle()
    val position by PlaybackStore.position.collectAsStateWithLifecycle()
    val track = snap.currentTrack ?: return

    // Poll MediaController directly so lyrics & seek stay rock-solid even when MainActivity is paused.
    LaunchedEffect(mediaController, snap.isPlaying, track.url) {
        val mc = mediaController ?: return@LaunchedEffect
        while (true) {
            val dur = mc.duration.takeIf { it > 0L } ?: PlaybackStore.position.value.durationMs
            val pos = mc.currentPosition.coerceAtLeast(0L)
            val buf = mc.bufferedPosition.coerceAtLeast(0L)
            PlaybackStore.updatePosition(pos, dur, buf)
            if (!snap.isPlaying) break
            delay(120L)
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(2_000L)
        }
    }
    val timeText = remember(nowMs) { SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(nowMs)) }
    val dateText = remember(nowMs) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs)) }

    val artworkUrl = snap.currentDetails?.thumbnailUrl ?: track.thumbnailUrl
    val targetAccent = rememberArtworkAccentColor(artworkUrl = artworkUrl, enabled = dynamicColors, fallback = YtmAccent)
    val accentColor by animateColorAsState(targetValue = targetAccent, label = "lockAccent")
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val playCorner by animateDpAsState(targetValue = if (snap.isPlaying) 22.dp else 36.dp, label = "lockPlayCorner")

    var lyrics by remember(track.url) { mutableStateOf(LyricsResult()) }
    var lyricsLoading by remember(track.url) { mutableStateOf(true) }
    var lyricsOffsetMs by remember(track.url) { mutableLongStateOf(0L) }
    var showMismatchedAnyway by remember(track.url) { mutableStateOf(false) }
    var lyricsExpanded by remember(track.url) { mutableStateOf(false) }

    LaunchedEffect(track.url) {
        lyricsLoading = true
        val extras = LyricsExtrasStore.getInstance(context)
        lyricsOffsetMs = withContext(Dispatchers.IO) { extras.getOffsetMs(track.url) }
        val loaded = withContext(Dispatchers.IO) {
            val custom = extras.getCustomLyrics(track.url)
            if (custom != null && !custom.isEmpty) return@withContext custom

            val offlineRaw = runCatching {
                DownloadManager.getInstance(context).readOfflineLyrics(track.url)
            }.getOrNull()
            val offlineParsed = offlineRaw?.takeIf { it.isNotBlank() }?.let { raw ->
                val synced = LyricsRepository.parseLrc(raw)
                if (synced.isNotEmpty()) LyricsResult(syncedLines = synced, source = "Offline")
                else LyricsResult(plainLyrics = raw.trim(), source = "Offline")
            }
            if (offlineParsed != null && offlineParsed.syncedLines.isNotEmpty()) {
                return@withContext offlineParsed
            }

            val remote = runCatching {
                LyricsRepository().fetchLyrics(track.title, track.artist)
            }.getOrDefault(LyricsResult())
            if (!remote.isEmpty) return@withContext remote

            offlineParsed ?: LyricsResult()
        }
        lyrics = loaded
        lyricsLoading = false
    }

    val updateOffset: (Long) -> Unit = { newOffset ->
        val clamped = LockScreenLyricsSync.clampOffset(newOffset)
        lyricsOffsetMs = clamped
        LyricsExtrasStore.getInstance(context).setOffsetMs(track.url, clamped)
    }

    val effectiveDurationMs = if (position.durationMs > 0L) {
        position.durationMs
    } else {
        (snap.currentDetails?.durationSeconds ?: 0L) * 1000L
    }
    val effectivePosMs = LockScreenLyricsSync.effectivePositionMs(position.positionMs, lyricsOffsetMs)
    val isMismatched = !showMismatchedAnyway &&
        LockScreenLyricsSync.isLikelyMismatched(lyrics.syncedLines, effectiveDurationMs, track.title)
    val isOutro = !isMismatched &&
        LockScreenLyricsSync.isPastFinalLyric(lyrics.syncedLines, effectivePosMs)
    val activeLyricIdx = remember(lyrics.syncedLines, effectivePosMs) {
        findActiveLyricIndex(lyrics.syncedLines, effectivePosMs, lookaheadMs = 200L)
    }

    val likeScale by animateFloatAsState(
        targetValue = if (isLiked) 1.18f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "lockLikeScale"
    )
    val likeTint by animateColorAsState(
        targetValue = if (isLiked) accentColor else Color.White.copy(alpha = 0.8f),
        label = "lockLikeTint"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (amoled) Color.Black else YtmBg)
    ) {
        if (!amoled) {
            AsyncImage(
                model = remember(artworkUrl) {
                    artworkUrl?.let { ImageRequest.Builder(context).data(it).size(180).crossfade(true).build() }
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (supportsNativeBlur) Modifier.blur(46.dp) else Modifier)
                    .alpha(if (supportsNativeBlur) 0.42f else 0.16f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.58f),
                            0.45f to YtmBg.copy(alpha = 0.62f),
                            1f to Color.Black.copy(alpha = 0.92f)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (lyricsExpanded) Arrangement.Top else Arrangement.SpaceBetween
        ) {
            // Top bar: Open App pill + optional clock + Close button
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onOpenApp() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.LockOpen, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("Open App", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (lyricsExpanded) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White.copy(alpha = 0.88f),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.8f))
                    }
                }
                AnimatedVisibility(visible = !lyricsExpanded) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = timeText,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (lyricsExpanded) {
                Spacer(Modifier.height(10.dp))
                // Compact mini-header when full synced lyrics are expanded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                        .clickable { lyricsExpanded = false }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ArtworkBox(
                        model = artworkUrl,
                        contentDescription = track.title,
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Collapse lyrics",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp).size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                LockScreenExpandedLyrics(
                    lyrics = lyrics,
                    activeIndex = activeLyricIdx,
                    isOutro = isOutro,
                    offsetMs = lyricsOffsetMs,
                    romanizeLyrics = romanizeLyrics,
                    accentColor = accentColor,
                    onSeekTo = onSeekTo,
                    onAdjustOffset = updateOffset,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
                Spacer(Modifier.height(10.dp))
            } else {
                // Center: Glowing album art + metadata + 3-line animated lyrics preview
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    val artShape = RoundedCornerShape(28.dp)
                    ArtworkBox(
                        model = artworkUrl,
                        contentDescription = track.title,
                        modifier = Modifier
                            .size(220.dp)
                            .shadow(
                                elevation = if (amoled) 0.dp else 24.dp,
                                shape = artShape,
                                ambientColor = accentColor.copy(alpha = 0.58f),
                                spotColor = accentColor.copy(alpha = 0.58f)
                            )
                            .clip(artShape)
                            .border(1.dp, accentColor.copy(alpha = 0.34f), artShape)
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        snap.currentDetails?.let { d ->
                            Surface(
                                color = accentColor.copy(alpha = 0.20f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.40f))
                            ) {
                                Text(
                                    "${d.audioBitrateKbps} kbps • ${d.audioFormat}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (automixEnabled) {
                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = accentColor, modifier = Modifier.size(12.dp))
                                    Text("Automix", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))

                    LockScreenLyricsPreview(
                        lyrics = lyrics,
                        isLoading = lyricsLoading,
                        isMismatched = isMismatched,
                        isOutro = isOutro,
                        activeIndex = activeLyricIdx,
                        offsetMs = lyricsOffsetMs,
                        romanizeLyrics = romanizeLyrics,
                        accentColor = accentColor,
                        onExpand = { lyricsExpanded = true },
                        onShowMismatchedAnyway = { showMismatchedAnyway = true }
                    )
                }
            }

            // Bottom: Seek + Transport + Animated Like
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PlayerSeekSection(
                    trackUrl = track.url,
                    positionState = PlaybackStore.position,
                    accentColor = accentColor,
                    onSeekTo = onSeekTo
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            "Shuffle",
                            tint = if (snap.isShuffleEnabled) accentColor else Color.White.copy(alpha = 0.65f)
                        )
                    }
                    GlassCircleBadge(size = 50.dp) {
                        IconButton(onClick = onPrevious, modifier = Modifier.size(50.dp)) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(RoundedCornerShape(playCorner + 4.dp))
                            .background(accentColor.copy(alpha = if (snap.isPlaying) 0.28f else 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(playCorner))
                                .background(Color.White)
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            if (snap.isBuffering) {
                                CircularProgressIndicator(Modifier.size(26.dp), color = Color.Black, strokeWidth = 3.dp)
                            } else {
                                Icon(
                                    imageVector = if (snap.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (snap.isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }
                    GlassCircleBadge(size = 50.dp) {
                        IconButton(onClick = onNext, modifier = Modifier.size(50.dp)) {
                            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            if (snap.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            "Repeat",
                            tint = if (snap.repeatMode != RepeatMode.OFF) accentColor else Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = likeTint,
                        modifier = Modifier.size(26.dp).scale(likeScale)
                    )
                }
            }
        }
    }
}

@Composable
private fun LockScreenLyricsPreview(
    lyrics: LyricsResult,
    isLoading: Boolean,
    isMismatched: Boolean,
    isOutro: Boolean,
    activeIndex: Int,
    offsetMs: Long,
    romanizeLyrics: Boolean,
    accentColor: Color,
    onExpand: () -> Unit,
    onShowMismatchedAnyway: () -> Unit
) {
    val lines = lyrics.syncedLines
    val hasSynced = lines.isNotEmpty()
    val hasPlain = !lyrics.plainLyrics.isNullOrBlank()
    val canExpand = !isMismatched && (hasSynced || hasPlain)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = if (canExpand) 0.06f else 0.03f))
            .border(0.5.dp, Color.White.copy(alpha = if (canExpand) 0.12f else 0.06f), RoundedCornerShape(18.dp))
            .then(if (canExpand) Modifier.clickable(onClick = onExpand) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when {
            isLoading -> {
                Text(
                    text = "Loading lyrics…",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center
                )
            }
            isMismatched -> {
                Text(
                    text = "Synced lyrics unavailable for full album / long mix",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onShowMismatchedAnyway)
                ) {
                    Text(
                        text = "Show anyway",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.90f),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
            hasSynced -> {
                val prevText = when {
                    isOutro -> lines.lastOrNull()?.text.orEmpty()
                    activeIndex > 0 -> lines[activeIndex - 1].text
                    else -> ""
                }
                val activeText = when {
                    isOutro -> "♪ Instrumental outro"
                    activeIndex >= 0 -> lines[activeIndex].text
                    else -> "♪"
                }
                val nextText = when {
                    isOutro -> ""
                    activeIndex + 1 in lines.indices -> lines[activeIndex + 1].text
                    else -> ""
                }

                Text(
                    text = prevText.ifBlank { " " },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = if (prevText.isNotBlank()) 0.42f else 0f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(3.dp))
                AnimatedContent(
                    targetState = activeText,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 3 }) togetherWith
                            (fadeOut() + slideOutVertically { -it / 3 })
                    },
                    label = "lockActiveLyric"
                ) { line ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isOutro) accentColor.copy(alpha = 0.92f) else Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        if (romanizeLyrics && !isOutro && line != "♪" && LyricsRomanizer.hasNonLatinScript(line)) {
                            val roman = remember(line) { LyricsRomanizer.romanize(line) }
                            if (roman.isNotBlank() && roman != line) {
                                Text(
                                    text = roman,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = nextText.ifBlank { " " },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = if (nextText.isNotBlank()) 0.46f else 0f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (offsetMs != 0L) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Sync ${LockScreenLyricsSync.formatOffset(offsetMs)} • Tap for full lyrics",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor.copy(alpha = 0.78f),
                        fontSize = 10.sp
                    )
                }
            }
            hasPlain -> {
                val preview = lyrics.plainLyrics.orEmpty()
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(2)
                    .joinToString("\n")
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            else -> {
                Text(
                    text = "No lyrics found",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.48f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun LockScreenExpandedLyrics(
    lyrics: LyricsResult,
    activeIndex: Int,
    isOutro: Boolean,
    offsetMs: Long,
    romanizeLyrics: Boolean,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = lyrics.syncedLines
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (lines.isNotEmpty()) {
            val listState = rememberLazyListState()
            LaunchedEffect(activeIndex) {
                if (activeIndex >= 0 && activeIndex < lines.size) {
                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap any line to seek",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f)
                )
                if (lyrics.source.isNotBlank()) {
                    Text(
                        text = lyrics.source,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor.copy(alpha = 0.85f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 18.dp)
            ) {
                itemsIndexed(lines) { index, line ->
                    val isActive = !isOutro && index == activeIndex
                    val isPast = isOutro || index < activeIndex
                    val targetAlpha = when {
                        isActive -> 1f
                        isPast -> 0.45f
                        else -> 0.58f
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSeekTo((line.timeMs - offsetMs).coerceAtLeast(0L))
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = line.text,
                            style = if (isActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = (if (isActive) Color.White else Color.White.copy(alpha = targetAlpha)),
                            textAlign = TextAlign.Center
                        )
                        if (romanizeLyrics && LyricsRomanizer.hasNonLatinScript(line.text)) {
                            val roman = remember(line.text) { LyricsRomanizer.romanize(line.text) }
                            if (roman.isNotBlank() && roman != line.text) {
                                Text(
                                    text = roman,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) accentColor.copy(alpha = 0.90f) else Color.White.copy(alpha = targetAlpha * 0.72f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                if (isOutro) {
                    item {
                        Text(
                            text = "♪ Instrumental outro",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor.copy(alpha = 0.9f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            LockScreenOffsetControls(
                offsetMs = offsetMs,
                accentColor = accentColor,
                onAdjustOffset = onAdjustOffset
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = lyrics.plainLyrics.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    lineHeight = 24.sp
                )
            }
        }
    }
}

@Composable
private fun LockScreenOffsetControls(
    offsetMs: Long,
    accentColor: Color,
    onAdjustOffset: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onAdjustOffset(offsetMs - 500L) }
        ) {
            Text(
                text = "−0.5s",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            color = if (offsetMs != 0L) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(0.75.dp, if (offsetMs != 0L) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)),
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onAdjustOffset(0L) }
        ) {
            Text(
                text = "Sync ${LockScreenLyricsSync.formatOffset(offsetMs)}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            color = Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onAdjustOffset(offsetMs + 500L) }
        ) {
            Text(
                text = "+0.5s",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

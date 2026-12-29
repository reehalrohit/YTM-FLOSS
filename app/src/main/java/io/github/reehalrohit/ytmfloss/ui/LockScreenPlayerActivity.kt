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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import io.github.reehalrohit.ytmfloss.data.LibraryStore
import io.github.reehalrohit.ytmfloss.data.LyricsExtrasStore
import io.github.reehalrohit.ytmfloss.data.LyricsRepository
import io.github.reehalrohit.ytmfloss.data.LyricsResult
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.player.MusicPlaybackService
import io.github.reehalrohit.ytmfloss.player.PlaybackStore
import io.github.reehalrohit.ytmfloss.player.RepeatMode
import kotlinx.coroutines.delay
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureShowOnLockScreen()

        val token = SessionToken(this, ComponentName(this, MusicPlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener(
                { mediaController = runCatching { future.get() }.getOrNull() },
                ContextCompat.getMainExecutor(this)
            )
        }

        val settingsStore = SettingsStore.getInstance(this)
        val libraryStore = LibraryStore(this)
        applyAppTheme(settingsStore.settings.value.effectiveThemePreset())

        setContent {
            MaterialTheme(colorScheme = activeColorScheme()) {
                val snap by PlaybackStore.state.collectAsStateWithLifecycle()
                val settings by settingsStore.settings.collectAsStateWithLifecycle()
                val likedTracks by libraryStore.likedTracksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val likedUrls = remember(likedTracks) { likedTracks.map { it.url }.toSet() }

                LaunchedEffect(settings.themePreset, settings.amoledTheme) {
                    applyAppTheme(settings.effectiveThemePreset())
                }

                // Close cleanly if playback stops completely and there is no active track
                LaunchedEffect(snap.currentTrack) {
                    if (snap.currentTrack == null) finish()
                }

                LockScreenPlayerContent(
                    isLiked = snap.currentTrack?.url?.let { it in likedUrls } == true,
                    automixEnabled = settings.automixEnabled,
                    dynamicColors = settings.dynamicColors,
                    amoled = settings.amoledTheme,
                    onTogglePlayPause = {
                        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    onPrevious = { sendCmd(PlaybackStore.CMD_PLAY_PREVIOUS) },
                    onNext = { sendCmd(PlaybackStore.CMD_PLAY_NEXT) },
                    onSeekTo = { ms -> mediaController?.seekTo(ms) },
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
        super.onDestroy()
    }
}

@Composable
private fun LockScreenPlayerContent(
    isLiked: Boolean,
    automixEnabled: Boolean,
    dynamicColors: Boolean,
    amoled: Boolean,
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

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val timeText = remember(nowMs) { SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(nowMs)) }
    val dateText = remember(nowMs) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs)) }

    val artworkUrl = snap.currentDetails?.thumbnailUrl ?: track.thumbnailUrl
    val targetAccent = rememberArtworkAccentColor(artworkUrl = artworkUrl, enabled = dynamicColors, fallback = YtmAccent)
    val accentColor by animateColorAsState(targetValue = targetAccent, label = "lockAccent")
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val playCorner by animateDpAsState(targetValue = if (snap.isPlaying) 22.dp else 36.dp, label = "lockPlayCorner")

    // Live synced lyrics preview for the current track
    var lyrics by remember(track.url) { mutableStateOf(LyricsResult()) }
    LaunchedEffect(track.url) {
        val extras = LyricsExtrasStore.getInstance(context)
        val custom = extras.getCustomLyrics(track.url)
        lyrics = if (custom != null && !custom.isEmpty) {
            custom
        } else {
            runCatching { LyricsRepository().fetchLyrics(track.title, track.artist) }.getOrDefault(LyricsResult())
        }
    }

    val activeLyricIdx = remember(lyrics.syncedLines, position.positionMs) {
        val lines = lyrics.syncedLines
        if (lines.isEmpty()) -1
        else lines.indexOfLast { it.timeMs <= position.positionMs + 250L }
    }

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
                .padding(horizontal = 26.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top: Clock + Date + Close pill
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
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.8f))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = timeText,
                    fontSize = 54.sp,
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

            // Center: Glowing album art + metadata + live lyric line
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                val artShape = RoundedCornerShape(28.dp)
                ArtworkBox(
                    model = artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier
                        .size(236.dp)
                        .shadow(
                            elevation = if (amoled) 0.dp else 24.dp,
                            shape = artShape,
                            ambientColor = accentColor.copy(alpha = 0.58f),
                            spotColor = accentColor.copy(alpha = 0.58f)
                        )
                        .clip(artShape)
                        .border(1.dp, accentColor.copy(alpha = 0.34f), artShape)
                )
                Spacer(Modifier.height(20.dp))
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
                Spacer(Modifier.height(16.dp))

                // Live synced lyric line preview
                Box(modifier = Modifier.fillMaxWidth().height(54.dp), contentAlignment = Alignment.Center) {
                    val activeText = when {
                        lyrics.syncedLines.isNotEmpty() && activeLyricIdx >= 0 -> lyrics.syncedLines[activeLyricIdx].text
                        lyrics.syncedLines.isNotEmpty() -> lyrics.syncedLines.first().text
                        else -> ""
                    }
                    AnimatedContent(
                        targetState = activeText,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "lockLyric"
                    ) { line ->
                        if (line.isNotBlank()) {
                            Text(
                                text = line,
                                color = Color.White.copy(alpha = 0.92f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Bottom: Seek + Transport + Like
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
                Spacer(Modifier.height(6.dp))
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = if (isLiked) accentColor else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

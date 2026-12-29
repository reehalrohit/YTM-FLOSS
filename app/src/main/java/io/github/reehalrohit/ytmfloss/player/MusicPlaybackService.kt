package io.github.reehalrohit.ytmfloss.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import android.view.TextureView
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import io.github.reehalrohit.ytmfloss.MainActivity
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.AudioCacheProvider
import io.github.reehalrohit.ytmfloss.data.AudioFxController
import io.github.reehalrohit.ytmfloss.data.AudioFxStore
import io.github.reehalrohit.ytmfloss.data.AudioQuality
import io.github.reehalrohit.ytmfloss.data.AudioStreamCandidate
import io.github.reehalrohit.ytmfloss.data.ContentFilter
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.InnerTubeStreamFallback
import io.github.reehalrohit.ytmfloss.data.LibraryStore
import io.github.reehalrohit.ytmfloss.data.LocalAudioScanner
import io.github.reehalrohit.ytmfloss.data.MultiSourceResolver
import io.github.reehalrohit.ytmfloss.data.OkHttpDownloader
import io.github.reehalrohit.ytmfloss.data.PlaybackMode
import io.github.reehalrohit.ytmfloss.data.QueuePersistenceStore
import io.github.reehalrohit.ytmfloss.data.ResolvedPlayback
import io.github.reehalrohit.ytmfloss.data.ScrobbleManager
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.data.SkipSegment
import io.github.reehalrohit.ytmfloss.data.SponsorBlockClient
import io.github.reehalrohit.ytmfloss.data.TrackDetails
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.data.YtAccountStore
import io.github.reehalrohit.ytmfloss.data.YtMusicRepository
import io.github.reehalrohit.ytmfloss.ui.LockScreenPlayerActivity
import io.github.reehalrohit.ytmfloss.widget.MusicWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository by lazy { YtMusicRepository() }
    private val libraryStore by lazy { LibraryStore(this) }
    private val settingsStore by lazy { SettingsStore.getInstance(this) }
    private val downloadManager by lazy { DownloadManager.getInstance(this) }
    private val queuePersistenceStore by lazy { QueuePersistenceStore.getInstance(this) }
    private val scrobbleManager by lazy { ScrobbleManager.getInstance(this) }
    private val audioFxStore by lazy { AudioFxStore.getInstance(this) }
    private val audioFxController = AudioFxController()
    private var btInitialized: Boolean = false
    private val btDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (!btInitialized) {
                btInitialized = true
                return
            }
            if (!settingsStore.settings.value.resumeOnBluetooth) return
            val hasBt = addedDevices.any { info ->
                info.isSink && (
                    info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                    )
            }
            if (!hasBt) return
            val player = exoPlayer ?: return
            if (!player.isPlaying && player.mediaItemCount > 0 && PlaybackStore.state.value.currentTrack != null) {
                player.play()
            }
        }
    }

    private fun currentAudioQuality(): AudioQuality =
        settingsStore.settings.value.effectiveAudioQuality(downloadManager.isOnUnmeteredNetwork())

    private fun persistCurrentQueue(positionMs: Long = exoPlayer?.currentPosition ?: PlaybackStore.position.value.positionMs) {
        val snapshot = PlaybackStore.state.value
        if (snapshot.queue.isNotEmpty()) {
            queuePersistenceStore.save(snapshot.queue, snapshot.currentIndex, positionMs)
        }
    }

    private var mediaSession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var standbyPlayer: ExoPlayer? = null
    private var sharedAudioAttributes: AudioAttributes? = null
    private var sharedDataSourceFactory: DefaultDataSource.Factory? = null
    private var currentSourceLabel: String = "Idle"

    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sponsorBlockFetchJob: Job? = null
    private var sponsorBlockMonitorJob: Job? = null
    private var monitorJob: Job? = null
    private var crossfadeJob: Job? = null
    private var crossfadeAttemptedForUrl: String? = null

    private var activeSkipSegments: List<SkipSegment> = emptyList()
    private val skippedSegmentStarts = mutableSetOf<Long>()

    private fun resetSponsorBlock() {
        sponsorBlockFetchJob?.cancel()
        sponsorBlockMonitorJob?.cancel()
        activeSkipSegments = emptyList()
        skippedSegmentStarts.clear()
    }

    private fun scheduleSponsorBlockFetch(trackUrl: String) {
        resetSponsorBlock()
        if (!settingsStore.settings.value.sponsorBlockEnabled) return
        if (LocalAudioScanner.isLocalContentUri(trackUrl)) return
        val videoId = YtAccountStore.extractVideoIdFromUrl(trackUrl) ?: return
        sponsorBlockFetchJob = serviceScope.launch {
            val segments = SponsorBlockClient.fetchMusicOfftopicSegments(videoId)
            if (activeAttemptTrackUrl == trackUrl && segments.isNotEmpty()) {
                activeSkipSegments = segments
                if (exoPlayer?.isPlaying == true) startSponsorBlockMonitor()
            }
        }
    }

    private fun startSponsorBlockMonitor() {
        sponsorBlockMonitorJob?.cancel()
        if (!settingsStore.settings.value.sponsorBlockEnabled || activeSkipSegments.isEmpty()) return
        sponsorBlockMonitorJob = serviceScope.launch {
            while (true) {
                val player = exoPlayer
                if (player != null && player.isPlaying && settingsStore.settings.value.sponsorBlockEnabled) {
                    val seg = SponsorBlockClient.findSegmentToSkip(
                        segments = activeSkipSegments,
                        positionMs = player.currentPosition,
                        skippedStarts = skippedSegmentStarts
                    )
                    if (seg != null) {
                        skippedSegmentStarts.add(seg.startMs)
                        player.seekTo(seg.endMs)
                    }
                }
                delay(500L)
            }
        }
    }

    private fun updatePipelineStats(sourceOverride: String? = null) {
        if (sourceOverride != null) currentSourceLabel = sourceOverride
        val player = exoPlayer
        val fmt = player?.audioFormat
        val details = PlaybackStore.state.value.currentDetails
        val bufferedMs = if (player != null) {
            (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
        } else 0L
        val bitrateKbps = when {
            fmt != null && fmt.bitrate > 0 -> fmt.bitrate / 1000
            details != null && details.audioBitrateKbps > 0 -> details.audioBitrateKbps
            else -> 0
        }
        PlaybackStore.update { state ->
            state.copy(
                pipelineStats = AudioPipelineStats(
                    sourceType = currentSourceLabel,
                    codec = fmt?.codecs?.takeIf { it.isNotBlank() } ?: "—",
                    mimeType = fmt?.sampleMimeType?.takeIf { it.isNotBlank() } ?: "—",
                    bitrateKbps = bitrateKbps,
                    sampleRateHz = fmt?.sampleRate?.takeIf { it > 0 } ?: 0,
                    channelCount = fmt?.channelCount?.takeIf { it > 0 } ?: 0,
                    audioFormatLabel = details?.audioFormat?.takeIf { it.isNotBlank() } ?: "—",
                    bufferedMs = bufferedMs,
                    qualityProfile = currentAudioQuality().label,
                    crossfadeSeconds = settingsStore.settings.value.crossfadeSeconds
                )
            )
        }
    }

    private fun buildExoPlayer(handleAudioFocus: Boolean): ExoPlayer {
        val attrs = sharedAudioAttributes ?: AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 45_000, 600, 1_800)
            .setBackBuffer(10_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val builder = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, handleAudioFocus)
            .setHandleAudioBecomingNoisy(handleAudioFocus)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
        sharedDataSourceFactory?.let { builder.setMediaSourceFactory(DefaultMediaSourceFactory(it)) }
        return builder.build().apply {
            skipSilenceEnabled = settingsStore.settings.value.skipSilence
            applyAudioOffload(this, settingsStore.settings.value.audioOffloadEnabled)
        }
    }

    private fun applyAudioOffload(player: ExoPlayer, enabled: Boolean) {
        val offloadPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(
                if (enabled) TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                else TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
            )
            .setIsGaplessSupportRequired(false)
            .setIsSpeedChangeSupportRequired(false)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(offloadPrefs)
            .build()
    }

    private fun applySpeedAndPitch(player: ExoPlayer) {
        val s = PlaybackStore.state.value
        player.setPlaybackParameters(
            PlaybackParameters(
                s.playbackSpeed.coerceIn(0.5f, 2.0f),
                s.playbackPitch.coerceIn(0.5f, 1.5f)
            )
        )
    }

    private fun getOrCreateStandbyPlayer(): ExoPlayer {
        return standbyPlayer ?: buildExoPlayer(handleAudioFocus = false).also { standbyPlayer = it }
    }

    private fun cancelCrossfade() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        exoPlayer?.volume = 1f
        standbyPlayer?.let { sp ->
            sp.pause()
            sp.stop()
            sp.clearMediaItems()
            sp.volume = 0f
        }
    }

    private fun wrapForwardingPlayer(player: ExoPlayer): ForwardingPlayer = object : ForwardingPlayer(player) {
        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands().buildUpon()
                .addAll(
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                )
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean = when (command) {
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                PlaybackStore.hasNext(settingsStore.settings.value.autoplayRelated)
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> PlaybackStore.hasPrevious()
            else -> super.isCommandAvailable(command)
        }

        override fun hasNextMediaItem(): Boolean =
            PlaybackStore.hasNext(settingsStore.settings.value.autoplayRelated)

        override fun hasPreviousMediaItem(): Boolean = PlaybackStore.hasPrevious()

        override fun seekToNext() = playNext(autoAdvance = false)

        override fun seekToNextMediaItem() = playNext(autoAdvance = false)

        override fun seekToPrevious() = playPrevious()

        override fun seekToPreviousMediaItem() = playPrevious()
    }

    private fun startPlaybackMonitor() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (true) {
                val player = exoPlayer
                val snap = PlaybackStore.state.value
                val track = snap.currentTrack
                if (player != null && player.isPlaying && track != null) {
                    val pos = player.currentPosition
                    val dur = player.duration.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
                    updatePipelineStats()
                    scrobbleManager.onPlaybackProgress(track, pos, dur)

                    val settings = settingsStore.settings.value
                    val nextTrack = when {
                        snap.isShuffleEnabled && snap.queue.size > 1 ->
                            snap.queue.firstOrNull { it.url != track.url }
                        snap.currentIndex + 1 in snap.queue.indices -> snap.queue[snap.currentIndex + 1]
                        settings.autoplayRelated -> snap.relatedTracks.firstOrNull()
                        else -> null
                    }
                    val plan = CrossfadeMath.computeAutomixPlan(
                        outgoingTitle = track.title,
                        outgoingDurationMs = dur,
                        incomingTitle = nextTrack?.title.orEmpty(),
                        incomingDurationMs = (nextTrack?.durationSeconds ?: 0L) * 1000L,
                        userCrossfadeSeconds = settings.crossfadeSeconds,
                        automixEnabled = settings.automixEnabled
                    )
                    if (crossfadeJob == null &&
                        crossfadeAttemptedForUrl != track.url &&
                        nextTrack != null &&
                        CrossfadeMath.shouldArmCrossfade(pos, dur, plan.crossfadeSeconds, snap.isRepeatOne, plan.leadInMs)
                    ) {
                        crossfadeAttemptedForUrl = track.url
                        beginCrossfadeToNext(plan)
                    }
                }
                delay(400L)
            }
        }
    }

    private fun beginCrossfadeToNext(plan: AutomixPlan) {
        val snap = PlaybackStore.state.value
        val nextTrack = when {
            snap.isShuffleEnabled && snap.queue.size > 1 ->
                snap.queue.firstOrNull { it.url != snap.currentTrack?.url }
            snap.currentIndex + 1 in snap.queue.indices -> snap.queue[snap.currentIndex + 1]
            settingsStore.settings.value.autoplayRelated -> snap.relatedTracks.firstOrNull()
            else -> null
        } ?: return

        val outgoing = exoPlayer ?: return
        val incoming = getOrCreateStandbyPlayer()
        crossfadeJob = serviceScope.launch {
            try {
                val quality = currentAudioQuality()
                val mediaItem: MediaItem
                val resolvedDetails: TrackDetails
                val sourceLabel: String
                var updatedTrack = nextTrack

                when {
                    LocalAudioScanner.isLocalContentUri(nextTrack.url) -> {
                        sourceLabel = "Local Device"
                        resolvedDetails = TrackDetails(
                            title = nextTrack.title, artist = nextTrack.artist, url = nextTrack.url,
                            thumbnailUrl = nextTrack.thumbnailUrl, durationSeconds = nextTrack.durationSeconds,
                            viewCount = -1L, likeCount = -1L, uploadDate = "Local Device",
                            description = "Playing directly from device storage.",
                            audioBitrateKbps = 0, audioFormat = "Local Audio", uploaderUrl = null
                        )
                        mediaItem = MediaItem.Builder()
                            .setUri(Uri.parse(nextTrack.url))
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(nextTrack.title)
                                    .setArtist(nextTrack.artist)
                                    .setArtworkUri(nextTrack.thumbnailUrl?.let(Uri::parse))
                                    .build()
                            )
                            .build()
                    }
                    else -> {
                        val local = downloadManager.getPlayableLocalEntity(nextTrack.url)
                        if (local != null) {
                            sourceLabel = "Offline Download"
                            updatedTrack = nextTrack.copy(
                                title = local.title, artist = local.artist,
                                thumbnailUrl = local.thumbnailUrl ?: nextTrack.thumbnailUrl,
                                durationSeconds = if (local.durationSeconds > 0) local.durationSeconds else nextTrack.durationSeconds
                            )
                            resolvedDetails = TrackDetails(
                                title = updatedTrack.title, artist = updatedTrack.artist, url = updatedTrack.url,
                                thumbnailUrl = updatedTrack.thumbnailUrl, durationSeconds = updatedTrack.durationSeconds,
                                viewCount = local.viewCount, likeCount = -1L, uploadDate = "Offline",
                                description = "Saved on this device (${DownloadManager.formatBytes(local.fileSizeBytes)}).",
                                audioBitrateKbps = local.bitrateKbps,
                                audioFormat = "${local.audioFormat} • Offline",
                                uploaderUrl = updatedTrack.uploaderUrl
                            )
                            mediaItem = MediaItem.Builder()
                                .setUri(Uri.fromFile(File(local.localPath)))
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(updatedTrack.title)
                                        .setArtist(updatedTrack.artist)
                                        .setArtworkUri(updatedTrack.thumbnailUrl?.let(Uri::parse))
                                        .build()
                                )
                                .build()
                        } else {
                            val resolved = repository.resolvePlayback(nextTrack, audioQuality = quality, useCache = true)
                            sourceLabel = "Stream (${quality.label})"
                            updatedTrack = nextTrack.copy(
                                title = resolved.details.title, artist = resolved.details.artist,
                                thumbnailUrl = resolved.details.thumbnailUrl ?: nextTrack.thumbnailUrl,
                                durationSeconds = resolved.details.durationSeconds,
                                uploaderUrl = resolved.details.uploaderUrl ?: nextTrack.uploaderUrl
                            )
                            resolvedDetails = resolved.details
                            mediaItem = MediaItem.Builder()
                                .setUri(resolved.streamUrl)
                                .setCustomCacheKey(buildStreamCacheKey(updatedTrack.url, quality.name, resolved.details.audioFormat))
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(updatedTrack.title)
                                        .setArtist(updatedTrack.artist)
                                        .setArtworkUri(updatedTrack.thumbnailUrl?.let(Uri::parse))
                                        .build()
                                )
                                .build()
                        }
                    }
                }

                // Abort if playback paused or user switched tracks while resolving
                if (!outgoing.isPlaying || PlaybackStore.state.value.currentTrack?.url != snap.currentTrack?.url) {
                    return@launch
                }

                incoming.volume = 0f
                incoming.setMediaItem(mediaItem)
                applySpeedAndPitch(incoming)
                incoming.prepare()
                incoming.play()

                val fadeMs = (plan.crossfadeSeconds * 1000L).coerceIn(1000L, 12_000L)
                val stepMs = 50L
                val steps = (fadeMs / stepMs).toInt().coerceAtLeast(1)
                for (i in 1..steps) {
                    if (!outgoing.isPlaying) {
                        cancelCrossfade()
                        return@launch
                    }
                    val progress = i.toFloat() / steps.toFloat()
                    outgoing.volume = CrossfadeMath.fadeOutGain(progress, plan.curve)
                    incoming.volume = CrossfadeMath.fadeInGain(progress, plan.curve)
                    delay(stepMs)
                }

                // Swap active/standby player roles cleanly
                outgoing.removeListener(playerListener)
                sharedAudioAttributes?.let { attrs ->
                    outgoing.setAudioAttributes(attrs, false)
                    incoming.setAudioAttributes(attrs, true)
                }
                outgoing.pause()
                outgoing.stop()
                outgoing.clearMediaItems()
                outgoing.volume = 1f

                incoming.volume = 1f
                incoming.addListener(playerListener)
                exoPlayer = incoming
                standbyPlayer = outgoing
                mediaSession?.player = wrapForwardingPlayer(incoming)

                activeAttemptTrackUrl = updatedTrack.url
                activeDetails = resolvedDetails
                crossfadeAttemptedForUrl = null
                PlaybackStore.update { s ->
                    val newQueue = if (s.queue.any { it.url == updatedTrack.url }) {
                        s.queue.map { if (it.url == updatedTrack.url) updatedTrack else it }
                    } else s.queue + updatedTrack
                    val newIdx = newQueue.indexOfFirst { it.url == updatedTrack.url }.coerceAtLeast(0)
                    s.copy(
                        currentTrack = updatedTrack,
                        currentDetails = resolvedDetails,
                        queue = newQueue,
                        currentIndex = newIdx,
                        audioSessionId = incoming.audioSessionId,
                        isPlaying = true,
                        isBuffering = false,
                        playerError = null
                    )
                }
                updatePipelineStats(sourceLabel)
                audioFxController.apply(incoming.audioSessionId, audioFxStore.settings.value)
                persistCurrentQueue(incoming.currentPosition)
                MusicWidgetProvider.updateAll(this@MusicPlaybackService)
                scheduleSponsorBlockFetch(updatedTrack.url)
                scrobbleManager.onTrackPlaying(updatedTrack)
                scheduleNextTrackPrefetch()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                outgoing.volume = 1f
                standbyPlayer?.let {
                    it.pause()
                    it.stop()
                    it.clearMediaItems()
                    it.volume = 0f
                }
            } finally {
                crossfadeJob = null
            }
        }
    }

    private var lastAutoSearchQuery: String = ""
    private var lastAutoSearchResults: List<TrackItem> = emptyList()

    private var activeAttemptTrackUrl: String? = null
    private var activeStreamUrl: String? = null
    private var activeDetails: TrackDetails? = null
    private var activeResolvedPlayback: ResolvedPlayback? = null
    private var isActiveStreamVideo: Boolean = false
    private var boundTextureView: TextureView? = null
    private var fallbackQueue: ArrayDeque<AudioStreamCandidate> = ArrayDeque()
    private val failedStreamUrls = mutableSetOf<String>()
    private val failedSources = mutableSetOf<String>()
    private var activeStreamSource: String? = null
    private var alternateClientTried: Boolean = false
    private var freshExtractionTried: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        sharedAudioAttributes = audioAttributes

        // Shares OkHttpDownloader's connection pool & dispatcher while aligning UA/Origin/Referer
        // with each googlevideo.com stream's `c=` client parameter to avoid HTTP 403 errors.
        val streamHttpClient = OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .addInterceptor(InnerTubeStreamFallback.newClientHeaderInterceptor())
            .build()

        val okHttpDataSourceFactory = OkHttpDataSource.Factory(streamHttpClient)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(AudioCacheProvider.get(this))
            .setUpstreamDataSourceFactory(okHttpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        // DefaultDataSource handles file:// offline downloads locally and delegates http(s):// to cacheDataSourceFactory
        val dataSourceFactory = DefaultDataSource.Factory(this, cacheDataSourceFactory)
        sharedDataSourceFactory = dataSourceFactory

        val player = buildExoPlayer(handleAudioFocus = true)
        player.addListener(playerListener)
        exoPlayer = player
        PlaybackStore.update {
            it.copy(
                audioSessionId = player.audioSessionId,
                playbackMode = settingsStore.settings.value.playbackMode
            )
        }
        audioFxController.apply(player.audioSessionId, audioFxStore.settings.value)
        val mainHandler = Handler(Looper.getMainLooper())
        VideoSurfaceHost.setListener(object : VideoSurfaceHost.Listener {
            override fun onVideoSurfaceAttached(view: TextureView) {
                mainHandler.post {
                    val p = exoPlayer ?: return@post
                    boundTextureView = view
                    p.setVideoTextureView(view)
                }
            }

            override fun onVideoSurfaceDetached(view: TextureView) {
                mainHandler.post {
                    if (boundTextureView === view) {
                        exoPlayer?.clearVideoTextureView(view)
                        boundTextureView = null
                    }
                }
            }
        })
        (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
            ?.registerAudioDeviceCallback(btDeviceCallback, mainHandler)

        val forwardingPlayer = wrapForwardingPlayer(player)

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaLibrarySession.Builder(this, forwardingPlayer, sessionCallback)
            .setSessionActivity(sessionActivityIntent)
            .build()

        // Keep lock-screen / notification custom actions synced with Like, Shuffle, and Repeat state
        serviceScope.launch {
            libraryStore.likedTracksFlow
                .map { list -> list.map { it.url }.toSet() }
                .distinctUntilChanged()
                .collect { urls ->
                    cachedLikedUrls = urls
                    updateSessionCustomLayout()
                }
        }
        serviceScope.launch {
            PlaybackStore.state
                .map { Triple(it.currentTrack?.url, it.isShuffleEnabled, it.repeatMode) }
                .distinctUntilChanged()
                .collect { updateSessionCustomLayout() }
        }
        updateSessionCustomLayout()

        runCatching {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
    }

    private var cachedLikedUrls: Set<String> = emptySet()

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            if (!settingsStore.settings.value.lockScreenPlayerEnabled) return
            val player = exoPlayer ?: return
            if (!player.isPlaying || PlaybackStore.state.value.currentTrack == null) return
            runCatching {
                startActivity(
                    Intent(this@MusicPlaybackService, LockScreenPlayerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            }
        }
    }

    private fun updateSessionCustomLayout() {
        val session = mediaSession ?: return
        val snap = PlaybackStore.state.value
        val isLiked = snap.currentTrack?.url?.let { it in cachedLikedUrls } == true
        val likeButton = CommandButton.Builder(
            if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (isLiked) "Unlike" else "Like")
            .setCustomIconResId(if (isLiked) R.drawable.ic_media_heart else R.drawable.ic_media_heart_outline)
            .setSessionCommand(SessionCommand(PlaybackStore.CMD_TOGGLE_LIKE, Bundle.EMPTY))
            .build()
        val shuffleButton = CommandButton.Builder(
            if (snap.isShuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName(if (snap.isShuffleEnabled) "Shuffle On" else "Shuffle Off")
            .setCustomIconResId(R.drawable.ic_media_shuffle)
            .setSessionCommand(SessionCommand(PlaybackStore.CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()
        val repeatIcon = when (snap.repeatMode) {
            RepeatMode.ONE -> R.drawable.ic_media_repeat_one
            else -> R.drawable.ic_media_repeat
        }
        val repeatPreset = when (snap.repeatMode) {
            RepeatMode.OFF -> CommandButton.ICON_REPEAT_OFF
            RepeatMode.ALL -> CommandButton.ICON_REPEAT_ALL
            RepeatMode.ONE -> CommandButton.ICON_REPEAT_ONE
        }
        val repeatButton = CommandButton.Builder(repeatPreset)
            .setDisplayName(
                when (snap.repeatMode) {
                    RepeatMode.OFF -> "Repeat Off"
                    RepeatMode.ALL -> "Repeat All"
                    RepeatMode.ONE -> "Repeat One"
                }
            )
            .setCustomIconResId(repeatIcon)
            .setSessionCommand(SessionCommand(PlaybackStore.CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .build()
        runCatching {
            session.setCustomLayout(ImmutableList.of(likeButton, shuffleButton, repeatButton))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            MusicWidgetProvider.ACTION_PLAY_PAUSE -> {
                val player = exoPlayer
                val current = PlaybackStore.state.value
                if (player != null) {
                    if (current.playerError != null ||
                        (current.currentTrack != null && player.mediaItemCount == 0 && !current.isBuffering)
                    ) {
                        current.currentTrack?.let { resolveAndPlay(it) }
                    } else if (player.isPlaying) {
                        player.pause()
                    } else {
                        player.play()
                    }
                }
            }
            MusicWidgetProvider.ACTION_NEXT -> playNext(autoAdvance = false)
            MusicWidgetProvider.ACTION_PREV -> playPrevious()
            MusicWidgetProvider.ACTION_TOGGLE_LIKE -> {
                val track = PlaybackStore.state.value.currentTrack
                if (track != null) {
                    serviceScope.launch {
                        libraryStore.toggleLike(track)
                        updateSessionCustomLayout()
                        MusicWidgetProvider.updateAll(this@MusicPlaybackService)
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            PlaybackStore.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startSponsorBlockMonitor()
                startPlaybackMonitor()
                PlaybackStore.state.value.currentTrack?.let { scrobbleManager.onTrackPlaying(it) }
            } else {
                sponsorBlockMonitorJob?.cancel()
                monitorJob?.cancel()
                persistCurrentQueue()
            }
            MusicWidgetProvider.updateAll(this@MusicPlaybackService)
        }

        override fun onTracksChanged(tracks: Tracks) {
            updatePipelineStats()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            VideoSurfaceHost.updateAspectRatio(
                width = videoSize.width,
                height = videoSize.height,
                pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
            )
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> PlaybackStore.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    val p = exoPlayer
                    val dur = p?.duration ?: 0L
                    if (p != null) {
                        val fallback = (PlaybackStore.state.value.currentTrack?.durationSeconds ?: 0L) * 1000L
                        PlaybackStore.updatePosition(
                            positionMs = p.currentPosition,
                            durationMs = if (dur > 0L) dur else fallback,
                            bufferedPositionMs = p.bufferedPosition
                        )
                    }
                    PlaybackStore.update { it.copy(isBuffering = false) }
                    updatePipelineStats()
                    scheduleNextTrackPrefetch()
                }
                Player.STATE_IDLE -> PlaybackStore.update { it.copy(isBuffering = false) }
                Player.STATE_ENDED -> {
                    cancelCrossfade()
                    playNext(autoAdvance = true)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentTrack = PlaybackStore.state.value.currentTrack
            val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
            val isBadHttp = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
            val isTimeout = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

            // If Video stream fails, fall back immediately to Audio stream at the same position
            if (currentTrack != null && isActiveStreamVideo) {
                val resolved = activeResolvedPlayback
                if (resolved != null) {
                    val resumePos = (exoPlayer?.currentPosition ?: PlaybackStore.position.value.positionMs)
                        .coerceAtLeast(0L)
                    switchActiveMediaSource(
                        track = currentTrack,
                        resolved = resolved,
                        useVideo = false,
                        positionMs = resumePos,
                        shouldPlay = true
                    )
                    return
                }
            }

            if (currentTrack != null && (isBadHttp || isTimeout)) {
                val resumePos = (exoPlayer?.currentPosition ?: PlaybackStore.position.value.positionMs)
                    .coerceAtLeast(0L)
                if (activeAttemptTrackUrl != currentTrack.url) {
                    resetRetryState(currentTrack.url)
                }
                val failingUrl = activeStreamUrl
                failingUrl?.let { failedStreamUrls.add(it) }
                val sourceTag = activeStreamSource ?: MultiSourceResolver.detectSourceTag(
                    (activeDetails ?: PlaybackStore.state.value.currentDetails)?.audioFormat
                )

                // If a raw IP-locked googlevideo URL from Invidious fails with HTTP 403, drop other
                // raw googlevideo URLs from that same response and only try a local=true proxy if queued.
                if (isBadHttp && sourceTag == "Invidious" && failingUrl != null &&
                    !MultiSourceResolver.isInvidiousLocalProxyUrl(failingUrl)
                ) {
                    val proxyOnly = fallbackQueue.filter {
                        MultiSourceResolver.isInvidiousLocalProxyUrl(it.url) && it.url !in failedStreamUrls
                    }
                    fallbackQueue = ArrayDeque(proxyOnly)
                }

                // Stage 1: Instantly try the next alternate format (e.g. M4A 128k after WebM Opus 160k 403)
                if (isBadHttp && fallbackQueue.isNotEmpty()) {
                    val nextFormat = fallbackQueue.removeFirst()
                    if (nextFormat.url !in failedStreamUrls) {
                        PlaybackStore.update { it.copy(isBuffering = true, playerError = null) }
                        playCandidateStream(currentTrack, nextFormat, resumePos)
                        return
                    }
                }

                // Exclude a failing third-party source before Stage 2/3 so retries advance to alternate uploads
                if (isBadHttp && (sourceTag == "Invidious" || sourceTag == "Piped" || sourceTag == "Audius")) {
                    failedSources.add(sourceTag)
                }

                // Stage 2: Re-extract preferring alternate InnerTube clients (ANDROID 2AMB / IOS 2AMB / ANDROID_MUSIC / VISIONOS)
                if (isBadHttp && !alternateClientTried) {
                    alternateClientTried = true
                    YtMusicRepository.invalidatePlaybackCache(
                        currentTrack.url,
                        currentAudioQuality()
                    )
                    PlaybackStore.update { it.copy(isBuffering = true, playerError = null) }
                    resolveAndPlay(
                        track = currentTrack,
                        startPositionMs = resumePos,
                        isRetry = true,
                        preferAlternateClient = true
                    )
                    return
                }

                // Stage 3: One fresh extraction excluding already-failed URLs & sources
                if (!freshExtractionTried) {
                    freshExtractionTried = true
                    YtMusicRepository.invalidatePlaybackCache(
                        currentTrack.url,
                        currentAudioQuality()
                    )
                    PlaybackStore.update { it.copy(isBuffering = true, playerError = null) }
                    resolveAndPlay(
                        track = currentTrack,
                        startPositionMs = resumePos,
                        isRetry = true,
                        preferAlternateClient = false
                    )
                    return
                }
            }

            val friendly = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
                    val codePart = httpCode?.let { " (HTTP $it)" }.orEmpty()
                    "Stream expired or blocked by server$codePart. Tap next or retry."
                }
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                    "Network error during playback. Check your connection."
                else -> error.localizedMessage ?: "Playback failed"
            }
            PlaybackStore.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    playerError = friendly
                )
            }
        }
    }

    private val sessionCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(PlaybackStore.CMD_PLAY_CURRENT, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_PLAY_NEXT, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_PLAY_PREVIOUS, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_SPEED, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_PITCH, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_SLEEP_END_OF_TRACK, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_CROSSFADE, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_AUDIO_OFFLOAD, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_APPLY_AUDIO_FX, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_PLAYBACK_MODE, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_CYCLE_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_AUTOMIX, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                PlaybackStore.CMD_PLAY_CURRENT -> {
                    val state = PlaybackStore.state.value
                    state.currentTrack?.let { track ->
                        if (state.playerError != null) {
                            YtMusicRepository.invalidatePlaybackCache(track.url, currentAudioQuality())
                        }
                        resolveAndPlay(track)
                    }
                }
                PlaybackStore.CMD_PLAY_NEXT -> playNext(autoAdvance = false)
                PlaybackStore.CMD_PLAY_PREVIOUS -> playPrevious()
                PlaybackStore.CMD_SET_SPEED -> {
                    val speed = args.getFloat(PlaybackStore.EXTRA_SPEED, 1.0f).coerceIn(0.5f, 2.0f)
                    PlaybackStore.update { it.copy(playbackSpeed = speed) }
                    exoPlayer?.let(::applySpeedAndPitch)
                }
                PlaybackStore.CMD_SET_PITCH -> {
                    val pitch = args.getFloat(PlaybackStore.EXTRA_PITCH, 1.0f).coerceIn(0.5f, 1.5f)
                    PlaybackStore.update { it.copy(playbackPitch = pitch) }
                    exoPlayer?.let(::applySpeedAndPitch)
                }
                PlaybackStore.CMD_SET_SLEEP_TIMER -> {
                    val minutes = args.getInt(PlaybackStore.EXTRA_MINUTES, 0)
                    setSleepTimer(if (minutes > 0) minutes else null)
                }
                PlaybackStore.CMD_SET_SLEEP_END_OF_TRACK -> {
                    val enabled = args.getBoolean(PlaybackStore.EXTRA_ENABLED, false)
                    setSleepTimerEndOfTrack(enabled)
                }
                PlaybackStore.CMD_SET_SKIP_SILENCE -> {
                    val enabled = args.getBoolean(PlaybackStore.EXTRA_ENABLED, false)
                    exoPlayer?.skipSilenceEnabled = enabled
                    standbyPlayer?.skipSilenceEnabled = enabled
                }
                PlaybackStore.CMD_SET_CROSSFADE -> {
                    val sec = args.getInt(PlaybackStore.EXTRA_SECONDS, 0).coerceIn(0, 12)
                    if (sec == 0 && !settingsStore.settings.value.automixEnabled) cancelCrossfade()
                    updatePipelineStats()
                }
                PlaybackStore.CMD_SET_AUTOMIX -> {
                    val enabled = args.getBoolean(PlaybackStore.EXTRA_ENABLED, false)
                    if (enabled) {
                        PlaybackStore.blendQueueDjMode()
                        persistCurrentQueue()
                    } else if (settingsStore.settings.value.crossfadeSeconds == 0) {
                        cancelCrossfade()
                    }
                    updatePipelineStats()
                }
                PlaybackStore.CMD_TOGGLE_LIKE -> {
                    val track = PlaybackStore.state.value.currentTrack
                    if (track != null) {
                        serviceScope.launch {
                            libraryStore.toggleLike(track)
                            updateSessionCustomLayout()
                        }
                    }
                }
                PlaybackStore.CMD_TOGGLE_SHUFFLE -> {
                    PlaybackStore.update { it.copy(isShuffleEnabled = !it.isShuffleEnabled) }
                    updateSessionCustomLayout()
                }
                PlaybackStore.CMD_CYCLE_REPEAT -> {
                    PlaybackStore.update { s ->
                        val next = when (s.repeatMode) {
                            RepeatMode.OFF -> RepeatMode.ALL
                            RepeatMode.ALL -> RepeatMode.ONE
                            RepeatMode.ONE -> RepeatMode.OFF
                        }
                        s.copy(repeatMode = next)
                    }
                    updateSessionCustomLayout()
                }
                PlaybackStore.CMD_SET_AUDIO_OFFLOAD -> {
                    val enabled = args.getBoolean(PlaybackStore.EXTRA_ENABLED, false)
                    if (!isActiveStreamVideo) {
                        exoPlayer?.let { applyAudioOffload(it, enabled) }
                    }
                    standbyPlayer?.let { applyAudioOffload(it, enabled) }
                }
                PlaybackStore.CMD_APPLY_AUDIO_FX -> {
                    exoPlayer?.audioSessionId?.let { sid ->
                        audioFxController.apply(sid, audioFxStore.settings.value)
                    }
                }
                PlaybackStore.CMD_SET_PLAYBACK_MODE -> {
                    val raw = args.getString(PlaybackStore.EXTRA_PLAYBACK_MODE)
                    applyPlaybackModeChange(PlaybackMode.fromStored(raw))
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = buildFolderItem(AutoMediaIds.ROOT, "YTM Floss", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val items: List<MediaItem> = runCatching {
                    when (parentId) {
                        AutoMediaIds.ROOT -> listOf(
                            buildFolderItem(AutoMediaIds.LIKED, "Liked Songs", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                            buildFolderItem(AutoMediaIds.RECENT, "Recently Played", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                            buildFolderItem(AutoMediaIds.DOWNLOADS, "Downloads", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                            buildFolderItem(AutoMediaIds.PLAYLISTS, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                        )
                        AutoMediaIds.LIKED ->
                            libraryStore.getLikedTracksOnce().map { buildPlayableItem(AutoMediaIds.LIKED, it) }
                        AutoMediaIds.RECENT ->
                            libraryStore.getRecentTracksOnce().map { buildPlayableItem(AutoMediaIds.RECENT, it) }
                        AutoMediaIds.DOWNLOADS ->
                            libraryStore.getDownloadsOnce().map { buildPlayableItem(AutoMediaIds.DOWNLOADS, it) }
                        AutoMediaIds.PLAYLISTS ->
                            libraryStore.getPlaylistsOnce().map { pl ->
                                buildFolderItem(
                                    AutoMediaIds.playlistFolderId(pl.id),
                                    pl.name,
                                    MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
                                )
                            }
                        else -> {
                            val plId = AutoMediaIds.parsePlaylistId(parentId)
                            if (plId != null) {
                                libraryStore.getPlaylistTracksOnce(plId)
                                    .map { buildPlayableItem(parentId, it) }
                            } else {
                                emptyList()
                            }
                        }
                    }
                }.getOrDefault(emptyList())

                val range = AutoMediaIds.paginate(items, page, pageSize)
                val sliced = if (range.isEmpty()) emptyList() else items.slice(range)
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(sliced), params))
            }
            return future
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val future = SettableFuture.create<LibraryResult<MediaItem>>()
            serviceScope.launch {
                val parsed = AutoMediaIds.parseTrackMediaId(mediaId)
                if (parsed == null) {
                    val folder = buildFolderItem(mediaId, "YTM Floss", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    future.set(LibraryResult.ofItem(folder, null))
                    return@launch
                }
                val track = loadTracksForAutoSource(parsed.source).firstOrNull { it.url == parsed.url }
                if (track != null) {
                    future.set(LibraryResult.ofItem(buildPlayableItem(parsed.source, track), null))
                } else {
                    future.set(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                }
            }
            return future
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            serviceScope.launch {
                val trimmed = query.trim()
                val results = if (trimmed.isNotEmpty()) {
                    runCatching { repository.searchSongs(trimmed) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                lastAutoSearchQuery = trimmed
                lastAutoSearchResults = results
                session.notifySearchResultChanged(browser, query, results.size, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val source = if (query.trim().equals(lastAutoSearchQuery, ignoreCase = true)) {
                lastAutoSearchResults
            } else {
                emptyList()
            }
            val items = source.map { buildPlayableItem(AutoMediaIds.SEARCH, it) }
            val range = AutoMediaIds.paginate(items, page, pageSize)
            val sliced = if (range.isEmpty()) emptyList() else items.slice(range)
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(sliced), params))
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val target = mediaItems.getOrNull(startIndex.coerceAtLeast(0)) ?: mediaItems.firstOrNull()
            val parsed = target?.let { AutoMediaIds.parseTrackMediaId(it.mediaId) }
            if (parsed != null) {
                serviceScope.launch {
                    val queue = loadTracksForAutoSource(parsed.source)
                    val track = queue.firstOrNull { it.url == parsed.url }
                        ?: TrackItem(
                            title = target.mediaMetadata.title?.toString().orEmpty().ifBlank { "Unknown Title" },
                            artist = target.mediaMetadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                            url = parsed.url,
                            thumbnailUrl = target.mediaMetadata.artworkUri?.toString(),
                            durationSeconds = 0L
                        )
                    PlaybackStore.prepareTrack(track, queue.ifEmpty { listOf(track) })
                    resolveAndPlay(track, startPositionMs = startPositionMs.coerceAtLeast(0L))
                }
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                )
            }
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }
    }

    private suspend fun loadTracksForAutoSource(source: String): List<TrackItem> =
        runCatching {
            when (source) {
                AutoMediaIds.LIKED -> libraryStore.getLikedTracksOnce()
                AutoMediaIds.RECENT -> libraryStore.getRecentTracksOnce()
                AutoMediaIds.DOWNLOADS -> libraryStore.getDownloadsOnce()
                AutoMediaIds.SEARCH -> lastAutoSearchResults
                else -> {
                    val plId = AutoMediaIds.parsePlaylistId(source)
                    if (plId != null) libraryStore.getPlaylistTracksOnce(plId) else emptyList()
                }
            }
        }.getOrDefault(emptyList())

    private fun buildFolderItem(id: String, title: String, mediaType: Int): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildPlayableItem(source: String, track: TrackItem): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(track.thumbnailUrl?.let(Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder()
            .setMediaId(AutoMediaIds.trackMediaId(source, track.url))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun resetRetryState(trackUrl: String) {
        activeAttemptTrackUrl = trackUrl
        activeStreamUrl = null
        activeStreamSource = null
        activeDetails = null
        activeResolvedPlayback = null
        isActiveStreamVideo = false
        fallbackQueue = ArrayDeque()
        failedStreamUrls.clear()
        failedSources.clear()
        alternateClientTried = false
        freshExtractionTried = false
    }

    private fun buildMediaSourceForPlayback(
        resolved: ResolvedPlayback,
        track: TrackItem,
        quality: AudioQuality,
        useVideo: Boolean
    ): MediaSource {
        val factory = sharedDataSourceFactory
            ?: error("sharedDataSourceFactory not initialized")
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(track.thumbnailUrl?.let(Uri::parse))
            .build()
        val videoUrl = resolved.videoStreamUrl
        if (useVideo && !videoUrl.isNullOrBlank()) {
            val videoItem = MediaItem.Builder()
                .setUri(videoUrl)
                .setMediaMetadata(metadata)
                .build()
            val videoSource = ProgressiveMediaSource.Factory(factory).createMediaSource(videoItem)
            return if (resolved.videoIsMuxed) {
                videoSource
            } else {
                val audioItem = MediaItem.Builder()
                    .setUri(resolved.streamUrl)
                    .setCustomCacheKey(buildStreamCacheKey(track.url, quality.name, resolved.details.audioFormat))
                    .setMediaMetadata(metadata)
                    .build()
                val audioSource = ProgressiveMediaSource.Factory(factory).createMediaSource(audioItem)
                MergingMediaSource(videoSource, audioSource)
            }
        }
        val audioItem = MediaItem.Builder()
            .setUri(resolved.streamUrl)
            .setCustomCacheKey(buildStreamCacheKey(track.url, quality.name, resolved.details.audioFormat))
            .setMediaMetadata(metadata)
            .build()
        return ProgressiveMediaSource.Factory(factory).createMediaSource(audioItem)
    }

    private fun switchActiveMediaSource(
        track: TrackItem,
        resolved: ResolvedPlayback,
        useVideo: Boolean,
        positionMs: Long,
        shouldPlay: Boolean
    ) {
        val p = exoPlayer ?: return
        val quality = currentAudioQuality()
        val actualVideo = useVideo && !resolved.videoStreamUrl.isNullOrBlank()
        isActiveStreamVideo = actualVideo
        activeStreamUrl = if (actualVideo) resolved.videoStreamUrl else resolved.streamUrl
        applyAudioOffload(p, !actualVideo && settingsStore.settings.value.audioOffloadEnabled)
        if (actualVideo) {
            VideoSurfaceHost.currentView()?.let { view ->
                boundTextureView = view
                p.setVideoTextureView(view)
            }
        } else {
            boundTextureView?.let { p.clearVideoTextureView(it) }
            boundTextureView = null
        }
        val mediaSource = buildMediaSourceForPlayback(resolved, track, quality, actualVideo)
        if (positionMs > 0L) {
            p.setMediaSource(mediaSource, positionMs)
        } else {
            p.setMediaSource(mediaSource)
        }
        applySpeedAndPitch(p)
        p.prepare()
        if (shouldPlay) p.play() else p.pause()
        PlaybackStore.update {
            it.copy(
                isVideoPlaying = actualVideo,
                isBuffering = true,
                playerError = null
            )
        }
        updatePipelineStats(if (actualVideo) "Video (${resolved.videoQualityLabel ?: "MP4"})" else "Stream (${quality.label})")
    }

    private fun applyPlaybackModeChange(mode: PlaybackMode) {
        PlaybackStore.update { it.copy(playbackMode = mode) }
        val track = PlaybackStore.state.value.currentTrack ?: return
        val resolved = activeResolvedPlayback ?: return
        val p = exoPlayer ?: return
        if (LocalAudioScanner.isLocalContentUri(track.url)) return
        val posMs = p.currentPosition.coerceAtLeast(0L)
        val shouldPlay = p.isPlaying || p.playWhenReady
        when (mode) {
            PlaybackMode.AUDIO -> {
                if (isActiveStreamVideo) {
                    switchActiveMediaSource(track, resolved, useVideo = false, positionMs = posMs, shouldPlay = shouldPlay)
                }
            }
            PlaybackMode.VIDEO -> {
                if (!isActiveStreamVideo && !resolved.videoStreamUrl.isNullOrBlank()) {
                    switchActiveMediaSource(track, resolved, useVideo = true, positionMs = posMs, shouldPlay = shouldPlay)
                } else if (resolved.videoStreamUrl.isNullOrBlank()) {
                    PlaybackStore.update { it.copy(isVideoPlaying = false) }
                }
            }
        }
    }

    private fun buildStreamCacheKey(trackUrl: String, qualityName: String, formatName: String): String {
        val idPart = YtAccountStore.extractVideoIdFromUrl(trackUrl) ?: trackUrl.hashCode()
        val cleanFormat = formatName.substringBefore(" •").uppercase().replace(Regex("[^A-Z0-9]"), "")
            .ifBlank { "AUDIO" }
        return "ytm_${idPart}_${qualityName}_$cleanFormat"
    }

    private fun playCandidateStream(
        track: TrackItem,
        candidate: AudioStreamCandidate,
        startPositionMs: Long
    ) {
        val quality = currentAudioQuality()
        activeStreamUrl = candidate.url
        val displayFormat = if (activeStreamSource != null && !candidate.formatName.contains(" • ")) {
            "${candidate.formatName} • $activeStreamSource"
        } else {
            candidate.formatName
        }
        val updatedDetails = (activeDetails ?: PlaybackStore.state.value.currentDetails)?.copy(
            audioBitrateKbps = candidate.bitrateKbps,
            audioFormat = displayFormat
        )
        activeDetails = updatedDetails

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(track.thumbnailUrl?.let(Uri::parse))
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(candidate.url)
            .setCustomCacheKey(buildStreamCacheKey(track.url, quality.name, candidate.formatName))
            .setMediaMetadata(metadata)
            .build()

        PlaybackStore.update { state ->
            state.copy(
                currentDetails = updatedDetails ?: state.currentDetails,
                isBuffering = true,
                playerError = null
            )
        }
        updatePipelineStats("Stream (${quality.label})")
        MusicWidgetProvider.updateAll(this@MusicPlaybackService)
        exoPlayer?.apply {
            if (startPositionMs > 0L) setMediaItem(mediaItem, startPositionMs) else setMediaItem(mediaItem)
            applySpeedAndPitch(this)
            prepare()
            play()
        }
    }

    private fun resolveAndPlay(
        track: TrackItem,
        startPositionMs: Long = 0L,
        isRetry: Boolean = false,
        preferAlternateClient: Boolean = false
    ) {
        if (!isRetry) {
            resetRetryState(track.url)
            crossfadeAttemptedForUrl = null
        }
        cancelCrossfade()
        val effectiveStartMs = if (startPositionMs > 0L) {
            startPositionMs
        } else if (!isRetry) {
            PlaybackStore.consumePendingResumePositionMs(track.url)
        } else {
            0L
        }
        resolveJob?.cancel()
        prefetchJob?.cancel()
        resetSponsorBlock()
        resolveJob = serviceScope.launch {
            try {
                // Local device audio (MediaStore content:// URI)
                if (LocalAudioScanner.isLocalContentUri(track.url)) {
                    activeResolvedPlayback = null
                    isActiveStreamVideo = false
                    boundTextureView?.let { exoPlayer?.clearVideoTextureView(it) }
                    boundTextureView = null
                    val localDetails = TrackDetails(
                        title = track.title,
                        artist = track.artist,
                        url = track.url,
                        thumbnailUrl = track.thumbnailUrl,
                        durationSeconds = track.durationSeconds,
                        viewCount = -1L,
                        likeCount = -1L,
                        uploadDate = "Local Device",
                        description = "Playing directly from device storage.",
                        audioBitrateKbps = 0,
                        audioFormat = "Local Audio",
                        uploaderUrl = null
                    )
                    val metadata = MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setArtworkUri(track.thumbnailUrl?.let(Uri::parse))
                        .build()
                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.parse(track.url))
                        .setMediaMetadata(metadata)
                        .build()

                    PlaybackStore.update { state ->
                        val updatedIndex = state.queue.indexOfFirst { it.url == track.url }.coerceAtLeast(0)
                        state.copy(
                            currentTrack = track,
                            currentDetails = localDetails,
                            currentIndex = updatedIndex,
                            isBuffering = false,
                            playerError = null,
                            isVideoPlaying = false
                        )
                    }
                    updatePipelineStats("Local Device")
                    persistCurrentQueue(effectiveStartMs)
                    MusicWidgetProvider.updateAll(this@MusicPlaybackService)

                    exoPlayer?.apply {
                        if (effectiveStartMs > 0L) setMediaItem(mediaItem, effectiveStartMs) else setMediaItem(mediaItem)
                        applySpeedAndPitch(this)
                        prepare()
                        play()
                    }
                    return@launch
                }

                // Offline-first: play directly from downloaded file if available
                if (!isRetry) {
                    val local = downloadManager.getPlayableLocalEntity(track.url)
                    if (local != null) {
                        activeResolvedPlayback = null
                        isActiveStreamVideo = false
                        boundTextureView?.let { exoPlayer?.clearVideoTextureView(it) }
                        boundTextureView = null
                        val offlineTrack = track.copy(
                            title = local.title,
                            artist = local.artist,
                            thumbnailUrl = local.thumbnailUrl ?: track.thumbnailUrl,
                            durationSeconds = if (local.durationSeconds > 0) local.durationSeconds else track.durationSeconds
                        )
                        val offlineDetails = TrackDetails(
                            title = offlineTrack.title,
                            artist = offlineTrack.artist,
                            url = offlineTrack.url,
                            thumbnailUrl = offlineTrack.thumbnailUrl,
                            durationSeconds = offlineTrack.durationSeconds,
                            viewCount = local.viewCount,
                            likeCount = -1L,
                            uploadDate = "Offline",
                            description = "Saved on this device (${DownloadManager.formatBytes(local.fileSizeBytes)}).",
                            audioBitrateKbps = local.bitrateKbps,
                            audioFormat = "${local.audioFormat} • Offline",
                            uploaderUrl = offlineTrack.uploaderUrl
                        )
                        val metadata = MediaMetadata.Builder()
                            .setTitle(offlineTrack.title)
                            .setArtist(offlineTrack.artist)
                            .setArtworkUri(offlineTrack.thumbnailUrl?.let(Uri::parse))
                            .build()
                        val mediaItem = MediaItem.Builder()
                            .setUri(Uri.fromFile(File(local.localPath)))
                            .setMediaMetadata(metadata)
                            .build()

                        PlaybackStore.update { state ->
                            val updatedQueue = state.queue.map { existing ->
                                if (existing.url == offlineTrack.url) offlineTrack else existing
                            }
                            val updatedIndex = updatedQueue.indexOfFirst { it.url == offlineTrack.url }
                                .coerceAtLeast(0)
                            state.copy(
                                currentTrack = offlineTrack,
                                currentDetails = offlineDetails,
                                queue = updatedQueue,
                                currentIndex = updatedIndex,
                                isBuffering = false,
                                playerError = null,
                                isVideoPlaying = false
                            )
                        }
                        updatePipelineStats("Offline Download")
                        persistCurrentQueue(effectiveStartMs)
                        MusicWidgetProvider.updateAll(this@MusicPlaybackService)
                        scheduleSponsorBlockFetch(offlineTrack.url)

                        exoPlayer?.apply {
                            if (effectiveStartMs > 0L) setMediaItem(mediaItem, effectiveStartMs) else setMediaItem(mediaItem)
                            applySpeedAndPitch(this)
                            prepare()
                            play()
                        }
                        return@launch
                    }
                }

                val quality = currentAudioQuality()
                val resolved = repository.resolvePlayback(
                    track = track,
                    audioQuality = quality,
                    useCache = !isRetry,
                    preferAlternateClient = preferAlternateClient,
                    excludeStreamUrls = failedStreamUrls.toSet(),
                    excludeSources = failedSources.toSet()
                )
                activeResolvedPlayback = resolved
                val wantsVideo = settingsStore.settings.value.playbackMode == PlaybackMode.VIDEO &&
                    !resolved.videoStreamUrl.isNullOrBlank()
                isActiveStreamVideo = wantsVideo
                activeStreamUrl = if (wantsVideo) resolved.videoStreamUrl else resolved.streamUrl
                activeStreamSource = MultiSourceResolver.detectSourceTag(resolved.details.audioFormat)
                activeDetails = resolved.details
                fallbackQueue = ArrayDeque(resolved.fallbackStreams.filter { it.url !in failedStreamUrls })

                val updatedTrack = track.copy(
                    title = resolved.details.title,
                    artist = resolved.details.artist,
                    thumbnailUrl = resolved.details.thumbnailUrl ?: track.thumbnailUrl,
                    durationSeconds = resolved.details.durationSeconds,
                    uploaderUrl = resolved.details.uploaderUrl ?: track.uploaderUrl
                )

                val mediaSource = buildMediaSourceForPlayback(resolved, updatedTrack, quality, wantsVideo)

                val autoplay = settingsStore.settings.value.autoplayRelated
                val filteredRelated = ContentFilter.filterTracks(
                    resolved.relatedTracks,
                    hideExplicit = settingsStore.settings.value.hideExplicit,
                    skipAiSongs = settingsStore.settings.value.skipAiSongs
                )
                PlaybackStore.update { state ->
                    val enrichedQueue = when {
                        autoplay && state.queue.size <= 1 && filteredRelated.isNotEmpty() -> {
                            (listOf(updatedTrack) + filteredRelated).distinctBy { it.url }
                        }
                        else -> state.queue.map { existing ->
                            if (existing.url == updatedTrack.url) updatedTrack else existing
                        }
                    }
                    val updatedIndex = enrichedQueue.indexOfFirst { it.url == updatedTrack.url }
                        .coerceAtLeast(0)
                    state.copy(
                        currentTrack = updatedTrack,
                        currentDetails = resolved.details,
                        queue = enrichedQueue,
                        currentIndex = updatedIndex,
                        relatedTracks = filteredRelated,
                        recommendations = if (filteredRelated.isNotEmpty()) {
                            filteredRelated.take(15)
                        } else state.recommendations,
                        recommendationSeedTitle = if (filteredRelated.isNotEmpty()) {
                            updatedTrack.title
                        } else state.recommendationSeedTitle,
                        isBuffering = false,
                        playerError = null,
                        playbackMode = settingsStore.settings.value.playbackMode,
                        isVideoPlaying = wantsVideo
                    )
                }
                updatePipelineStats(
                    if (wantsVideo) "Video (${resolved.videoQualityLabel ?: "MP4"})" else "Stream (${quality.label})"
                )
                persistCurrentQueue(effectiveStartMs)
                MusicWidgetProvider.updateAll(this@MusicPlaybackService)
                scheduleSponsorBlockFetch(updatedTrack.url)

                exoPlayer?.apply {
                    applyAudioOffload(this, !wantsVideo && settingsStore.settings.value.audioOffloadEnabled)
                    if (wantsVideo) {
                        VideoSurfaceHost.currentView()?.let { view ->
                            boundTextureView = view
                            setVideoTextureView(view)
                        }
                    } else {
                        boundTextureView?.let { clearVideoTextureView(it) }
                        boundTextureView = null
                    }
                    if (effectiveStartMs > 0L) {
                        setMediaSource(mediaSource, effectiveStartMs)
                    } else {
                        setMediaSource(mediaSource)
                    }
                    applySpeedAndPitch(this)
                    prepare()
                    play()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                PlaybackStore.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        playerError = err.message ?: "Stream extraction failed"
                    )
                }
            }
        }
    }

    private fun scheduleNextTrackPrefetch() {
        prefetchJob?.cancel()
        val state = PlaybackStore.state.value
        val nextTrack = when {
            state.currentIndex + 1 in state.queue.indices -> state.queue[state.currentIndex + 1]
            settingsStore.settings.value.autoplayRelated -> state.relatedTracks.firstOrNull()
            else -> null
        } ?: return

        if (LocalAudioScanner.isLocalContentUri(nextTrack.url)) return
        val quality = currentAudioQuality()
        if (YtMusicRepository.hasCachedPlayback(nextTrack.url, quality)) return

        prefetchJob = serviceScope.launch {
            // Wait until initial playback is settled before warming the next stream URL
            delay(3_000L)
            if (downloadManager.getPlayableLocalEntity(nextTrack.url) != null) return@launch
            runCatching {
                repository.resolvePlayback(nextTrack, audioQuality = quality, useCache = true)
            }
        }
    }

    private fun playNext(autoAdvance: Boolean) {
        cancelCrossfade()
        val state = PlaybackStore.state.value
        if (autoAdvance && state.sleepTimerEndOfTrack) {
            exoPlayer?.apply {
                pause()
                volume = 1f
            }
            PlaybackStore.update {
                it.copy(sleepTimerEndOfTrack = false, sleepTimerRemainingSec = null)
            }
            return
        }
        if (autoAdvance && state.repeatMode == RepeatMode.ONE && state.currentTrack != null) {
            exoPlayer?.apply {
                seekTo(0L)
                play()
            }
            PlaybackStore.updatePosition(0L, PlaybackStore.position.value.durationMs)
            return
        }
        val next = PlaybackStore.selectNextTrack(
            autoplayRelated = if (autoAdvance) settingsStore.settings.value.autoplayRelated else true
        ) ?: return
        resolveAndPlay(next)
    }

    private fun playPrevious() {
        cancelCrossfade()
        val pos = exoPlayer?.currentPosition ?: PlaybackStore.position.value.positionMs
        if (pos > 3000L) {
            exoPlayer?.seekTo(0L)
            PlaybackStore.updatePosition(0L, PlaybackStore.position.value.durationMs)
            return
        }
        val prev = PlaybackStore.selectPreviousTrack()
        if (prev != null) {
            resolveAndPlay(prev)
        } else {
            exoPlayer?.seekTo(0L)
            PlaybackStore.updatePosition(0L, PlaybackStore.position.value.durationMs)
        }
    }

    private fun setSleepTimerEndOfTrack(enabled: Boolean) {
        sleepTimerJob?.cancel()
        exoPlayer?.volume = 1f
        PlaybackStore.update {
            it.copy(sleepTimerRemainingSec = null, sleepTimerEndOfTrack = enabled)
        }
    }

    private fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        exoPlayer?.volume = 1f
        if (minutes == null || minutes <= 0) {
            PlaybackStore.update {
                it.copy(sleepTimerRemainingSec = null, sleepTimerEndOfTrack = false)
            }
            return
        }
        PlaybackStore.update { it.copy(sleepTimerEndOfTrack = false) }
        sleepTimerJob = serviceScope.launch {
            var remaining = minutes * 60
            PlaybackStore.update { it.copy(sleepTimerRemainingSec = remaining) }
            while (remaining > 0) {
                val player = exoPlayer
                if (player?.isPlaying == true) {
                    PlaybackStore.update { it.copy(sleepTimerRemainingSec = remaining) }
                    if (remaining <= SleepTimerMath.FADE_OUT_WINDOW_SEC) {
                        player.volume = SleepTimerMath.volumeForRemainingSeconds(remaining)
                    }
                    delay(1000L)
                    remaining--
                } else {
                    if (player != null && player.volume < 1f) {
                        player.volume = 1f
                    }
                    delay(1000L)
                }
            }
            exoPlayer?.pause()
            exoPlayer?.volume = 1f
            PlaybackStore.update { it.copy(sleepTimerRemainingSec = null, sleepTimerEndOfTrack = false) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentQueue()
        val player = exoPlayer
        if (settingsStore.settings.value.stopOnTaskRemoved) {
            player?.pause()
            stopSelf()
            return
        }
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        persistCurrentQueue()
        resetSponsorBlock()
        cancelCrossfade()
        VideoSurfaceHost.setListener(null)
        boundTextureView = null
        runCatching {
            unregisterReceiver(screenOffReceiver)
        }
        runCatching {
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                ?.unregisterAudioDeviceCallback(btDeviceCallback)
        }
        audioFxController.release()
        monitorJob?.cancel()
        resolveJob?.cancel()
        prefetchJob?.cancel()
        sleepTimerJob?.cancel()
        serviceScope.cancel()
        exoPlayer?.removeListener(playerListener)
        standbyPlayer?.release()
        standbyPlayer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }
}

package com.musicplayer.app.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.musicplayer.app.MainActivity
import com.musicplayer.app.data.AudioCacheProvider
import com.musicplayer.app.data.AudioStreamCandidate
import com.musicplayer.app.data.DownloadManager
import com.musicplayer.app.data.InnerTubeStreamFallback
import com.musicplayer.app.data.LibraryStore
import com.musicplayer.app.data.LocalAudioScanner
import com.musicplayer.app.data.OkHttpDownloader
import com.musicplayer.app.data.QueuePersistenceStore
import com.musicplayer.app.data.SettingsStore
import com.musicplayer.app.data.SkipSegment
import com.musicplayer.app.data.SponsorBlockClient
import com.musicplayer.app.data.TrackDetails
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.data.YtAccountStore
import com.musicplayer.app.data.YtMusicRepository
import com.musicplayer.app.widget.MusicWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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

    private fun persistCurrentQueue(positionMs: Long = exoPlayer?.currentPosition ?: PlaybackStore.position.value.positionMs) {
        val snapshot = PlaybackStore.state.value
        if (snapshot.queue.isNotEmpty()) {
            queuePersistenceStore.save(snapshot.queue, snapshot.currentIndex, positionMs)
        }
    }

    private var mediaSession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sponsorBlockFetchJob: Job? = null
    private var sponsorBlockMonitorJob: Job? = null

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

    private var lastAutoSearchQuery: String = ""
    private var lastAutoSearchResults: List<TrackItem> = emptyList()

    private var activeAttemptTrackUrl: String? = null
    private var activeStreamUrl: String? = null
    private var activeDetails: TrackDetails? = null
    private var fallbackQueue: ArrayDeque<AudioStreamCandidate> = ArrayDeque()
    private val failedStreamUrls = mutableSetOf<String>()
    private var alternateClientTried: Boolean = false
    private var freshExtractionTried: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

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

        // Audio-tuned buffering: faster initial start and faster recovery while keeping instant back-seek
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500
            )
            .setBackBuffer(15_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()

        player.skipSilenceEnabled = settingsStore.settings.value.skipSilence
        player.addListener(playerListener)
        exoPlayer = player
        PlaybackStore.update { it.copy(audioSessionId = player.audioSessionId) }

        val forwardingPlayer = object : ForwardingPlayer(player) {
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
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            PlaybackStore.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startSponsorBlockMonitor()
            } else {
                sponsorBlockMonitorJob?.cancel()
                persistCurrentQueue()
            }
            MusicWidgetProvider.updateAll(this@MusicPlaybackService)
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
                            p.currentPosition,
                            if (dur > 0L) dur else fallback
                        )
                    }
                    PlaybackStore.update { it.copy(isBuffering = false) }
                    scheduleNextTrackPrefetch()
                }
                Player.STATE_IDLE -> PlaybackStore.update { it.copy(isBuffering = false) }
                Player.STATE_ENDED -> playNext(autoAdvance = true)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentTrack = PlaybackStore.state.value.currentTrack
            val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
            val isBadHttp = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
            val isTimeout = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

            if (currentTrack != null && (isBadHttp || isTimeout)) {
                val resumePos = (exoPlayer?.currentPosition ?: PlaybackStore.position.value.positionMs)
                    .coerceAtLeast(0L)
                if (activeAttemptTrackUrl != currentTrack.url) {
                    resetRetryState(currentTrack.url)
                }
                activeStreamUrl?.let { failedStreamUrls.add(it) }

                // Stage 1: Instantly try the next alternate format (e.g. M4A 128k after WebM Opus 160k 403)
                if (isBadHttp && fallbackQueue.isNotEmpty()) {
                    val nextFormat = fallbackQueue.removeFirst()
                    if (nextFormat.url !in failedStreamUrls) {
                        PlaybackStore.update { it.copy(isBuffering = true, playerError = null) }
                        playCandidateStream(currentTrack, nextFormat, resumePos)
                        return
                    }
                }

                // Stage 2: Re-extract preferring alternate InnerTube clients (ANDROID 2AMB / IOS 2AMB / ANDROID_MUSIC)
                if (isBadHttp && !alternateClientTried) {
                    alternateClientTried = true
                    YtMusicRepository.invalidatePlaybackCache(
                        currentTrack.url,
                        settingsStore.settings.value.audioQuality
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

                // Stage 3: One fresh extraction excluding already-failed URLs
                if (!freshExtractionTried) {
                    freshExtractionTried = true
                    YtMusicRepository.invalidatePlaybackCache(
                        currentTrack.url,
                        settingsStore.settings.value.audioQuality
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
                .add(SessionCommand(PlaybackStore.CMD_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(PlaybackStore.CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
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
                    PlaybackStore.state.value.currentTrack?.let { resolveAndPlay(it) }
                }
                PlaybackStore.CMD_PLAY_NEXT -> playNext(autoAdvance = false)
                PlaybackStore.CMD_PLAY_PREVIOUS -> playPrevious()
                PlaybackStore.CMD_SET_SPEED -> {
                    val speed = args.getFloat(PlaybackStore.EXTRA_SPEED, 1.0f).coerceIn(0.5f, 2.0f)
                    exoPlayer?.setPlaybackParameters(PlaybackParameters(speed))
                    PlaybackStore.update { it.copy(playbackSpeed = speed) }
                }
                PlaybackStore.CMD_SET_SLEEP_TIMER -> {
                    val minutes = args.getInt(PlaybackStore.EXTRA_MINUTES, 0)
                    setSleepTimer(if (minutes > 0) minutes else null)
                }
                PlaybackStore.CMD_SET_SKIP_SILENCE -> {
                    val enabled = args.getBoolean(PlaybackStore.EXTRA_ENABLED, false)
                    exoPlayer?.skipSilenceEnabled = enabled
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
        activeDetails = null
        fallbackQueue = ArrayDeque()
        failedStreamUrls.clear()
        alternateClientTried = false
        freshExtractionTried = false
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
        val quality = settingsStore.settings.value.audioQuality
        activeStreamUrl = candidate.url
        val updatedDetails = (activeDetails ?: PlaybackStore.state.value.currentDetails)?.copy(
            audioBitrateKbps = candidate.bitrateKbps,
            audioFormat = candidate.formatName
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
        MusicWidgetProvider.updateAll(this@MusicPlaybackService)
        exoPlayer?.apply {
            if (startPositionMs > 0L) setMediaItem(mediaItem, startPositionMs) else setMediaItem(mediaItem)
            setPlaybackParameters(PlaybackParameters(PlaybackStore.state.value.playbackSpeed))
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
        if (!isRetry) resetRetryState(track.url)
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
                            playerError = null
                        )
                    }
                    persistCurrentQueue(effectiveStartMs)
                    MusicWidgetProvider.updateAll(this@MusicPlaybackService)

                    exoPlayer?.apply {
                        if (effectiveStartMs > 0L) setMediaItem(mediaItem, effectiveStartMs) else setMediaItem(mediaItem)
                        setPlaybackParameters(PlaybackParameters(PlaybackStore.state.value.playbackSpeed))
                        prepare()
                        play()
                    }
                    return@launch
                }

                // Offline-first: play directly from downloaded file if available
                if (!isRetry) {
                    val local = downloadManager.getPlayableLocalEntity(track.url)
                    if (local != null) {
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
                                playerError = null
                            )
                        }
                        persistCurrentQueue(effectiveStartMs)
                        MusicWidgetProvider.updateAll(this@MusicPlaybackService)
                        scheduleSponsorBlockFetch(offlineTrack.url)

                        exoPlayer?.apply {
                            if (effectiveStartMs > 0L) setMediaItem(mediaItem, effectiveStartMs) else setMediaItem(mediaItem)
                            setPlaybackParameters(PlaybackParameters(PlaybackStore.state.value.playbackSpeed))
                            prepare()
                            play()
                        }
                        return@launch
                    }
                }

                val quality = settingsStore.settings.value.audioQuality
                val resolved = repository.resolvePlayback(
                    track = track,
                    audioQuality = quality,
                    useCache = !isRetry,
                    preferAlternateClient = preferAlternateClient,
                    excludeStreamUrls = failedStreamUrls.toSet()
                )
                activeStreamUrl = resolved.streamUrl
                activeDetails = resolved.details
                fallbackQueue = ArrayDeque(resolved.fallbackStreams.filter { it.url !in failedStreamUrls })

                val updatedTrack = track.copy(
                    title = resolved.details.title,
                    artist = resolved.details.artist,
                    thumbnailUrl = resolved.details.thumbnailUrl ?: track.thumbnailUrl,
                    durationSeconds = resolved.details.durationSeconds,
                    uploaderUrl = resolved.details.uploaderUrl ?: track.uploaderUrl
                )

                val metadata = MediaMetadata.Builder()
                    .setTitle(updatedTrack.title)
                    .setArtist(updatedTrack.artist)
                    .setArtworkUri(updatedTrack.thumbnailUrl?.let(Uri::parse))
                    .build()

                val mediaItem = MediaItem.Builder()
                    .setUri(resolved.streamUrl)
                    .setCustomCacheKey(buildStreamCacheKey(updatedTrack.url, quality.name, resolved.details.audioFormat))
                    .setMediaMetadata(metadata)
                    .build()

                val autoplay = settingsStore.settings.value.autoplayRelated
                PlaybackStore.update { state ->
                    val enrichedQueue = when {
                        autoplay && state.queue.size <= 1 && resolved.relatedTracks.isNotEmpty() -> {
                            (listOf(updatedTrack) + resolved.relatedTracks).distinctBy { it.url }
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
                        relatedTracks = resolved.relatedTracks,
                        recommendations = if (resolved.relatedTracks.isNotEmpty()) {
                            resolved.relatedTracks.take(15)
                        } else state.recommendations,
                        recommendationSeedTitle = if (resolved.relatedTracks.isNotEmpty()) {
                            updatedTrack.title
                        } else state.recommendationSeedTitle,
                        isBuffering = false,
                        playerError = null
                    )
                }
                persistCurrentQueue(effectiveStartMs)
                MusicWidgetProvider.updateAll(this@MusicPlaybackService)
                scheduleSponsorBlockFetch(updatedTrack.url)

                exoPlayer?.apply {
                    if (effectiveStartMs > 0L) {
                        setMediaItem(mediaItem, effectiveStartMs)
                    } else {
                        setMediaItem(mediaItem)
                    }
                    setPlaybackParameters(PlaybackParameters(PlaybackStore.state.value.playbackSpeed))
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
        val quality = settingsStore.settings.value.audioQuality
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
        val state = PlaybackStore.state.value
        if (autoAdvance && state.isRepeatOne && state.currentTrack != null) {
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

    private fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            PlaybackStore.update { it.copy(sleepTimerRemainingSec = null) }
            return
        }
        sleepTimerJob = serviceScope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                PlaybackStore.update { it.copy(sleepTimerRemainingSec = remaining) }
                delay(1000L)
                remaining--
            }
            exoPlayer?.pause()
            PlaybackStore.update { it.copy(sleepTimerRemainingSec = null) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentQueue()
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        persistCurrentQueue()
        resetSponsorBlock()
        resolveJob?.cancel()
        prefetchJob?.cancel()
        sleepTimerJob?.cancel()
        serviceScope.cancel()
        exoPlayer?.removeListener(playerListener)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }
}

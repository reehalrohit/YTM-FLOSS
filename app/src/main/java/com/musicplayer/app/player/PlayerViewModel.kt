package com.musicplayer.app.player

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.musicplayer.app.data.LibraryStore
import com.musicplayer.app.data.LyricsRepository
import com.musicplayer.app.data.LyricsResult
import com.musicplayer.app.data.TrackDetails
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.data.YtMusicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class MoodCategory(val label: String, val query: String)

data class PlayerUiState(
    val selectedTab: Int = 0, // 0 = Home, 1 = Search, 2 = Library
    val selectedMood: String = "All",
    val isHomeLoading: Boolean = true,
    val isMoodLoading: Boolean = false,
    val homeError: String? = null,
    val indiaCharts: List<TrackItem> = emptyList(),
    val globalCharts: List<TrackItem> = emptyList(),
    val quickPicks: List<TrackItem> = emptyList(),
    val moodTracks: List<TrackItem> = emptyList(),
    val recommendations: List<TrackItem> = emptyList(),
    val recommendationSeedTitle: String? = null,

    val likedTracks: List<TrackItem> = emptyList(),
    val recentTracks: List<TrackItem> = emptyList(),
    val likedUrls: Set<String> = emptySet(),

    val query: String = "",
    val searchResults: List<TrackItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,

    val currentTrack: TrackItem? = null,
    val currentDetails: TrackDetails? = null,
    val queue: List<TrackItem> = emptyList(),
    val currentIndex: Int = -1,
    val relatedTracks: List<TrackItem> = emptyList(),

    val lyrics: LyricsResult = LyricsResult(),
    val isLyricsLoading: Boolean = false,

    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val isRepeatOne: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val isPlayerExpanded: Boolean = false,
    val playerError: String? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    val moods = listOf(
        MoodCategory("All", ""),
        MoodCategory("Punjabi", "Top Punjabi Songs Hits"),
        MoodCategory("Hindi", "Top Bollywood Hindi Songs"),
        MoodCategory("Hip-Hop", "Desi Hip Hop Rap Hits"),
        MoodCategory("Lo-Fi", "Hindi Punjabi Lofi Chill Beats"),
        MoodCategory("Workout", "High Energy Punjabi Gym Workout Songs"),
        MoodCategory("90s Retro", "90s Bollywood Evergreen Hit Songs")
    )

    private val repository = YtMusicRepository()
    private val lyricsRepository = LyricsRepository()
    private val libraryStore = LibraryStore(application)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var resolveJob: Job? = null
    private var lyricsJob: Job? = null
    private var sleepTimerJob: Job? = null

    init {
        val liked = libraryStore.getLikedTracks()
        val recent = libraryStore.getRecentTracks()
        _uiState.update {
            it.copy(
                likedTracks = liked,
                likedUrls = liked.map { t -> t.url }.toSet(),
                recentTracks = recent
            )
        }
        connectMediaController(application)
        loadHome()
        startProgressTicker()
    }

    private fun connectMediaController(application: Application) {
        val sessionToken = SessionToken(
            application,
            ComponentName(application, MusicPlaybackService::class.java)
        )
        controllerFuture = MediaController.Builder(application, sessionToken).buildAsync()
        controllerFuture?.addListener(
            {
                mediaController = controllerFuture?.get()?.apply {
                    setPlaybackParameters(PlaybackParameters(_uiState.value.playbackSpeed))
                    addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _uiState.update { it.copy(isPlaying = isPlaying) }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            when (playbackState) {
                                Player.STATE_BUFFERING -> _uiState.update { it.copy(isBuffering = true) }
                                Player.STATE_READY -> _uiState.update { it.copy(isBuffering = false) }
                                Player.STATE_ENDED -> playNext(autoAdvance = true)
                            }
                        }
                    })
                }
            },
            ContextCompat.getMainExecutor(application)
        )
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (true) {
                mediaController?.let { controller ->
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration
                    _uiState.update { state ->
                        val fallbackDur =
                            ((state.currentTrack?.durationSeconds ?: 0L) * 1000L).coerceAtLeast(0L)
                        state.copy(
                            currentPositionMs = pos,
                            durationMs = if (dur > 0L) dur else fallbackDur
                        )
                    }
                }
                delay(350L)
            }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun loadHome() {
        viewModelScope.launch {
            _uiState.update { it.copy(isHomeLoading = true, homeError = null) }
            runCatching { repository.loadHomeFeed() }
                .onSuccess { feed ->
                    _uiState.update {
                        it.copy(
                            isHomeLoading = false,
                            indiaCharts = feed.indiaCharts,
                            globalCharts = feed.globalCharts,
                            quickPicks = feed.quickPicks
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isHomeLoading = false, homeError = err.message ?: "Failed to load charts")
                    }
                }
        }
    }

    fun selectMood(mood: MoodCategory) {
        _uiState.update { it.copy(selectedMood = mood.label) }
        if (mood.label == "All") return

        viewModelScope.launch {
            _uiState.update { it.copy(isMoodLoading = true, homeError = null) }
            runCatching { repository.searchSongs(mood.query) }
                .onSuccess { tracks ->
                    _uiState.update { it.copy(isMoodLoading = false, moodTracks = tracks) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isMoodLoading = false, homeError = err.message ?: "Could not load ${mood.label}")
                    }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun clearQuery() {
        _uiState.update { it.copy(query = "", searchResults = emptyList(), searchError = null) }
    }

    fun search() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null) }
            runCatching { repository.searchSongs(q) }
                .onSuccess { tracks ->
                    _uiState.update { it.copy(searchResults = tracks, isSearching = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSearching = false, searchError = err.message ?: "Search failed")
                    }
                }
        }
    }

    fun toggleLike(track: TrackItem) {
        val updated = libraryStore.toggleLike(track)
        _uiState.update {
            it.copy(
                likedTracks = updated,
                likedUrls = updated.map { t -> t.url }.toSet()
            )
        }
    }

    fun clearHistory() {
        libraryStore.clearRecent()
        _uiState.update { it.copy(recentTracks = emptyList()) }
    }

    fun playTrack(
        track: TrackItem,
        sourceList: List<TrackItem> = emptyList(),
        openPlayer: Boolean = true
    ) {
        val currentState = _uiState.value
        val newQueue = when {
            sourceList.isNotEmpty() -> {
                if (sourceList.any { it.url == track.url }) sourceList else listOf(track) + sourceList
            }
            currentState.queue.any { it.url == track.url } -> currentState.queue
            else -> listOf(track)
        }
        val newIndex = newQueue.indexOfFirst { it.url == track.url }.coerceAtLeast(0)
        val updatedRecent = libraryStore.recordRecent(track)

        _uiState.update {
            it.copy(
                currentTrack = track,
                currentDetails = null,
                queue = newQueue,
                currentIndex = newIndex,
                recentTracks = updatedRecent,
                lyrics = LyricsResult(),
                isBuffering = true,
                currentPositionMs = 0L,
                durationMs = (track.durationSeconds * 1000L).coerceAtLeast(0L),
                isPlayerExpanded = if (openPlayer) true else it.isPlayerExpanded,
                playerError = null
            )
        }

        loadLyrics(track.title, track.artist)

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            runCatching { repository.resolvePlayback(track) }
                .onSuccess { resolved ->
                    val updatedTrack = track.copy(
                        title = resolved.details.title,
                        artist = resolved.details.artist,
                        thumbnailUrl = resolved.details.thumbnailUrl ?: track.thumbnailUrl,
                        durationSeconds = resolved.details.durationSeconds
                    )

                    val metadata = MediaMetadata.Builder()
                        .setTitle(updatedTrack.title)
                        .setArtist(updatedTrack.artist)
                        .setArtworkUri(updatedTrack.thumbnailUrl?.let(Uri::parse))
                        .build()

                    val mediaItem = MediaItem.Builder()
                        .setUri(resolved.streamUrl)
                        .setMediaMetadata(metadata)
                        .build()

                    mediaController?.apply {
                        setMediaItem(mediaItem)
                        setPlaybackParameters(PlaybackParameters(_uiState.value.playbackSpeed))
                        prepare()
                        play()
                    }

                    _uiState.update { state ->
                        val enrichedQueue = if (state.queue.size <= 1 && resolved.relatedTracks.isNotEmpty()) {
                            (listOf(updatedTrack) + resolved.relatedTracks).distinctBy { it.url }
                        } else {
                            state.queue
                        }
                        state.copy(
                            currentTrack = updatedTrack,
                            currentDetails = resolved.details,
                            queue = enrichedQueue,
                            relatedTracks = resolved.relatedTracks,
                            recommendations = if (resolved.relatedTracks.isNotEmpty()) {
                                resolved.relatedTracks.take(15)
                            } else state.recommendations,
                            recommendationSeedTitle = if (resolved.relatedTracks.isNotEmpty()) {
                                updatedTrack.title
                            } else state.recommendationSeedTitle,
                            isBuffering = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBuffering = false, playerError = err.message ?: "Stream extraction failed")
                    }
                }
        }
    }

    fun loadLyrics(title: String, artist: String) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLyricsLoading = true) }
            val result = runCatching { lyricsRepository.fetchLyrics(title, artist) }
                .getOrDefault(LyricsResult())
            _uiState.update { it.copy(lyrics = result, isLyricsLoading = false) }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackParameters(PlaybackParameters(clamped))
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            return
        }
        sleepTimerJob = viewModelScope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
                delay(1000L)
                remaining--
            }
            mediaController?.pause()
            _uiState.update { it.copy(sleepTimerRemainingSec = null) }
        }
    }

    fun togglePlayPause() {
        mediaController?.let { controller ->
            if (controller.isPlaying) controller.pause() else controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update { it.copy(currentPositionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun playNext(autoAdvance: Boolean = false) {
        val state = _uiState.value
        if (autoAdvance && state.isRepeatOne && state.currentTrack != null) {
            seekTo(0L)
            mediaController?.play()
            return
        }

        val queue = state.queue
        if (queue.isEmpty()) return

        val nextIndex = when {
            state.isShuffleEnabled && queue.size > 1 -> {
                var idx = Random.nextInt(queue.size)
                if (idx == state.currentIndex) idx = (idx + 1) % queue.size
                idx
            }
            state.currentIndex + 1 < queue.size -> state.currentIndex + 1
            state.relatedTracks.isNotEmpty() -> {
                playTrack(state.relatedTracks.first(), state.relatedTracks, openPlayer = false)
                return
            }
            else -> 0
        }
        playTrack(queue[nextIndex], queue, openPlayer = false)
    }

    fun playPrevious() {
        val state = _uiState.value
        if (state.currentPositionMs > 3000L) {
            seekTo(0L)
            return
        }
        val prevIndex = state.currentIndex - 1
        if (prevIndex >= 0 && prevIndex < state.queue.size) {
            playTrack(state.queue[prevIndex], state.queue, openPlayer = false)
        } else {
            seekTo(0L)
        }
    }

    fun toggleShuffle() {
        _uiState.update { it.copy(isShuffleEnabled = !it.isShuffleEnabled) }
    }

    fun toggleRepeatOne() {
        _uiState.update { it.copy(isRepeatOne = !it.isRepeatOne) }
    }

    fun expandPlayer() {
        if (_uiState.value.currentTrack != null) {
            _uiState.update { it.copy(isPlayerExpanded = true) }
        }
    }

    fun collapsePlayer() {
        _uiState.update { it.copy(isPlayerExpanded = false) }
    }

    override fun onCleared() {
        resolveJob?.cancel()
        lyricsJob?.cancel()
        sleepTimerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}

package com.musicplayer.app.player

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.musicplayer.app.data.LibraryStore
import com.musicplayer.app.data.LyricsRepository
import com.musicplayer.app.data.LyricsResult
import com.musicplayer.app.data.TrackDetails
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.data.YtMusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val hasSearched: Boolean = false,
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

    val playbackPosition: StateFlow<PlaybackPosition> = PlaybackStore.position

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingPlayCommand: Boolean = false
    private var pendingSpeed: Float? = null
    private var pendingSleepMinutes: Int? = null
    private var lastLyricsTrackUrl: String? = null

    private var homeJob: Job? = null
    private var moodJob: Job? = null
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null

    init {
        loadLibraryFromDisk()
        observePlaybackStore()
        observeProgressWhilePlaying()
        connectMediaController(application)
        loadHome()
    }

    private fun loadLibraryFromDisk() {
        viewModelScope.launch {
            val (liked, recent) = withContext(Dispatchers.IO) {
                libraryStore.getLikedTracks() to libraryStore.getRecentTracks()
            }
            _uiState.update {
                it.copy(
                    likedTracks = liked,
                    likedUrls = liked.map { t -> t.url }.toSet(),
                    recentTracks = recent
                )
            }
        }
    }

    private fun observePlaybackStore() {
        viewModelScope.launch {
            PlaybackStore.state.collect { playback ->
                val trackChanged = playback.currentTrack?.url != lastLyricsTrackUrl
                if (trackChanged && playback.currentTrack != null) {
                    lastLyricsTrackUrl = playback.currentTrack.url
                    loadLyrics(playback.currentTrack.title, playback.currentTrack.artist)
                    recordRecentAsync(playback.currentTrack)
                }

                _uiState.update { state ->
                    state.copy(
                        currentTrack = playback.currentTrack,
                        currentDetails = playback.currentDetails,
                        queue = playback.queue,
                        currentIndex = playback.currentIndex,
                        relatedTracks = playback.relatedTracks,
                        recommendations = playback.recommendations,
                        recommendationSeedTitle = playback.recommendationSeedTitle,
                        isPlaying = playback.isPlaying,
                        isBuffering = playback.isBuffering,
                        isShuffleEnabled = playback.isShuffleEnabled,
                        isRepeatOne = playback.isRepeatOne,
                        playbackSpeed = playback.playbackSpeed,
                        sleepTimerRemainingSec = playback.sleepTimerRemainingSec,
                        playerError = playback.playerError
                    )
                }
            }
        }
    }

    private fun observeProgressWhilePlaying() {
        viewModelScope.launch {
            PlaybackStore.state
                .map { it.isPlaying }
                .distinctUntilChanged()
                .collectLatest { isPlaying ->
                    if (!isPlaying) return@collectLatest
                    while (true) {
                        mediaController?.let { controller ->
                            val fallbackDur =
                                ((PlaybackStore.state.value.currentTrack?.durationSeconds ?: 0L) * 1000L)
                            val dur = controller.duration
                            PlaybackStore.updatePosition(
                                positionMs = controller.currentPosition,
                                durationMs = if (dur > 0L) dur else fallbackDur
                            )
                        }
                        delay(500L)
                    }
                }
        }
    }

    private fun connectMediaController(application: Application) {
        val sessionToken = SessionToken(
            application,
            ComponentName(application, MusicPlaybackService::class.java)
        )
        val future = MediaController.Builder(application, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { controller ->
                        mediaController = controller
                        val fallbackDur =
                            ((PlaybackStore.state.value.currentTrack?.durationSeconds ?: 0L) * 1000L)
                        val dur = controller.duration
                        PlaybackStore.updatePosition(
                            controller.currentPosition,
                            if (dur > 0L) dur else fallbackDur
                        )
                        if (pendingPlayCommand) {
                            pendingPlayCommand = false
                            sendCustomCommand(PlaybackStore.CMD_PLAY_CURRENT)
                        }
                        pendingSpeed?.let { speed ->
                            pendingSpeed = null
                            sendCustomCommand(
                                PlaybackStore.CMD_SET_SPEED,
                                Bundle().apply { putFloat(PlaybackStore.EXTRA_SPEED, speed) }
                            )
                        }
                        pendingSleepMinutes?.let { mins ->
                            pendingSleepMinutes = null
                            sendCustomCommand(
                                PlaybackStore.CMD_SET_SLEEP_TIMER,
                                Bundle().apply { putInt(PlaybackStore.EXTRA_MINUTES, mins) }
                            )
                        }
                    }
                    .onFailure { err ->
                        PlaybackStore.update {
                            it.copy(
                                isBuffering = false,
                                playerError = err.message ?: "Could not connect to playback service"
                            )
                        }
                    }
            },
            ContextCompat.getMainExecutor(application)
        )
    }

    private fun sendCustomCommand(action: String, args: Bundle = Bundle.EMPTY) {
        mediaController?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _uiState.update { it.copy(isHomeLoading = true, homeError = null) }
            try {
                val feed = repository.loadHomeFeed()
                _uiState.update {
                    it.copy(
                        isHomeLoading = false,
                        indiaCharts = feed.indiaCharts,
                        globalCharts = feed.globalCharts,
                        quickPicks = feed.quickPicks
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(isHomeLoading = false, homeError = err.message ?: "Failed to load charts")
                }
            }
        }
    }

    fun selectMood(mood: MoodCategory) {
        moodJob?.cancel()
        _uiState.update { it.copy(selectedMood = mood.label, isMoodLoading = false, homeError = null) }
        if (mood.label == "All") return

        moodJob = viewModelScope.launch {
            _uiState.update { it.copy(isMoodLoading = true, homeError = null) }
            try {
                val tracks = repository.searchSongs(mood.query)
                _uiState.update { it.copy(isMoodLoading = false, moodTracks = tracks) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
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
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                hasSearched = false,
                searchResults = emptyList(),
                isSearching = false,
                searchError = null
            )
        }
    }

    fun search() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, hasSearched = true, searchError = null) }
            try {
                val tracks = repository.searchSongs(q)
                _uiState.update { it.copy(searchResults = tracks, isSearching = false) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(isSearching = false, searchError = err.message ?: "Search failed")
                }
            }
        }
    }

    fun toggleLike(track: TrackItem) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                libraryStore.toggleLike(track)
            }
            _uiState.update {
                it.copy(
                    likedTracks = updated,
                    likedUrls = updated.map { t -> t.url }.toSet()
                )
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                libraryStore.clearRecent()
            }
            _uiState.update { it.copy(recentTracks = emptyList()) }
        }
    }

    private fun recordRecentAsync(track: TrackItem) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                libraryStore.recordRecent(track)
            }
            _uiState.update { it.copy(recentTracks = updated) }
        }
    }

    fun playTrack(
        track: TrackItem,
        sourceList: List<TrackItem> = emptyList(),
        openPlayer: Boolean = true
    ) {
        _uiState.update {
            it.copy(
                lyrics = LyricsResult(),
                isPlayerExpanded = if (openPlayer) true else it.isPlayerExpanded
            )
        }
        PlaybackStore.prepareTrack(track, sourceList)

        val controller = mediaController
        if (controller != null) {
            sendCustomCommand(PlaybackStore.CMD_PLAY_CURRENT)
        } else {
            pendingPlayCommand = true
        }
    }

    fun loadLyrics(title: String, artist: String) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLyricsLoading = true) }
            val result = try {
                lyricsRepository.fetchLyrics(title, artist)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                LyricsResult()
            }
            _uiState.update { it.copy(lyrics = result, isLyricsLoading = false) }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        PlaybackStore.update { it.copy(playbackSpeed = clamped) }
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_SPEED,
                Bundle().apply { putFloat(PlaybackStore.EXTRA_SPEED, clamped) }
            )
        } else {
            pendingSpeed = clamped
        }
    }

    fun setSleepTimer(minutes: Int?) {
        val value = minutes?.takeIf { it > 0 } ?: 0
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_SLEEP_TIMER,
                Bundle().apply { putInt(PlaybackStore.EXTRA_MINUTES, value) }
            )
        } else {
            pendingSleepMinutes = value
        }
    }

    fun togglePlayPause() {
        mediaController?.let { controller ->
            if (controller.isPlaying) controller.pause() else controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(clamped)
        PlaybackStore.updatePosition(clamped, PlaybackStore.position.value.durationMs)
    }

    fun playNext() {
        if (mediaController != null) {
            sendCustomCommand(PlaybackStore.CMD_PLAY_NEXT)
        } else {
            val next = PlaybackStore.selectNextTrack() ?: return
            playTrack(next, PlaybackStore.state.value.queue, openPlayer = false)
        }
    }

    fun playPrevious() {
        if (mediaController != null) {
            sendCustomCommand(PlaybackStore.CMD_PLAY_PREVIOUS)
        } else {
            seekTo(0L)
        }
    }

    fun toggleShuffle() {
        PlaybackStore.update { it.copy(isShuffleEnabled = !it.isShuffleEnabled) }
    }

    fun toggleRepeatOne() {
        PlaybackStore.update { it.copy(isRepeatOne = !it.isRepeatOne) }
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
        homeJob?.cancel()
        moodJob?.cancel()
        searchJob?.cancel()
        lyricsJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        super.onCleared()
    }
}

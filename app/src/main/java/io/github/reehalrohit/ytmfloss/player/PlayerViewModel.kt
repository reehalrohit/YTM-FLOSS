package io.github.reehalrohit.ytmfloss.player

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
import io.github.reehalrohit.ytmfloss.data.AccountState
import io.github.reehalrohit.ytmfloss.data.AlbumDetails
import io.github.reehalrohit.ytmfloss.data.AlbumItem
import io.github.reehalrohit.ytmfloss.data.AppSettings
import io.github.reehalrohit.ytmfloss.data.ArtistDetails
import io.github.reehalrohit.ytmfloss.data.ArtistItem
import io.github.reehalrohit.ytmfloss.data.AudioFxSettings
import io.github.reehalrohit.ytmfloss.data.AudioFxStore
import io.github.reehalrohit.ytmfloss.data.AudioQuality
import io.github.reehalrohit.ytmfloss.data.BackupCodec
import io.github.reehalrohit.ytmfloss.data.BackupPlaylist
import io.github.reehalrohit.ytmfloss.data.ContentFilter
import io.github.reehalrohit.ytmfloss.data.DeepLinkParser
import io.github.reehalrohit.ytmfloss.data.DeepLinkTarget
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.DownloadTransferInfo
import io.github.reehalrohit.ytmfloss.data.DownloadedTrackEntity
import io.github.reehalrohit.ytmfloss.data.EqPreset
import io.github.reehalrohit.ytmfloss.data.ExternalLinkResolver
import io.github.reehalrohit.ytmfloss.data.LibraryStore
import io.github.reehalrohit.ytmfloss.data.ListeningStatsStore
import io.github.reehalrohit.ytmfloss.data.ListeningStatsSummary
import io.github.reehalrohit.ytmfloss.data.LocalAudioScanner
import io.github.reehalrohit.ytmfloss.data.LyricsExtrasStore
import io.github.reehalrohit.ytmfloss.data.LyricsRepository
import io.github.reehalrohit.ytmfloss.data.LyricsResult
import io.github.reehalrohit.ytmfloss.data.PlaylistImportCodec
import io.github.reehalrohit.ytmfloss.data.PlaylistSortOrder
import io.github.reehalrohit.ytmfloss.data.PlaylistSummary
import io.github.reehalrohit.ytmfloss.data.QueuePersistenceStore
import io.github.reehalrohit.ytmfloss.data.RestoreSummary
import io.github.reehalrohit.ytmfloss.data.SearchHistoryStore
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.data.TrackDetails
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.data.TrackStat
import io.github.reehalrohit.ytmfloss.data.YtAccountStore
import io.github.reehalrohit.ytmfloss.data.YtMusicRepository
import io.github.reehalrohit.ytmfloss.data.YtMusicSyncClient
import kotlinx.coroutines.CancellationException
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

data class MoodCategory(val label: String, val query: String)

data class PlayerUiState(
    val selectedTab: Int = 0, // 0 = Home, 1 = Search, 2 = Library
    val selectedMood: String = "All",
    val isHomeLoading: Boolean = true,
    val isHomeRefreshing: Boolean = false,
    val isMoodLoading: Boolean = false,
    val homeError: String? = null,
    val regionalCharts: List<TrackItem> = emptyList(),
    val globalCharts: List<TrackItem> = emptyList(),
    val quickPicks: List<TrackItem> = emptyList(),
    val moodTracks: List<TrackItem> = emptyList(),
    val recommendations: List<TrackItem> = emptyList(),
    val recommendationSeedTitle: String? = null,
    val audiusTrending: List<TrackItem> = emptyList(),

    val settings: AppSettings = AppSettings(),
    val accountState: AccountState = AccountState(),
    val isSyncingAccount: Boolean = false,

    val likedTracks: List<TrackItem> = emptyList(),
    val recentTracks: List<TrackItem> = emptyList(),
    val likedUrls: Set<String> = emptySet(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val activePlaylistId: Long? = null,
    val activePlaylistTracks: List<TrackItem> = emptyList(),

    val downloads: List<DownloadedTrackEntity> = emptyList(),
    val downloadedUrls: Set<String> = emptySet(),
    val downloadingProgress: Map<String, Int> = emptyMap(),
    val activeDownloadTransfers: Map<String, DownloadTransferInfo> = emptyMap(),
    val failedDownloads: List<DownloadTransferInfo> = emptyList(),
    val localTracks: List<TrackItem> = emptyList(),
    val isLoadingLocal: Boolean = false,
    val listeningStats: ListeningStatsSummary = ListeningStatsSummary(),

    val query: String = "",
    val searchFilter: Int = 0, // 0 = Songs (YT), 1 = Artists, 2 = Audius Open
    val searchHistory: List<String> = emptyList(),
    val searchSuggestions: List<String> = emptyList(),
    val showSuggestions: Boolean = false,
    val hasSearched: Boolean = false,
    val searchResults: List<TrackItem> = emptyList(),
    val artistResults: List<ArtistItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,

    val activeArtist: ArtistDetails? = null,
    val activeArtistUrl: String? = null,
    val activeArtistFallbackName: String? = null,
    val isArtistLoading: Boolean = false,
    val artistError: String? = null,

    val activeAlbum: AlbumDetails? = null,
    val activeAlbumTarget: AlbumItem? = null,
    val isAlbumLoading: Boolean = false,
    val albumError: String? = null,

    val audioFxSettings: AudioFxSettings = AudioFxSettings(),
    val rawTrackStats: Map<String, TrackStat> = emptyMap(),

    val currentTrack: TrackItem? = null,
    val currentDetails: TrackDetails? = null,
    val queue: List<TrackItem> = emptyList(),
    val currentIndex: Int = -1,
    val relatedTracks: List<TrackItem> = emptyList(),

    val lyrics: LyricsResult = LyricsResult(),
    val lyricsOffsetMs: Long = 0L,
    val isLyricsLoading: Boolean = false,

    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val audioSessionId: Int = 0,
    val pipelineStats: AudioPipelineStats = AudioPipelineStats(),
    val isPlayerExpanded: Boolean = false,
    val playerError: String? = null,
    val userMessage: String? = null,
    val isVideoPlaying: Boolean = false
) {
    val isRepeatOne: Boolean get() = repeatMode == RepeatMode.ONE
}

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    val moods = listOf(
        MoodCategory("All", ""),
        MoodCategory("Punjabi", "Top Punjabi Songs Hits"),
        MoodCategory("Hindi", "Top Bollywood Hindi Songs"),
        MoodCategory("Hip-Hop", "Desi Hip Hop Rap Hits"),
        MoodCategory("Lo-Fi", "Hindi Punjabi Lofi Chill Beats"),
        MoodCategory("Workout", "High Energy Gym Workout Songs"),
        MoodCategory("90s Retro", "90s Bollywood Evergreen Hit Songs")
    )

    private val repository = YtMusicRepository()
    private val lyricsRepository = LyricsRepository()
    private val libraryStore = LibraryStore(application)
    private val settingsStore = SettingsStore.getInstance(application)
    private val searchHistoryStore = SearchHistoryStore.getInstance(application)
    private val downloadManager = DownloadManager.getInstance(application)
    private val accountStore = YtAccountStore.getInstance(application)
    private val syncClient = YtMusicSyncClient(accountStore, libraryStore)
    private val queuePersistenceStore = QueuePersistenceStore.getInstance(application)
    private val listeningStatsStore = ListeningStatsStore.getInstance(application)
    private val lyricsExtrasStore = LyricsExtrasStore.getInstance(application)
    private val audioFxStore = AudioFxStore.getInstance(application)

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            settings = settingsStore.settings.value,
            accountState = accountStore.accountState.value,
            searchHistory = searchHistoryStore.history.value,
            listeningStats = listeningStatsStore.summary.value,
            rawTrackStats = listeningStatsStore.rawStats.value,
            audioFxSettings = audioFxStore.settings.value
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val playbackPosition: StateFlow<PlaybackPosition> = PlaybackStore.position

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingPlayCommand: Boolean = false
    private var pendingSpeed: Float? = null
    private var pendingPitch: Float? = null
    private var pendingSleepMinutes: Int? = null
    private var pendingSkipSilence: Boolean? = null
    private var pendingCrossfadeSeconds: Int? = null
    private var pendingAudioOffload: Boolean? = null
    private var lastLyricsTrackUrl: String? = null
    private var lastRecordedStatKey: String? = null

    private var homeJob: Job? = null
    private var moodJob: Job? = null
    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private var lyricsJob: Job? = null
    private var activePlaylistJob: Job? = null
    private var artistJob: Job? = null
    private var albumJob: Job? = null

    init {
        restorePersistedQueueIfIdle()
        observeSettings()
        observeAudioFx()
        observeSearchHistory()
        observeListeningStats()
        observeAccount()
        observeLibraryDatabase()
        observeDownloads()
        observePlaybackStore()
        observeProgressWhilePlaying()
        connectMediaController(application)
        loadHome()
    }

    private fun observeAudioFx() {
        viewModelScope.launch {
            audioFxStore.settings.collect { fx ->
                _uiState.update { it.copy(audioFxSettings = fx) }
            }
        }
    }

    private fun observeListeningStats() {
        viewModelScope.launch {
            listeningStatsStore.summary.collect { summary ->
                _uiState.update { it.copy(listeningStats = summary) }
            }
        }
        viewModelScope.launch {
            listeningStatsStore.rawStats.collect { raw ->
                _uiState.update { it.copy(rawTrackStats = raw) }
            }
        }
    }

    private fun restorePersistedQueueIfIdle() {
        if (PlaybackStore.state.value.currentTrack != null) return
        val persisted = queuePersistenceStore.load() ?: return
        PlaybackStore.restorePersistedQueue(
            queue = persisted.queue,
            currentIndex = persisted.currentIndex,
            positionMs = persisted.positionMs
        )
    }

    private fun observeSearchHistory() {
        viewModelScope.launch {
            searchHistoryStore.history.collect { history ->
                _uiState.update { it.copy(searchHistory = history) }
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    private fun observeAccount() {
        viewModelScope.launch {
            accountStore.accountState.collect { account ->
                _uiState.update { it.copy(accountState = account) }
            }
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            libraryStore.downloadsFlow.collect { list ->
                _uiState.update {
                    it.copy(
                        downloads = list,
                        downloadedUrls = list.map { d -> d.url }.toSet()
                    )
                }
            }
        }
        viewModelScope.launch {
            downloadManager.progress.collect { progressMap ->
                _uiState.update { it.copy(downloadingProgress = progressMap) }
            }
        }
        viewModelScope.launch {
            downloadManager.activeTransfers.collect { transfers ->
                _uiState.update { it.copy(activeDownloadTransfers = transfers) }
            }
        }
        viewModelScope.launch {
            downloadManager.failedDownloads.collect { failed ->
                _uiState.update { it.copy(failedDownloads = failed) }
            }
        }
    }

    private fun observeLibraryDatabase() {
        viewModelScope.launch {
            libraryStore.migrateLegacyPrefsIfNeeded()
        }
        viewModelScope.launch {
            libraryStore.likedTracksFlow.collect { liked ->
                _uiState.update {
                    it.copy(
                        likedTracks = liked,
                        likedUrls = liked.map { t -> t.url }.toSet()
                    )
                }
            }
        }
        viewModelScope.launch {
            libraryStore.recentTracksFlow.collect { recent ->
                _uiState.update { it.copy(recentTracks = recent) }
            }
        }
        viewModelScope.launch {
            libraryStore.playlistsFlow.collect { playlists ->
                _uiState.update { state ->
                    val stillExists = state.activePlaylistId == null ||
                        playlists.any { it.id == state.activePlaylistId }
                    state.copy(
                        playlists = playlists,
                        activePlaylistId = if (stillExists) state.activePlaylistId else null,
                        activePlaylistTracks = if (stillExists) state.activePlaylistTracks else emptyList()
                    )
                }
            }
        }
    }

    private fun observePlaybackStore() {
        viewModelScope.launch {
            PlaybackStore.state.collect { playback ->
                val curTrack = playback.currentTrack
                val trackChanged = curTrack?.url != lastLyricsTrackUrl
                if (trackChanged && curTrack != null) {
                    lastLyricsTrackUrl = curTrack.url
                    loadLyrics(curTrack.title, curTrack.artist)
                    if (!LocalAudioScanner.isLocalContentUri(curTrack.url)) {
                        viewModelScope.launch { libraryStore.recordRecent(curTrack) }
                    }
                }
                if (curTrack != null && playback.isPlaying && curTrack.url != lastRecordedStatKey) {
                    lastRecordedStatKey = curTrack.url
                    listeningStatsStore.recordPlay(curTrack)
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
                        repeatMode = playback.repeatMode,
                        playbackSpeed = playback.playbackSpeed,
                        playbackPitch = playback.playbackPitch,
                        sleepTimerRemainingSec = playback.sleepTimerRemainingSec,
                        sleepTimerEndOfTrack = playback.sleepTimerEndOfTrack,
                        audioSessionId = playback.audioSessionId,
                        pipelineStats = playback.pipelineStats,
                        playerError = playback.playerError,
                        isVideoPlaying = playback.isVideoPlaying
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
                                durationMs = if (dur > 0L) dur else fallbackDur,
                                bufferedPositionMs = controller.bufferedPosition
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
                            positionMs = controller.currentPosition,
                            durationMs = if (dur > 0L) dur else fallbackDur,
                            bufferedPositionMs = controller.bufferedPosition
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
                        pendingSkipSilence?.let { enabled ->
                            pendingSkipSilence = null
                            sendCustomCommand(
                                PlaybackStore.CMD_SET_SKIP_SILENCE,
                                Bundle().apply { putBoolean(PlaybackStore.EXTRA_ENABLED, enabled) }
                            )
                        }
                        pendingCrossfadeSeconds?.let { sec ->
                            pendingCrossfadeSeconds = null
                            sendCustomCommand(
                                PlaybackStore.CMD_SET_CROSSFADE,
                                Bundle().apply { putInt(PlaybackStore.EXTRA_SECONDS, sec) }
                            )
                        }
                        pendingPitch?.let { pitch ->
                            pendingPitch = null
                            sendCustomCommand(
                                PlaybackStore.CMD_SET_PITCH,
                                Bundle().apply { putFloat(PlaybackStore.EXTRA_PITCH, pitch) }
                            )
                        }
                        pendingAudioOffload?.let { enabled ->
                            pendingAudioOffload = null
                            sendCustomCommand(
                                PlaybackStore.CMD_SET_AUDIO_OFFLOAD,
                                Bundle().apply { putBoolean(PlaybackStore.EXTRA_ENABLED, enabled) }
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

    fun loadHome(isRefresh: Boolean = false) {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isHomeLoading = !isRefresh,
                    isHomeRefreshing = isRefresh,
                    homeError = null
                )
            }
            try {
                val region = settingsStore.settings.value.region
                launch(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        io.github.reehalrohit.ytmfloss.data.MultiSourceResolver.refreshRemoteSourcesIfStale()
                    }
                    val trending = runCatching {
                        io.github.reehalrohit.ytmfloss.data.MultiSourceResolver.fetchAudiusTrending(12)
                    }.getOrDefault(emptyList())
                    if (trending.isNotEmpty()) {
                        _uiState.update { it.copy(audiusTrending = trending) }
                    }
                }
                val feed = repository.loadHomeFeed(region, forceRefresh = isRefresh)
                _uiState.update {
                    it.copy(
                        isHomeLoading = false,
                        isHomeRefreshing = false,
                        regionalCharts = feed.regionalCharts,
                        globalCharts = feed.globalCharts,
                        quickPicks = feed.quickPicks
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(
                        isHomeLoading = false,
                        isHomeRefreshing = false,
                        homeError = err.message ?: "Failed to load charts"
                    )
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
        suggestionJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(searchSuggestions = emptyList(), showSuggestions = false) }
            return
        }
        _uiState.update { it.copy(showSuggestions = true) }
        suggestionJob = viewModelScope.launch {
            delay(250L)
            val list = repository.getSearchSuggestions(trimmed)
            if (_uiState.value.query.trim() == trimmed && _uiState.value.showSuggestions) {
                _uiState.update { it.copy(searchSuggestions = list) }
            }
        }
    }

    fun selectSearchFilter(filterIndex: Int) {
        if (_uiState.value.searchFilter == filterIndex) return
        _uiState.update { it.copy(searchFilter = filterIndex, searchError = null) }
        if (filterIndex != 3 && _uiState.value.query.trim().isNotEmpty()) {
            search()
        }
    }

    fun clearQuery() {
        searchJob?.cancel()
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                searchSuggestions = emptyList(),
                showSuggestions = false,
                hasSearched = false,
                searchResults = emptyList(),
                artistResults = emptyList(),
                isSearching = false,
                searchError = null
            )
        }
    }

    fun fillSearchSuggestion(suggestion: String) {
        onQueryChange(suggestion)
    }

    fun applySearchHistoryItem(query: String) {
        suggestionJob?.cancel()
        _uiState.update { it.copy(query = query, searchSuggestions = emptyList(), showSuggestions = false) }
        search()
    }

    fun removeSearchHistoryItem(query: String) {
        searchHistoryStore.remove(query)
    }

    fun clearSearchHistory() {
        searchHistoryStore.clear()
    }

    fun handleDeepLink(rawText: String?) {
        when (val target = DeepLinkParser.parseFromText(rawText)) {
            is DeepLinkTarget.Track -> {
                val placeholder = TrackItem(
                    title = "Loading track…",
                    artist = "YouTube Music",
                    url = target.url,
                    thumbnailUrl = null,
                    durationSeconds = 0L
                )
                playTrack(placeholder, openPlayer = true)
            }
            is DeepLinkTarget.Playlist -> {
                playAlbumOrPlaylist(
                    AlbumItem(
                        title = "Playlist",
                        url = target.url,
                        thumbnailUrl = null,
                        uploaderName = "YouTube Music",
                        streamCount = 0L
                    )
                )
            }
            is DeepLinkTarget.Artist -> {
                openArtist(target.url)
            }
            is DeepLinkTarget.ExternalSearch -> {
                viewModelScope.launch {
                    showMessage("Resolving ${target.provider} link…")
                    val resolvedQuery = ExternalLinkResolver.resolveToSearchQuery(target.url, target.provider)
                    if (resolvedQuery.isNullOrBlank()) {
                        showMessage("Could not resolve ${target.provider} link")
                    } else {
                        selectTab(1)
                        onQueryChange(resolvedQuery)
                        search()
                    }
                }
            }
            null -> Unit
        }
    }

    fun search() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return
        val filter = _uiState.value.searchFilter
        searchHistoryStore.add(q)
        suggestionJob?.cancel()

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearching = true,
                    hasSearched = true,
                    showSuggestions = false,
                    searchSuggestions = emptyList(),
                    searchError = null
                )
            }
            try {
                when (filter) {
                    1 -> {
                        val artists = repository.searchArtists(q)
                        _uiState.update { it.copy(artistResults = artists, isSearching = false) }
                    }
                    2 -> {
                        val audius = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            io.github.reehalrohit.ytmfloss.data.MultiSourceResolver.searchAudiusTracks(q)
                        }
                        val tracks = ContentFilter.filterTracks(
                            audius,
                            hideExplicit = settingsStore.settings.value.hideExplicit,
                            skipAiSongs = settingsStore.settings.value.skipAiSongs
                        )
                        _uiState.update { it.copy(searchResults = tracks, isSearching = false) }
                    }
                    else -> {
                        val tracks = ContentFilter.filterTracks(
                            repository.searchSongs(q),
                            hideExplicit = settingsStore.settings.value.hideExplicit,
                            skipAiSongs = settingsStore.settings.value.skipAiSongs
                        )
                        _uiState.update { it.copy(searchResults = tracks, isSearching = false) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(isSearching = false, searchError = err.message ?: "Search failed")
                }
            }
        }
    }

    // --- Artist / Channel Info Page ---

    fun openArtist(url: String, fallbackName: String? = null) {
        if (url.isBlank()) return
        artistJob?.cancel()
        _uiState.update {
            it.copy(
                isPlayerExpanded = false,
                activeArtist = null,
                activeArtistUrl = url,
                activeArtistFallbackName = fallbackName,
                isArtistLoading = true,
                artistError = null
            )
        }
        artistJob = viewModelScope.launch {
            try {
                val details = repository.getArtistDetails(url)
                _uiState.update {
                    it.copy(activeArtist = details, activeArtistUrl = details.url, isArtistLoading = false, artistError = null)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(isArtistLoading = false, artistError = err.message ?: "Could not load artist info")
                }
            }
        }
    }

    fun openArtistForTrack(track: TrackItem) {
        val directUrl = _uiState.value.currentDetails
            ?.takeIf { it.url == track.url }?.uploaderUrl
            ?: track.uploaderUrl
        if (!directUrl.isNullOrBlank()) {
            openArtist(directUrl, fallbackName = track.artist)
            return
        }
        // Fallback: search artist by name and open best match
        artistJob?.cancel()
        _uiState.update {
            it.copy(
                isPlayerExpanded = false,
                activeArtist = null,
                activeArtistUrl = null,
                activeArtistFallbackName = track.artist,
                isArtistLoading = true,
                artistError = null
            )
        }
        artistJob = viewModelScope.launch {
            try {
                val matches = repository.searchArtists(track.artist)
                val first = matches.firstOrNull()
                    ?: throw IllegalStateException("No channel found for ${track.artist}")
                _uiState.update { it.copy(activeArtistUrl = first.url) }
                val details = repository.getArtistDetails(first.url)
                _uiState.update {
                    it.copy(activeArtist = details, activeArtistUrl = details.url, isArtistLoading = false, artistError = null)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(isArtistLoading = false, artistError = err.message ?: "Could not load artist info")
                }
            }
        }
    }

    fun closeArtist() {
        artistJob?.cancel()
        _uiState.update {
            it.copy(
                activeArtist = null,
                activeArtistUrl = null,
                activeArtistFallbackName = null,
                isArtistLoading = false,
                artistError = null
            )
        }
    }

    fun openAlbum(item: AlbumItem) {
        albumJob?.cancel()
        _uiState.update {
            it.copy(
                activeAlbumTarget = item,
                activeAlbum = null,
                isAlbumLoading = true,
                albumError = null
            )
        }
        albumJob = viewModelScope.launch {
            runCatching { repository.getAlbumDetails(item) }
                .onSuccess { details ->
                    _uiState.update {
                        it.copy(activeAlbum = details, isAlbumLoading = false, albumError = null)
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isAlbumLoading = false,
                            albumError = err.message ?: "Failed to load album"
                        )
                    }
                }
        }
    }

    fun retryActiveAlbum() {
        _uiState.value.activeAlbumTarget?.let(::openAlbum)
    }

    fun closeAlbum() {
        albumJob?.cancel()
        _uiState.update {
            it.copy(
                activeAlbum = null,
                activeAlbumTarget = null,
                isAlbumLoading = false,
                albumError = null
            )
        }
    }

    fun saveAlbumAsPlaylist(album: AlbumDetails) {
        if (album.tracks.isEmpty()) return
        viewModelScope.launch {
            val id = libraryStore.createPlaylist(album.name.ifBlank { "Saved Album" })
            album.tracks.forEach { libraryStore.addTrackToPlaylist(id, it) }
            showMessage("Saved \"${album.name}\" (${album.tracks.size} tracks)")
        }
    }

    fun playAlbumOrPlaylist(item: AlbumItem) {
        viewModelScope.launch {
            showMessage("Loading ${item.title}...")
            try {
                val tracks = repository.getPlaylistTracks(item.url)
                val first = tracks.firstOrNull()
                if (first != null) {
                    playTrack(first, tracks, openPlayer = true)
                } else {
                    showMessage("No playable tracks in ${item.title}")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                showMessage(err.message ?: "Could not load playlist")
            }
        }
    }

    // --- Offline Downloads & Local Audio ---

    fun downloadTrack(track: TrackItem) {
        if (LocalAudioScanner.isLocalContentUri(track.url)) {
            showMessage("Already stored on this device")
            return
        }
        if (_uiState.value.downloadedUrls.contains(track.url)) {
            showMessage("Already downloaded")
            return
        }
        if (_uiState.value.downloadingProgress.containsKey(track.url)) {
            showMessage("Download in progress")
            return
        }
        if (settingsStore.settings.value.wifiOnlyDownloads && !downloadManager.isOnUnmeteredNetwork()) {
            showMessage("Connect to Wi-Fi to download (Wi-Fi Only is enabled)")
            return
        }
        showMessage("Downloading: ${track.title}")
        downloadManager.downloadTrack(
            track = track,
            quality = settingsStore.settings.value.downloadQuality
        ) { result ->
            result.onSuccess {
                showMessage("Downloaded for offline playback")
            }.onFailure { err ->
                showMessage(err.message ?: "Download failed")
            }
        }
    }

    fun downloadAllTracks(tracks: List<TrackItem>) {
        if (tracks.isEmpty()) return
        if (settingsStore.settings.value.wifiOnlyDownloads && !downloadManager.isOnUnmeteredNetwork()) {
            showMessage("Connect to Wi-Fi to download (Wi-Fi Only is enabled)")
            return
        }
        val downloadable = tracks.count { t ->
            !LocalAudioScanner.isLocalContentUri(t.url) &&
                t.url !in _uiState.value.downloadedUrls &&
                !_uiState.value.downloadingProgress.containsKey(t.url)
        }
        if (downloadable == 0) {
            showMessage("All tracks are already downloaded")
            return
        }
        showMessage("Downloading $downloadable track${if (downloadable == 1) "" else "s"}…")
        downloadManager.downloadBatch(
            tracks = tracks,
            quality = settingsStore.settings.value.downloadQuality,
            alreadyDownloadedUrls = _uiState.value.downloadedUrls
        ) { ok, failed, total ->
            if (total == 0) {
                showMessage("All tracks are already downloaded")
            } else if (failed == 0) {
                showMessage("Downloaded $ok/$total tracks for offline playback")
            } else {
                showMessage("Downloaded $ok/$total tracks ($failed failed)")
            }
        }
    }

    fun retryFailedDownload(url: String) {
        if (settingsStore.settings.value.wifiOnlyDownloads && !downloadManager.isOnUnmeteredNetwork()) {
            showMessage("Connect to Wi-Fi to retry download")
            return
        }
        downloadManager.retryFailed(url, settingsStore.settings.value.downloadQuality) { res ->
            res.onSuccess { showMessage("Downloaded ${it.title}") }
                .onFailure { err -> showMessage(err.message ?: "Retry failed") }
        }
    }

    fun retryAllFailedDownloads() {
        if (settingsStore.settings.value.wifiOnlyDownloads && !downloadManager.isOnUnmeteredNetwork()) {
            showMessage("Connect to Wi-Fi to retry downloads")
            return
        }
        downloadManager.retryAllFailed(settingsStore.settings.value.downloadQuality) { ok, failed, total ->
            if (total > 0) {
                showMessage("Retried: $ok succeeded" + if (failed > 0) ", $failed failed" else "")
            }
        }
    }

    fun dismissFailedDownload(url: String) = downloadManager.clearFailed(url)

    fun clearAllFailedDownloads() = downloadManager.clearAllFailed()

    fun cancelAllDownloads() {
        downloadManager.cancelAllDownloads()
        showMessage("Canceled all active downloads")
    }

    fun exportDownloadToMusic(entity: DownloadedTrackEntity) {
        viewModelScope.launch {
            downloadManager.exportToPublicMusic(entity)
                .onSuccess { dest -> showMessage("Saved to $dest") }
                .onFailure { err -> showMessage(err.message ?: "Export failed") }
        }
    }

    fun setDownloadQuality(quality: AudioQuality) {
        settingsStore.setDownloadQuality(quality)
        showMessage("Download quality: ${quality.label}")
    }

    fun scanLocalAudio() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLocal = true) }
            val tracks = LocalAudioScanner.scan(getApplication())
            _uiState.update { it.copy(localTracks = tracks, isLoadingLocal = false) }
        }
    }

    fun clearListeningStats() {
        listeningStatsStore.clear()
        lastRecordedStatKey = null
        showMessage("Listening stats reset")
    }

    fun cancelDownload(trackUrl: String) {
        downloadManager.cancelDownload(trackUrl)
        showMessage("Download canceled")
    }

    fun removeDownload(trackUrl: String) {
        viewModelScope.launch {
            downloadManager.removeDownload(trackUrl)
            showMessage("Removed offline download")
        }
    }

    // --- Account Login & Sync ---

    fun onAccountCookiesCaptured(rawCookies: String): Boolean {
        val ok = accountStore.saveCookies(rawCookies)
        if (ok) {
            showMessage("Signed in! Syncing your library...")
            syncAccount()
        } else {
            showMessage("Could not find valid YouTube Music session cookies")
        }
        return ok
    }

    fun syncAccount() {
        if (_uiState.value.isSyncingAccount) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingAccount = true) }
            try {
                val summary = syncClient.syncAll()
                showMessage(
                    "Synced ${summary.likedCount} likes, ${summary.playlistCount} playlists, ${summary.historyCount} history"
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                showMessage(err.message ?: "Sync failed")
            } finally {
                _uiState.update { it.copy(isSyncingAccount = false) }
            }
        }
    }

    fun signOutAccount() {
        accountStore.signOut()
        showMessage("Signed out of YouTube Music")
    }

    // --- Library & Custom Playlists ---

    fun toggleLike(track: TrackItem) {
        viewModelScope.launch {
            val liked = libraryStore.toggleLike(track)
            showMessage(if (liked) "Saved to Liked Songs" else "Removed from Liked Songs")
            if (liked && settingsStore.settings.value.autoDownloadLiked && !LocalAudioScanner.isLocalContentUri(track.url)) {
                val cfg = settingsStore.settings.value
                val unmetered = downloadManager.isOnUnmeteredNetwork()
                if (!cfg.wifiOnlyDownloads || unmetered) {
                    if (!_uiState.value.downloadedUrls.contains(track.url)) {
                        downloadManager.downloadTrack(track, cfg.effectiveAudioQuality(unmetered))
                    }
                }
            }
            if (accountStore.accountState.value.isSignedIn && !LocalAudioScanner.isLocalContentUri(track.url)) {
                launch { syncClient.syncLikeStatus(track.url, liked) }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            libraryStore.clearRecent()
            showMessage("Listening history cleared")
        }
    }

    fun createPlaylist(name: String, initialTrack: TrackItem? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val id = libraryStore.createPlaylist(trimmed)
            if (initialTrack != null) {
                libraryStore.addTrackToPlaylist(id, initialTrack)
                showMessage("Added to \"$trimmed\"")
            } else {
                showMessage("Created playlist \"$trimmed\"")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            libraryStore.renamePlaylist(playlistId, newName)
            showMessage("Playlist renamed")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            libraryStore.deletePlaylist(playlistId)
            showMessage("Playlist deleted")
        }
    }

    fun openPlaylist(playlistId: Long?) {
        activePlaylistJob?.cancel()
        if (playlistId == null) {
            _uiState.update { it.copy(activePlaylistId = null, activePlaylistTracks = emptyList()) }
            return
        }
        _uiState.update { it.copy(activePlaylistId = playlistId, activePlaylistTracks = emptyList()) }
        activePlaylistJob = viewModelScope.launch {
            libraryStore.observePlaylistTracks(playlistId).collect { tracks ->
                _uiState.update { it.copy(activePlaylistTracks = tracks) }
            }
        }
    }

    fun addTrackToPlaylist(playlistId: Long, playlistName: String, track: TrackItem) {
        viewModelScope.launch {
            val added = libraryStore.addTrackToPlaylist(playlistId, track)
            showMessage(
                if (added) "Added to \"$playlistName\"" else "Already in \"$playlistName\""
            )
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackUrl: String) {
        viewModelScope.launch {
            libraryStore.removeTrackFromPlaylist(playlistId, trackUrl)
            showMessage("Removed from playlist")
        }
    }

    fun movePlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            libraryStore.movePlaylistTrack(playlistId, fromIndex, toIndex)
        }
    }

    fun deduplicatePlaylist(playlistId: Long) {
        viewModelScope.launch {
            val removed = libraryStore.deduplicatePlaylist(playlistId)
            showMessage(
                if (removed > 0) "Removed $removed duplicate track(s)" else "No duplicates found"
            )
        }
    }

    fun shuffleAndPlay(tracks: List<TrackItem>, openPlayer: Boolean = true) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        playTrack(shuffled.first(), shuffled, openPlayer = openPlayer)
    }

    // --- Backup, Export & Import ---

    suspend fun exportFullBackupJson(): String {
        val liked = libraryStore.getLikedTracksOnce()
        val recent = libraryStore.getRecentTracksOnce()
        val playlists = libraryStore.getPlaylistsOnce().map { pl ->
            BackupPlaylist(
                name = pl.name,
                tracks = libraryStore.getPlaylistTracksOnce(pl.id)
            )
        }
        return BackupCodec.encodeFullBackup(
            likedTracks = liked,
            recentTracks = recent,
            playlists = playlists,
            settings = settingsStore.settings.value
        )
    }

    suspend fun exportPlaylistJson(playlistId: Long, name: String): String {
        val tracks = libraryStore.getPlaylistTracksOnce(playlistId)
        return BackupCodec.encodeSinglePlaylist(name = name, tracks = tracks)
    }

    suspend fun exportPlaylistM3u(playlistId: Long, name: String): String {
        val tracks = libraryStore.getPlaylistTracksOnce(playlistId)
        return BackupCodec.encodePlaylistM3u(name = name, tracks = tracks)
    }

    suspend fun exportPlaylistCsv(playlistId: Long): String {
        val tracks = libraryStore.getPlaylistTracksOnce(playlistId)
        return BackupCodec.encodePlaylistCsv(tracks)
    }

    suspend fun exportPlaylistText(playlistId: Long, name: String): String {
        val tracks = libraryStore.getPlaylistTracksOnce(playlistId)
        return BackupCodec.encodePlaylistText(name = name, tracks = tracks)
    }

    private fun persistQueueSnapshot() {
        val s = PlaybackStore.state.value
        if (s.queue.isNotEmpty()) {
            queuePersistenceStore.save(s.queue, s.currentIndex, PlaybackStore.position.value.positionMs)
        }
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                val backup = BackupCodec.decode(rawJson)
                if (backup.likedTracks.isNotEmpty()) {
                    libraryStore.mergeSyncedLiked(backup.likedTracks)
                }
                if (backup.recentTracks.isNotEmpty()) {
                    libraryStore.mergeSyncedRecent(backup.recentTracks)
                }
                var playlistsImported = 0
                backup.playlists.forEach { pl ->
                    if (pl.tracks.isNotEmpty()) {
                        libraryStore.mergeSyncedPlaylist(pl.name, pl.tracks)
                        playlistsImported++
                    }
                }
                backup.settings?.let { s ->
                    setRegion(s.regionCode)
                    settingsStore.setAudioQuality(s.audioQuality)
                    settingsStore.setMobileAudioQuality(s.mobileAudioQuality)
                    setCrossfadeSeconds(s.crossfadeSeconds)
                    settingsStore.setAutoplayRelated(s.autoplayRelated)
                    settingsStore.setDynamicColors(s.dynamicColors)
                    setSkipSilence(s.skipSilence)
                    settingsStore.setThemePreset(s.themePreset)
                    settingsStore.setAmoledTheme(s.amoledTheme)
                    settingsStore.setCustomAccentHex(s.customAccentHex)
                    settingsStore.setFontFamily(s.fontFamily)
                    settingsStore.setSponsorBlockEnabled(s.sponsorBlockEnabled)
                    settingsStore.setWifiOnlyDownloads(s.wifiOnlyDownloads)
                    setAudioOffloadEnabled(s.audioOffloadEnabled)
                    settingsStore.setHideExplicit(s.hideExplicit)
                    settingsStore.setRomanizeLyrics(s.romanizeLyrics)
                    setAutoCheckUpdates(s.autoCheckUpdates)
                }
                RestoreSummary(
                    likedImported = backup.likedTracks.size,
                    recentImported = backup.recentTracks.size,
                    playlistsImported = playlistsImported,
                    settingsRestored = backup.settings != null
                )
            }.onSuccess { summary ->
                val parts = buildList {
                    if (summary.likedImported > 0) add("${summary.likedImported} liked")
                    if (summary.recentImported > 0) add("${summary.recentImported} history")
                    if (summary.playlistsImported > 0) add("${summary.playlistsImported} playlists")
                    if (summary.settingsRestored) add("settings")
                }
                showMessage(
                    if (parts.isEmpty()) "No playable items found in file"
                    else "Imported ${parts.joinToString(", ")}"
                )
            }.onFailure { err ->
                showMessage(err.message ?: "Invalid backup file")
            }
        }
    }

    // --- Queue & Playback ---

    fun playTrack(
        track: TrackItem,
        sourceList: List<TrackItem> = emptyList(),
        openPlayer: Boolean = true
    ) {
        val memStore = io.github.reehalrohit.ytmfloss.data.TrackPlaybackMemoryStore.getInstance(getApplication())
        val prevTrack = PlaybackStore.state.value.currentTrack
        val prevPos = PlaybackStore.position.value
        if (prevTrack != null && prevTrack.url != track.url && prevPos.durationMs > 0L) {
            memStore.recordResume(prevTrack.url, prevPos.positionMs, prevPos.durationMs)
        }
        val savedMem = memStore.get(track.url)
        _uiState.update {
            it.copy(
                lyrics = LyricsResult(),
                isPlayerExpanded = if (openPlayer) true else it.isPlayerExpanded
            )
        }
        PlaybackStore.prepareTrack(track, sourceList)
        persistQueueSnapshot()

        val controller = mediaController
        if (controller != null) {
            sendCustomCommand(PlaybackStore.CMD_PLAY_CURRENT)
        } else {
            pendingPlayCommand = true
        }
        if (savedMem != null) {
            if (kotlin.math.abs(savedMem.speed - 1.0f) >= 0.01f) setPlaybackSpeed(savedMem.speed)
            if (kotlin.math.abs(savedMem.pitch - 1.0f) >= 0.01f) setPlaybackPitch(savedMem.pitch)
            if (savedMem.resumePositionMs >= io.github.reehalrohit.ytmfloss.data.TrackPlaybackMemoryCodec.MIN_RESUME_POSITION_MS) {
                viewModelScope.launch {
                    kotlinx.coroutines.delay(900L)
                    if (PlaybackStore.state.value.currentTrack?.url == track.url) {
                        seekTo(savedMem.resumePositionMs)
                        showMessage("Resumed from ${io.github.reehalrohit.ytmfloss.ui.formatTime(savedMem.resumePositionMs)}")
                    }
                }
            }
        }
    }

    fun playNextInQueue(track: TrackItem) {
        if (_uiState.value.currentTrack == null) {
            playTrack(track, openPlayer = false)
            return
        }
        PlaybackStore.playNextInQueue(track)
        persistQueueSnapshot()
        showMessage("Playing next: ${track.title}")
    }

    fun addToQueue(track: TrackItem) {
        if (_uiState.value.currentTrack == null) {
            playTrack(track, openPlayer = false)
            return
        }
        val added = PlaybackStore.addToQueue(track)
        if (added) persistQueueSnapshot()
        showMessage(if (added) "Added to queue" else "Already in queue")
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        PlaybackStore.moveQueueItem(fromIndex, toIndex)
        persistQueueSnapshot()
    }

    fun removeFromQueue(trackUrl: String) {
        if (PlaybackStore.removeFromQueue(trackUrl)) {
            persistQueueSnapshot()
            showMessage("Removed from queue")
        }
    }

    fun clearUpcomingQueue() {
        val removed = PlaybackStore.clearUpcomingQueue()
        if (removed > 0) {
            persistQueueSnapshot()
            showMessage("Cleared $removed upcoming track${if (removed == 1) "" else "s"}")
        }
    }

    fun saveQueueAsPlaylist(name: String) {
        val trimmed = name.trim()
        val snapshot = _uiState.value.queue
        if (trimmed.isEmpty() || snapshot.isEmpty()) return
        viewModelScope.launch {
            val id = libraryStore.createPlaylist(trimmed)
            snapshot.forEach { track -> libraryStore.addTrackToPlaylist(id, track) }
            showMessage("Saved ${snapshot.size} track${if (snapshot.size == 1) "" else "s"} to \"$trimmed\"")
        }
    }

    // --- Settings ---

    fun setRegion(regionCode: String) {
        if (regionCode == settingsStore.settings.value.regionCode) return
        settingsStore.setRegion(regionCode)
        _uiState.update { it.copy(selectedMood = "All") }
        loadHome(isRefresh = false)
    }

    fun setAudioQuality(quality: AudioQuality) {
        settingsStore.setAudioQuality(quality)
        showMessage("Wi-Fi audio quality: ${quality.label}")
    }

    fun setMobileAudioQuality(quality: AudioQuality) {
        settingsStore.setMobileAudioQuality(quality)
        showMessage("Mobile data quality: ${quality.label}")
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        settingsStore.setCrossfadeSeconds(clamped)
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_CROSSFADE,
                Bundle().apply { putInt(PlaybackStore.EXTRA_SECONDS, clamped) }
            )
        } else {
            pendingCrossfadeSeconds = clamped
        }
    }

    fun setAutomixEnabled(enabled: Boolean) {
        settingsStore.setAutomixEnabled(enabled)
        if (enabled) {
            PlaybackStore.blendQueueDjMode()
            persistQueueSnapshot()
        }
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_AUTOMIX,
                Bundle().apply { putBoolean(PlaybackStore.EXTRA_ENABLED, enabled) }
            )
        }
        showMessage(if (enabled) "Automix enabled — smart DJ blends active" else "Automix disabled")
    }

    fun setLockScreenPlayerEnabled(enabled: Boolean) {
        settingsStore.setLockScreenPlayerEnabled(enabled)
        showMessage(if (enabled) "Lock Screen Player enabled" else "Lock Screen Player disabled")
    }

    fun setAutoplayRelated(enabled: Boolean) {
        settingsStore.setAutoplayRelated(enabled)
    }

    fun setDynamicColors(enabled: Boolean) {
        settingsStore.setDynamicColors(enabled)
    }

    fun setAmoledTheme(enabled: Boolean) {
        settingsStore.setAmoledTheme(enabled)
    }

    fun setThemePreset(preset: io.github.reehalrohit.ytmfloss.data.AppThemePreset) {
        settingsStore.setThemePreset(preset)
    }

    fun setCustomAccentHex(argbHex: Long) {
        settingsStore.setCustomAccentHex(argbHex)
    }

    fun setFontFamily(fontFamily: io.github.reehalrohit.ytmfloss.data.AppFontFamily) {
        settingsStore.setFontFamily(fontFamily)
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        settingsStore.setSponsorBlockEnabled(enabled)
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        settingsStore.setWifiOnlyDownloads(enabled)
    }

    fun setAudioOffloadEnabled(enabled: Boolean) {
        settingsStore.setAudioOffloadEnabled(enabled)
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_AUDIO_OFFLOAD,
                Bundle().apply { putBoolean(PlaybackStore.EXTRA_ENABLED, enabled) }
            )
        } else {
            pendingAudioOffload = enabled
        }
    }

    fun setPlaybackMode(mode: io.github.reehalrohit.ytmfloss.data.PlaybackMode) {
        settingsStore.setPlaybackMode(mode)
        PlaybackStore.update { it.copy(playbackMode = mode) }
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_PLAYBACK_MODE,
                Bundle().apply { putString(PlaybackStore.EXTRA_PLAYBACK_MODE, mode.name) }
            )
        }
    }

    fun setHideExplicit(enabled: Boolean) {
        settingsStore.setHideExplicit(enabled)
    }

    fun setSkipAiSongs(enabled: Boolean) {
        settingsStore.setSkipAiSongs(enabled)
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        val app = getApplication<android.app.Application>()
        if (enabled) {
            if (!io.github.reehalrohit.ytmfloss.ui.FloatingLyricsService.start(app)) {
                showMessage("Allow 'Display over other apps' permission first")
                settingsStore.setFloatingLyricsEnabled(false)
                return
            }
        } else {
            io.github.reehalrohit.ytmfloss.ui.FloatingLyricsService.stop(app)
        }
        settingsStore.setFloatingLyricsEnabled(enabled)
    }

    fun applyDjMixQueue() {
        PlaybackStore.blendQueueDjMode()
        showMessage("Queue blended for smooth DJ transitions")
    }

    fun importSpotifyHistory(rawJson: String) {
        viewModelScope.launch {
            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                listeningStatsStore.importSpotifyJson(rawJson)
            }
            if (res.importedPlays > 0) {
                val dur = io.github.reehalrohit.ytmfloss.data.ListeningStatsCodec.formatDurationSummary(res.totalMsAdded)
                showMessage("Imported ${res.importedPlays} plays across ${res.importedTracks} songs ($dur)")
            } else {
                showMessage("No valid Spotify history entries found")
            }
        }
    }

    fun setRomanizeLyrics(enabled: Boolean) {
        settingsStore.setRomanizeLyrics(enabled)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        settingsStore.setAutoCheckUpdates(enabled)
        io.github.reehalrohit.ytmfloss.data.UpdateCheckJobService.scheduleOrCancel(getApplication(), enabled)
    }

    fun setStopOnTaskRemoved(enabled: Boolean) {
        settingsStore.setStopOnTaskRemoved(enabled)
    }

    fun setResumeOnBluetooth(enabled: Boolean) {
        settingsStore.setResumeOnBluetooth(enabled)
    }

    fun setAutoDownloadLiked(enabled: Boolean) {
        settingsStore.setAutoDownloadLiked(enabled)
    }

    fun setMaxDownloadStorageMb(limitMb: Int) {
        settingsStore.setMaxDownloadStorageMb(limitMb)
        if (limitMb > 0) {
            viewModelScope.launch {
                val evicted = downloadManager.enforceStorageCap(
                    maxStorageMb = limitMb,
                    protectedUrl = PlaybackStore.state.value.currentTrack?.url
                )
                if (evicted > 0) showMessage("Freed $evicted oldest download(s) to stay within limit")
            }
        }
    }

    private fun pushAudioFxToService() {
        if (mediaController != null) sendCustomCommand(PlaybackStore.CMD_APPLY_AUDIO_FX)
    }

    fun setAudioFxEnabled(enabled: Boolean) {
        audioFxStore.setEnabled(enabled)
        pushAudioFxToService()
    }

    fun selectEqPreset(preset: EqPreset) {
        audioFxStore.selectPreset(preset)
        pushAudioFxToService()
    }

    fun setEqBand(index: Int, millibels: Int) {
        audioFxStore.setBandLevel(index, millibels)
        pushAudioFxToService()
    }

    fun setBassBoost(strength: Int) {
        audioFxStore.setBassBoost(strength)
        pushAudioFxToService()
    }

    fun setLoudnessGain(millibels: Int) {
        audioFxStore.setLoudnessGain(millibels)
        pushAudioFxToService()
    }

    fun resetAudioFx() {
        audioFxStore.reset()
        pushAudioFxToService()
    }

    fun importPlaylistOrBackup(rawText: String, fallbackName: String = "Imported Playlist") {
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        if (trimmed.startsWith("{")) {
            importBackupJson(trimmed)
            return
        }
        if (trimmed.lowercase().startsWith("title,artist,url")) {
            val csvBackup = BackupCodec.decodePlaylistCsv(trimmed, fallbackName)
            val pl = csvBackup.playlists.firstOrNull()
            if (pl != null && pl.tracks.isNotEmpty()) {
                viewModelScope.launch {
                    val id = libraryStore.createPlaylist(pl.name)
                    pl.tracks.forEach { libraryStore.addTrackToPlaylist(id, it) }
                    showMessage("Imported \"${pl.name}\" (${pl.tracks.size} tracks)")
                }
                return
            }
        }
        val parsed = PlaylistImportCodec.detectAndParse(trimmed, fallbackName)
        if (parsed == null || parsed.entries.isEmpty()) {
            showMessage("Unsupported or empty playlist file")
            return
        }
        viewModelScope.launch {
            showMessage("Importing ${parsed.entries.size} track(s) from ${parsed.name}…")
            val resolvedTracks = mutableListOf<TrackItem>()
            var searchLookups = 0
            for (entry in parsed.entries) {
                val direct = entry.directUrl
                if (!direct.isNullOrBlank()) {
                    resolvedTracks.add(
                        TrackItem(
                            title = entry.title,
                            artist = entry.artist,
                            url = direct,
                            thumbnailUrl = null,
                            durationSeconds = entry.durationSeconds
                        )
                    )
                } else if (searchLookups < 50) {
                    searchLookups++
                    val q = listOf(entry.title, entry.artist.takeIf { it != "Unknown Artist" })
                        .filterNotNull()
                        .joinToString(" ")
                        .trim()
                    if (q.isNotEmpty()) {
                        val match = runCatching { repository.searchSongs(q).firstOrNull() }.getOrNull()
                        if (match != null) resolvedTracks.add(match)
                    }
                }
            }
            if (resolvedTracks.isEmpty()) {
                showMessage("Could not match any tracks from ${parsed.name}")
            } else {
                libraryStore.mergeSyncedPlaylist(parsed.name, resolvedTracks)
                showMessage("Imported ${resolvedTracks.size} track(s) into \"${parsed.name}\"")
            }
        }
    }

    fun setSkipSilence(enabled: Boolean) {
        settingsStore.setSkipSilence(enabled)
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_SKIP_SILENCE,
                Bundle().apply { putBoolean(PlaybackStore.EXTRA_ENABLED, enabled) }
            )
        } else {
            pendingSkipSilence = enabled
        }
    }

    fun retryCurrentTrack() {
        PlaybackStore.state.value.currentTrack ?: return
        PlaybackStore.update { it.copy(isBuffering = true, playerError = null) }
        if (mediaController != null) {
            sendCustomCommand(PlaybackStore.CMD_PLAY_CURRENT)
        } else {
            pendingPlayCommand = true
        }
    }

    fun consumeUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun showMessage(msg: String) {
        _uiState.update { it.copy(userMessage = msg) }
    }

    fun loadLyrics(title: String, artist: String) {
        lyricsJob?.cancel()
        val trackUrl = PlaybackStore.state.value.currentTrack?.url
        val savedOffset = if (trackUrl != null) lyricsExtrasStore.getOffsetMs(trackUrl) else 0L
        val custom = if (trackUrl != null) lyricsExtrasStore.getCustomLyrics(trackUrl) else null
        if (custom != null) {
            _uiState.update {
                it.copy(lyrics = custom, lyricsOffsetMs = savedOffset, isLyricsLoading = false)
            }
            return
        }
        lyricsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLyricsLoading = true, lyricsOffsetMs = savedOffset) }
            val result = try {
                val online = lyricsRepository.fetchLyrics(title, artist)
                if (!online.isEmpty || trackUrl == null) online
                else loadOfflineLyrics(trackUrl)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                if (trackUrl != null) loadOfflineLyrics(trackUrl) else LyricsResult()
            }
            _uiState.update { it.copy(lyrics = result, isLyricsLoading = false) }
        }
    }

    private fun loadOfflineLyrics(trackUrl: String): LyricsResult {
        val raw = downloadManager.readOfflineLyrics(trackUrl) ?: return LyricsResult()
        val parsed = LyricsRepository.parseLrc(raw)
        return if (parsed.isNotEmpty()) {
            LyricsResult(syncedLines = parsed, source = "Offline Cache")
        } else {
            LyricsResult(plainLyrics = raw, source = "Offline Cache")
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val url = PlaybackStore.state.value.currentTrack?.url ?: return
        val next = lyricsExtrasStore.setOffsetMs(url, _uiState.value.lyricsOffsetMs + deltaMs)
        _uiState.update { it.copy(lyricsOffsetMs = next) }
    }

    fun resetLyricsOffset() {
        val url = PlaybackStore.state.value.currentTrack?.url ?: return
        lyricsExtrasStore.setOffsetMs(url, 0L)
        _uiState.update { it.copy(lyricsOffsetMs = 0L) }
    }

    fun getCustomLyricsRaw(trackUrl: String): String = lyricsExtrasStore.getCustomLyricsRaw(trackUrl)

    fun saveCustomLyrics(rawText: String) {
        val track = PlaybackStore.state.value.currentTrack ?: return
        val parsed = lyricsExtrasStore.saveCustomLyrics(track.url, rawText)
        if (parsed.isEmpty) {
            loadLyrics(track.title, track.artist)
            showMessage("Cleared custom lyrics")
        } else {
            _uiState.update { it.copy(lyrics = parsed, isLyricsLoading = false) }
            showMessage("Saved custom lyrics")
        }
    }

    fun clearCustomLyrics() {
        val track = PlaybackStore.state.value.currentTrack ?: return
        lyricsExtrasStore.saveCustomLyrics(track.url, "")
        loadLyrics(track.title, track.artist)
        showMessage("Reset to auto-fetched lyrics")
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        PlaybackStore.update { it.copy(playbackSpeed = clamped) }
        PlaybackStore.state.value.currentTrack?.url?.let { url ->
            io.github.reehalrohit.ytmfloss.data.TrackPlaybackMemoryStore.getInstance(getApplication())
                .saveSpeedPitch(url, clamped, PlaybackStore.state.value.playbackPitch)
        }
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_SPEED,
                Bundle().apply { putFloat(PlaybackStore.EXTRA_SPEED, clamped) }
            )
        } else {
            pendingSpeed = clamped
        }
    }

    fun setPlaybackPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 1.5f)
        PlaybackStore.update { it.copy(playbackPitch = clamped) }
        PlaybackStore.state.value.currentTrack?.url?.let { url ->
            io.github.reehalrohit.ytmfloss.data.TrackPlaybackMemoryStore.getInstance(getApplication())
                .saveSpeedPitch(url, PlaybackStore.state.value.playbackSpeed, clamped)
        }
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_PITCH,
                Bundle().apply { putFloat(PlaybackStore.EXTRA_PITCH, clamped) }
            )
        } else {
            pendingPitch = clamped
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

    fun setSleepTimerEndOfTrack(enabled: Boolean) {
        if (mediaController != null) {
            sendCustomCommand(
                PlaybackStore.CMD_SET_SLEEP_END_OF_TRACK,
                Bundle().apply { putBoolean(PlaybackStore.EXTRA_ENABLED, enabled) }
            )
        } else {
            PlaybackStore.update { it.copy(sleepTimerEndOfTrack = enabled, sleepTimerRemainingSec = null) }
        }
    }

    fun togglePlayPause() {
        val currentState = PlaybackStore.state.value
        val controller = mediaController
        if (controller == null) {
            if (currentState.currentTrack != null) {
                pendingPlayCommand = true
            }
            return
        }
        if (currentState.playerError != null ||
            (currentState.currentTrack != null && controller.mediaItemCount == 0 && !currentState.isBuffering)
        ) {
            PlaybackStore.update { it.copy(isBuffering = true, playerError = null) }
            sendCustomCommand(PlaybackStore.CMD_PLAY_CURRENT)
            return
        }
        if (controller.isPlaying) controller.pause() else controller.play()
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
            val next = PlaybackStore.selectNextTrack(settingsStore.settings.value.autoplayRelated) ?: return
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

    fun cycleRepeatMode() {
        PlaybackStore.update { it.copy(repeatMode = it.repeatMode.next()) }
    }

    fun toggleRepeatOne() = cycleRepeatMode()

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
        suggestionJob?.cancel()
        lyricsJob?.cancel()
        activePlaylistJob?.cancel()
        artistJob?.cancel()
        albumJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        super.onCleared()
    }
}

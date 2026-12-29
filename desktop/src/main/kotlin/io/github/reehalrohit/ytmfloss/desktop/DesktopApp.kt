package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.random.Random

private val DefaultAccentRed = Color(0xFFFF0033)
private val TextSecondary = Color(0xFFAAAAAA)

enum class DesktopPage { HOME, SEARCH, LIBRARY, SETTINGS, ABOUT }

@Composable
fun YtmFlossDesktopApp(
    audioPlayer: DesktopAudioPlayer,
    libraryStore: DesktopLibraryStore,
    downloadManager: DesktopDownloadManager,
    scrobbler: DesktopScrobbler,
    isWindowMinimized: Boolean = false,
    registerShortcuts: ((DesktopShortcut) -> Unit) -> Unit = {},
    registerSaveOnClose: (() -> Unit) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val playback by audioPlayer.state.collectAsState()
    val downloadProgress by downloadManager.progress.collectAsState()

    var library by remember { mutableStateOf(libraryStore.load()) }
    fun updateLibrary(transform: (DesktopLibraryData) -> DesktopLibraryData) {
        val next = transform(library)
        library = next
        libraryStore.save(next)
    }

    var powerStatus by remember { mutableStateOf(DesktopPowerStatus()) }
    val ecoActive = DesktopPowerManager.isBatterySaverActive(library.settings.batterySaverMode, powerStatus)
    val effectiveQuality = if (ecoActive && library.settings.ecoLowerAudioQuality) DesktopAudioQuality.LOW else library.settings.audioQuality

    LaunchedEffect(library.settings.batterySaverMode) {
        if (library.settings.batterySaverMode == DesktopBatterySaverMode.AUTO) {
            while (true) {
                powerStatus = DesktopPowerManager.detectPowerStatus(forceRefresh = true)
                delay(120_000L)
            }
        }
    }
    LaunchedEffect(ecoActive, isWindowMinimized) {
        audioPlayer.setPowerHints(ecoActive = ecoActive, minimized = isWindowMinimized)
        DesktopImageLoader.setMemoryLimit(if (ecoActive) 40 else 96)
    }

    val activeTheme = library.settings.effectiveThemePreset()
    val activePalette = DesktopThemeHelper.resolve(
        preset = activeTheme,
        amoledOverlay = library.settings.amoledTheme,
        customAccentHex = library.settings.customAccentHex
    )
    var dynamicAccentRgb by remember { mutableStateOf<Int?>(null) }
    val useDynamicAccent = library.settings.dynamicColors &&
        dynamicAccentRgb != null &&
        !(ecoActive && library.settings.ecoPauseDecorations)
    val activeAccentRgb = if (useDynamicAccent) {
        dynamicAccentRgb!!
    } else {
        (activePalette.accentHex and 0x00FFFFFFL).toInt()
    }
    val accentColor = rgbToComposeColor(activeAccentRgb)

    val bgColor = Color(activePalette.bgHex)
    val sidebarColor = Color(activePalette.sidebarHex)
    val surfaceColor = Color(activePalette.surfaceHex)
    val elevatedColor = Color(activePalette.elevatedHex)

    var page by remember { mutableStateOf(DesktopPage.HOME) }
    var libraryTab by remember { mutableStateOf(0) } // 0=Liked, 1=History, 2=Playlists, 3=Downloads, 4=Local
    var libraryFilter by remember { mutableStateOf("") }
    var activePlaylistId by remember { mutableStateOf<String?>(null) }
    var activeSmartPlaylistId by remember { mutableStateOf<String?>(null) }
    var playlistSort by remember { mutableStateOf(DesktopPlaylistSort.CUSTOM) }

    // Dialog states
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<DesktopPlaylist?>(null) }
    var exportPlaylistTarget by remember { mutableStateOf<DesktopPlaylist?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<DesktopTrack?>(null) }
    var showEqDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showCustomLyricsDialog by remember { mutableStateOf(false) }
    var showOpenLinkDialog by remember { mutableStateOf(false) }
    var showStatsForNerds by remember { mutableStateOf(false) }
    var showScrobblingDialog by remember { mutableStateOf(false) }
    var showCrashDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var supportAutoChecked by remember { mutableStateOf(false) }
    var showStorageLimitDialog by remember { mutableStateOf(false) }
    val accountStore = remember { DesktopAccountStore() }
    val syncClient = remember(accountStore) { DesktopYtMusicSyncClient(accountStore) }
    val accountState by accountStore.accountState.collectAsState()
    var showAccountDialog by remember { mutableStateOf(false) }
    var isSyncingAccount by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<DesktopUpdateInfo?>(DesktopUpdateChecker.loadPersistedRequiredUpdate()) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    // Home feed
    var charts by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var quickPicks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var isHomeLoading by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var selectedMood by remember { mutableStateOf("All") }
    val moods = remember {
        listOf(
            "All" to "",
            "Punjabi" to "Top Punjabi Songs Hits",
            "Hindi" to "Top Bollywood Hindi Songs",
            "Hip-Hop" to "Desi Hip Hop Rap Hits",
            "Lo-Fi" to "Hindi Lofi Chill Beats",
            "Workout" to "Gym Workout Energy Songs"
        )
    }

    // Search
    var searchQuery by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(0) } // 0=Songs, 1=Artists
    var searchSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchTracks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var searchArtists by remember { mutableStateOf<List<DesktopArtist>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    // Artist & Album overlays
    var activeArtist by remember { mutableStateOf<DesktopArtistDetails?>(null) }
    var artistTab by remember { mutableStateOf(0) } // 0=Top, 1=Videos, 2=Albums, 3=Playlists
    var isArtistLoading by remember { mutableStateOf(false) }
    var activeAlbum by remember { mutableStateOf<DesktopAlbumDetails?>(null) }
    var isAlbumLoading by remember { mutableStateOf(false) }

    // Local music
    var localTracks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }

    // Playback queue & details
    var currentTrack by remember {
        mutableStateOf(
            library.lastQueue.queue.getOrNull(library.lastQueue.currentIndex)
        )
    }
    var currentDetails by remember { mutableStateOf<DesktopTrackDetails?>(null) }
    var queue by remember { mutableStateOf(library.lastQueue.queue) }
    var currentIndex by remember { mutableStateOf(library.lastQueue.currentIndex) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(DesktopRepeatMode.OFF) }
    var isResolving by remember { mutableStateOf(false) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var preMuteVolume by remember { mutableStateOf(library.settings.volume.coerceAtLeast(0.25f)) }

    // SponsorBlock
    var skipSegments by remember { mutableStateOf<List<DesktopSkipSegment>>(emptyList()) }
    var lastSkippedStartMs by remember { mutableStateOf(-1L) }

    // Sleep Timer
    var sleepRemainingSec by remember { mutableStateOf(0) }
    var sleepEndOfTrack by remember { mutableStateOf(false) }

    // Right panel
    var showRightPanel by remember { mutableStateOf(true) }
    var rightTab by remember { mutableStateOf(1) } // 0=Queue, 1=Lyrics, 2=Details
    var lyrics by remember { mutableStateOf(DesktopLyricsResult()) }
    var isLyricsLoading by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val downloadedByUrl = remember(library.downloads) {
        library.downloads.associateBy { it.track.url }
    }
    val smartPlaylists = remember(library.stats, library.likedTracks, library.recentTracks, library.downloads) {
        DesktopSmartPlaylists.build(library.stats, library.likedTracks, library.recentTracks, library.downloads)
    }
    val statsSummary = remember(library.stats) {
        DesktopStatsMath.summarize(library.stats)
    }

    fun showMessage(msg: String) {
        statusBanner = msg
    }

    fun persistQueueSnapshot() {
        updateLibrary {
            it.copy(
                lastQueue = DesktopQueueSnapshot(
                    queue = queue.take(100),
                    currentIndex = currentIndex,
                    positionMs = playback.positionMs
                )
            )
        }
    }

    fun enforceStorageCap(protectedUrl: String? = currentTrack?.url) {
        val capMb = library.settings.maxDownloadStorageMb
        if (capMb <= 0) return
        val toEvict = DesktopEvictionPolicy.selectUrlsToEvict(library.downloads, capMb, protectedUrl)
        if (toEvict.isNotEmpty()) {
            val evictSet = toEvict.toSet()
            library.downloads.filter { it.track.url in evictSet }.forEach { downloadManager.deleteFile(it.localPath) }
            updateLibrary { it.copy(downloads = it.downloads.filterNot { d -> d.track.url in evictSet }) }
        }
    }

    fun startDownload(track: DesktopTrack) {
        if (DesktopLocalAudio.isLocalUri(track.url)) {
            showMessage("Local files are already on disk.")
            return
        }
        if (downloadedByUrl.containsKey(track.url)) {
            showMessage("Already downloaded: ${track.title}")
            return
        }
        showMessage("Downloading: ${track.title}")
        downloadManager.downloadTrack(track, library.settings.audioQuality) { result ->
            scope.launch {
                result.onSuccess { entry ->
                    updateLibrary { cur ->
                        cur.copy(downloads = (listOf(entry) + cur.downloads).distinctBy { it.track.url })
                    }
                    enforceStorageCap(currentTrack?.url)
                    showMessage("Downloaded: ${entry.track.title} (${DesktopFormat.bytes(entry.fileSizeBytes)})")
                }.onFailure { err ->
                    showMessage("Download failed: ${err.message}")
                }
            }
        }
    }

    fun startBatchDownload(tracks: List<DesktopTrack>, label: String) {
        val existing = downloadedByUrl.keys
        val pendingCount = tracks.distinctBy { it.url }.count { !DesktopLocalAudio.isLocalUri(it.url) && it.url !in existing }
        if (pendingCount == 0) {
            showMessage("All tracks in $label are already downloaded.")
            return
        }
        showMessage("Downloading $pendingCount track(s) from $label...")
        downloadManager.downloadBatch(
            tracks = tracks,
            quality = effectiveQuality,
            existingUrls = existing,
            maxConcurrency = if (ecoActive) 1 else 2,
            onEachSaved = { entry ->
                scope.launch {
                    updateLibrary { cur ->
                        cur.copy(downloads = (listOf(entry) + cur.downloads).distinctBy { it.track.url })
                    }
                    enforceStorageCap(currentTrack?.url)
                }
            },
            onDone = { ok, fail ->
                scope.launch {
                    showMessage("Finished $label: $ok downloaded" + if (fail > 0) ", $fail failed" else "")
                }
            }
        )
    }

    fun applyTrackAccent(url: String?) {
        if (!library.settings.dynamicColors || (ecoActive && library.settings.ecoPauseDecorations) || url.isNullOrBlank()) return
        scope.launch {
            DesktopImageLoader.loadWithAccent(url)?.accentRgb?.let { dynamicAccentRgb = it }
        }
    }

    var automixTriggeredForUrl by remember { mutableStateOf<String?>(null) }

    fun playTrack(track: DesktopTrack, sourceList: List<DesktopTrack>, fadeInSeconds: Int = 0) {
        val nextQueue = if (sourceList.isNotEmpty()) {
            if (sourceList.any { it.url == track.url }) sourceList else listOf(track) + sourceList
        } else {
            listOf(track)
        }
        queue = nextQueue
        currentIndex = nextQueue.indexOfFirst { it.url == track.url }.coerceAtLeast(0)
        currentTrack = track
        currentDetails = null
        resolveError = null
        skipSegments = emptyList()
        lastSkippedStartMs = -1L
        automixTriggeredForUrl = null
        isResolving = true
        applyTrackAccent(track.thumbnailUrl)

        updateLibrary { cur ->
            cur.copy(
                recentTracks = (listOf(track) + cur.recentTracks.filterNot { it.url == track.url }).take(150),
                stats = DesktopStatsMath.recordPlay(cur.stats, track),
                lastQueue = DesktopQueueSnapshot(nextQueue.take(100), currentIndex, 0L)
            )
        }
        if (!DesktopLocalAudio.isLocalUri(track.url)) {
            scrobbler.scrobble(track)
        }

        scope.launch {
            // SponsorBlock fetch (best-effort, paused in Battery Saver when decorations paused)
            if (library.settings.sponsorBlockEnabled && !(ecoActive && library.settings.ecoPauseDecorations)) {
                val vid = DesktopLinks.extractVideoId(track.url)
                if (!vid.isNullOrBlank()) {
                    launch { skipSegments = DesktopSponsorBlock.fetchMusicOfftopic(vid) }
                }
            }
            // Local file or offline download playback
            val offline = downloadedByUrl[track.url]
            if (DesktopLocalAudio.isLocalUri(track.url)) {
                val localFile = runCatching { File(java.net.URI(track.url)) }.getOrNull()
                isResolving = false
                if (localFile != null && localFile.isFile) {
                    audioPlayer.playLocalFile(
                        filePath = localFile.absolutePath,
                        formatLabel = localFile.extension.uppercase(),
                        bitrateKbps = 0,
                        sourceLabel = "Local File",
                        initialVolume = library.settings.volume,
                        fadeInSeconds = fadeInSeconds
                    )
                } else {
                    resolveError = "Local audio file not found."
                }
            } else if (offline != null && File(offline.localPath).isFile) {
                isResolving = false
                audioPlayer.playLocalFile(
                    filePath = offline.localPath,
                    formatLabel = offline.formatLabel,
                    bitrateKbps = offline.bitrateKbps,
                    sourceLabel = "Offline",
                    initialVolume = library.settings.volume,
                    fadeInSeconds = fadeInSeconds
                )
            } else {
                runCatching { DesktopYtmRepository.resolveStream(track, effectiveQuality, library.settings.playbackMode) }
                    .onSuccess { resolved ->
                        isResolving = false
                        currentDetails = resolved.details
                        audioPlayer.playStream(resolved, library.settings.volume, fadeInSeconds = fadeInSeconds)
                    }
                    .onFailure { err ->
                        isResolving = false
                        resolveError = err.message ?: "Unable to stream this track"
                    }
            }
        }
    }

    val playNextRef = remember { mutableStateOf<() -> Unit>({}) }
    val playPrevRef = remember { mutableStateOf<() -> Unit>({}) }
    playNextRef.value = {
        val active = currentTrack
        if (sleepEndOfTrack) {
            sleepEndOfTrack = false
            audioPlayer.pause()
            showMessage("Sleep timer paused playback after track ended.")
        } else if (active != null && repeatMode == DesktopRepeatMode.ONE) {
            playTrack(active, queue)
        } else if (queue.isNotEmpty()) {
            when {
                shuffleEnabled && queue.size > 1 -> {
                    val candidates = queue.indices.filter { it != currentIndex }
                    val pick = candidates[Random.nextInt(candidates.size)]
                    playTrack(queue[pick], queue)
                }
                currentIndex + 1 < queue.size -> playTrack(queue[currentIndex + 1], queue)
                repeatMode == DesktopRepeatMode.ALL -> playTrack(queue.first(), queue)
                library.settings.autoplayRelated && active != null && !DesktopLocalAudio.isLocalUri(active.url) -> {
                    scope.launch {
                        val related = DesktopYtmRepository.getRelatedTracks(active.url)
                            .filter { rel -> queue.none { it.url == rel.url } }
                        val filtered = DesktopContentFilter.filter(related, library.settings.hideExplicit)
                        if (filtered.isNotEmpty()) {
                            val extended = queue + filtered
                            queue = extended
                            playTrack(filtered.first(), extended)
                        }
                    }
                }
            }
        }
    }
    playPrevRef.value = {
        if (playback.positionMs > 4_000L) {
            audioPlayer.seekTo(0L)
        } else if (currentIndex > 0 && queue.isNotEmpty()) {
            playTrack(queue[currentIndex - 1], queue)
        }
    }

    LaunchedEffect(playback.positionMs, playback.durationMs, playback.isPlaying, currentTrack?.url) {
        val active = currentTrack ?: return@LaunchedEffect
        if (!playback.isPlaying || automixTriggeredForUrl == active.url || repeatMode == DesktopRepeatMode.ONE || sleepEndOfTrack) {
            return@LaunchedEffect
        }
        val nextTrack = when {
            shuffleEnabled && queue.size > 1 -> queue.firstOrNull { it.url != active.url }
            currentIndex + 1 in queue.indices -> queue[currentIndex + 1]
            repeatMode == DesktopRepeatMode.ALL && queue.size > 1 -> queue.first()
            else -> null
        } ?: return@LaunchedEffect
        val fadeSec = DesktopAutomixMath.computeCrossfadeSeconds(
            outgoingTitle = active.title,
            outgoingDurationMs = playback.durationMs,
            incomingTitle = nextTrack.title,
            incomingDurationMs = nextTrack.durationSeconds * 1000L,
            userCrossfadeSeconds = library.settings.crossfadeSeconds,
            automixEnabled = library.settings.automixEnabled
        )
        if (DesktopAutomixMath.shouldArm(playback.positionMs, playback.durationMs, fadeSec, false)) {
            automixTriggeredForUrl = active.url
            audioPlayer.beginCrossfadeOut(fadeSec)
            playTrack(nextTrack, queue, fadeInSeconds = fadeSec)
        }
    }

    LaunchedEffect(Unit) {
        audioPlayer.onTrackEnded = { scope.launch { playNextRef.value() } }
        audioPlayer.applyEq(library.settings.eqSettings)
        localTracks = DesktopLocalAudio.scanFolder(library.settings.localMusicFolder)
        registerSaveOnClose { persistQueueSnapshot() }
        registerShortcuts { sc ->
            if (availableUpdate != null) return@registerShortcuts
            when (sc) {
                DesktopShortcut.PLAY_PAUSE -> {
                    val t = currentTrack
                    if (t != null && playback.durationMs == 0L && !playback.isPlaying && !playback.isBuffering) {
                        playTrack(t, queue)
                    } else {
                        audioPlayer.togglePlayPause()
                    }
                }
                DesktopShortcut.NEXT -> playNextRef.value()
                DesktopShortcut.PREV -> playPrevRef.value()
                DesktopShortcut.FOCUS_SEARCH -> {
                    page = DesktopPage.SEARCH
                    activeArtist = null
                    activeAlbum = null
                    scope.launch {
                        delay(80)
                        runCatching { searchFocusRequester.requestFocus() }
                    }
                }
                DesktopShortcut.TOGGLE_PANEL -> showRightPanel = !showRightPanel
                DesktopShortcut.TOGGLE_MUTE -> {
                    val nextVol = if (library.settings.volume > 0.01f) {
                        preMuteVolume = library.settings.volume
                        0f
                    } else {
                        preMuteVolume.coerceAtLeast(0.2f)
                    }
                    audioPlayer.setVolume(nextVol)
                    updateLibrary { it.copy(settings = it.settings.copy(volume = nextVol)) }
                }
            }
        }
        // What's New popup once per version
        if (library.lastSeenVersion != DesktopUpdateChecker.CURRENT_VERSION) {
            showChangelogDialog = true
            updateLibrary { it.copy(lastSeenVersion = DesktopUpdateChecker.CURRENT_VERSION) }
        }
        // Always check once on launch for mandatory updates; keep any persisted required update if offline
        launch {
            DesktopUpdateChecker.checkLatestResult().onSuccess { found ->
                availableUpdate = found
            }
        }
    }

    // Sleep timer tick & 10s linear fade-out
    LaunchedEffect(sleepRemainingSec) {
        if (sleepRemainingSec <= 0) {
            audioPlayer.setVolumeMultiplier(1f)
            return@LaunchedEffect
        }
        while (sleepRemainingSec > 0) {
            audioPlayer.setVolumeMultiplier(DesktopSleepTimerMath.volumeFactor(sleepRemainingSec))
            delay(1000L)
            sleepRemainingSec = (sleepRemainingSec - 1).coerceAtLeast(0)
            if (sleepRemainingSec == 0) {
                audioPlayer.pause()
                audioPlayer.setVolumeMultiplier(1f)
                showMessage("Sleep timer paused playback.")
            }
        }
    }

    // SponsorBlock skip monitor
    LaunchedEffect(playback.positionMs, skipSegments, library.settings.sponsorBlockEnabled) {
        if (!library.settings.sponsorBlockEnabled || skipSegments.isEmpty()) return@LaunchedEffect
        val hit = DesktopSponsorBlock.activeSegmentAt(skipSegments, playback.positionMs) ?: return@LaunchedEffect
        if (hit.startMs != lastSkippedStartMs) {
            lastSkippedStartMs = hit.startMs
            audioPlayer.seekTo(hit.endMs)
            showMessage("SponsorBlock skipped non-music segment")
        }
    }

    fun loadHome(moodLabel: String = selectedMood, forceRefresh: Boolean = false) {
        selectedMood = moodLabel
        val moodQuery = moods.firstOrNull { it.first == moodLabel }?.second.orEmpty()
        isHomeLoading = true
        homeError = null
        scope.launch {
            runCatching {
                val region = library.settings.region
                val c = DesktopYtmRepository.searchSongs(moodQuery.ifBlank { region.chartQuery }, useCache = !forceRefresh)
                val q = DesktopYtmRepository.searchSongs(if (moodQuery.isBlank()) region.quickPicksQuery else "$moodQuery hits", useCache = !forceRefresh)
                c to q
            }.onSuccess { (c, q) ->
                charts = c
                quickPicks = q
                isHomeLoading = false
            }.onFailure { err ->
                homeError = err.message ?: "Failed to load Home feed"
                isHomeLoading = false
            }
        }
    }

    LaunchedEffect(library.settings.regionCode) { loadHome(selectedMood) }

    // Fetch lyrics (with custom/local override priority)
    LaunchedEffect(currentTrack?.url, library.customLyrics[currentTrack?.url]) {
        val t = currentTrack
        if (t == null) {
            lyrics = DesktopLyricsResult()
            return@LaunchedEffect
        }
        val custom = library.customLyrics[t.url]
        if (!custom.isNullOrBlank()) {
            lyrics = DesktopLyricsRepo.parseLrcOrPlain(custom, source = "Custom")
            isLyricsLoading = false
            return@LaunchedEffect
        }
        isLyricsLoading = true
        lyrics = DesktopLyricsRepo.fetchLyrics(t.title, t.artist)
        isLyricsLoading = false
    }

    // Debounced search autocomplete suggestions
    LaunchedEffect(searchQuery, ecoActive) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            searchSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(if (ecoActive) 550L else 280L)
        searchSuggestions = DesktopYtmRepository.getSearchSuggestions(q)
    }

    fun runSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: searchQuery).trim()
        if (q.isEmpty()) return
        searchQuery = q
        searchSuggestions = emptyList()
        isSearching = true
        searchError = null
        activeArtist = null
        activeAlbum = null
        updateLibrary { cur ->
            cur.copy(searchHistory = (listOf(q) + cur.searchHistory.filterNot { it.equals(q, ignoreCase = true) }).take(25))
        }
        scope.launch {
            runCatching {
                if (searchMode == 0) {
                    searchTracks = DesktopYtmRepository.searchSongs(q)
                } else {
                    searchArtists = DesktopYtmRepository.searchArtists(q)
                }
            }.onFailure { err ->
                searchError = err.message ?: "Search failed"
            }
            isSearching = false
        }
    }

    fun openArtist(url: String) {
        isArtistLoading = true
        activeAlbum = null
        artistTab = 0
        scope.launch {
            runCatching { DesktopYtmRepository.getArtistDetails(url) }
                .onSuccess { activeArtist = it }
                .onFailure { showMessage("Could not load artist: ${it.message}") }
            isArtistLoading = false
        }
    }

    fun openAlbum(album: DesktopAlbum) {
        isAlbumLoading = true
        scope.launch {
            runCatching { DesktopYtmRepository.getAlbumDetails(album) }
                .onSuccess { activeAlbum = it }
                .onFailure { showMessage("Could not load album: ${it.message}") }
            isAlbumLoading = false
        }
    }

    fun openMusicLink(rawUrl: String) {
        val target = DesktopLinks.parse(rawUrl)
        if (target == null) {
            showMessage("Unsupported link. Use YouTube, YouTube Music, Spotify, or Apple Music.")
            return
        }
        scope.launch {
            when (target) {
                is DesktopLinkTarget.Track -> {
                    showMessage("Opening track link...")
                    runCatching { DesktopYtmRepository.getTrackByUrl(target.url) }
                        .onSuccess { playTrack(it, listOf(it)) }
                        .onFailure { showMessage("Failed to load track: ${it.message}") }
                }
                is DesktopLinkTarget.Artist -> openArtist(target.url)
                is DesktopLinkTarget.ExternalSearch -> {
                    showMessage("Resolving external link...")
                    val query = DesktopLinks.resolveExternalQuery(target.url)
                    if (!query.isNullOrBlank()) {
                        page = DesktopPage.SEARCH
                        searchMode = 0
                        runSearch(query)
                    } else {
                        showMessage("Could not resolve title from that link.")
                    }
                }
            }
        }
    }

    fun runAccountSync() {
        if (isSyncingAccount) return
        if (!accountState.isSignedIn) {
            showAccountDialog = true
            return
        }
        isSyncingAccount = true
        scope.launch {
            runCatching {
                val summary = syncClient.syncAll()
                updateLibrary { cur -> DesktopYtMusicSyncClient.mergeIntoLibrary(cur, summary) }
                summary
            }.onSuccess { s ->
                showMessage("Synced ${s.likedCount} liked, ${s.playlistCount} playlist(s), and ${s.historyCount} history tracks.")
            }.onFailure { err ->
                showMessage(err.message ?: "YouTube Music sync failed.")
            }
            isSyncingAccount = false
        }
    }

    val isLiked = currentTrack != null && library.likedTracks.any { it.url == currentTrack?.url }
    fun toggleLike(track: DesktopTrack) {
        val already = library.likedTracks.any { it.url == track.url }
        updateLibrary { cur ->
            val updated = if (already) cur.likedTracks.filterNot { it.url == track.url } else listOf(track) + cur.likedTracks
            cur.copy(likedTracks = updated)
        }
        if (accountState.isSignedIn && !DesktopLocalAudio.isLocalUri(track.url)) {
            scope.launch {
                syncClient.syncLikeStatus(track.url, liked = !already)
            }
        }
        if (!already && library.settings.autoDownloadLiked && !DesktopLocalAudio.isLocalUri(track.url)) {
            startDownload(track)
        }
    }

    val visibleCharts = remember(charts, library.settings.hideExplicit) {
        DesktopContentFilter.filter(charts, library.settings.hideExplicit)
    }
    val visibleQuickPicks = remember(quickPicks, library.settings.hideExplicit) {
        DesktopContentFilter.filter(quickPicks, library.settings.hideExplicit)
    }
    val visibleSearchTracks = remember(searchTracks, library.settings.hideExplicit) {
        DesktopContentFilter.filter(searchTracks, library.settings.hideExplicit)
    }

    val colorScheme = darkColorScheme(
        primary = accentColor,
        onPrimary = Color.White,
        background = bgColor,
        surface = surfaceColor,
        onBackground = Color.White,
        onSurface = Color.White,
        secondaryContainer = elevatedColor,
        onSecondaryContainer = Color.White
    )

    MaterialTheme(colorScheme = colorScheme) {
        Column(Modifier.fillMaxSize().background(bgColor)) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Sidebar Navigation
                Column(
                    modifier = Modifier.width(224.dp).fillMaxHeight().background(sidebarColor).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 14.dp, top = 2.dp)) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(accentColor, accentColor.copy(alpha = 0.65f))
                                )
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("YTM Floss", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = (-0.3).sp)
                            Text("Desktop ${DesktopUpdateChecker.CURRENT_VERSION}", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    SidebarItem("Home", Icons.Rounded.Home, page == DesktopPage.HOME, accentColor) {
                        page = DesktopPage.HOME; activeArtist = null; activeAlbum = null
                    }
                    SidebarItem("Search", Icons.Rounded.Search, page == DesktopPage.SEARCH, accentColor) {
                        page = DesktopPage.SEARCH; activeArtist = null; activeAlbum = null
                    }
                    SidebarItem("Library", Icons.Rounded.LibraryMusic, page == DesktopPage.LIBRARY, accentColor) {
                        page = DesktopPage.LIBRARY; activeArtist = null; activeAlbum = null
                    }
                    SidebarItem("Settings", Icons.Rounded.Settings, page == DesktopPage.SETTINGS, accentColor) {
                        page = DesktopPage.SETTINGS; activeArtist = null; activeAlbum = null
                    }
                    SidebarItem("About", Icons.Rounded.Info, page == DesktopPage.ABOUT, accentColor) {
                        page = DesktopPage.ABOUT; activeArtist = null; activeAlbum = null
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showOpenLinkDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DesktopHairlineStrong),
                        contentPadding = PaddingValues(vertical = 9.dp, horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Link", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { showAccountDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (accountState.isSignedIn) accentColor.copy(alpha = 0.55f) else DesktopHairlineStrong
                        ),
                        contentPadding = PaddingValues(vertical = 9.dp, horizontal = 12.dp)
                    ) {
                        Icon(
                            if (accountState.isSignedIn) Icons.Rounded.AccountCircle else Icons.AutoMirrored.Rounded.Login,
                            null,
                            tint = if (accountState.isSignedIn) accentColor else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            accountState.name?.take(16) ?: if (accountState.isSignedIn) "Account & Sync" else "Google Sign In",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (ecoActive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1F3A26).copy(alpha = 0.72f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.EnergySavingsLeaf, null, tint = Color(0xFF7BE082), modifier = Modifier.size(14.dp))
                            Text(
                                buildString {
                                    append("Battery Saver")
                                    powerStatus.batteryPercent?.let { append(" • $it%") }
                                },
                                color = Color(0xFF7BE082),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "${library.likedTracks.size} liked • ${library.downloads.size} offline",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "${library.settings.region.label} • ${effectiveQuality.name}",
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(DesktopHairline))

                // Main Content Area
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            if (library.settings.amoledTheme || ecoActive) {
                                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bgColor, bgColor))
                            } else {
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to accentColor.copy(alpha = 0.13f),
                                    0.32f to bgColor,
                                    1f to bgColor
                                )
                            }
                        )
                ) {
                    Column(Modifier.fillMaxSize()) {
                        statusBanner?.let { msg ->
                            Row(
                                Modifier.fillMaxWidth().background(elevatedColor).padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(msg, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { statusBanner = null }, modifier = Modifier.size(22.dp)) {
                                    Icon(Icons.Rounded.Close, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        when {
                            isAlbumLoading -> CenterSpinner("Loading album...")
                            activeAlbum != null -> AlbumDetailView(
                                album = activeAlbum!!,
                                likedUrls = library.likedTracks.map { it.url }.toSet(),
                                downloadedUrls = downloadedByUrl.keys,
                                downloadProgress = downloadProgress,
                                surfaceColor = surfaceColor,
                                accentColor = accentColor,
                                onBack = { activeAlbum = null },
                                onPlay = { t -> playTrack(t, activeAlbum!!.tracks) },
                                onShuffle = {
                                    val sh = activeAlbum!!.tracks.shuffled()
                                    if (sh.isNotEmpty()) playTrack(sh.first(), sh)
                                },
                                onSaveAsPlaylist = {
                                    val a = activeAlbum!!
                                    updateLibrary { cur ->
                                        cur.copy(playlists = cur.playlists + DesktopPlaylist(UUID.randomUUID().toString(), a.name, a.tracks))
                                    }
                                    showMessage("Saved \"${a.name}\" to playlists.")
                                },
                                onDownloadAll = { startBatchDownload(activeAlbum!!.tracks, activeAlbum!!.name) },
                                onToggleLike = ::toggleLike,
                                onDownload = ::startDownload,
                                onAddToPlaylist = { playlistPickerTrack = it }
                            )
                            isArtistLoading -> CenterSpinner("Loading artist profile...")
                            activeArtist != null -> ArtistDetailView(
                                artist = activeArtist!!,
                                activeTab = artistTab,
                                onSelectTab = { artistTab = it },
                                likedUrls = library.likedTracks.map { it.url }.toSet(),
                                downloadedUrls = downloadedByUrl.keys,
                                downloadProgress = downloadProgress,
                                surfaceColor = surfaceColor,
                                accentColor = accentColor,
                                onBack = { activeArtist = null },
                                onPlay = { t, src -> playTrack(t, src) },
                                onShuffle = {
                                    val sh = activeArtist!!.topTracks.shuffled()
                                    if (sh.isNotEmpty()) playTrack(sh.first(), sh)
                                },
                                onOpenAlbum = ::openAlbum,
                                onToggleLike = ::toggleLike,
                                onDownload = ::startDownload,
                                onAddToPlaylist = { playlistPickerTrack = it }
                            )
                            page == DesktopPage.HOME -> HomeView(
                                charts = visibleCharts,
                                quickPicks = visibleQuickPicks,
                                isLoading = isHomeLoading,
                                error = homeError,
                                selectedMood = selectedMood,
                                moods = moods.map { it.first },
                                likedUrls = library.likedTracks.map { it.url }.toSet(),
                                downloadedUrls = downloadedByUrl.keys,
                                downloadProgress = downloadProgress,
                                surfaceColor = surfaceColor,
                                accentColor = accentColor,
                                onSelectMood = { loadHome(it) },
                                onRefresh = { loadHome(selectedMood, forceRefresh = true) },
                                onOpenLink = { showOpenLinkDialog = true },
                                onPlay = ::playTrack,
                                onToggleLike = ::toggleLike,
                                onDownload = ::startDownload,
                                onAddToPlaylist = { playlistPickerTrack = it },
                                onOpenArtist = ::openArtist
                            )
                            page == DesktopPage.SEARCH -> SearchView(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                mode = searchMode,
                                onModeChange = { searchMode = it; if (searchQuery.isNotBlank()) runSearch() },
                                suggestions = searchSuggestions,
                                history = library.searchHistory,
                                tracks = visibleSearchTracks,
                                artists = searchArtists,
                                isSearching = isSearching,
                                error = searchError,
                                likedUrls = library.likedTracks.map { it.url }.toSet(),
                                downloadedUrls = downloadedByUrl.keys,
                                downloadProgress = downloadProgress,
                                surfaceColor = surfaceColor,
                                elevatedColor = elevatedColor,
                                accentColor = accentColor,
                                focusRequester = searchFocusRequester,
                                onSearch = { runSearch(it) },
                                onClearHistory = { updateLibrary { it.copy(searchHistory = emptyList()) } },
                                onPlay = ::playTrack,
                                onToggleLike = ::toggleLike,
                                onDownload = ::startDownload,
                                onAddToPlaylist = { playlistPickerTrack = it },
                                onOpenArtist = ::openArtist
                            )
                            page == DesktopPage.LIBRARY -> LibraryView(
                                library = library,
                                smartPlaylists = smartPlaylists,
                                statsSummary = statsSummary,
                                activeTab = libraryTab,
                                onTabChange = { libraryTab = it; activePlaylistId = null; activeSmartPlaylistId = null },
                                filterQuery = libraryFilter,
                                onFilterChange = { libraryFilter = it },
                                activePlaylistId = activePlaylistId,
                                onSelectPlaylist = { activePlaylistId = it; activeSmartPlaylistId = null; playlistSort = DesktopPlaylistSort.CUSTOM },
                                activeSmartPlaylistId = activeSmartPlaylistId,
                                onSelectSmartPlaylist = { activeSmartPlaylistId = it; activePlaylistId = null },
                                playlistSort = playlistSort,
                                onPlaylistSortChange = { playlistSort = it },
                                downloadedUrls = downloadedByUrl.keys,
                                downloadProgress = downloadProgress,
                                localTracks = localTracks,
                                surfaceColor = surfaceColor,
                                elevatedColor = elevatedColor,
                                accentColor = accentColor,
                                accentRgb = activeAccentRgb,
                                onCreatePlaylist = { showCreatePlaylist = true },
                                onRenamePlaylist = { renamePlaylistTarget = it },
                                onExportPlaylist = { exportPlaylistTarget = it },
                                onImportPlaylist = {
                                    val file = chooseOpenFile("Import Playlist or Backup", "Playlists (*.json, *.m3u, *.m3u8, *.csv)", "json", "m3u", "m3u8", "csv")
                                    if (file != null && file.isFile) {
                                        runCatching {
                                            val (liked, pls) = DesktopBackupCodec.parseImport(file.readText(Charsets.UTF_8), file.nameWithoutExtension)
                                            updateLibrary { cur ->
                                                cur.copy(
                                                    likedTracks = (cur.likedTracks + liked).distinctBy { it.url },
                                                    playlists = cur.playlists + pls
                                                )
                                            }
                                            showMessage("Imported ${pls.size} playlist(s) and ${liked.size} liked track(s).")
                                        }.onFailure { err -> showMessage("Import failed: ${err.message}") }
                                    }
                                },
                                onDeletePlaylist = { id ->
                                    updateLibrary { it.copy(playlists = it.playlists.filterNot { p -> p.id == id }) }
                                    if (activePlaylistId == id) activePlaylistId = null
                                },
                                onRemoveDuplicates = { pl ->
                                    val deduped = DesktopPlaylistTools.deduplicate(pl.tracks)
                                    val removed = pl.tracks.size - deduped.size
                                    updateLibrary { cur ->
                                        cur.copy(playlists = cur.playlists.map { if (it.id == pl.id) it.copy(tracks = deduped) else it })
                                    }
                                    showMessage("Removed $removed duplicate track(s).")
                                },
                                onMovePlaylistTrack = { pl, from, to ->
                                    val moved = DesktopPlaylistTools.moveItem(pl.tracks, from, to)
                                    updateLibrary { cur ->
                                        cur.copy(playlists = cur.playlists.map { if (it.id == pl.id) it.copy(tracks = moved) else it })
                                    }
                                },
                                onRemoveTrackFromPlaylist = { plId, trackUrl ->
                                    updateLibrary { cur ->
                                        cur.copy(playlists = cur.playlists.map { p ->
                                            if (p.id == plId) p.copy(tracks = p.tracks.filterNot { it.url == trackUrl }) else p
                                        })
                                    }
                                },
                                onSaveWrappedPng = {
                                    val f = chooseSaveFile("Save Mini Wrapped Card", "ytm-floss-wrapped.png", "PNG Image (*.png)", "png")
                                    if (f != null) {
                                        val ok = DesktopShareCards.saveStatsCard(statsSummary, activeAccentRgb, f)
                                        showMessage(if (ok) "Saved stats card to ${f.name}" else "Failed to save stats card")
                                    }
                                },
                                onDownload = ::startDownload,
                                onDownloadAll = ::startBatchDownload,
                                onDeleteDownload = { d ->
                                    downloadManager.deleteFile(d.localPath)
                                    updateLibrary { cur -> cur.copy(downloads = cur.downloads.filterNot { it.track.url == d.track.url }) }
                                },
                                onChooseLocalFolder = {
                                    val dir = chooseDirectory("Choose Local Music Folder", library.settings.localMusicFolder)
                                    if (dir != null) {
                                        updateLibrary { it.copy(settings = it.settings.copy(localMusicFolder = dir.absolutePath)) }
                                        localTracks = DesktopLocalAudio.scanFolder(dir.absolutePath)
                                        showMessage("Found ${localTracks.size} local track(s) in ${dir.name}")
                                    }
                                },
                                onRefreshLocal = {
                                    localTracks = DesktopLocalAudio.scanFolder(library.settings.localMusicFolder)
                                    showMessage("Scanned ${localTracks.size} local track(s).")
                                },
                                onPlay = ::playTrack,
                                onToggleLike = ::toggleLike,
                                onAddToPlaylist = { playlistPickerTrack = it },
                                onOpenArtist = ::openArtist
                            )
                            page == DesktopPage.SETTINGS -> SettingsView(
                                settings = library.settings,
                                ecoActive = ecoActive,
                                powerStatus = powerStatus,
                                downloadsBytes = library.downloads.sumOf { it.fileSizeBytes },
                                downloadCount = library.downloads.size,
                                crashCount = DesktopCrashStore.load().size,
                                scrobblePending = scrobbler.currentConfig().pendingCount,
                                isCheckingUpdate = isCheckingUpdate,
                                accountState = accountState,
                                isSyncingAccount = isSyncingAccount,
                                surfaceColor = surfaceColor,
                                accentColor = accentColor,
                                onOpenAccount = { showAccountDialog = true },
                                onSyncAccount = ::runAccountSync,
                                onSignOutAccount = {
                                    accountStore.signOut()
                                    showMessage("Signed out from YouTube Music.")
                                },
                                onUpdate = { next ->
                                    val prevEq = library.settings.eqSettings
                                    updateLibrary { it.copy(settings = next) }
                                    if (prevEq != next.eqSettings) audioPlayer.applyEq(next.eqSettings)
                                },
                                onRefreshPower = {
                                    scope.launch {
                                        powerStatus = DesktopPowerManager.detectPowerStatus(forceRefresh = true)
                                    }
                                },
                                onClearCaches = {
                                    DesktopImageLoader.clearMemoryCache()
                                    DesktopImageLoader.clearDiskCache()
                                    DesktopYtmRepository.clearCaches()
                                    System.gc()
                                    showMessage("Cleared artwork & search caches and trimmed memory.")
                                },
                                onOpenEq = { showEqDialog = true },
                                onOpenStorageLimit = { showStorageLimitDialog = true },
                                onChooseLocalFolder = {
                                    val dir = chooseDirectory("Choose Local Music Folder", library.settings.localMusicFolder)
                                    if (dir != null) {
                                        updateLibrary { it.copy(settings = it.settings.copy(localMusicFolder = dir.absolutePath)) }
                                        localTracks = DesktopLocalAudio.scanFolder(dir.absolutePath)
                                        showMessage("Local folder updated (${localTracks.size} tracks).")
                                    }
                                },
                                onOpenScrobbling = { showScrobblingDialog = true },
                                onExportBackup = {
                                    val f = chooseSaveFile("Export YTM Floss Backup", "ytm-floss-backup.json", "JSON Backup (*.json)", "json")
                                    if (f != null) {
                                        runCatching {
                                            f.writeText(DesktopBackupCodec.exportFullJson(library), Charsets.UTF_8)
                                            showMessage("Exported backup to ${f.name}")
                                        }.onFailure { showMessage("Export failed: ${it.message}") }
                                    }
                                },
                                onRestoreBackup = {
                                    val f = chooseOpenFile("Restore Backup or Import Playlist", "Backup (*.json, *.m3u, *.csv)", "json", "m3u", "m3u8", "csv")
                                    if (f != null && f.isFile) {
                                        runCatching {
                                            val (liked, pls) = DesktopBackupCodec.parseImport(fileText(f), f.nameWithoutExtension)
                                            updateLibrary { cur ->
                                                cur.copy(
                                                    likedTracks = (liked + cur.likedTracks).distinctBy { it.url },
                                                    playlists = cur.playlists + pls
                                                )
                                            }
                                            showMessage("Restored ${liked.size} liked track(s) and ${pls.size} playlist(s).")
                                        }.onFailure { showMessage("Restore failed: ${it.message}") }
                                    }
                                },
                                onCheckUpdates = {
                                    isCheckingUpdate = true
                                    scope.launch {
                                        val result = DesktopUpdateChecker.checkLatestResult()
                                        isCheckingUpdate = false
                                        result.onSuccess { found ->
                                            availableUpdate = found
                                            if (found == null) {
                                                showMessage("You're on the latest desktop version (${DesktopUpdateChecker.CURRENT_VERSION}).")
                                            }
                                        }.onFailure { err ->
                                            showMessage(err.message ?: "Could not check for updates.")
                                        }
                                    }
                                },
                                onOpenCrashes = { showCrashDialog = true },
                                onOpenChangelog = { showChangelogDialog = true },
                                onClearHistory = {
                                    updateLibrary { it.copy(recentTracks = emptyList(), searchHistory = emptyList()) }
                                    showMessage("Cleared listening & search history.")
                                }
                            )
                            page == DesktopPage.ABOUT -> AboutView(
                                surfaceColor = surfaceColor,
                                accentColor = accentColor,
                                onOpenChangelog = { showChangelogDialog = true },
                                onOpenSupport = { showSupportDialog = true }
                            )
                        }
                    }
                }

                // Right Panel (Queue / Lyrics / Details)
                if (showRightPanel) {
                    val currentOffsetMs = currentTrack?.let { library.lyricsOffsetsMs[it.url] } ?: 0L
                    RightPanel(
                        tab = rightTab,
                        onTabChange = { rightTab = it },
                        queue = queue,
                        currentIndex = currentIndex,
                        currentTrack = currentTrack,
                        currentDetails = currentDetails,
                        positionMs = playback.positionMs,
                        isVideoPlaying = playback.isVideoPlaying,
                        playbackMode = library.settings.playbackMode,
                        lyrics = lyrics,
                        isLyricsLoading = isLyricsLoading,
                        lyricsOffsetMs = currentOffsetMs,
                        romanizeLyrics = library.settings.romanizeLyrics,
                        sidebarColor = sidebarColor,
                        elevatedColor = elevatedColor,
                        accentColor = accentColor,
                        onPlayFromQueue = { idx -> if (idx in queue.indices) playTrack(queue[idx], queue) },
                        onMoveQueueItem = { from, to ->
                            val moved = DesktopPlaylistTools.moveItem(queue, from, to)
                            val curUrl = currentTrack?.url
                            queue = moved
                            currentIndex = if (curUrl != null) moved.indexOfFirst { it.url == curUrl } else -1
                        },
                        onRemoveFromQueue = { idx ->
                            if (idx in queue.indices) {
                                val next = queue.toMutableList().apply { removeAt(idx) }
                                queue = next
                                if (idx < currentIndex) currentIndex-- else if (idx == currentIndex) currentIndex = currentIndex.coerceAtMost(next.lastIndex)
                            }
                        },
                        onClearQueue = { queue = emptyList(); currentIndex = -1 },
                        onSeek = { audioPlayer.seekTo(it) },
                        onAdjustOffset = { delta ->
                            val t = currentTrack ?: return@RightPanel
                            val next = if (delta == 0L) 0L else (currentOffsetMs + delta).coerceIn(-10_000L, 10_000L)
                            updateLibrary { cur -> cur.copy(lyricsOffsetsMs = cur.lyricsOffsetsMs + (t.url to next)) }
                        },
                        onToggleRomanize = {
                            updateLibrary { it.copy(settings = it.settings.copy(romanizeLyrics = !it.settings.romanizeLyrics)) }
                        },
                        onEditLyrics = { if (currentTrack != null) showCustomLyricsDialog = true },
                        onSaveLyricCard = { lines ->
                            val t = currentTrack ?: return@RightPanel
                            val f = chooseSaveFile("Save Lyric Quote Card", "ytm-floss-lyrics.png", "PNG Image (*.png)", "png")
                            if (f != null) {
                                val ok = DesktopShareCards.saveLyricCard(t, lines, activeAccentRgb, f)
                                showMessage(if (ok) "Saved lyric card to ${f.name}" else "Failed to save lyric card")
                            }
                        },
                        onOpenArtist = ::openArtist,
                        onOpenStatsForNerds = { showStatsForNerds = true }
                    )
                }
            }

            // Bottom Player Bar
            DesktopPlayerBar(
                track = currentTrack,
                playback = playback,
                playbackMode = library.settings.playbackMode,
                isResolving = isResolving,
                errorText = resolveError ?: playback.errorMessage,
                isLiked = isLiked,
                isDownloaded = currentTrack != null && downloadedByUrl.containsKey(currentTrack?.url),
                downloadPct = currentTrack?.let { downloadProgress[it.url] },
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                sleepRemainingSec = sleepRemainingSec,
                sleepEndOfTrack = sleepEndOfTrack,
                showRightPanel = showRightPanel,
                surfaceColor = surfaceColor,
                accentColor = accentColor,
                onTogglePlay = {
                    val t = currentTrack
                    if (t != null && playback.durationMs == 0L && !playback.isPlaying && !playback.isBuffering) {
                        playTrack(t, queue)
                    } else {
                        audioPlayer.togglePlayPause()
                    }
                },
                onPrev = { playPrevRef.value() },
                onNext = { playNextRef.value() },
                onSeek = { audioPlayer.seekTo(it) },
                onVolumeChange = { v ->
                    audioPlayer.setVolume(v)
                    updateLibrary { it.copy(settings = it.settings.copy(volume = v)) }
                },
                onToggleMute = {
                    val nextVol = if (library.settings.volume > 0.01f) {
                        preMuteVolume = library.settings.volume
                        0f
                    } else preMuteVolume.coerceAtLeast(0.2f)
                    audioPlayer.setVolume(nextVol)
                    updateLibrary { it.copy(settings = it.settings.copy(volume = nextVol)) }
                },
                onToggleLike = { currentTrack?.let(::toggleLike) },
                onDownload = { currentTrack?.let(::startDownload) },
                onToggleShuffle = { shuffleEnabled = !shuffleEnabled },
                onCycleRepeat = { repeatMode = repeatMode.next() },
                onTogglePlaybackMode = {
                    val nextMode = if (library.settings.playbackMode == DesktopPlaybackMode.VIDEO) {
                        DesktopPlaybackMode.AUDIO
                    } else {
                        DesktopPlaybackMode.VIDEO
                    }
                    updateLibrary { it.copy(settings = it.settings.copy(playbackMode = nextMode)) }
                    if (nextMode == DesktopPlaybackMode.VIDEO) {
                        showRightPanel = true
                        rightTab = 2
                    }
                    currentTrack?.let { active -> playTrack(active, queue) }
                },
                onOpenSpeed = { showSpeedDialog = true },
                onOpenSleep = { showSleepDialog = true },
                onOpenStats = { showStatsForNerds = true },
                onToggleRightPanel = { showRightPanel = !showRightPanel },
                onOpenArtist = { currentTrack?.uploaderUrl?.let(::openArtist) }
            )
        }

        // Core & Feature Dialogs
        if (showCreatePlaylist) {
            CreatePlaylistDialog(
                accentColor = accentColor,
                surfaceColor = surfaceColor,
                onDismiss = { showCreatePlaylist = false },
                onCreate = { name ->
                    updateLibrary { cur -> cur.copy(playlists = cur.playlists + DesktopPlaylist(UUID.randomUUID().toString(), name)) }
                    showCreatePlaylist = false
                }
            )
        }
        renamePlaylistTarget?.let { pl ->
            DesktopRenamePlaylistDialog(
                currentName = pl.name,
                accent = accentColor,
                surface = surfaceColor,
                onRename = { newName ->
                    updateLibrary { cur -> cur.copy(playlists = cur.playlists.map { if (it.id == pl.id) it.copy(name = newName) else it }) }
                },
                onDismiss = { renamePlaylistTarget = null }
            )
        }
        exportPlaylistTarget?.let { pl ->
            DesktopExportFormatDialog(
                playlistName = pl.name,
                surface = surfaceColor,
                onExportJson = {
                    val f = chooseSaveFile("Export Playlist (JSON)", "${safeFilename(pl.name)}.json", "JSON (*.json)", "json")
                    if (f != null) {
                        val single = DesktopBackupCodec.exportFullJson(DesktopLibraryData(playlists = listOf(pl)))
                        runCatching { f.writeText(single, Charsets.UTF_8); showMessage("Exported ${f.name}") }
                    }
                },
                onExportM3u = {
                    val f = chooseSaveFile("Export Playlist (M3U)", "${safeFilename(pl.name)}.m3u", "M3U Playlist (*.m3u)", "m3u")
                    if (f != null) {
                        runCatching { f.writeText(DesktopBackupCodec.exportPlaylistM3u(pl.name, pl.tracks), Charsets.UTF_8); showMessage("Exported ${f.name}") }
                    }
                },
                onExportText = {
                    val f = chooseSaveFile("Export Playlist (Text)", "${safeFilename(pl.name)}.txt", "Text (*.txt)", "txt")
                    if (f != null) {
                        runCatching { f.writeText(DesktopBackupCodec.exportPlaylistText(pl.name, pl.tracks), Charsets.UTF_8); showMessage("Exported ${f.name}") }
                    }
                },
                onDismiss = { exportPlaylistTarget = null }
            )
        }
        playlistPickerTrack?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = library.playlists,
                accentColor = accentColor,
                surfaceColor = surfaceColor,
                onDismiss = { playlistPickerTrack = null },
                onPick = { pl ->
                    updateLibrary { cur ->
                        cur.copy(playlists = cur.playlists.map {
                            if (it.id == pl.id) it.copy(tracks = (it.tracks + track).distinctBy { t -> t.url }) else it
                        })
                    }
                    showMessage("Added to \"${pl.name}\"")
                    playlistPickerTrack = null
                },
                onCreateAndAdd = { name ->
                    updateLibrary { cur -> cur.copy(playlists = cur.playlists + DesktopPlaylist(UUID.randomUUID().toString(), name, listOf(track))) }
                    showMessage("Created \"$name\" and added track")
                    playlistPickerTrack = null
                }
            )
        }
        if (showEqDialog) {
            DesktopEqualizerDialog(
                current = library.settings.eqSettings,
                accent = accentColor,
                surface = surfaceColor,
                onApply = { eq ->
                    audioPlayer.applyEq(eq)
                    updateLibrary { it.copy(settings = it.settings.copy(eqSettings = eq)) }
                },
                onDismiss = { showEqDialog = false }
            )
        }
        if (showSpeedDialog) {
            DesktopSpeedDialog(
                currentSpeed = playback.speed,
                accent = accentColor,
                surface = surfaceColor,
                onSelect = { audioPlayer.setSpeed(it) },
                onDismiss = { showSpeedDialog = false }
            )
        }
        if (showSleepDialog) {
            DesktopSleepTimerDialog(
                remainingSec = sleepRemainingSec,
                stopAfterTrack = sleepEndOfTrack,
                accent = accentColor,
                surface = surfaceColor,
                onSetMinutes = { m ->
                    sleepEndOfTrack = false
                    sleepRemainingSec = m * 60
                    showMessage("Sleep timer set for $m min.")
                },
                onSetEndOfTrack = {
                    sleepRemainingSec = 0
                    sleepEndOfTrack = true
                    showMessage("Will pause after current track ends.")
                },
                onCancelTimer = {
                    sleepRemainingSec = 0
                    sleepEndOfTrack = false
                    audioPlayer.setVolumeMultiplier(1f)
                },
                onDismiss = { showSleepDialog = false }
            )
        }
        if (showCustomLyricsDialog && currentTrack != null) {
            val t = currentTrack!!
            val existingRaw = library.customLyrics[t.url]
                ?: lyrics.syncedLines.joinToString("\n") { "[${DesktopFormat.time(it.timeMs)}.00]${it.text}" }
                    .ifBlank { lyrics.plainLyrics.orEmpty() }
            DesktopCustomLyricsDialog(
                track = t,
                initialText = existingRaw,
                accent = accentColor,
                surface = surfaceColor,
                onSave = { raw ->
                    updateLibrary { cur -> cur.copy(customLyrics = cur.customLyrics + (t.url to raw)) }
                    showMessage("Saved custom lyrics.")
                },
                onReset = {
                    updateLibrary { cur -> cur.copy(customLyrics = cur.customLyrics - t.url) }
                    showMessage("Reset to online lyrics.")
                },
                onDismiss = { showCustomLyricsDialog = false }
            )
        }
        if (showOpenLinkDialog) {
            DesktopOpenLinkDialog(
                accent = accentColor,
                surface = surfaceColor,
                onOpen = ::openMusicLink,
                onDismiss = { showOpenLinkDialog = false }
            )
        }
        if (showStatsForNerds) {
            DesktopStatsForNerdsDialog(
                track = currentTrack,
                playback = playback,
                details = currentDetails,
                eqSettings = library.settings.eqSettings,
                queueSize = queue.size,
                surface = surfaceColor,
                onDismiss = { showStatsForNerds = false }
            )
        }
        if (showScrobblingDialog) {
            DesktopScrobblingDialog(
                initial = scrobbler.currentConfig(),
                accent = accentColor,
                surface = surfaceColor,
                onSave = { cfg ->
                    scrobbler.saveConfig(cfg)
                    showMessage("Saved scrobbling settings locally.")
                },
                onFlush = {
                    scrobbler.flushOutbox { sent, rem ->
                        scope.launch { showMessage("Scrobble flush: $sent sent, $rem pending") }
                    }
                },
                onDismiss = { showScrobblingDialog = false }
            )
        }
        if (showCrashDialog && availableUpdate == null) {
            DesktopCrashReportsDialog(accent = accentColor, surface = surfaceColor, onDismiss = { showCrashDialog = false })
        }
        if (showChangelogDialog && availableUpdate == null) {
            DesktopChangelogDialog(accent = accentColor, surface = surfaceColor, onDismiss = { showChangelogDialog = false })
        }
        LaunchedEffect(availableUpdate, playback.isPlaying) {
            if (availableUpdate != null && playback.isPlaying) {
                audioPlayer.pause()
            }
        }
        LaunchedEffect(showChangelogDialog, availableUpdate) {
            if (availableUpdate != null) {
                audioPlayer.pause()
            } else if (!supportAutoChecked && !showChangelogDialog) {
                supportAutoChecked = true
                if (DesktopSupportPolicy.shouldShow(library.supportPromptLastShownMs)) {
                    showSupportDialog = true
                }
            }
        }
        if (showSupportDialog && !showChangelogDialog && availableUpdate == null) {
            DesktopSupportDialog(
                accent = accentColor,
                surface = surfaceColor,
                onCopy = { showMessage("Copied UPI ID: ${DesktopSupportPolicy.UPI_ID}") },
                onLater = {
                    updateLibrary { it.copy(supportPromptLastShownMs = System.currentTimeMillis()) }
                    showSupportDialog = false
                },
                isReminder = true
            )
        }
        if (showStorageLimitDialog && availableUpdate == null) {
            DesktopStorageLimitDialog(
                currentMb = library.settings.maxDownloadStorageMb,
                accent = accentColor,
                surface = surfaceColor,
                onSelect = { mb ->
                    updateLibrary { it.copy(settings = it.settings.copy(maxDownloadStorageMb = mb)) }
                    enforceStorageCap(currentTrack?.url)
                },
                onDismiss = { showStorageLimitDialog = false }
            )
        }
        if (showAccountDialog && availableUpdate == null) {
            DesktopAccountDialog(
                accountState = accountState,
                isSyncing = isSyncingAccount,
                accent = accentColor,
                surface = surfaceColor,
                onOpenBrowserLogin = {
                    openExternal("https://music.youtube.com")
                    showMessage("Opened music.youtube.com in your browser. Sign in with Google, then copy or import your cookies.")
                },
                onImportCookiesFile = {
                    val f = chooseOpenFile("Import Cookies File", "Cookies (*.txt, *.json)", "txt", "json")
                    if (f != null && f.isFile) runCatching { fileText(f) }.getOrNull() else null
                },
                onSaveCookies = { raw ->
                    val ok = accountStore.saveCookies(raw)
                    if (ok) {
                        showMessage("Cookies encrypted & saved. Syncing YouTube Music...")
                        runAccountSync()
                    }
                    ok
                },
                onSyncNow = ::runAccountSync,
                onSignOut = {
                    accountStore.signOut()
                    showMessage("Signed out from YouTube Music.")
                },
                onDismiss = { showAccountDialog = false }
            )
        }
        availableUpdate?.let { upd ->
            var updateStatusMsg by remember(upd.version) { mutableStateOf<String?>(null) }
            DesktopUpdateDialog(
                update = upd,
                accent = accentColor,
                surface = surfaceColor,
                isChecking = isCheckingUpdate,
                statusMessage = updateStatusMsg,
                onCheckAgain = {
                    isCheckingUpdate = true
                    updateStatusMsg = null
                    scope.launch {
                        val result = DesktopUpdateChecker.checkLatestResult()
                        isCheckingUpdate = false
                        result.onSuccess { found ->
                            availableUpdate = found
                            if (found != null) {
                                updateStatusMsg = "Please install v${found.version} and restart YTM Floss to continue."
                            }
                        }.onFailure {
                            // Do not unlock on offline/error; only the updated binary passes CURRENT_VERSION
                            updateStatusMsg = "Still waiting for v${upd.version}. Install the update and restart the app."
                        }
                    }
                }
            )
        }
    }
}

private fun fileText(file: File): String = file.readText(Charsets.UTF_8)
private fun safeFilename(raw: String): String = raw.replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-').ifBlank { "playlist" }

@Composable
private fun CenterSpinner(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(10.dp))
            Text(label, color = TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SidebarItem(label: String, icon: ImageVector, selected: Boolean, accentColor: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentColor.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Box(
                Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(accentColor)
            )
            Spacer(Modifier.width(9.dp))
        }
        Icon(icon, null, tint = if (selected) accentColor else TextSecondary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            color = if (selected) Color.White else TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 14.sp
        )
    }
}

@Composable
internal fun RemoteArtwork(url: String?, modifier: Modifier, cornerRadius: Int = 8) {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { bmp = DesktopImageLoader.load(url) }
    Box(
        modifier.clip(RoundedCornerShape(cornerRadius.dp)).background(Color(0xFF23232D)),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bmp
        if (loaded != null) {
            Image(loaded, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF666677), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun TrackRow(
    track: DesktopTrack,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadPct: Int?,
    surfaceColor: Color,
    accentColor: Color,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    ecoMode: Boolean = false,
    trailingExtra: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isCurrent) accentColor.copy(alpha = 0.16f) else surfaceColor.copy(alpha = 0.85f)
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(46.dp)) {
            RemoteArtwork(track.thumbnailUrl, Modifier.fillMaxSize(), cornerRadius = 10)
            if (isCurrent) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.50f)),
                    contentAlignment = Alignment.Center
                ) {
                    DesktopPlayingBars(isPlaying = isPlaying, color = Color.White, ecoMode = ecoMode, height = 14.dp)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    track.title,
                    color = if (isCurrent) accentColor else Color.White,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isDownloaded) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.OfflinePin, null, tint = accentColor, modifier = Modifier.size(14.dp))
                }
            }
            Text(
                track.artist,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onOpenArtist != null && track.uploaderUrl != null) Modifier.clickable { onOpenArtist() } else Modifier
            )
        }
        if (track.durationSeconds > 0L) {
            Text(DesktopFormat.time(track.durationSeconds * 1000L), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
        }
        if (onDownload != null && !DesktopLocalAudio.isLocalUri(track.url)) {
            when {
                downloadPct != null -> Text(
                    if (downloadPct < 0) "..." else "$downloadPct%",
                    color = accentColor,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                !isDownloaded -> IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Download, null, tint = TextSecondary, modifier = Modifier.size(17.dp))
                }
            }
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
            Icon(
                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                null,
                tint = if (isLiked) accentColor else TextSecondary,
                modifier = Modifier.size(17.dp)
            )
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = TextSecondary, modifier = Modifier.size(19.dp))
            }
        }
        trailingExtra?.invoke()
    }
}

@Composable
private fun HomeView(
    charts: List<DesktopTrack>,
    quickPicks: List<DesktopTrack>,
    isLoading: Boolean,
    error: String?,
    selectedMood: String,
    moods: List<String>,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadProgress: Map<String, Int>,
    surfaceColor: Color,
    accentColor: Color,
    onSelectMood: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenLink: () -> Unit,
    onPlay: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onDownload: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("DISCOVER", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("Listen Your Way", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenLink,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DesktopHairlineStrong)
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open URL", fontSize = 12.sp)
                    }
                    IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, null, tint = Color.White) }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(moods) { mood ->
                    val selected = mood == selectedMood
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMood(mood) },
                        label = { Text(mood, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.06f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = DesktopHairline,
                            selectedBorderColor = accentColor
                        )
                    )
                }
            }
        }
        if (isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (error != null) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(surfaceColor).padding(20.dp)) {
                    Text(error, color = Color(0xFFFF8A80))
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onRefresh) { Text("Retry") }
                }
            }
        } else {
            quickPicks.firstOrNull()?.let { hero ->
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(accentColor.copy(alpha = 0.28f), surfaceColor)
                                )
                            )
                            .clickable { onPlay(hero, quickPicks) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RemoteArtwork(hero.thumbnailUrl, Modifier.size(92.dp), cornerRadius = 14)
                        Spacer(Modifier.width(18.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("FEATURED PICK", color = Color.White.copy(alpha = 0.78f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text(hero.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(hero.artist, color = Color.White.copy(alpha = 0.76f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onPlay(hero, quickPicks) },
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play Now", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val sh = quickPicks.shuffled()
                                    if (sh.isNotEmpty()) onPlay(sh.first(), sh)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, DesktopHairlineStrong)
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle")
                            }
                        }
                    }
                }
            }
            item { Text("Quick Picks", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(quickPicks.take(12), key = { _, it -> "qp_${it.url}" }) { idx, t ->
                        Column(
                            Modifier.width(156.dp).clip(RoundedCornerShape(14.dp)).background(surfaceColor.copy(alpha = 0.9f))
                                .clickable { onPlay(t, quickPicks) }.padding(10.dp)
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                                RemoteArtwork(t.thumbnailUrl, Modifier.fillMaxSize(), 12)
                                if (idx < 3) {
                                    Box(
                                        Modifier.align(Alignment.TopStart).padding(6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(desktopRankBrush(idx + 1, accentColor))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            "#${idx + 1}",
                                            color = if (idx == 1) Color(0xFF111116) else Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(t.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(2.dp)); Text("Top Charts", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            items(charts, key = { "ch_${it.url}" }) { t ->
                TrackRow(
                    track = t,
                    isLiked = t.url in likedUrls,
                    isDownloaded = t.url in downloadedUrls,
                    downloadPct = downloadProgress[t.url],
                    surfaceColor = surfaceColor,
                    accentColor = accentColor,
                    onPlay = { onPlay(t, charts) },
                    onToggleLike = { onToggleLike(t) },
                    onDownload = { onDownload(t) },
                    onAddToPlaylist = { onAddToPlaylist(t) },
                    onOpenArtist = t.uploaderUrl?.let { u -> { onOpenArtist(u) } }
                )
            }
        }
    }
}

@Composable
private fun SearchView(
    query: String,
    onQueryChange: (String) -> Unit,
    mode: Int,
    onModeChange: (Int) -> Unit,
    suggestions: List<String>,
    history: List<String>,
    tracks: List<DesktopTrack>,
    artists: List<DesktopArtist>,
    isSearching: Boolean,
    error: String?,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadProgress: Map<String, Int>,
    surfaceColor: Color,
    elevatedColor: Color,
    accentColor: Color,
    focusRequester: FocusRequester,
    onSearch: (String?) -> Unit,
    onClearHistory: () -> Unit,
    onPlay: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onDownload: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("Search", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search songs, artists, albums... (Ctrl+F)") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, null) }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch(null) }),
                modifier = Modifier.weight(1f).focusRequester(focusRequester)
            )
            Button(onClick = { onSearch(null) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                Text("Search")
            }
        }
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(suggestions) { s ->
                    AssistChip(onClick = { onSearch(s) }, label = { Text(s, fontSize = 12.sp) })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { onModeChange(0) }, label = { Text("Songs") })
            FilterChip(selected = mode == 1, onClick = { onModeChange(1) }, label = { Text("Artists") })
        }
        Spacer(Modifier.height(12.dp))
        when {
            isSearching -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> Text(error, color = Color(0xFFFF8A80))
            query.isBlank() && tracks.isEmpty() && artists.isEmpty() && history.isNotEmpty() -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent Searches", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onClearHistory) { Text("Clear", fontSize = 12.sp) }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(history) { item ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(elevatedColor)
                                .clickable { onSearch(item) }.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.History, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(item, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
            mode == 0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tracks, key = { it.url }) { t ->
                    TrackRow(
                        track = t,
                        isLiked = t.url in likedUrls,
                        isDownloaded = t.url in downloadedUrls,
                        downloadPct = downloadProgress[t.url],
                        surfaceColor = surfaceColor,
                        accentColor = accentColor,
                        onPlay = { onPlay(t, tracks) },
                        onToggleLike = { onToggleLike(t) },
                        onDownload = { onDownload(t) },
                        onAddToPlaylist = { onAddToPlaylist(t) },
                        onOpenArtist = t.uploaderUrl?.let { u -> { onOpenArtist(u) } }
                    )
                }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(artists, key = { it.url }) { a ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(surfaceColor)
                            .clickable { onOpenArtist(a.url) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RemoteArtwork(a.thumbnailUrl, Modifier.size(52.dp).clip(CircleShape), cornerRadius = 26)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            if (a.subscriberCount >= 0L) {
                                Text("${DesktopFormat.count(a.subscriberCount)} subscribers", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistDetailView(
    artist: DesktopArtistDetails,
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadProgress: Map<String, Int>,
    surfaceColor: Color,
    accentColor: Color,
    onBack: () -> Unit,
    onPlay: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onShuffle: () -> Unit,
    onOpenAlbum: (DesktopAlbum) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onDownload: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Back")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RemoteArtwork(artist.avatarUrl, Modifier.size(86.dp).clip(CircleShape), cornerRadius = 43)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(artist.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    if (artist.subscriberCount >= 0L) {
                        Text("${DesktopFormat.count(artist.subscriberCount)} subscribers", color = TextSecondary, fontSize = 13.sp)
                    }
                    if (artist.description.isNotBlank()) {
                        Text(artist.description, color = TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (artist.topTracks.isNotEmpty()) {
                        Button(
                            onClick = { onPlay(artist.topTracks.first(), artist.topTracks) },
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Play Top")
                        }
                        OutlinedButton(onClick = onShuffle) {
                            Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle")
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = activeTab == 0, onClick = { onSelectTab(0) }, label = { Text("Top Songs (${artist.topTracks.size})") })
                if (artist.videos.isNotEmpty()) FilterChip(selected = activeTab == 1, onClick = { onSelectTab(1) }, label = { Text("Videos (${artist.videos.size})") })
                if (artist.albums.isNotEmpty()) FilterChip(selected = activeTab == 2, onClick = { onSelectTab(2) }, label = { Text("Albums (${artist.albums.size})") })
                if (artist.playlists.isNotEmpty()) FilterChip(selected = activeTab == 3, onClick = { onSelectTab(3) }, label = { Text("Playlists (${artist.playlists.size})") })
            }
        }
        when (activeTab) {
            0 -> items(artist.topTracks, key = { it.url }) { t ->
                TrackRow(t, t.url in likedUrls, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor, { onPlay(t, artist.topTracks) }, { onToggleLike(t) }, { onDownload(t) }, { onAddToPlaylist(t) })
            }
            1 -> items(artist.videos, key = { it.url }) { t ->
                TrackRow(t, t.url in likedUrls, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor, { onPlay(t, artist.videos) }, { onToggleLike(t) }, { onDownload(t) }, { onAddToPlaylist(t) })
            }
            2 -> item {
                AlbumGrid(artist.albums, surfaceColor, onOpenAlbum)
            }
            3 -> item {
                AlbumGrid(artist.playlists, surfaceColor, onOpenAlbum)
            }
        }
    }
}

@Composable
private fun AlbumGrid(items: List<DesktopAlbum>, surfaceColor: Color, onOpenAlbum: (DesktopAlbum) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { al ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(surfaceColor)
                            .clickable { onOpenAlbum(al) }.padding(10.dp)
                    ) {
                        RemoteArtwork(al.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(1f), 8)
                        Spacer(Modifier.height(6.dp))
                        Text(al.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (al.uploaderName.isNotBlank()) {
                            Text(al.uploaderName, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AlbumDetailView(
    album: DesktopAlbumDetails,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadProgress: Map<String, Int>,
    surfaceColor: Color,
    accentColor: Color,
    onBack: () -> Unit,
    onPlay: (DesktopTrack) -> Unit,
    onShuffle: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onDownloadAll: () -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onDownload: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Back")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RemoteArtwork(album.thumbnailUrl, Modifier.size(120.dp), cornerRadius = 12)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(album.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    if (album.artist.isNotBlank()) Text(album.artist, color = TextSecondary, fontSize = 14.sp)
                    Text("${album.tracks.size} tracks", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { album.tracks.firstOrNull()?.let(onPlay) },
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Play")
                        }
                        OutlinedButton(onClick = onShuffle) { Text("Shuffle") }
                        OutlinedButton(onClick = onSaveAsPlaylist) { Text("Save Playlist") }
                        OutlinedButton(onClick = onDownloadAll) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download All")
                        }
                    }
                }
            }
        }
        items(album.tracks, key = { it.url }) { t ->
            TrackRow(t, t.url in likedUrls, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor, { onPlay(t) }, { onToggleLike(t) }, { onDownload(t) }, { onAddToPlaylist(t) })
        }
    }
}

@Composable
private fun LibraryView(
    library: DesktopLibraryData,
    smartPlaylists: List<DesktopSmartPlaylist>,
    statsSummary: DesktopStatsSummary,
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    filterQuery: String,
    onFilterChange: (String) -> Unit,
    activePlaylistId: String?,
    onSelectPlaylist: (String?) -> Unit,
    activeSmartPlaylistId: String?,
    onSelectSmartPlaylist: (String?) -> Unit,
    playlistSort: DesktopPlaylistSort,
    onPlaylistSortChange: (DesktopPlaylistSort) -> Unit,
    downloadedUrls: Set<String>,
    downloadProgress: Map<String, Int>,
    localTracks: List<DesktopTrack>,
    surfaceColor: Color,
    elevatedColor: Color,
    accentColor: Color,
    accentRgb: Int,
    onCreatePlaylist: () -> Unit,
    onRenamePlaylist: (DesktopPlaylist) -> Unit,
    onExportPlaylist: (DesktopPlaylist) -> Unit,
    onImportPlaylist: () -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveDuplicates: (DesktopPlaylist) -> Unit,
    onMovePlaylistTrack: (DesktopPlaylist, Int, Int) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onSaveWrappedPng: () -> Unit,
    onDownload: (DesktopTrack) -> Unit,
    onDownloadAll: (List<DesktopTrack>, String) -> Unit,
    onDeleteDownload: (DesktopDownloadedTrack) -> Unit,
    onChooseLocalFolder: () -> Unit,
    onRefreshLocal: () -> Unit,
    onPlay: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val likedUrls = remember(library.likedTracks) { library.likedTracks.map { it.url }.toSet() }
    val activePlaylist = library.playlists.firstOrNull { it.id == activePlaylistId }
    val activeSmart = smartPlaylists.firstOrNull { it.id == activeSmartPlaylistId }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Library", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onImportPlaylist) { Text("Import", fontSize = 12.sp) }
                Button(onClick = onCreatePlaylist, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Playlist", fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(selected = activeTab == 0, onClick = { onTabChange(0) }, label = { Text("Liked (${library.likedTracks.size})") }) }
            item { FilterChip(selected = activeTab == 1, onClick = { onTabChange(1) }, label = { Text("History & Stats") }) }
            item { FilterChip(selected = activeTab == 2, onClick = { onTabChange(2) }, label = { Text("Playlists (${library.playlists.size})") }) }
            item { FilterChip(selected = activeTab == 3, onClick = { onTabChange(3) }, label = { Text("Downloads (${library.downloads.size})") }) }
            item { FilterChip(selected = activeTab == 4, onClick = { onTabChange(4) }, label = { Text("Local (${localTracks.size})") }) }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = filterQuery,
            onValueChange = onFilterChange,
            placeholder = { Text("Filter tracks in this view...") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.FilterList, null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.fillMaxWidth().heightIn(max = 52.dp)
        )
        Spacer(Modifier.height(12.dp))

        when (activeTab) {
            0 -> {
                val filtered = DesktopPlaylistTools.filterTracks(library.likedTracks, filterQuery)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    if (filtered.isNotEmpty()) {
                        Button(onClick = { onPlay(filtered.first(), filtered) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) { Text("Play All", fontSize = 12.sp) }
                        OutlinedButton(onClick = { val s = filtered.shuffled(); onPlay(s.first(), s) }) { Text("Shuffle", fontSize = 12.sp) }
                        OutlinedButton(onClick = { onDownloadAll(filtered, "Liked Songs") }) { Text("Download All", fontSize = 12.sp) }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.url }) { t ->
                        TrackRow(t, true, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor, { onPlay(t, filtered) }, { onToggleLike(t) }, { onDownload(t) }, { onAddToPlaylist(t) }, t.uploaderUrl?.let { u -> { onOpenArtist(u) } })
                    }
                }
            }
            1 -> {
                val filtered = DesktopPlaylistTools.filterTracks(library.recentTracks, filterQuery)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!statsSummary.isEmpty) {
                        item {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(elevatedColor).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("MINI WRAPPED", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text("${DesktopFormat.durationSummary(statsSummary.totalListenMs)} listened • ${statsSummary.totalPlays} plays", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Button(onClick = onSaveWrappedPng, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                                        Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save Card PNG", fontSize = 12.sp)
                                    }
                                }
                                if (statsSummary.topArtists.isNotEmpty()) {
                                    Text(
                                        "Top artists: " + statsSummary.topArtists.take(3).joinToString(" • ") { "${it.artist} (${it.playCount}x)" },
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                    items(filtered, key = { it.url }) { t ->
                        TrackRow(t, t.url in likedUrls, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor, { onPlay(t, filtered) }, { onToggleLike(t) }, { onDownload(t) }, { onAddToPlaylist(t) }, t.uploaderUrl?.let { u -> { onOpenArtist(u) } })
                    }
                }
            }
            2 -> when {
                activeSmart != null -> {
                    val tracks = DesktopPlaylistTools.filterTracks(activeSmart.tracks, filterQuery)
                    TextButton(onClick = { onSelectSmartPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("All Playlists")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(activeSmart.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(activeSmart.subtitle, color = TextSecondary, fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (tracks.isNotEmpty()) {
                                Button(onClick = { onPlay(tracks.first(), tracks) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) { Text("Play") }
                                OutlinedButton(onClick = { val s = tracks.shuffled(); onPlay(s.first(), s) }) { Text("Shuffle") }
                                OutlinedButton(onClick = { onDownloadAll(tracks, activeSmart.title) }) { Text("Download All") }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tracks, key = { it.url }) { t ->
                            TrackRow(t, t.url in likedUrls, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor, { onPlay(t, tracks) }, { onToggleLike(t) }, { onDownload(t) }, { onAddToPlaylist(t) })
                        }
                    }
                }
                activePlaylist != null -> {
                    val dupes = DesktopPlaylistTools.countDuplicates(activePlaylist.tracks)
                    val sorted = DesktopPlaylistTools.sort(activePlaylist.tracks, playlistSort)
                    val visible = DesktopPlaylistTools.filterTracks(sorted, filterQuery)
                    TextButton(onClick = { onSelectPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("All Playlists")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(activePlaylist.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onRenamePlaylist(activePlaylist) }) { Text("Rename", fontSize = 11.sp) }
                            OutlinedButton(onClick = { onExportPlaylist(activePlaylist) }) { Text("Export", fontSize = 11.sp) }
                            OutlinedButton(onClick = { onDownloadAll(activePlaylist.tracks, activePlaylist.name) }) { Text("Download All", fontSize = 11.sp) }
                            IconButton(onClick = { onDeletePlaylist(activePlaylist.id) }) { Icon(Icons.Rounded.Delete, null, tint = Color(0xFFFF7A8A)) }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        items(DesktopPlaylistSort.entries) { ord ->
                            FilterChip(selected = playlistSort == ord, onClick = { onPlaylistSortChange(ord) }, label = { Text(ord.label, fontSize = 11.sp) })
                        }
                        if (dupes > 0) {
                            item {
                                AssistChip(onClick = { onRemoveDuplicates(activePlaylist) }, label = { Text("Remove $dupes Duplicate(s)", fontSize = 11.sp, color = accentColor) })
                            }
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(visible, key = { i, t -> "${i}_${t.url}" }) { idx, t ->
                            val canReorder = playlistSort == DesktopPlaylistSort.CUSTOM && filterQuery.isBlank()
                            TrackRow(
                                t, t.url in likedUrls, t.url in downloadedUrls, downloadProgress[t.url], surfaceColor, accentColor,
                                { onPlay(t, visible) }, { onToggleLike(t) }, { onDownload(t) }, null, null,
                                trailingExtra = {
                                    Row {
                                        if (canReorder) {
                                            IconButton(onClick = { onMovePlaylistTrack(activePlaylist, idx, idx - 1) }, enabled = idx > 0, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.KeyboardArrowUp, null, tint = if (idx > 0) TextSecondary else Color(0xFF444444), modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { onMovePlaylistTrack(activePlaylist, idx, idx + 1) }, enabled = idx < visible.lastIndex, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (idx < visible.lastIndex) TextSecondary else Color(0xFF444444), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        IconButton(onClick = { onRemoveTrackFromPlaylist(activePlaylist.id, t.url) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (smartPlaylists.isNotEmpty()) {
                        item { Text("Smart Playlists", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        items(smartPlaylists, key = { it.id }) { sp ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(elevatedColor)
                                    .clickable { onSelectSmartPlaylist(sp.id) }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = accentColor)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(sp.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(sp.subtitle, color = TextSecondary, fontSize = 12.sp)
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = TextSecondary)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(4.dp)); Text("Your Playlists", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    items(library.playlists, key = { it.id }) { pl ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(surfaceColor)
                                .clickable { onSelectPlaylist(pl.id) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = accentColor)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text("${pl.tracks.size} tracks", color = TextSecondary, fontSize = 12.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = TextSecondary)
                        }
                    }
                }
            }
            3 -> {
                val totalBytes = library.downloads.sumOf { it.fileSizeBytes }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${library.downloads.size} offline • ${DesktopFormat.bytes(totalBytes)} / ${DesktopEvictionPolicy.formatLimit(library.settings.maxDownloadStorageMb)}",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (library.downloads.isNotEmpty()) {
                        Button(onClick = { onPlay(library.downloads.first().track, library.downloads.map { it.track }) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                            Text("Play Offline", fontSize = 12.sp)
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(library.downloads.filter { filterQuery.isBlank() || it.track.title.contains(filterQuery, true) || it.track.artist.contains(filterQuery, true) }, key = { it.track.url }) { dl ->
                        TrackRow(
                            dl.track, dl.track.url in likedUrls, true, null, surfaceColor, accentColor,
                            { onPlay(dl.track, library.downloads.map { it.track }) }, { onToggleLike(dl.track) }, null, { onAddToPlaylist(dl.track) },
                            trailingExtra = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${dl.formatLabel} • ${DesktopFormat.bytes(dl.fileSizeBytes)}", color = TextSecondary, fontSize = 10.sp)
                                    IconButton(onClick = { onDeleteDownload(dl) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFFF7A8A), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        )
                    }
                }
            }
            else -> {
                val filtered = DesktopPlaylistTools.filterTracks(localTracks, filterQuery)
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(library.settings.localMusicFolder.ifBlank { DesktopLocalAudio.defaultFolder().absolutePath }, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onChooseLocalFolder) { Text("Choose Folder", fontSize = 12.sp) }
                        OutlinedButton(onClick = onRefreshLocal) { Text("Rescan", fontSize = 12.sp) }
                    }
                }
                if (filtered.isEmpty()) {
                    Text("No MP3/M4A/AAC/WAV files found. Choose a folder containing audio files.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 20.dp))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.url }) { t ->
                            TrackRow(t, t.url in likedUrls, false, null, surfaceColor, accentColor, { onPlay(t, filtered) }, { onToggleLike(t) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsView(
    settings: DesktopSettings,
    ecoActive: Boolean,
    powerStatus: DesktopPowerStatus,
    downloadsBytes: Long,
    downloadCount: Int,
    crashCount: Int,
    scrobblePending: Int,
    isCheckingUpdate: Boolean,
    accountState: DesktopAccountState,
    isSyncingAccount: Boolean,
    surfaceColor: Color,
    accentColor: Color,
    onOpenAccount: () -> Unit,
    onSyncAccount: () -> Unit,
    onSignOutAccount: () -> Unit,
    onUpdate: (DesktopSettings) -> Unit,
    onRefreshPower: () -> Unit,
    onClearCaches: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenStorageLimit: () -> Unit,
    onChooseLocalFolder: () -> Unit,
    onOpenScrobbling: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenCrashes: () -> Unit,
    onOpenChangelog: () -> Unit,
    onClearHistory: () -> Unit
) {
    val artCacheBytes = remember(downloadCount, ecoActive) { DesktopImageLoader.diskCacheSizeBytes() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }

        item {
            SettingsCard("Google Account & YouTube Music Sync", surfaceColor) {
                if (accountState.isSignedIn) {
                    Text(
                        (accountState.name ?: "Connected") + (accountState.handle?.let { " • $it" } ?: ""),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    if (accountState.lastSyncedMs > 0L) {
                        val fmt = remember(accountState.lastSyncedMs) {
                            java.text.DateFormat.getDateTimeInstance(
                                java.text.DateFormat.SHORT,
                                java.text.DateFormat.SHORT
                            ).format(java.util.Date(accountState.lastSyncedMs))
                        }
                        Text("Last synced: $fmt", color = accentColor, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncAccount,
                            enabled = !isSyncingAccount,
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Text(if (isSyncingAccount) "Syncing..." else "Sync Now")
                        }
                        OutlinedButton(onClick = onOpenAccount) { Text("Manage / Update Cookies") }
                        OutlinedButton(onClick = onSignOutAccount) { Text("Sign Out") }
                    }
                } else {
                    Text(
                        "Sign in with Google via browser and paste or import cookies.txt / Cookie-Editor JSON to sync your Liked Songs, History, and Playlists.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = onOpenAccount,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text("Sign in with Google / Import Cookies")
                    }
                }
            }
        }

        item {
            SettingsCard("Performance & Battery Saver", surfaceColor) {
                val powerLabel = when {
                    !powerStatus.isDetected -> "Power source: Plugged in / Desktop AC"
                    powerStatus.onBattery -> "Power source: On Battery" + (powerStatus.batteryPercent?.let { " ($it%)" } ?: "")
                    else -> "Power source: Plugged in" + (powerStatus.batteryPercent?.let { " ($it%)" } ?: "")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (ecoActive) "Battery Saver is ACTIVE" else "Normal performance mode",
                            color = if (ecoActive) Color(0xFF7BE082) else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(powerLabel, color = TextSecondary, fontSize = 11.sp)
                    }
                    TextButton(onClick = onRefreshPower) { Text("Detect", fontSize = 12.sp) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DesktopBatterySaverMode.entries) { m ->
                        FilterChip(
                            selected = settings.batterySaverMode == m,
                            onClick = { onUpdate(settings.copy(batterySaverMode = m)) },
                            label = { Text(m.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White)
                        )
                    }
                }
                ToggleRow("Use Data Saver quality in Battery Saver", settings.ecoLowerAudioQuality) {
                    onUpdate(settings.copy(ecoLowerAudioQuality = it))
                }
                ToggleRow("Pause accent scan, SponsorBlock & auto-update in Battery Saver", settings.ecoPauseDecorations) {
                    onUpdate(settings.copy(ecoPauseDecorations = it))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Artwork disk cache: ${DesktopFormat.bytes(artCacheBytes)} / 25 MB • Throttled UI when minimized", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onClearCaches) { Text("Clear Cache & Trim RAM", fontSize = 11.sp) }
                }
            }
        }

        item {
            SettingsCard("Region / Charts", surfaceColor) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DesktopRegion.SUPPORTED) { r ->
                        FilterChip(
                            selected = settings.regionCode == r.code,
                            onClick = { onUpdate(settings.copy(regionCode = r.code)) },
                            label = { Text(r.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White)
                        )
                    }
                }
            }
        }
        item {
            SettingsCard("Streaming & Audio", surfaceColor) {
                DesktopAudioQuality.entries.forEach { q ->
                    Row(Modifier.fillMaxWidth().clickable { onUpdate(settings.copy(audioQuality = q)) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = settings.audioQuality == q, onClick = { onUpdate(settings.copy(audioQuality = q)) })
                        Spacer(Modifier.width(6.dp))
                        Text(q.label, color = Color.White, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Playback mode", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopPlaybackMode.entries.forEach { mode ->
                        val selected = settings.playbackMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdate(settings.copy(playbackMode = mode)) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onOpenEq) {
                    Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (settings.eqSettings.enabled) "10-Band Equalizer: ON (${settings.eqSettings.preset.label})" else "10-Band Equalizer: OFF")
                }
                ToggleRow("Autoplay related tracks", settings.autoplayRelated) { onUpdate(settings.copy(autoplayRelated = it)) }
                ToggleRow("Automix (smart DJ S-curve transitions)", settings.automixEnabled) { onUpdate(settings.copy(automixEnabled = it)) }
                if (!settings.automixEnabled) {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Crossfade", color = Color.White, fontSize = 13.sp)
                        Text(
                            if (settings.crossfadeSeconds > 0) "${settings.crossfadeSeconds}s" else "Off",
                            color = if (settings.crossfadeSeconds > 0) accentColor else TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = settings.crossfadeSeconds.toFloat(),
                        onValueChange = { onUpdate(settings.copy(crossfadeSeconds = it.toInt().coerceIn(0, 12))) },
                        valueRange = 0f..12f,
                        steps = 11,
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                    )
                }
                ToggleRow("SponsorBlock (skip non-music intros/outros)", settings.sponsorBlockEnabled) { onUpdate(settings.copy(sponsorBlockEnabled = it)) }
            }
        }
        item {
            SettingsCard("Appearance & Lyrics", surfaceColor) {
                val activePreset = settings.effectiveThemePreset()
                var themeCategory by remember { mutableStateOf("All") }
                var accentHexInput by remember(settings.customAccentHex) {
                    mutableStateOf(
                        if ((settings.customAccentHex and 0x00FFFFFFL) != 0L) {
                            DesktopThemeHelper.formatHexColor(settings.customAccentHex)
                        } else ""
                    )
                }
                var accentHexError by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Theme Studio", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        val summary = buildString {
                            append(activePreset.label)
                            if (settings.amoledTheme && activePreset != DesktopThemePreset.AMOLED) append(" • AMOLED")
                            if ((settings.customAccentHex and 0x00FFFFFFL) != 0L) {
                                append(" • ")
                                append(DesktopThemeHelper.formatHexColor(settings.customAccentHex))
                            }
                        }
                        Text(summary, color = TextSecondary, fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = {
                            onUpdate(
                                settings.copy(
                                    themePreset = DesktopThemePreset.OBSIDIAN,
                                    amoledTheme = false,
                                    customAccentHex = 0L
                                )
                            )
                            accentHexError = false
                        }
                    ) {
                        Text("Reset", color = TextSecondary, fontSize = 12.sp)
                    }
                }

                // Category chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopThemeHelper.CATEGORIES.forEach { cat ->
                        val active = cat == themeCategory
                        val count = if (cat == "All") DesktopThemePreset.entries.size
                        else DesktopThemePreset.entries.count { it.category == cat }
                        val accArgb = 0xFF000000L or
                            (((accentColor.red * 255f).toLong() and 0xFFL) shl 16) or
                            (((accentColor.green * 255f).toLong() and 0xFFL) shl 8) or
                            ((accentColor.blue * 255f).toLong() and 0xFFL)
                        val chipOnAccent = Color(DesktopThemeHelper.onColorHex(accArgb))
                        Surface(
                            color = if (active) accentColor else Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { themeCategory = cat }
                        ) {
                            Text(
                                text = "$cat ($count)",
                                color = if (active) chipOnAccent else Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                val shownPresets = remember(themeCategory) {
                    if (themeCategory == "All") DesktopThemePreset.entries
                    else DesktopThemePreset.entries.filter { it.category == themeCategory }
                }

                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    shownPresets.forEach { preset ->
                        val selected = preset == activePreset
                        val resolved = DesktopThemeHelper.resolve(
                            preset = preset,
                            amoledOverlay = settings.amoledTheme,
                            customAccentHex = if (selected) settings.customAccentHex else 0L
                        )
                        val pBg = Color(resolved.bgHex)
                        val pSide = Color(resolved.sidebarHex)
                        val pSurf = Color(resolved.surfaceHex)
                        val pAcc = Color(resolved.accentHex)
                        val pOnAcc = Color(resolved.onAccentHex)
                        val pSec = Color(resolved.secondaryHex)

                        Column(
                            modifier = Modifier
                                .width(156.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(pBg)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) pAcc else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    val nextAmoled = when {
                                        preset == DesktopThemePreset.AMOLED -> true
                                        settings.themePreset == DesktopThemePreset.AMOLED -> false
                                        else -> settings.amoledTheme
                                    }
                                    onUpdate(settings.copy(themePreset = preset, amoledTheme = nextAmoled))
                                }
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Mini Desktop window mockup (sidebar + content + accent bar)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(pSurf),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(18.dp).fillMaxHeight().background(pSide))
                                Row(
                                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Box(Modifier.fillMaxWidth(0.85f).height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.85f)))
                                        Box(Modifier.fillMaxWidth(0.55f).height(3.dp).clip(RoundedCornerShape(50)).background(pSec.copy(alpha = 0.85f)))
                                    }
                                    Box(
                                        modifier = Modifier.size(16.dp).clip(CircleShape).background(pAcc),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = pOnAcc, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(preset.category, color = TextSecondary, fontSize = 9.sp)
                                }
                                if (selected) {
                                    Box(
                                        modifier = Modifier.size(16.dp).clip(CircleShape).background(pAcc),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Check, null, tint = pOnAcc, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Custom Accent Color dots + hex input
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom Accent", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if ((settings.customAccentHex and 0x00FFFFFFL) != 0L) {
                        Text(
                            text = "Use preset default",
                            color = accentColor,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onUpdate(settings.copy(customAccentHex = 0L))
                                    accentHexError = false
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DesktopThemeHelper.CURATED_ACCENTS.forEach { dotHex ->
                        val isSelected = (settings.customAccentHex and 0x00FFFFFFL) == (dotHex and 0x00FFFFFFL)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(dotHex))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdate(settings.copy(customAccentHex = dotHex))
                                    accentHexError = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    null,
                                    tint = Color(DesktopThemeHelper.onColorHex(dotHex)),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = accentHexInput,
                        onValueChange = {
                            accentHexInput = it.take(9)
                            accentHexError = false
                        },
                        placeholder = { Text("#38BDF8", fontSize = 12.sp) },
                        isError = accentHexError,
                        singleLine = true,
                        modifier = Modifier.width(150.dp)
                    )
                    Button(
                        onClick = {
                            val parsed = DesktopThemeHelper.parseHexColor(accentHexInput)
                            if (parsed != null) {
                                onUpdate(settings.copy(customAccentHex = parsed))
                                accentHexError = false
                            } else {
                                accentHexError = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color(
                                DesktopThemeHelper.onColorHex(
                                    0xFF000000L or
                                        (((accentColor.red * 255f).toLong() and 0xFFL) shl 16) or
                                        (((accentColor.green * 255f).toLong() and 0xFFL) shl 8) or
                                        ((accentColor.blue * 255f).toLong() and 0xFFL)
                                )
                            )
                        )
                    ) {
                        Text("Apply", fontSize = 12.sp)
                    }
                    if (accentHexError) {
                        Text("Invalid hex (use #RRGGBB)", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }

                ToggleRow("Dynamic accent colors from album art", settings.dynamicColors) { onUpdate(settings.copy(dynamicColors = it)) }
                ToggleRow("AMOLED True Black overlay (keeps your accent)", settings.amoledTheme) { enabled ->
                    val nextPreset = if (!enabled && settings.themePreset == DesktopThemePreset.AMOLED) {
                        DesktopThemePreset.OBSIDIAN
                    } else {
                        settings.themePreset
                    }
                    onUpdate(settings.copy(amoledTheme = enabled, themePreset = nextPreset))
                }
                ToggleRow("Hide explicit tracks", settings.hideExplicit) { onUpdate(settings.copy(hideExplicit = it)) }
                ToggleRow("Romanize Hindi / Punjabi / Korean lyrics", settings.romanizeLyrics) { onUpdate(settings.copy(romanizeLyrics = it)) }
            }
        }
        item {
            SettingsCard("Offline Downloads & Local Files", surfaceColor) {
                Text("$downloadCount downloaded • ${DesktopFormat.bytes(downloadsBytes)} used (limit: ${DesktopEvictionPolicy.formatLimit(settings.maxDownloadStorageMb)})", color = TextSecondary, fontSize = 12.sp)
                ToggleRow("Auto-download liked tracks", settings.autoDownloadLiked) { onUpdate(settings.copy(autoDownloadLiked = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenStorageLimit) { Text("Storage Limit") }
                    OutlinedButton(onClick = onChooseLocalFolder) { Text("Local Music Folder") }
                }
            }
        }
        item {
            SettingsCard("Backup, Scrobbling & Updates", surfaceColor) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportBackup) { Text("Export Backup (JSON)") }
                    OutlinedButton(onClick = onRestoreBackup) { Text("Restore / Import") }
                    OutlinedButton(onClick = onOpenScrobbling) { Text(if (scrobblePending > 0) "Scrobbling ($scrobblePending)" else "Scrobbling") }
                }
                ToggleRow("Check for desktop updates automatically", settings.autoCheckUpdates) { onUpdate(settings.copy(autoCheckUpdates = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCheckUpdates, enabled = !isCheckingUpdate, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                        Text(if (isCheckingUpdate) "Checking..." else "Check for Updates")
                    }
                    OutlinedButton(onClick = onOpenChangelog) { Text("What's New") }
                    OutlinedButton(onClick = onOpenCrashes) { Text("Crash Reports ($crashCount)") }
                    OutlinedButton(onClick = onClearHistory) { Text("Clear History") }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, surfaceColor: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor.copy(alpha = 0.92f))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.2).sp)
        HorizontalDivider(color = DesktopHairline, thickness = 0.75.dp)
        content()
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AboutView(surfaceColor: Color, accentColor: Color, onOpenChangelog: () -> Unit, onOpenSupport: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ABOUT", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("YTM Floss Desktop", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
                Text("Version ${DesktopUpdateChecker.CURRENT_VERSION} • Standalone PC Edition (GPL-3.0)", color = TextSecondary, fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenSupport,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Favorite, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Support (UPI)", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { openExternal("https://github.com/reehalrohit/YTM-FLOSS") },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("GitHub", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { openExternal("https://t.me/modzone01") },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Telegram @modzone01") }
                OutlinedButton(
                    onClick = onOpenChangelog,
                    shape = RoundedCornerShape(12.dp)
                ) { Text("What's New") }
            }
        }
        item {
            SettingsCard("Keyboard Shortcuts", surfaceColor) {
                listOf(
                    "Ctrl + Space" to "Play / Pause",
                    "Ctrl + Right" to "Next track",
                    "Ctrl + Left" to "Previous track",
                    "Ctrl + F" to "Focus Search",
                    "Ctrl + L" to "Toggle Right Panel (Queue / Lyrics / Details)",
                    "Ctrl + M" to "Mute / Unmute"
                ).forEach { (k, v) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(v, color = Color.White, fontSize = 13.sp)
                        DesktopKeycap(k, accentColor)
                    }
                }
            }
        }
        item {
            SettingsCard("Open-Source Credits", surfaceColor) {
                Text(
                    "Powered by Compose for Desktop, Kotlin, NewPipeExtractor (v0.27.1), OkHttp, JavaFX Media, LRCLIB, SimpMusic, KuGou, Lyrics.ovh, and SponsorBlock.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun RightPanel(
    tab: Int,
    onTabChange: (Int) -> Unit,
    queue: List<DesktopTrack>,
    currentIndex: Int,
    currentTrack: DesktopTrack?,
    currentDetails: DesktopTrackDetails?,
    positionMs: Long,
    isVideoPlaying: Boolean,
    playbackMode: DesktopPlaybackMode,
    lyrics: DesktopLyricsResult,
    isLyricsLoading: Boolean,
    lyricsOffsetMs: Long,
    romanizeLyrics: Boolean,
    sidebarColor: Color,
    elevatedColor: Color,
    accentColor: Color,
    onPlayFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSeek: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onToggleRomanize: () -> Unit,
    onEditLyrics: () -> Unit,
    onSaveLyricCard: (List<String>) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenStatsForNerds: () -> Unit
) {
    Row(Modifier.width(348.dp).fillMaxHeight()) {
        Box(Modifier.width(1.dp).fillMaxHeight().background(DesktopHairline))
        Column(Modifier.weight(1f).fillMaxHeight().background(sidebarColor).padding(12.dp)) {
            DesktopSegmentedTabs(
                labels = listOf("Queue", "Lyrics", "Details"),
                selectedIndex = tab,
                accentColor = accentColor,
                containerColor = elevatedColor.copy(alpha = 0.72f),
                onSelect = onTabChange,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        when (tab) {
            0 -> {
                if (queue.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${queue.size} track(s)", color = TextSecondary, fontSize = 11.sp)
                        TextButton(onClick = onClearQueue) { Text("Clear", fontSize = 11.sp) }
                    }
                }
                if (queue.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Queue is empty", color = TextSecondary, fontSize = 13.sp) }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(queue, key = { i, t -> "${i}_${t.url}" }) { idx, t ->
                            val active = idx == currentIndex
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(if (active) accentColor.copy(alpha = 0.2f) else elevatedColor)
                                    .clickable { onPlayFromQueue(idx) }.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RemoteArtwork(t.thumbnailUrl, Modifier.size(36.dp), 6)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, color = if (active) accentColor else Color.White, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onMoveQueueItem(idx, idx - 1) }, enabled = idx > 0, modifier = Modifier.size(22.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, null, tint = if (idx > 0) TextSecondary else Color(0xFF444444), modifier = Modifier.size(14.dp))
                                }
                                IconButton(onClick = { onMoveQueueItem(idx, idx + 1) }, enabled = idx < queue.lastIndex, modifier = Modifier.size(22.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (idx < queue.lastIndex) TextSecondary else Color(0xFF444444), modifier = Modifier.size(14.dp))
                                }
                                IconButton(onClick = { onRemoveFromQueue(idx) }, modifier = Modifier.size(22.dp)) {
                                    Icon(Icons.Rounded.Close, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onAdjustOffset(-500L) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("−0.5s", fontSize = 11.sp) }
                    Text(DesktopLyricsRepo.formatOffset(lyricsOffsetMs), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.clickable { onAdjustOffset(0L) })
                    TextButton(onClick = { onAdjustOffset(500L) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("+0.5s", fontSize = 11.sp) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onToggleRomanize, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Translate, null, tint = if (romanizeLyrics) accentColor else TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onEditLyrics, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Edit, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    if (!lyrics.isEmpty) {
                        IconButton(onClick = {
                            val activeIdx = DesktopLyricsRepo.findActiveIndex(lyrics.syncedLines, positionMs + lyricsOffsetMs).coerceAtLeast(0)
                            val sample = if (lyrics.syncedLines.isNotEmpty()) {
                                lyrics.syncedLines.drop(activeIdx).take(4).map { it.text }
                            } else {
                                lyrics.plainLyrics.orEmpty().lines().filter { it.isNotBlank() }.take(4)
                            }
                            onSaveLyricCard(sample)
                        }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Image, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                val listState = rememberLazyListState()
                val activeIdx = remember(lyrics.syncedLines, positionMs, lyricsOffsetMs) {
                    DesktopLyricsRepo.findActiveIndex(lyrics.syncedLines, positionMs + lyricsOffsetMs)
                }
                LaunchedEffect(activeIdx) {
                    if (activeIdx >= 0) runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
                }
                when {
                    isLyricsLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    lyrics.syncedLines.isNotEmpty() -> {
                        Text("Source: ${lyrics.source}", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(bottom = 4.dp))
                        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(lyrics.syncedLines) { idx, line ->
                                val isActive = idx == activeIdx
                                Column(Modifier.fillMaxWidth().clickable { onSeek((line.timeMs - lyricsOffsetMs).coerceAtLeast(0L)) }) {
                                    Text(
                                        line.text,
                                        color = if (isActive) Color.White else Color(0xFF7D7D88),
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = if (isActive) 15.sp else 13.sp
                                    )
                                    if (romanizeLyrics && DesktopLyricsRomanizer.hasNonLatinScript(line.text)) {
                                        Text(DesktopLyricsRomanizer.romanize(line.text), color = accentColor.copy(alpha = 0.85f), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    !lyrics.plainLyrics.isNullOrBlank() -> {
                        Text("Source: ${lyrics.source} (Plain)", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(bottom = 4.dp))
                        val text = if (romanizeLyrics && DesktopLyricsRomanizer.hasNonLatinScript(lyrics.plainLyrics)) {
                            lyrics.plainLyrics.lines().joinToString("\n") { if (DesktopLyricsRomanizer.hasNonLatinScript(it)) "${it}\n${DesktopLyricsRomanizer.romanize(it)}" else it }
                        } else lyrics.plainLyrics
                        LazyColumn { item { Text(text, color = Color(0xFFDDDDDD), fontSize = 13.sp, lineHeight = 20.sp) } }
                    }
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No lyrics found. Click edit to import .lrc.", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            else -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        if (currentTrack == null) {
                            Text("Nothing playing yet.", color = TextSecondary, fontSize = 13.sp)
                        } else {
                            if (isVideoPlaying) {
                                DesktopVideoView(accentColor = accentColor)
                            } else {
                                Box {
                                    RemoteArtwork(currentTrack.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(1.4f), 10)
                                    if (playbackMode == DesktopPlaybackMode.VIDEO && currentDetails != null && !currentDetails.hasVideo) {
                                        Text(
                                            "Audio only",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(currentTrack.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                currentTrack.artist,
                                color = accentColor,
                                fontSize = 13.sp,
                                modifier = Modifier.clickable {
                                    (currentDetails?.uploaderUrl ?: currentTrack.uploaderUrl)?.let(onOpenArtist)
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                            val d = currentDetails
                            if (d != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (d.viewCount >= 0) Text("${DesktopFormat.count(d.viewCount)} views", color = TextSecondary, fontSize = 12.sp)
                                    if (d.likeCount >= 0) Text("${DesktopFormat.count(d.likeCount)} likes", color = TextSecondary, fontSize = 12.sp)
                                }
                                if (d.uploadDate.isNotBlank()) Text("Uploaded: ${d.uploadDate}", color = TextSecondary, fontSize = 11.sp)
                                if (d.description.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(d.description.take(1200), color = Color(0xFFCCCCCC), fontSize = 12.sp, lineHeight = 17.sp)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onOpenStatsForNerds, modifier = Modifier.fillMaxWidth()) {
                                Text("Stats for Nerds")
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun CreatePlaylistDialog(
    accentColor: Color,
    surfaceColor: Color,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surfaceColor,
        title = { Text("New Playlist", color = Color.White) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist name") }, singleLine = true) },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onCreate(name.trim()) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddToPlaylistDialog(
    track: DesktopTrack,
    playlists: List<DesktopPlaylist>,
    accentColor: Color,
    surfaceColor: Color,
    onDismiss: () -> Unit,
    onPick: (DesktopPlaylist) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surfaceColor,
        title = { Text("Add to Playlist", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(track.title, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                playlists.forEach { pl ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(pl) }.padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(pl.name, color = Color.White)
                        Text("${pl.tracks.size}", color = TextSecondary, fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = Color(0xFF2D2D3A))
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Or create new playlist") }, singleLine = true)
            }
        },
        confirmButton = {
            if (newName.isNotBlank()) {
                Button(onClick = { onCreateAndAdd(newName.trim()) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) { Text("Create & Add") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

package io.github.reehalrohit.ytmfloss

import android.Manifest
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.reehalrohit.ytmfloss.data.AppIconHelper
import io.github.reehalrohit.ytmfloss.data.AppIconStyle
import io.github.reehalrohit.ytmfloss.data.AppUpdateChecker
import io.github.reehalrohit.ytmfloss.data.BackupCodec
import io.github.reehalrohit.ytmfloss.data.ChangelogStore
import io.github.reehalrohit.ytmfloss.data.CrashReportStore
import io.github.reehalrohit.ytmfloss.data.PlaylistSummary
import io.github.reehalrohit.ytmfloss.data.ScrobbleManager
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.data.SupportPromptStore
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.data.UpdateCheckJobService
import io.github.reehalrohit.ytmfloss.data.UpdateDownloadState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel
import io.github.reehalrohit.ytmfloss.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = mutableStateOf<String?>(null)
    private val pendingVoiceQuery = mutableStateOf<String?>(null)
    private val pendingShortcut = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        val settingsStore = SettingsStore.getInstance(this)
        setContent {
            val incomingLink by pendingDeepLink
            val incomingVoice by pendingVoiceQuery
            val incomingShortcut by pendingShortcut
            val appSettings by settingsStore.settings.collectAsStateWithLifecycle()
            applyAppTheme(
                preset = appSettings.effectiveThemePreset(),
                amoledOverlay = appSettings.amoledTheme,
                customAccentHex = appSettings.customAccentHex
            )
            val isLightTheme = io.github.reehalrohit.ytmfloss.ui.YtmIsLight
            LaunchedEffect(isLightTheme, appSettings.themePreset, appSettings.amoledTheme, appSettings.customAccentHex) {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = isLightTheme
                    isAppearanceLightNavigationBars = isLightTheme
                }
                io.github.reehalrohit.ytmfloss.widget.MusicWidgetProvider.updateAll(this@MainActivity)
            }
            MaterialTheme(
                colorScheme = io.github.reehalrohit.ytmfloss.ui.rememberAnimatedColorScheme(),
                typography = io.github.reehalrohit.ytmfloss.ui.rememberAppTypography(appSettings.fontFamily)
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = YtmBg) {
                    YtmApp(
                        incomingDeepLink = incomingLink,
                        onDeepLinkConsumed = { pendingDeepLink.value = null },
                        incomingVoiceQuery = incomingVoice,
                        onVoiceQueryConsumed = { pendingVoiceQuery.value = null },
                        incomingShortcut = incomingShortcut,
                        onShortcutConsumed = { pendingShortcut.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (AppUpdateChecker.shouldAutoCheckNow(this)) {
            lifecycleScope.launch {
                AppUpdateChecker.checkForUpdate(applicationContext, manual = false)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateCheckJobService.EXTRA_OPEN_UPDATE_CHECK, false) == true) {
            intent.removeExtra(UpdateCheckJobService.EXTRA_OPEN_UPDATE_CHECK)
            lifecycleScope.launch {
                AppUpdateChecker.checkForUpdate(applicationContext, manual = true)
            }
        }
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let { pendingDeepLink.value = it }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { pendingDeepLink.value = it }
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                intent.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() }?.let {
                    pendingVoiceQuery.value = it
                }
            }
            "io.github.reehalrohit.ytmfloss.SHORTCUT_SEARCH",
            "io.github.reehalrohit.ytmfloss.SHORTCUT_LIKED",
            "io.github.reehalrohit.ytmfloss.SHORTCUT_DOWNLOADS",
            "io.github.reehalrohit.ytmfloss.SHORTCUT_RESUME" -> {
                pendingShortcut.value = intent.action
            }
        }
    }
}

@Composable
fun YtmApp(
    incomingDeepLink: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    incomingVoiceQuery: String? = null,
    onVoiceQueryConsumed: () -> Unit = {},
    incomingShortcut: String? = null,
    onShortcutConsumed: () -> Unit = {},
    vm: PlayerViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val versionInfo = rememberAppVersionInfo()

    val availableUpdate by AppUpdateChecker.availableUpdate.collectAsStateWithLifecycle()
    val updateDownloadState by AppUpdateChecker.downloadState.collectAsStateWithLifecycle()
    val isCheckingUpdate by AppUpdateChecker.isChecking.collectAsStateWithLifecycle()

    LaunchedEffect(incomingDeepLink, availableUpdate) {
        if (availableUpdate != null) return@LaunchedEffect
        val raw = incomingDeepLink ?: return@LaunchedEffect
        vm.handleDeepLink(raw)
        onDeepLinkConsumed()
    }

    LaunchedEffect(incomingVoiceQuery, availableUpdate) {
        if (availableUpdate != null) return@LaunchedEffect
        val query = incomingVoiceQuery?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        vm.selectTab(1)
        vm.applySearchHistoryItem(query)
        onVoiceQueryConsumed()
    }

    var requestedLibraryFilter by remember { mutableStateOf<Int?>(null) }
    var showEqualizerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(incomingShortcut, availableUpdate) {
        if (availableUpdate != null) return@LaunchedEffect
        val action = incomingShortcut ?: return@LaunchedEffect
        when (action) {
            "io.github.reehalrohit.ytmfloss.SHORTCUT_SEARCH" -> vm.selectTab(1)
            "io.github.reehalrohit.ytmfloss.SHORTCUT_LIKED" -> {
                requestedLibraryFilter = 0
                vm.selectTab(2)
            }
            "io.github.reehalrohit.ytmfloss.SHORTCUT_DOWNLOADS" -> {
                requestedLibraryFilter = 3
                vm.selectTab(2)
            }
            "io.github.reehalrohit.ytmfloss.SHORTCUT_RESUME" -> {
                if (!state.isPlaying && state.currentTrack != null) vm.togglePlayPause()
                vm.expandPlayer()
            }
        }
        onShortcutConsumed()
    }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCrashReportsSheet by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(versionInfo.versionCode) {
        if (ChangelogStore.shouldShow(context, versionInfo.versionCode)) {
            showChangelogDialog = true
        }
    }
    var crashReportCount by remember { mutableIntStateOf(CrashReportStore.getReportCount(context)) }
    var actionTrack by remember { mutableStateOf<TrackItem?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<TrackItem?>(null) }
    var pendingExportPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    var exportFormatTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var showScrobblingDialog by remember { mutableStateOf(false) }
    var showAppIconDialog by remember { mutableStateOf(false) }
    val scrobbleManager = remember { ScrobbleManager.getInstance(context) }
    val scrobbleStatus by scrobbleManager.status.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        AppUpdateChecker.hydratePersistedUpdate(context)
        AppUpdateChecker.checkForUpdate(context, manual = false)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = vm.exportFullBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open output stream")
                }
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_export_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val pl = pendingExportPlaylist
        pendingExportPlaylist = null
        if (uri == null || pl == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = vm.exportPlaylistJson(pl.id, pl.name)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open output stream")
                }
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_export_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val pl = pendingExportPlaylist
        pendingExportPlaylist = null
        if (uri == null || pl == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val m3u = vm.exportPlaylistM3u(pl.id, pl.name)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(m3u.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open output stream")
                }
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_export_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val pl = pendingExportPlaylist
        pendingExportPlaylist = null
        if (uri == null || pl == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = vm.exportPlaylistCsv(pl.id)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open output stream")
                }
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_export_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Could not open input stream")
                }
            }.onSuccess { rawText ->
                val fallback = uri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.replace(Regex("[_-]+"), " ")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Imported Playlist"
                vm.importPlaylistOrBackup(rawText, fallback)
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_import_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val hasArtistOverlay = state.activeArtist != null || state.isArtistLoading || state.artistError != null

    val targetMiniAccent = rememberArtworkAccentColor(
        artworkUrl = state.currentDetails?.thumbnailUrl ?: state.currentTrack?.thumbnailUrl,
        enabled = state.settings.dynamicColors,
        fallback = YtmAccent
    )
    val miniAccent by animateColorAsState(targetValue = targetMiniAccent, label = "miniAccent")

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.userMessage) {
        val msg = state.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        vm.consumeUserMessage()
    }

    val hasAlbumOverlay = state.activeAlbumTarget != null || state.activeAlbum != null

    BackHandler(enabled = state.isPlayerExpanded) {
        vm.collapsePlayer()
    }
    BackHandler(enabled = !state.isPlayerExpanded && hasAlbumOverlay) {
        vm.closeAlbum()
    }
    BackHandler(enabled = !state.isPlayerExpanded && !hasAlbumOverlay && hasArtistOverlay) {
        vm.closeArtist()
    }
    BackHandler(
        enabled = !state.isPlayerExpanded && !hasAlbumOverlay && !hasArtistOverlay &&
            state.selectedTab == 2 && state.activePlaylistId != null
    ) {
        vm.openPlaylist(null)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = YtmBg,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = YtmSurfaceElevated,
                        contentColor = YtmOnSurface
                    )
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth().background(YtmBg)) {
                    state.currentTrack?.let { track ->
                        MiniPlayerBar(
                            track = track,
                            isPlaying = state.isPlaying,
                            isBuffering = state.isBuffering,
                            isLiked = state.likedUrls.contains(track.url),
                            accentColor = miniAccent,
                            positionState = vm.playbackPosition,
                            onClick = vm::expandPlayer,
                            onToggleLike = { vm.toggleLike(track) },
                            onTogglePlayPause = vm::togglePlayPause,
                            onPrevious = vm::playPrevious,
                            onNext = vm::playNext
                        )
                    }
                    androidx.compose.material3.HorizontalDivider(
                        color = YtmHairline,
                        thickness = 0.75.dp
                    )
                    NavigationBar(containerColor = YtmSurface, tonalElevation = 0.dp) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = YtmOnSurface,
                            selectedTextColor = YtmOnSurface,
                            indicatorColor = miniAccent.copy(alpha = if (YtmIsLight) 0.16f else 0.24f),
                            unselectedIconColor = YtmSubtext,
                            unselectedTextColor = YtmSubtext
                        )
                        NavigationBarItem(
                            selected = state.selectedTab == 0,
                            onClick = { vm.selectTab(0) },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = stringResource(R.string.nav_home)) },
                            label = { Text(stringResource(R.string.nav_home)) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = state.selectedTab == 1,
                            onClick = { vm.selectTab(1) },
                            icon = { Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.nav_search)) },
                            label = { Text(stringResource(R.string.nav_search)) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = state.selectedTab == 2,
                            onClick = { vm.selectTab(2) },
                            icon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = stringResource(R.string.nav_library)) },
                            label = { Text(stringResource(R.string.nav_library)) },
                            colors = navColors
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
            ) {
                when (state.selectedTab) {
                    0 -> HomeScreen(
                        state = state,
                        vm = vm,
                        onOpenAccount = { showAccountSheet = true },
                        onOpenSettings = {
                            crashReportCount = CrashReportStore.getReportCount(context)
                            showSettingsSheet = true
                        },
                        onTrackMore = { actionTrack = it }
                    )
                    1 -> SearchScreen(
                        state = state,
                        vm = vm,
                        onTrackMore = { actionTrack = it }
                    )
                    else -> LibraryScreen(
                        state = state,
                        vm = vm,
                        requestedFilter = requestedLibraryFilter,
                        onFilterRequestConsumed = { requestedLibraryFilter = null },
                        onExportPlaylist = { pl ->
                            exportFormatTarget = pl
                        },
                        onImportBackup = {
                            importBackupLauncher.launch(arrayOf("application/json", "audio/x-mpegurl", "text/*", "application/octet-stream"))
                        },
                        onTrackMore = { actionTrack = it }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = hasArtistOverlay,
            enter = slideInVertically(initialOffsetY = { it / 3 }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            ArtistInfoScreen(
                artist = state.activeArtist,
                fallbackName = state.activeArtistFallbackName,
                isLoading = state.isArtistLoading,
                error = state.artistError,
                currentTrackUrl = state.currentTrack?.url,
                likedUrls = state.likedUrls,
                downloadedUrls = state.downloadedUrls,
                downloadingProgress = state.downloadingProgress,
                onBack = vm::closeArtist,
                onRetry = {
                    val url = state.activeArtistUrl ?: state.activeArtist?.url
                    if (url != null) {
                        vm.openArtist(url, state.activeArtistFallbackName)
                    } else {
                        vm.closeArtist()
                    }
                },
                onPlayTrack = { track, list -> vm.playTrack(track, list) },
                onShuffleTopTracks = { tracks ->
                    if (!state.isShuffleEnabled) vm.toggleShuffle()
                    tracks.randomOrNull()?.let { vm.playTrack(it, tracks) }
                },
                onPlayAlbum = vm::openAlbum,
                onToggleLike = vm::toggleLike,
                onTrackMore = { actionTrack = it }
            )
        }

        AnimatedVisibility(
            visible = hasAlbumOverlay,
            enter = slideInVertically(initialOffsetY = { it / 3 }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = YtmBg) {
                AlbumScreen(
                    album = state.activeAlbum,
                    fallbackTitle = state.activeAlbumTarget?.title,
                    isLoading = state.isAlbumLoading,
                    error = state.albumError,
                    currentTrackUrl = state.currentTrack?.url,
                    likedUrls = state.likedUrls,
                    downloadedUrls = state.downloadedUrls,
                    downloadingProgress = state.downloadingProgress,
                    onBack = vm::closeAlbum,
                    onRetry = vm::retryActiveAlbum,
                    onPlayTrack = { track, list -> vm.playTrack(track, list) },
                    onShuffleTracks = { tracks -> vm.shuffleAndPlay(tracks) },
                    onSaveAsPlaylist = vm::saveAlbumAsPlaylist,
                    onDownloadAll = vm::downloadAllTracks,
                    onToggleLike = vm::toggleLike,
                    onTrackMore = { actionTrack = it }
                )
            }
        }

        AnimatedVisibility(
            visible = state.isPlayerExpanded && state.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            state.currentTrack?.let { track ->
                FullScreenPlayer(
                    track = track,
                    state = state,
                    positionState = vm.playbackPosition,
                    vm = vm,
                    onOpenEqualizer = { showEqualizerDialog = true },
                    onAddToPlaylist = { playlistPickerTrack = it }
                )
            }
        }
    }

    if (showAccountSheet) {
        AccountSheet(
            accountState = state.accountState,
            isSyncing = state.isSyncingAccount,
            onCookiesCaptured = vm::onAccountCookiesCaptured,
            onSyncNow = vm::syncAccount,
            onSignOut = vm::signOutAccount,
            onDismiss = { showAccountSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            settings = state.settings,
            audioSessionId = state.audioSessionId,
            crashReportCount = crashReportCount,
            onSelectRegion = vm::setRegion,
            onSelectAudioQuality = vm::setAudioQuality,
            onSelectMobileAudioQuality = vm::setMobileAudioQuality,
            onSelectDownloadQuality = vm::setDownloadQuality,
            onSelectPlaybackMode = vm::setPlaybackMode,
            onToggleAutomix = vm::setAutomixEnabled,
            onChangeCrossfadeSeconds = vm::setCrossfadeSeconds,
            onToggleAutoplay = vm::setAutoplayRelated,
            onToggleDynamicColors = vm::setDynamicColors,
            onToggleSkipSilence = vm::setSkipSilence,
            onToggleAmoledTheme = vm::setAmoledTheme,
            onSelectThemePreset = vm::setThemePreset,
            onSelectCustomAccent = vm::setCustomAccentHex,
            onSelectFontFamily = vm::setFontFamily,
            onToggleSponsorBlock = vm::setSponsorBlockEnabled,
            onToggleWifiOnlyDownloads = vm::setWifiOnlyDownloads,
            onToggleAudioOffload = vm::setAudioOffloadEnabled,
            onToggleHideExplicit = vm::setHideExplicit,
            onToggleSkipAiSongs = vm::setSkipAiSongs,
            onToggleLockScreenPlayer = vm::setLockScreenPlayerEnabled,
            onOpenLockScreenPlayer = {
                if (state.currentTrack != null) {
                    runCatching {
                        context.startActivity(
                            Intent(context, io.github.reehalrohit.ytmfloss.ui.LockScreenPlayerActivity::class.java)
                        )
                    }
                } else {
                    Toast.makeText(context, "Play a song first to preview Lock Screen Player", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleFloatingLyrics = { enabled ->
                if (enabled && !android.provider.Settings.canDrawOverlays(context)) {
                    Toast.makeText(context, "Allow 'Display over other apps', then turn Floating Lyrics on", Toast.LENGTH_LONG).show()
                    runCatching {
                        context.startActivity(
                            Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                } else {
                    vm.setFloatingLyricsEnabled(enabled)
                }
            },
            onToggleRomanizeLyrics = vm::setRomanizeLyrics,
            onOpenEqualizer = { showEqualizerDialog = true },
            onToggleStopOnTaskRemoved = vm::setStopOnTaskRemoved,
            onToggleResumeOnBluetooth = vm::setResumeOnBluetooth,
            onToggleAutoDownloadLiked = vm::setAutoDownloadLiked,
            onSelectMaxDownloadStorageMb = vm::setMaxDownloadStorageMb,
            onOpenAppIconPicker = { showAppIconDialog = true },
            onToggleAutoCheckUpdates = vm::setAutoCheckUpdates,
            onOpenScrobbling = { showScrobblingDialog = true },
            onCheckForUpdates = {
                scope.launch {
                    val result = AppUpdateChecker.checkForUpdate(context, manual = true)
                    result.onSuccess { info ->
                        if (info == null) {
                            Toast.makeText(context, "You're on the latest version", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Could not check for updates",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onClearHistory = vm::clearHistory,
            onExportBackup = {
                exportBackupLauncher.launch("ytm-floss-backup.json")
            },
            onImportBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "audio/x-mpegurl", "text/*", "application/octet-stream"))
            },
            onOpenCrashReports = { showCrashReportsSheet = true },
            onOpenChangelog = { showChangelogDialog = true },
            onOpenAbout = { showAboutSheet = true },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showEqualizerDialog) {
        EqualizerDialog(
            settings = state.audioFxSettings,
            onToggleEnabled = vm::setAudioFxEnabled,
            onSelectPreset = vm::selectEqPreset,
            onChangeBand = vm::setEqBand,
            onChangeBass = vm::setBassBoost,
            onChangeLoudness = vm::setLoudnessGain,
            onReset = vm::resetAudioFx,
            onOpenSystemEq = {
                val eqIntent = Intent(android.media.audiofx.AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                    putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    putExtra(android.media.audiofx.AudioEffect.EXTRA_CONTENT_TYPE, android.media.audiofx.AudioEffect.CONTENT_TYPE_MUSIC)
                    if (state.audioSessionId != 0) {
                        putExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION, state.audioSessionId)
                    }
                }
                runCatching { context.startActivity(eqIntent) }
                    .onFailure {
                        Toast.makeText(
                            context,
                            context.getString(R.string.settings_equalizer_unavailable),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            },
            onDismiss = { showEqualizerDialog = false }
        )
    }

    if (showAppIconDialog) {
        val currentIcon = remember { AppIconHelper.currentIcon(context) }
        AppIconPickerDialog(
            currentIcon = currentIcon,
            onSelectIcon = { style ->
                AppIconHelper.applyIcon(context, style)
                Toast.makeText(context, "App icon switched to ${style.label}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAppIconDialog = false }
        )
    }

    if (showScrobblingDialog) {
        ScrobblingDialog(
            status = scrobbleStatus,
            onSaveListenBrainz = { token, enabled -> scrobbleManager.configureListenBrainz(token, enabled) },
            onToggleListenBrainz = { enabled -> scrobbleManager.setListenBrainzEnabled(enabled) },
            onSaveLastFm = { key, secret, sk, user, enabled ->
                scrobbleManager.configureLastFmSession(key, secret, sk, user, enabled)
            },
            onToggleLastFm = { enabled -> scrobbleManager.setLastFmEnabled(enabled) },
            onFlushQueue = { scrobbleManager.flushOutbox() },
            onClearQueue = { scrobbleManager.clearOutbox() },
            onDismiss = { showScrobblingDialog = false }
        )
    }

    availableUpdate?.let { info ->
        BackHandler(enabled = true) {}
        LaunchedEffect(info.version, state.isPlaying) {
            if (state.isPlaying) vm.togglePlayPause()
        }
        LaunchedEffect(info.version) {
            if (state.isPlayerExpanded) vm.collapsePlayer()
            showSettingsSheet = false
            showAccountSheet = false
            showAboutSheet = false
            showCrashReportsSheet = false
            showEqualizerDialog = false
            showScrobblingDialog = false
            showAppIconDialog = false
            showChangelogDialog = false
            showSupportDialog = false
            actionTrack = null
            playlistPickerTrack = null
            exportFormatTarget = null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        )
        UpdateAvailableDialog(
            info = info,
            downloadState = updateDownloadState,
            isChecking = isCheckingUpdate,
            onDownload = { AppUpdateChecker.startDownload(context, info) },
            onCancelDownload = { AppUpdateChecker.cancelDownload() },
            onInstall = {
                val ready = updateDownloadState as? UpdateDownloadState.Ready
                if (ready != null) {
                    val launched = AppUpdateChecker.installApk(context, ready.file)
                    if (!launched) {
                        Toast.makeText(context, "Allow installing unknown apps, then tap Install again", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onRetryCheck = {
                scope.launch {
                    val result = AppUpdateChecker.checkForUpdate(context, manual = true)
                    result.onSuccess { latest ->
                        if (latest != null) {
                            Toast.makeText(context, "Update v${latest.version} is required to continue", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Could not reach GitHub. Please connect and update.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }

    if (showChangelogDialog && availableUpdate == null) {
        ChangelogDialog(
            onDismiss = {
                ChangelogStore.markSeen(context, versionInfo.versionCode)
                showChangelogDialog = false
            }
        )
    }

    var supportAutoChecked by remember { mutableStateOf(false) }
    LaunchedEffect(showChangelogDialog, availableUpdate) {
        if (!supportAutoChecked && !showChangelogDialog && availableUpdate == null) {
            supportAutoChecked = true
            if (SupportPromptStore.shouldShow(context)) {
                showSupportDialog = true
            }
        }
    }

    if (showSupportDialog && !showChangelogDialog && availableUpdate == null) {
        SupportDevelopmentDialog(
            onLater = {
                SupportPromptStore.markSnoozed(context)
                showSupportDialog = false
            },
            isReminder = true
        )
    }

    exportFormatTarget?.let { pl ->
        ExportPlaylistFormatDialog(
            playlistName = pl.name,
            onExportJson = {
                pendingExportPlaylist = pl
                exportPlaylistLauncher.launch("${BackupCodec.sanitizeFileName(pl.name)}.json")
            },
            onExportM3u = {
                pendingExportPlaylist = pl
                exportM3uLauncher.launch("${BackupCodec.sanitizeFileName(pl.name)}.m3u")
            },
            onExportCsv = {
                pendingExportPlaylist = pl
                exportCsvLauncher.launch("${BackupCodec.sanitizeFileName(pl.name)}.csv")
            },
            onShareText = {
                scope.launch {
                    val text = vm.exportPlaylistText(pl.id, pl.name)
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, pl.name)
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, pl.name))
                }
            },
            onDismiss = { exportFormatTarget = null }
        )
    }

    if (showCrashReportsSheet) {
        CrashReportsSheet(
            onReportsChanged = { crashReportCount = CrashReportStore.getReportCount(context) },
            onDismiss = { showCrashReportsSheet = false }
        )
    }

    if (showAboutSheet) {
        AboutSheet(onDismiss = { showAboutSheet = false })
    }

    actionTrack?.let { track ->
        val isDownloaded = state.downloadedUrls.contains(track.url)
        val dlProgress = state.downloadingProgress[track.url]
        TrackActionsSheet(
            track = track,
            isLiked = state.likedUrls.contains(track.url),
            isDownloaded = isDownloaded,
            downloadProgress = dlProgress,
            onPlayNext = { vm.playNextInQueue(track) },
            onAddToQueue = { vm.addToQueue(track) },
            onAddToPlaylist = { playlistPickerTrack = track },
            onToggleLike = { vm.toggleLike(track) },
            onDownloadAction = {
                when {
                    isDownloaded -> vm.removeDownload(track.url)
                    dlProgress != null -> vm.cancelDownload(track.url)
                    else -> vm.downloadTrack(track)
                }
            },
            onViewArtist = { vm.openArtistForTrack(track) },
            onDismiss = { actionTrack = null }
        )
    }

    playlistPickerTrack?.let { track ->
        AddToPlaylistDialog(
            playlists = state.playlists,
            onSelectPlaylist = { pl -> vm.addTrackToPlaylist(pl.id, pl.name, track) },
            onCreateNew = { name -> vm.createPlaylist(name, initialTrack = track) },
            onDismiss = { playlistPickerTrack = null }
        )
    }
}

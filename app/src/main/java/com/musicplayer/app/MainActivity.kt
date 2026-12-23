package com.musicplayer.app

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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musicplayer.app.data.BackupCodec
import com.musicplayer.app.data.ChangelogStore
import com.musicplayer.app.data.CrashReportStore
import com.musicplayer.app.data.DownloadManager
import com.musicplayer.app.data.PlaylistSummary
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.player.PlayerUiState
import com.musicplayer.app.player.PlayerViewModel
import com.musicplayer.app.data.SettingsStore
import com.musicplayer.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = mutableStateOf<String?>(null)
    private val pendingVoiceQuery = mutableStateOf<String?>(null)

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
            val appSettings by settingsStore.settings.collectAsStateWithLifecycle()
            applyAmoledTheme(appSettings.amoledTheme)
            MaterialTheme(colorScheme = if (appSettings.amoledTheme) YtmAmoledScheme else YtmDarkScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = YtmBg) {
                    YtmApp(
                        incomingDeepLink = incomingLink,
                        onDeepLinkConsumed = { pendingDeepLink.value = null },
                        incomingVoiceQuery = incomingVoice,
                        onVoiceQueryConsumed = { pendingVoiceQuery.value = null }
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

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let { pendingDeepLink.value = it }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { pendingDeepLink.value = it }
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                intent.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() }?.let {
                    pendingVoiceQuery.value = it
                }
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
    vm: PlayerViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val versionInfo = rememberAppVersionInfo()

    LaunchedEffect(incomingDeepLink) {
        val raw = incomingDeepLink ?: return@LaunchedEffect
        vm.handleDeepLink(raw)
        onDeepLinkConsumed()
    }

    LaunchedEffect(incomingVoiceQuery) {
        val query = incomingVoiceQuery?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        vm.selectTab(1)
        vm.applySearchHistoryItem(query)
        onVoiceQueryConsumed()
    }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCrashReportsSheet by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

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
            }.onSuccess { rawJson ->
                vm.importBackupJson(rawJson)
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

    BackHandler(enabled = state.isPlayerExpanded) {
        vm.collapsePlayer()
    }
    BackHandler(enabled = !state.isPlayerExpanded && hasArtistOverlay) {
        vm.closeArtist()
    }
    BackHandler(
        enabled = !state.isPlayerExpanded && !hasArtistOverlay &&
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
                        contentColor = Color.White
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
                    NavigationBar(containerColor = YtmSurface, tonalElevation = 0.dp) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            indicatorColor = YtmAccent.copy(alpha = 0.25f),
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
                        onExportPlaylist = { pl ->
                            exportFormatTarget = pl
                        },
                        onImportBackup = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/*"))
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
                onPlayAlbum = vm::playAlbumOrPlaylist,
                onToggleLike = vm::toggleLike,
                onTrackMore = { actionTrack = it }
            )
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
                    vm = vm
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
            onToggleAutoplay = vm::setAutoplayRelated,
            onToggleDynamicColors = vm::setDynamicColors,
            onToggleSkipSilence = vm::setSkipSilence,
            onToggleAmoledTheme = vm::setAmoledTheme,
            onClearHistory = vm::clearHistory,
            onExportBackup = {
                exportBackupLauncher.launch("ytm-floss-backup.json")
            },
            onImportBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "text/*"))
            },
            onOpenCrashReports = { showCrashReportsSheet = true },
            onOpenChangelog = { showChangelogDialog = true },
            onOpenAbout = { showAboutSheet = true },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showChangelogDialog) {
        ChangelogDialog(
            onDismiss = {
                ChangelogStore.markSeen(context, versionInfo.versionCode)
                showChangelogDialog = false
            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    state: PlayerUiState,
    vm: PlayerViewModel,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onTrackMore: (TrackItem) -> Unit
) {
    PullToRefreshBox(
        isRefreshing = state.isHomeRefreshing,
        onRefresh = {
            val activeMood = vm.moods.find { it.label == state.selectedMood }
            if (activeMood != null && activeMood.label != "All") {
                vm.selectMood(activeMood)
            } else {
                vm.loadHome(isRefresh = true)
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(YtmAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { vm.loadHome(isRefresh = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.home_refresh))
                    }
                    IconButton(onClick = onOpenAccount) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = stringResource(R.string.account_title),
                            tint = if (state.accountState.isSignedIn) YtmAccent else Color.White
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                }
            }

            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(vm.moods, key = { it.label }) { mood ->
                        FilterChip(
                            selected = state.selectedMood == mood.label,
                            onClick = { vm.selectMood(mood) },
                            label = { Text(mood.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = Color.Black,
                                containerColor = YtmSurfaceElevated,
                                labelColor = Color.White
                            ),
                            border = null,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (state.isHomeLoading || state.isMoodLoading) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        color = YtmAccent
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            state.homeError?.let { err ->
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            val activeMood = vm.moods.find { it.label == state.selectedMood }
                            if (activeMood != null && activeMood.label != "All") {
                                vm.selectMood(activeMood)
                            } else {
                                vm.loadHome(isRefresh = false)
                            }
                        }) {
                            Text(stringResource(R.string.action_retry), color = Color.White)
                        }
                    }
                }
            }

            if (state.selectedMood != "All") {
                item { SectionHeader("${state.selectedMood} Mix", stringResource(R.string.home_mood_subtitle)) }
                if (state.moodTracks.isEmpty() && !state.isMoodLoading && state.homeError == null) {
                    item {
                        Text(
                            text = stringResource(R.string.home_mood_empty, state.selectedMood),
                            color = YtmSubtext,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                        )
                    }
                } else {
                    items(state.moodTracks, key = { "mood_${it.url}" }) { track ->
                        TrackListRow(
                            track = track,
                            isCurrent = state.currentTrack?.url == track.url,
                            isLiked = state.likedUrls.contains(track.url),
                            isDownloaded = state.downloadedUrls.contains(track.url),
                            downloadProgress = state.downloadingProgress[track.url],
                            onToggleLike = { vm.toggleLike(track) },
                            onMoreClick = { onTrackMore(track) },
                            onClick = { vm.playTrack(track, state.moodTracks) }
                        )
                    }
                }
            } else {
                val allEmpty = !state.isHomeLoading &&
                    !state.isHomeRefreshing &&
                    state.homeError == null &&
                    state.recentTracks.isEmpty() &&
                    state.recommendations.isEmpty() &&
                    state.regionalCharts.isEmpty() &&
                    state.quickPicks.isEmpty() &&
                    state.globalCharts.isEmpty()

                if (allEmpty) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = YtmSubtext.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.home_empty_message),
                                color = YtmSubtext,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(onClick = { vm.loadHome(isRefresh = false) }) {
                                Text(stringResource(R.string.action_retry), color = Color.White)
                            }
                        }
                    }
                }

                if (state.recentTracks.isNotEmpty()) {
                    item {
                        SectionHeader(stringResource(R.string.home_keep_listening), stringResource(R.string.home_speed_dial))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.recentTracks.take(10), key = { "rec_hist_${it.url}" }) { track ->
                                ChartSquareCard(track = track, rank = null) {
                                    vm.playTrack(track, state.recentTracks)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (state.recommendations.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = stringResource(R.string.home_recommended),
                            subtitle = state.recommendationSeedTitle?.let {
                                stringResource(R.string.home_similar_to, it)
                            } ?: stringResource(R.string.home_for_you)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.recommendations, key = { "rec_${it.url}" }) { track ->
                                ChartSquareCard(track = track, rank = null) {
                                    vm.playTrack(track, state.recommendations)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (state.regionalCharts.isNotEmpty()) {
                    item {
                        SectionHeader(state.settings.region.chartTitle, stringResource(R.string.home_youtube_charts))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(state.regionalCharts, key = { _, t -> "reg_${t.url}" }) { index, track ->
                                ChartSquareCard(track = track, rank = index + 1) {
                                    vm.playTrack(track, state.regionalCharts)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (state.quickPicks.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.home_quick_picks), stringResource(R.string.home_start_radio)) }
                    items(state.quickPicks.take(6), key = { "qp_${it.url}" }) { track ->
                        TrackListRow(
                            track = track,
                            isCurrent = state.currentTrack?.url == track.url,
                            isLiked = state.likedUrls.contains(track.url),
                            isDownloaded = state.downloadedUrls.contains(track.url),
                            downloadProgress = state.downloadingProgress[track.url],
                            onToggleLike = { vm.toggleLike(track) },
                            onMoreClick = { onTrackMore(track) },
                            onClick = { vm.playTrack(track, state.quickPicks) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(18.dp)) }
                }

                if (state.globalCharts.isNotEmpty()) {
                    item {
                        SectionHeader(stringResource(R.string.home_global_charts), stringResource(R.string.home_worldwide_top_100))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(state.globalCharts, key = { _, t -> "gl_${t.url}" }) { index, track ->
                                ChartSquareCard(track = track, rank = index + 1) {
                                    vm.playTrack(track, state.globalCharts)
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
private fun SearchScreen(
    state: PlayerUiState,
    vm: PlayerViewModel,
    onTrackMore: (TrackItem) -> Unit
) {
    val focusManager = LocalFocusManager.current

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = state.query,
            onValueChange = vm::onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = YtmSurfaceElevated,
                unfocusedContainerColor = YtmSurface,
                focusedBorderColor = YtmAccent,
                unfocusedBorderColor = Color.Transparent
            ),
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = YtmSubtext) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = vm::clearQuery) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focusManager.clearFocus()
                vm.search()
            })
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.searchFilter == 0,
                onClick = { vm.selectSearchFilter(0) },
                label = { Text(stringResource(R.string.search_filter_songs)) },
                leadingIcon = { Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color.White,
                    selectedLabelColor = Color.Black,
                    selectedLeadingIconColor = YtmAccent,
                    containerColor = YtmSurfaceElevated,
                    labelColor = Color.White
                ),
                border = null
            )
            FilterChip(
                selected = state.searchFilter == 1,
                onClick = { vm.selectSearchFilter(1) },
                label = { Text(stringResource(R.string.search_filter_artists)) },
                leadingIcon = { Icon(Icons.Rounded.Person, null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color.White,
                    selectedLabelColor = Color.Black,
                    selectedLeadingIconColor = YtmAccent,
                    containerColor = YtmSurfaceElevated,
                    labelColor = Color.White
                ),
                border = null
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (state.isSearching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = YtmAccent)
            Spacer(modifier = Modifier.height(8.dp))
        }

        state.searchError?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (state.showSuggestions && state.searchSuggestions.isNotEmpty() && !state.isSearching) {
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(state.searchSuggestions, key = { "sug_$it" }) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) {
                                focusManager.clearFocus()
                                vm.applySearchHistoryItem(suggestion)
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = YtmSubtext,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { vm.fillSearchSuggestion(suggestion) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NorthWest,
                                contentDescription = stringResource(R.string.search_suggestion_fill),
                                tint = YtmSubtext,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        } else if (!state.hasSearched && state.searchHistory.isNotEmpty() && !state.isSearching) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.search_recent_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = YtmSubtext,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = vm::clearSearchHistory) {
                    Text(stringResource(R.string.search_recent_clear), color = YtmAccent)
                }
            }
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(state.searchHistory, key = { "sh_$it" }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) {
                                focusManager.clearFocus()
                                vm.applySearchHistoryItem(item)
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = YtmSubtext,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { vm.removeSearchHistoryItem(item) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_remove),
                                tint = YtmSubtext,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        } else if (state.searchFilter == 1) {
            if (state.artistResults.isEmpty() && !state.isSearching) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (state.hasSearched) Icons.Rounded.PersonOff else Icons.Rounded.PersonSearch,
                            contentDescription = null,
                            tint = YtmSubtext.copy(alpha = 0.45f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                if (state.hasSearched) R.string.search_no_artists else R.string.search_empty_prompt
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = YtmSubtext
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(state.artistResults, key = { "ar_${it.url}" }) { artist ->
                        ArtistListRow(artist = artist) {
                            focusManager.clearFocus()
                            vm.openArtist(artist.url, fallbackName = artist.name)
                        }
                    }
                }
            }
        } else {
            if (state.searchResults.isEmpty() && !state.isSearching) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (state.hasSearched) Icons.Rounded.SearchOff else Icons.Rounded.Search,
                            contentDescription = null,
                            tint = YtmSubtext.copy(alpha = 0.45f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                if (state.hasSearched) R.string.search_no_results else R.string.search_empty_prompt
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = YtmSubtext
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(state.searchResults, key = { "sr_${it.url}" }) { track ->
                        TrackListRow(
                            track = track,
                            isCurrent = state.currentTrack?.url == track.url,
                            isLiked = state.likedUrls.contains(track.url),
                            isDownloaded = state.downloadedUrls.contains(track.url),
                            downloadProgress = state.downloadingProgress[track.url],
                            onToggleLike = { vm.toggleLike(track) },
                            onMoreClick = { onTrackMore(track) },
                            onClick = {
                                focusManager.clearFocus()
                                vm.playTrack(track, state.searchResults)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    state: PlayerUiState,
    vm: PlayerViewModel,
    onExportPlaylist: (PlaylistSummary) -> Unit,
    onImportBackup: () -> Unit,
    onTrackMore: (TrackItem) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) } // 0 = Liked, 1 = History, 2 = Playlists
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }

    val activePlaylist = state.activePlaylistId?.let { id ->
        state.playlists.firstOrNull { it.id == id }
    }

    if (activePlaylist != null) {
        PlaylistDetailView(
            playlist = activePlaylist,
            tracks = state.activePlaylistTracks,
            currentTrackUrl = state.currentTrack?.url,
            onBack = { vm.openPlaylist(null) },
            onPlayAll = {
                state.activePlaylistTracks.firstOrNull()?.let { first ->
                    vm.playTrack(first, state.activePlaylistTracks)
                }
            },
            onPlayTrack = { track -> vm.playTrack(track, state.activePlaylistTracks) },
            onMoveUp = { idx -> vm.movePlaylistTrack(activePlaylist.id, idx, idx - 1) },
            onMoveDown = { idx -> vm.movePlaylistTrack(activePlaylist.id, idx, idx + 1) },
            onRemoveTrack = { url -> vm.removeTrackFromPlaylist(activePlaylist.id, url) },
            onExport = { onExportPlaylist(activePlaylist) },
            onRename = { renameTarget = activePlaylist },
            onDelete = {
                vm.deletePlaylist(activePlaylist.id)
                vm.openPlaylist(null)
            }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (selectedFilter == 1 && state.recentTracks.isNotEmpty()) {
                    TextButton(onClick = vm::clearHistory) {
                        Text(stringResource(R.string.action_clear), color = YtmAccent)
                    }
                }
                if (selectedFilter == 2) {
                    TextButton(onClick = onImportBackup) {
                        Icon(Icons.Rounded.Download, null, tint = YtmSubtext, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_import), color = YtmSubtext)
                    }
                    TextButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Rounded.Add, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_create), color = YtmAccent)
                    }
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == 0,
                        onClick = { selectedFilter = 0 },
                        label = { Text(stringResource(R.string.library_liked_chip, state.likedTracks.size)) },
                        leadingIcon = { Icon(Icons.Rounded.Favorite, null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color.Black,
                            selectedLeadingIconColor = YtmAccent,
                            containerColor = YtmSurfaceElevated,
                            labelColor = Color.White
                        ),
                        border = null
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == 1,
                        onClick = { selectedFilter = 1 },
                        label = { Text(stringResource(R.string.library_history_chip, state.recentTracks.size)) },
                        leadingIcon = { Icon(Icons.Rounded.History, null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color.Black,
                            containerColor = YtmSurfaceElevated,
                            labelColor = Color.White
                        ),
                        border = null
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == 2,
                        onClick = { selectedFilter = 2 },
                        label = { Text(stringResource(R.string.library_playlists_chip, state.playlists.size)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color.Black,
                            containerColor = YtmSurfaceElevated,
                            labelColor = Color.White
                        ),
                        border = null
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == 3,
                        onClick = { selectedFilter = 3 },
                        label = { Text(stringResource(R.string.library_downloads_chip, state.downloads.size)) },
                        leadingIcon = { Icon(Icons.Rounded.DownloadDone, null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color.Black,
                            selectedLeadingIconColor = YtmAccent,
                            containerColor = YtmSurfaceElevated,
                            labelColor = Color.White
                        ),
                        border = null
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (selectedFilter == 3) {
                if (state.downloads.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.library_downloads_empty),
                            color = YtmSubtext,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                } else {
                    val totalBytes = remember(state.downloads) {
                        state.downloads.sumOf { it.fileSizeBytes }
                    }
                    val offlineTracks = remember(state.downloads) {
                        state.downloads.map { it.toTrackItem() }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.downloads_storage_fmt,
                                DownloadManager.formatBytes(totalBytes)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = YtmSubtext,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                offlineTracks.firstOrNull()?.let { vm.playTrack(it, offlineTracks) }
                            }
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_play_all), color = YtmAccent)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(state.downloads, key = { "dl_${it.url}" }) { entity ->
                            val track = entity.toTrackItem()
                            val isCurrent = state.currentTrack?.url == track.url
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { vm.playTrack(track, offlineTracks) }
                                    .background(if (isCurrent) YtmAccent.copy(alpha = 0.14f) else Color.Transparent)
                                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkBox(
                                    model = track.thumbnailUrl,
                                    contentDescription = track.title,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        track.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) YtmAccent else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${track.artist} • ${DownloadManager.formatBytes(entity.fileSizeBytes)} • ${entity.bitrateKbps} kbps",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = YtmSubtext,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { vm.removeDownload(track.url) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_download_remove),
                                        tint = YtmSubtext,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (selectedFilter == 2) {
                if (state.playlists.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.library_playlists_empty),
                                color = YtmSubtext,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(onClick = { showCreatePlaylist = true }) {
                                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.playlist_new_button), color = Color.White)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(state.playlists, key = { "pl_${it.id}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { vm.openPlaylist(pl.id) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(YtmSurfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = YtmAccent, modifier = Modifier.size(26.dp))
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        pluralStringResource(R.plurals.playlist_track_count, pl.trackCount, pl.trackCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = YtmSubtext
                                    )
                                }
                                IconButton(onClick = { renameTarget = pl }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_rename), tint = YtmSubtext, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { vm.deletePlaylist(pl.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.action_delete), tint = YtmSubtext, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                val tracks = if (selectedFilter == 0) state.likedTracks else state.recentTracks
                if (tracks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(
                                if (selectedFilter == 0) R.string.library_liked_empty else R.string.library_history_empty
                            ),
                            color = YtmSubtext,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(tracks, key = { "lib_${selectedFilter}_${it.url}" }) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = state.currentTrack?.url == track.url,
                                isLiked = state.likedUrls.contains(track.url),
                                isDownloaded = state.downloadedUrls.contains(track.url),
                                downloadProgress = state.downloadingProgress[track.url],
                                onToggleLike = { vm.toggleLike(track) },
                                onMoreClick = { onTrackMore(track) },
                                onClick = { vm.playTrack(track, tracks) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_create_title),
            confirmLabel = stringResource(R.string.action_create),
            onConfirm = { name -> vm.createPlaylist(name) },
            onDismiss = { showCreatePlaylist = false }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_rename_title),
            initialValue = target.name,
            confirmLabel = stringResource(R.string.action_save),
            onConfirm = { newName -> vm.renamePlaylist(target.id, newName) },
            onDismiss = { renameTarget = null }
        )
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: PlaylistSummary,
    tracks: List<TrackItem>,
    currentTrackUrl: String?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(playlist.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pluralStringResource(R.plurals.playlist_track_count, tracks.size, tracks.size), style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
            }
            IconButton(onClick = onExport) {
                Icon(Icons.Rounded.Upload, contentDescription = stringResource(R.string.action_export), tint = YtmSubtext)
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_rename), tint = YtmSubtext)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.action_delete), tint = YtmSubtext)
            }
        }

        if (tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.library_playlist_empty),
                    color = YtmSubtext,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
        } else {
            Button(
                onClick = onPlayAll,
                colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_play_all))
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(tracks, key = { _, t -> "plt_${playlist.id}_${t.url}" }) { index, track ->
                    val isCurrent = currentTrackUrl == track.url
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onPlayTrack(track) }
                            .background(if (isCurrent) YtmAccent.copy(alpha = 0.14f) else Color.Transparent)
                            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkBox(
                            model = track.thumbnailUrl,
                            contentDescription = track.title,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) YtmAccent else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = YtmSubtext, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onMoveUp(index) }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.action_move_up), tint = if (index > 0) YtmSubtext else YtmSubtext.copy(alpha = 0.25f))
                        }
                        IconButton(onClick = { onMoveDown(index) }, enabled = index < tracks.lastIndex, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.action_move_down), tint = if (index < tracks.lastIndex) YtmSubtext else YtmSubtext.copy(alpha = 0.25f))
                        }
                        IconButton(onClick = { onRemoveTrack(track.url) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_remove), tint = YtmSubtext, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = YtmSubtext,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun ChartSquareCard(track: TrackItem, rank: Int?, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(146.dp)
                .clip(RoundedCornerShape(14.dp))
        ) {
            ArtworkBox(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize()
            )
            if (rank != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("#$rank", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = YtmSubtext, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

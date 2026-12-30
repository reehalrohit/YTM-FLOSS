package io.github.reehalrohit.ytmfloss.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.LibraryFilter
import io.github.reehalrohit.ytmfloss.data.ListeningStatsCodec
import io.github.reehalrohit.ytmfloss.data.ListeningStatsSummary
import io.github.reehalrohit.ytmfloss.data.PlaylistSortOrder
import io.github.reehalrohit.ytmfloss.data.PlaylistSummary
import io.github.reehalrohit.ytmfloss.data.PlaylistTools
import io.github.reehalrohit.ytmfloss.data.SmartPlaylist
import io.github.reehalrohit.ytmfloss.data.SmartPlaylistBuilder
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.player.PlayerUiState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    state: PlayerUiState,
    vm: PlayerViewModel,
    requestedFilter: Int? = null,
    onFilterRequestConsumed: () -> Unit = {},
    onExportPlaylist: (PlaylistSummary) -> Unit,
    onImportBackup: () -> Unit,
    onTrackMore: (TrackItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) } // 0=Liked, 1=History, 2=Playlists, 3=Downloads, 4=Local
    var filterQuery by rememberSaveable(selectedFilter) { mutableStateOf("") }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var activeSmartPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(requestedFilter) {
        if (requestedFilter != null) {
            selectedFilter = requestedFilter
            activeSmartPlaylistId = null
            vm.openPlaylist(null)
            onFilterRequestConsumed()
        }
    }

    val smartPlaylists = remember(state.rawTrackStats, state.likedTracks, state.recentTracks, state.downloads) {
        SmartPlaylistBuilder.build(
            statsMap = state.rawTrackStats,
            likedTracks = state.likedTracks,
            recentTracks = state.recentTracks,
            downloadedTracks = state.downloads.map { it.toTrackItem() }
        )
    }

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) vm.scanLocalAudio()
    }

    LaunchedEffect(selectedFilter, hasAudioPermission) {
        if (selectedFilter == 4 && hasAudioPermission && state.localTracks.isEmpty() && !state.isLoadingLocal) {
            vm.scanLocalAudio()
        }
    }

    val activePlaylist = state.activePlaylistId?.let { id ->
        state.playlists.firstOrNull { it.id == id }
    }
    val activeSmartPlaylist = activeSmartPlaylistId?.let { id ->
        smartPlaylists.firstOrNull { it.id == id }
    }

    if (activeSmartPlaylist != null) {
        SmartPlaylistDetailView(
            smartPlaylist = activeSmartPlaylist,
            currentTrackUrl = state.currentTrack?.url,
            likedUrls = state.likedUrls,
            downloadedUrls = state.downloadedUrls,
            downloadingProgress = state.downloadingProgress,
            onBack = { activeSmartPlaylistId = null },
            onPlayTrack = { track -> vm.playTrack(track, activeSmartPlaylist.tracks) },
            onShufflePlay = { vm.shuffleAndPlay(activeSmartPlaylist.tracks) },
            onDownloadAll = { vm.downloadAllTracks(activeSmartPlaylist.tracks) },
            onToggleLike = vm::toggleLike,
            onPlayNext = vm::playNextInQueue,
            onAddToQueue = vm::addToQueue,
            onTrackMore = onTrackMore
        )
    } else if (activePlaylist != null) {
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
            onShuffleAll = { vm.shuffleAndPlay(state.activePlaylistTracks) },
            onCleanDuplicates = { vm.deduplicatePlaylist(activePlaylist.id) },
            onDownloadAll = { vm.downloadAllTracks(state.activePlaylistTracks) },
            onPlayTrack = { track, ordered -> vm.playTrack(track, ordered) },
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
                if (selectedFilter == 0 && state.likedTracks.isNotEmpty()) {
                    TextButton(onClick = { vm.downloadAllTracks(state.likedTracks) }) {
                        Icon(Icons.Rounded.Download, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_download_all), color = YtmAccent)
                    }
                }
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
                if (selectedFilter == 4 && hasAudioPermission) {
                    IconButton(onClick = vm::scanLocalAudio) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.home_refresh), tint = YtmAccent)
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
                            selectedContainerColor = YtmOnBg,
                            selectedLabelColor = YtmBg,
                            selectedLeadingIconColor = YtmAccent,
                            containerColor = YtmSurfaceElevated,
                            labelColor = YtmOnBg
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
                            selectedContainerColor = YtmOnBg,
                            selectedLabelColor = YtmBg,
                            containerColor = YtmSurfaceElevated,
                            labelColor = YtmOnBg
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
                            selectedContainerColor = YtmOnBg,
                            selectedLabelColor = YtmBg,
                            containerColor = YtmSurfaceElevated,
                            labelColor = YtmOnBg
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
                            selectedContainerColor = YtmOnBg,
                            selectedLabelColor = YtmBg,
                            selectedLeadingIconColor = YtmAccent,
                            containerColor = YtmSurfaceElevated,
                            labelColor = YtmOnBg
                        ),
                        border = null
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == 4,
                        onClick = { selectedFilter = 4 },
                        label = { Text(stringResource(R.string.library_local_chip, state.localTracks.size)) },
                        leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = YtmOnBg,
                            selectedLabelColor = YtmBg,
                            selectedLeadingIconColor = YtmAccent,
                            containerColor = YtmSurfaceElevated,
                            labelColor = YtmOnBg
                        ),
                        border = null
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (selectedFilter != 2) {
                LibraryFilterBar(
                    query = filterQuery,
                    onQueryChange = { filterQuery = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            when (selectedFilter) {
                4 -> {
                    val filteredLocal = remember(state.localTracks, filterQuery) {
                        LibraryFilter.filterTracks(state.localTracks, filterQuery)
                    }
                    if (!hasAudioPermission) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, null, tint = YtmAccent, modifier = Modifier.size(44.dp))
                                Text(
                                    text = stringResource(R.string.library_local_permission_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = stringResource(R.string.library_local_permission_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = YtmSubtext,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { audioPermissionLauncher.launch(audioPermission) },
                                    colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White)
                                ) {
                                    Text(stringResource(R.string.library_local_permission_button))
                                }
                            }
                        }
                    } else if (state.isLoadingLocal) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = YtmAccent)
                    } else if (filteredLocal.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (filterQuery.isNotBlank()) "No matching local tracks" else stringResource(R.string.library_local_empty),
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
                            items(filteredLocal, key = { "loc_${it.url}" }, contentType = { "track_row" }) { track ->
                                TrackListRow(
                                    track = track,
                                    isCurrent = state.currentTrack?.url == track.url,
                                    isLiked = state.likedUrls.contains(track.url),
                                    isDownloaded = false,
                                    downloadProgress = null,
                                    onToggleLike = { vm.toggleLike(track) },
                                    onMoreClick = { onTrackMore(track) },
                                    onClick = { vm.playTrack(track, filteredLocal) }
                                )
                            }
                        }
                    }
                }
                3 -> {
                    val activeList = state.activeDownloadTransfers.values.toList()
                    val failedList = state.failedDownloads
                    val filteredDownloads = remember(state.downloads, filterQuery) {
                        val q = filterQuery.trim()
                        if (q.isEmpty()) state.downloads
                        else state.downloads.filter {
                            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
                        }
                    }
                    if (filteredDownloads.isEmpty() && activeList.isEmpty() && failedList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (filterQuery.isNotBlank()) "No matching downloads" else stringResource(R.string.library_downloads_empty),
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
                        val offlineTracks = remember(filteredDownloads) {
                            filteredDownloads.map { it.toTrackItem() }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            if (activeList.isNotEmpty()) {
                                item(key = "dl_active_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Downloading (${activeList.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = YtmAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = vm::cancelAllDownloads, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                            Text("Cancel All", color = YtmSubtext, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                items(activeList, key = { "dl_act_${it.url}" }) { item ->
                                    Surface(
                                        color = YtmSurfaceElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = YtmOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                val meta = buildString {
                                                    if (item.progressPct < 0) append("Resolving stream…")
                                                    else {
                                                        append("${item.progressPct}%")
                                                        if (item.totalBytes > 0L) {
                                                            append(" • ${DownloadManager.formatBytes(item.downloadedBytes)} / ${DownloadManager.formatBytes(item.totalBytes)}")
                                                        }
                                                        val spd = io.github.reehalrohit.ytmfloss.data.DownloadTransferPolicy.formatSpeed(item.speedBytesPerSec)
                                                        if (spd.isNotEmpty()) append(" • $spd")
                                                    }
                                                }
                                                Text(meta, style = MaterialTheme.typography.labelSmall, color = YtmSubtext, maxLines = 1)
                                                Spacer(Modifier.height(4.dp))
                                                if (item.progressPct >= 0) {
                                                    LinearProgressIndicator(
                                                        progress = { item.progressPct / 100f },
                                                        color = YtmAccent,
                                                        trackColor = YtmHairlineStrong,
                                                        modifier = Modifier.fillMaxWidth().height(3.dp)
                                                    )
                                                } else {
                                                    LinearProgressIndicator(
                                                        color = YtmAccent,
                                                        trackColor = YtmHairlineStrong,
                                                        modifier = Modifier.fillMaxWidth().height(3.dp)
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { vm.cancelDownload(item.url) }, modifier = Modifier.size(34.dp)) {
                                                Icon(Icons.Rounded.Close, "Cancel", tint = YtmSubtext, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            if (failedList.isNotEmpty()) {
                                item(key = "dl_failed_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Failed (${failedList.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFF6B6B),
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = vm::retryAllFailedDownloads, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                            Text("Retry All", color = YtmAccent, style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(onClick = vm::clearAllFailedDownloads, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                            Text("Dismiss", color = YtmSubtext, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                items(failedList, key = { "dl_fail_${it.url}" }) { item ->
                                    Surface(
                                        color = Color(0xFFFF6B6B).copy(alpha = 0.10f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = YtmOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(item.errorMessage ?: "Download failed", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF9A9A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = { vm.retryFailedDownload(item.url) }, modifier = Modifier.size(34.dp)) {
                                                Icon(Icons.Rounded.Refresh, "Retry", tint = YtmAccent, modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { vm.dismissFailedDownload(item.url) }, modifier = Modifier.size(34.dp)) {
                                                Icon(Icons.Rounded.Close, "Dismiss", tint = YtmSubtext, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            if (filteredDownloads.isNotEmpty()) {
                                item(key = "dl_summary_header") {
                                    var isBackfillingLyrics by remember { mutableStateOf(false) }
                                    var lyricsStatus by remember { mutableStateOf<String?>(null) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = lyricsStatus ?: stringResource(
                                                R.string.downloads_storage_fmt,
                                                DownloadManager.formatBytes(totalBytes)
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (lyricsStatus != null) YtmAccent else YtmSubtext,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        TextButton(
                                            enabled = !isBackfillingLyrics,
                                            onClick = {
                                                isBackfillingLyrics = true
                                                scope.launch {
                                                    val dm = DownloadManager.getInstance(context)
                                                    val allTracks = state.downloads.map { it.toTrackItem() }
                                                    val added = dm.backfillMissingLyrics(allTracks) { done, total, cached ->
                                                        lyricsStatus = "Lyrics $done/$total ($cached saved)"
                                                    }
                                                    isBackfillingLyrics = false
                                                    lyricsStatus = if (added > 0) "Saved $added lyric file(s)" else "All lyrics already cached"
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text(
                                                if (isBackfillingLyrics) "Caching…" else "Fetch Lyrics",
                                                color = YtmSubtext,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                offlineTracks.firstOrNull()?.let { vm.playTrack(it, offlineTracks) }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(R.string.action_play_all), color = YtmAccent)
                                        }
                                    }
                                }
                            }
                            items(filteredDownloads, key = { "dl_${it.url}" }, contentType = { "download_row" }) { entity ->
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
                                            color = if (isCurrent) YtmAccent else YtmOnBg,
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
                                    IconButton(onClick = { vm.exportDownloadToMusic(entity) }) {
                                        Icon(
                                            Icons.Rounded.FileDownload,
                                            contentDescription = "Save to Music folder",
                                            tint = YtmSubtext,
                                            modifier = Modifier.size(20.dp)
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
                }
                2 -> {
                    if (state.playlists.isEmpty() && smartPlaylists.isEmpty()) {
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
                                    Icon(Icons.Rounded.Add, null, tint = YtmOnSurface, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.playlist_new_button), color = YtmOnSurface)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            if (smartPlaylists.isNotEmpty()) {
                                item(key = "smart_header") {
                                    Text(
                                        text = "Smart Playlists",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = YtmSubtext,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                                items(smartPlaylists, key = { it.id }, contentType = { "smart_playlist_card" }) { sp ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) { activeSmartPlaylistId = sp.id }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(YtmAccent.copy(alpha = 0.22f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, null, tint = YtmAccent, modifier = Modifier.size(24.dp))
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sp.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = YtmOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(sp.subtitle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            if (state.playlists.isNotEmpty()) {
                                item(key = "custom_header") {
                                    Text(
                                        text = "Your Playlists",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = YtmSubtext,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
                                    )
                                }
                                items(state.playlists, key = { "pl_${it.id}" }, contentType = { "playlist_row" }) { pl ->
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
                                            Text(pl.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = YtmOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    }
                }
                else -> {
                    val rawTracks = if (selectedFilter == 0) state.likedTracks else state.recentTracks
                    val tracks = remember(rawTracks, filterQuery) {
                        LibraryFilter.filterTracks(rawTracks, filterQuery)
                    }
                    val showStats = selectedFilter == 1 && !state.listeningStats.isEmpty && filterQuery.isBlank()
                    var statsRange by rememberSaveable { mutableStateOf(io.github.reehalrohit.ytmfloss.data.StatsTimeRange.ALL_TIME) }
                    val rangeStats = remember(state.rawTrackStats, statsRange) {
                        io.github.reehalrohit.ytmfloss.data.ListeningStatsCodec.summarize(state.rawTrackStats, statsRange)
                    }
                    val spotifyImportLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri == null) return@rememberLauncherForActivityResult
                        scope.launch {
                            val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching {
                                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                                }.getOrNull()
                            }
                            if (!json.isNullOrBlank()) {
                                vm.importSpotifyHistory(json)
                            } else {
                                Toast.makeText(context, "Could not read Spotify history file", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    if (tracks.isEmpty() && !showStats && selectedFilter != 1) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = when {
                                    filterQuery.isNotBlank() -> "No matching tracks"
                                    selectedFilter == 0 -> stringResource(R.string.library_liked_empty)
                                    else -> stringResource(R.string.library_history_empty)
                                },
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
                            if (showStats || (selectedFilter == 1 && filterQuery.isBlank())) {
                                item(key = "listening_stats_card") {
                                    ListeningStatsCard(
                                        stats = rangeStats,
                                        selectedRange = statsRange,
                                        onSelectRange = { statsRange = it },
                                        onImportSpotify = {
                                            spotifyImportLauncher.launch(arrayOf("application/json", "text/*"))
                                        },
                                        onShare = {
                                            scope.launch {
                                                val ok = StatsShareCard.shareStatsSummary(
                                                    context = context,
                                                    stats = rangeStats,
                                                    accentColorArgb = YtmAccent.toArgb()
                                                )
                                                if (!ok) {
                                                    Toast.makeText(context, "No stats in this range yet", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        onReset = vm::clearListeningStats
                                    )
                                }
                            }
                            items(
                                items = tracks,
                                key = { "lib_${selectedFilter}_${it.url}" },
                                contentType = { "track_row" }
                            ) { track ->
                                val isCurrent = state.currentTrack?.url == track.url
                                TrackListRow(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && state.isPlaying,
                                    isLiked = state.likedUrls.contains(track.url),
                                    isDownloaded = state.downloadedUrls.contains(track.url),
                                    downloadProgress = state.downloadingProgress[track.url],
                                    onToggleLike = { vm.toggleLike(track) },
                                    onMoreClick = { onTrackMore(track) },
                                    onPlayNext = { vm.playNextInQueue(track) },
                                    onAddToQueue = { vm.addToQueue(track) },
                                    onClick = { vm.playTrack(track, tracks) }
                                )
                            }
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
private fun ListeningStatsCard(
    stats: ListeningStatsSummary,
    selectedRange: io.github.reehalrohit.ytmfloss.data.StatsTimeRange = io.github.reehalrohit.ytmfloss.data.StatsTimeRange.ALL_TIME,
    onSelectRange: (io.github.reehalrohit.ytmfloss.data.StatsTimeRange) -> Unit = {},
    onImportSpotify: () -> Unit = {},
    onShare: () -> Unit = {},
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(YtmSurfaceElevated)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BarChart, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.stats_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = if (stats.isEmpty) {
                        "No plays in ${selectedRange.label} yet"
                    } else {
                        stringResource(
                            R.string.stats_card_summary_fmt,
                            stats.totalPlays,
                            ListeningStatsCodec.formatDurationSummary(stats.totalListenMs)
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmSubtext
                )
            }
            if (!stats.isEmpty) {
                IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share Replay card", tint = YtmAccent, modifier = Modifier.size(18.dp))
                }
                TextButton(onClick = onReset, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text(stringResource(R.string.stats_clear), color = YtmSubtext, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            io.github.reehalrohit.ytmfloss.data.StatsTimeRange.entries.forEach { r ->
                FilterChip(
                    selected = selectedRange == r,
                    onClick = { onSelectRange(r) },
                    label = { Text(r.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = YtmAccent.copy(alpha = 0.25f),
                        selectedLabelColor = YtmAccent
                    )
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = onImportSpotify,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Spotify", color = YtmAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
        if (stats.topTracks.isNotEmpty()) {
            HorizontalDivider(color = YtmHairline)
            Text(
                text = stringResource(R.string.stats_top_tracks),
                style = MaterialTheme.typography.labelSmall,
                color = YtmSubtext,
                fontWeight = FontWeight.SemiBold
            )
            stats.topTracks.forEachIndexed { idx, t ->
                Text(
                    text = "${idx + 1}. ${t.title} — ${t.artist} (${t.playCount}×)",
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmOnSurface.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (stats.topArtists.isNotEmpty()) {
            Text(
                text = stringResource(R.string.stats_top_artists),
                style = MaterialTheme.typography.labelSmall,
                color = YtmSubtext,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stats.topArtists.joinToString(" • ") { "${it.artist} (${it.playCount}×)" },
                style = MaterialTheme.typography.bodySmall,
                color = YtmOnSurface.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: PlaylistSummary,
    tracks: List<TrackItem>,
    currentTrackUrl: String?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onCleanDuplicates: () -> Unit,
    onDownloadAll: () -> Unit,
    onPlayTrack: (TrackItem, List<TrackItem>) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var playlistQuery by rememberSaveable(playlist.id) { mutableStateOf("") }
    var sortOrder by rememberSaveable(playlist.id) { mutableStateOf(PlaylistSortOrder.CUSTOM) }
    val duplicateCount = remember(tracks) { PlaylistTools.countDuplicates(tracks) }
    val filteredTracks = remember(tracks, playlistQuery, sortOrder) {
        val sorted = PlaylistTools.sortTracks(tracks, sortOrder)
        LibraryFilter.filterTracks(sorted, playlistQuery)
    }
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
            LibraryFilterBar(
                query = playlistQuery,
                onQueryChange = { playlistQuery = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Button(
                        onClick = onPlayAll,
                        colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_play_all))
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onShuffleAll,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, null, tint = YtmOnSurface, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_shuffle), color = YtmOnSurface)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onDownloadAll,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = YtmOnSurface, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_download_all), color = YtmOnSurface)
                    }
                }
                if (duplicateCount > 0) {
                    item {
                        OutlinedButton(
                            onClick = onCleanDuplicates,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.CleaningServices, null, tint = YtmAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove $duplicateCount dupes", color = YtmAccent)
                        }
                    }
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(PlaylistSortOrder.entries, key = { it.name }) { order ->
                    FilterChip(
                        selected = sortOrder == order,
                        onClick = { sortOrder = order },
                        label = { Text(order.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = YtmAccent.copy(alpha = 0.25f),
                            selectedLabelColor = YtmAccent
                        )
                    )
                }
            }
            val canReorder = playlistQuery.isBlank() && sortOrder == PlaylistSortOrder.CUSTOM
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(filteredTracks, key = { idx, t -> "plt_${playlist.id}_${idx}_${t.url}" }) { index, track ->
                    val isCurrent = currentTrackUrl == track.url
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onPlayTrack(track, filteredTracks) }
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
                                color = if (isCurrent) YtmAccent else YtmOnBg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = YtmSubtext, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (canReorder) {
                            IconButton(onClick = { onMoveUp(index) }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.action_move_up), tint = if (index > 0) YtmSubtext else YtmSubtext.copy(alpha = 0.25f))
                            }
                            IconButton(onClick = { onMoveDown(index) }, enabled = index < filteredTracks.lastIndex, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.action_move_down), tint = if (index < filteredTracks.lastIndex) YtmSubtext else YtmSubtext.copy(alpha = 0.25f))
                            }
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
private fun SmartPlaylistDetailView(
    smartPlaylist: SmartPlaylist,
    currentTrackUrl: String?,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadingProgress: Map<String, Int>,
    onBack: () -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onShufflePlay: () -> Unit,
    onDownloadAll: () -> Unit,
    onToggleLike: (TrackItem) -> Unit,
    onPlayNext: (TrackItem) -> Unit,
    onAddToQueue: (TrackItem) -> Unit,
    onTrackMore: (TrackItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = YtmOnSurface)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(smartPlaylist.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = YtmOnSurface)
                Text(smartPlaylist.subtitle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { smartPlaylist.tracks.firstOrNull()?.let(onPlayTrack) },
                colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White)
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_play_all))
            }
            OutlinedButton(onClick = onShufflePlay) {
                Icon(Icons.Rounded.Shuffle, null, tint = YtmOnSurface, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_shuffle), color = YtmOnSurface)
            }
            IconButton(onClick = onDownloadAll) {
                Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.action_download_all), tint = YtmSubtext)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(smartPlaylist.tracks, key = { "${smartPlaylist.id}_${it.url}" }) { track ->
                TrackListRow(
                    track = track,
                    isCurrent = currentTrackUrl == track.url,
                    isLiked = likedUrls.contains(track.url),
                    isDownloaded = downloadedUrls.contains(track.url),
                    downloadProgress = downloadingProgress[track.url],
                    onToggleLike = { onToggleLike(track) },
                    onMoreClick = { onTrackMore(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onClick = { onPlayTrack(track) }
                )
            }
        }
    }
}

package com.musicplayer.app.ui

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicplayer.app.R
import com.musicplayer.app.data.DownloadManager
import com.musicplayer.app.data.PlaylistSummary
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.player.PlayerUiState
import com.musicplayer.app.player.PlayerViewModel

@Composable
fun LibraryScreen(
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

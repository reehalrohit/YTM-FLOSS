package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.reehalrohit.ytmfloss.data.AlbumDetails
import io.github.reehalrohit.ytmfloss.data.TrackItem

@Composable
fun AlbumScreen(
    album: AlbumDetails?,
    fallbackTitle: String?,
    isLoading: Boolean,
    error: String?,
    currentTrackUrl: String?,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadingProgress: Map<String, Int>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (TrackItem, List<TrackItem>) -> Unit,
    onShuffleTracks: (List<TrackItem>) -> Unit,
    onSaveAsPlaylist: (AlbumDetails) -> Unit,
    onDownloadAll: (List<TrackItem>) -> Unit,
    onToggleLike: (TrackItem) -> Unit,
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
            Text(
                text = album?.name ?: fallbackTitle ?: "Album",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = YtmOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (album != null && album.tracks.isNotEmpty()) {
                IconButton(onClick = { onSaveAsPlaylist(album) }) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Save as playlist", tint = YtmSubtext)
                }
                IconButton(onClick = { onDownloadAll(album.tracks) }) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download all", tint = YtmSubtext)
                }
            }
        }

        when {
            isLoading && album == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = YtmAccent)
                }
            }
            error != null && album == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(error, color = YtmSubtext, textAlign = TextAlign.Center)
                        OutlinedButton(onClick = onRetry) { Text("Retry", color = YtmOnSurface) }
                    }
                }
            }
            album != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtworkBox(
                                model = album.thumbnailUrl,
                                contentDescription = album.name,
                                modifier = Modifier
                                    .size(200.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = YtmOnSurface,
                                textAlign = TextAlign.Center
                            )
                            val meta = buildList {
                                if (album.artist.isNotBlank()) add(album.artist)
                                add("${album.tracks.size} tracks")
                                val totalMin = (album.tracks.sumOf { it.durationSeconds } / 60L)
                                if (totalMin > 0L) add("${totalMin} min")
                            }.joinToString(" • ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = YtmSubtext,
                                textAlign = TextAlign.Center
                            )
                            if (album.tracks.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onPlayTrack(album.tracks.first(), album.tracks) },
                                        colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Play")
                                    }
                                    OutlinedButton(
                                        onClick = { onShuffleTracks(album.tracks) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = YtmOnSurface)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Shuffle", color = YtmOnSurface)
                                    }
                                }
                            }
                        }
                    }

                    if (album.tracks.isEmpty()) {
                        item {
                            Text(
                                text = "No playable tracks found in this album.",
                                color = YtmSubtext,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(24.dp)
                            )
                        }
                    } else {
                        items(album.tracks, key = { "alb_${it.url}" }) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = currentTrackUrl == track.url,
                                isLiked = likedUrls.contains(track.url),
                                isDownloaded = downloadedUrls.contains(track.url),
                                downloadProgress = downloadingProgress[track.url],
                                onToggleLike = { onToggleLike(track) },
                                onMoreClick = { onTrackMore(track) },
                                onClick = { onPlayTrack(track, album.tracks) }
                            )
                        }
                    }
                }
            }
        }
    }
}

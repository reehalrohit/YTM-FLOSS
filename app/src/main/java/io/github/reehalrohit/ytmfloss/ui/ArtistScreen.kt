package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.AlbumItem
import io.github.reehalrohit.ytmfloss.data.ArtistDetails
import io.github.reehalrohit.ytmfloss.data.ArtistItem
import io.github.reehalrohit.ytmfloss.data.TrackItem

@Composable
fun ArtistListRow(
    artist: ArtistItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(YtmSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Person, null, tint = YtmSubtext.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
            if (!artist.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artist.avatarUrl,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = YtmOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = if (artist.subscriberCount > 0L) {
                stringResource(R.string.artist_subscribers_fmt, formatCount(artist.subscriberCount))
            } else {
                stringResource(R.string.artist_label)
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = YtmSubtext)
    }
}

@Composable
fun ArtistInfoScreen(
    artist: ArtistDetails?,
    fallbackName: String?,
    isLoading: Boolean,
    error: String?,
    currentTrackUrl: String?,
    likedUrls: Set<String>,
    downloadedUrls: Set<String>,
    downloadingProgress: Map<String, Int>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (TrackItem, List<TrackItem>) -> Unit,
    onShuffleTopTracks: (List<TrackItem>) -> Unit,
    onPlayAlbum: (AlbumItem) -> Unit,
    onToggleLike: (TrackItem) -> Unit,
    onTrackMore: (TrackItem) -> Unit
) {
    var expandBio by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YtmBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = fallbackName ?: stringResource(R.string.artist_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                CircularProgressIndicator(color = YtmAccent)
                Spacer(modifier = Modifier.weight(1f))
            }
            return@Box
        }

        if (error != null || artist == null) {
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = error ?: stringResource(R.string.artist_load_error),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onRetry) {
                    Text(stringResource(R.string.action_retry), color = YtmOnSurface)
                }
                Spacer(modifier = Modifier.weight(1f))
            }
            return@Box
        }

        var wikiBio by remember(artist.name) { mutableStateOf<String?>(null) }
        LaunchedEffect(artist.name, artist.description) {
            if (artist.description.length < 40) {
                wikiBio = io.github.reehalrohit.ytmfloss.data.ArtistWikiClient.fetchBio(artist.name)
            }
        }
        val bioText = artist.description.takeIf { it.length >= 40 } ?: wikiBio ?: artist.description
        val isFromWiki = artist.description.length < 40 && !wikiBio.isNullOrBlank()

        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                ) {
                    val heroImage = artist.bannerUrl ?: artist.avatarUrl
                    if (!heroImage.isNullOrBlank()) {
                        AsyncImage(
                            model = heroImage,
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(YtmSurfaceElevated))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Black.copy(alpha = 0.30f),
                                        YtmBg.copy(alpha = 0.92f),
                                        YtmBg
                                    )
                                )
                            )
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = YtmOnSurface)
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(YtmSurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, null, tint = YtmSubtext, modifier = Modifier.size(36.dp))
                            if (!artist.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = artist.avatarUrl,
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = YtmOnSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (artist.isVerified) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        Icons.Rounded.Verified,
                                        contentDescription = "Verified",
                                        tint = YtmAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (artist.subscriberCount > 0L) {
                                Text(
                                    text = stringResource(R.string.artist_subscribers_fmt, formatCount(artist.subscriberCount)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = YtmSubtext
                                )
                            }
                        }
                    }
                }
            }

            if (artist.topTracks.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onPlayTrack(artist.topTracks.first(), artist.topTracks) },
                            colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_play_all))
                        }
                        OutlinedButton(
                            onClick = { onShuffleTopTracks(artist.topTracks) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = YtmOnSurface)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_shuffle), color = YtmOnSurface)
                        }
                    }
                }
            }

            if (bioText.isNotBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandBio = !expandBio }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = bioText,
                            style = MaterialTheme.typography.bodySmall,
                            color = YtmSubtext,
                            maxLines = if (expandBio) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isFromWiki) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Bio via Wikipedia • tap to ${if (expandBio) "collapse" else "read more"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = YtmAccent.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            if (artist.topTracks.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.artist_top_songs),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = YtmOnSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
                items(artist.topTracks, key = { "art_top_${it.url}" }) { track ->
                    TrackListRow(
                        track = track,
                        isCurrent = currentTrackUrl == track.url,
                        isLiked = likedUrls.contains(track.url),
                        isDownloaded = downloadedUrls.contains(track.url),
                        downloadProgress = downloadingProgress[track.url],
                        onToggleLike = { onToggleLike(track) },
                        onMoreClick = { onTrackMore(track) },
                        onClick = { onPlayTrack(track, artist.topTracks) }
                    )
                }
            }

            if (artist.albums.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.artist_albums),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = YtmOnSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(artist.albums, key = { "art_alb_${it.url}" }) { album ->
                            AlbumSquareCard(item = album) { onPlayAlbum(album) }
                        }
                    }
                }
            }

            if (artist.videos.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.artist_videos),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = YtmOnSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                items(artist.videos, key = { "art_vid_${it.url}" }) { video ->
                    TrackListRow(
                        track = video,
                        isCurrent = currentTrackUrl == video.url,
                        isLiked = likedUrls.contains(video.url),
                        isDownloaded = downloadedUrls.contains(video.url),
                        downloadProgress = downloadingProgress[video.url],
                        onToggleLike = { onToggleLike(video) },
                        onMoreClick = { onTrackMore(video) },
                        onClick = { onPlayTrack(video, artist.videos) }
                    )
                }
            }

            if (artist.playlists.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.artist_playlists),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = YtmOnSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(artist.playlists, key = { "art_pl_${it.url}" }) { pl ->
                            AlbumSquareCard(item = pl) { onPlayAlbum(pl) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumSquareCard(item: AlbumItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(142.dp)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        ArtworkBox(
            model = item.thumbnailUrl,
            contentDescription = item.title,
            modifier = Modifier
                .size(142.dp)
                .clip(RoundedCornerShape(14.dp))
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = YtmOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (item.streamCount > 0L) {
            Text(
                text = "${item.streamCount} tracks",
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                maxLines = 1
            )
        }
    }
}

package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.player.PlayerUiState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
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
                            onPlayNext = { vm.playNextInQueue(track) },
                            onAddToQueue = { vm.addToQueue(track) },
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
                            onPlayNext = { vm.playNextInQueue(track) },
                            onAddToQueue = { vm.addToQueue(track) },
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

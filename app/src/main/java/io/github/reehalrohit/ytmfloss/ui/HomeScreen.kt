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
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
    val homeBgBrush = remember(YtmAccent, YtmBg) {
        Brush.verticalGradient(
            0f to YtmAccent.copy(alpha = 0.14f),
            0.28f to YtmBg,
            1f to YtmBg
        )
    }
    val logoBrush = remember(YtmAccent) {
        Brush.linearGradient(listOf(YtmAccent, Color(0xFFFF6B81)))
    }
    val dailyMixes = remember(state.rawTrackStats, state.likedTracks, state.recentTracks, state.regionalCharts) {
        io.github.reehalrohit.ytmfloss.data.DailyMixBuilder.buildMixes(
            stats = state.rawTrackStats,
            likedTracks = state.likedTracks,
            recentTracks = state.recentTracks,
            chartTracks = state.regionalCharts
        )
    }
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
            modifier = Modifier
                .fillMaxSize()
                .background(homeBgBrush),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(contentType = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(logoBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(21.dp))
                    }
                    val greeting = remember {
                        when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
                            in 5..11 -> "Good morning"
                            in 12..16 -> "Good afternoon"
                            in 17..21 -> "Good evening"
                            else -> "Late night vibes"
                        }
                    }
                    Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmAccent.copy(alpha = 0.9f),
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        )
                    }
                    GlassCircleBadge {
                        IconButton(onClick = { vm.loadHome(isRefresh = true) }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.home_refresh), modifier = Modifier.size(20.dp))
                        }
                    }
                    GlassCircleBadge(accentTint = if (state.accountState.isSignedIn) YtmAccent else Color.Transparent) {
                        IconButton(onClick = onOpenAccount, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = stringResource(R.string.account_title),
                                tint = if (state.accountState.isSignedIn) YtmAccent else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    GlassCircleBadge {
                        IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(vm.moods, key = { it.label }) { mood ->
                        val selected = state.selectedMood == mood.label
                        FilterChip(
                            selected = selected,
                            onClick = { vm.selectMood(mood) },
                            label = {
                                Text(
                                    mood.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = Color.Black,
                                containerColor = Color.White.copy(alpha = 0.07f),
                                labelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = YtmHairline,
                                selectedBorderColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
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
                    item(contentType = "speed_dial_grid") {
                        val quickTiles = state.recentTracks.take(6)
                        SectionHeader(stringResource(R.string.home_keep_listening), stringResource(R.string.home_speed_dial))
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickTiles.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { track ->
                                        val isCurrent = state.currentTrack?.url == track.url
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(58.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (isCurrent) YtmAccent.copy(alpha = 0.22f)
                                                    else Color.White.copy(alpha = 0.06f)
                                                )
                                                .clickable(role = Role.Button) {
                                                    vm.playTrack(track, state.recentTracks)
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ArtworkBox(
                                                model = track.thumbnailUrl,
                                                contentDescription = track.title,
                                                modifier = Modifier
                                                    .size(58.dp)
                                                    .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f).padding(horizontal = 9.dp)
                                            ) {
                                                Text(
                                                    text = track.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = if (isCurrent) YtmAccent else Color.White,
                                                    maxLines = 2,
                                                    lineHeight = 14.sp,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isCurrent) {
                                                Box(modifier = Modifier.padding(end = 8.dp)) {
                                                    PlayingEqualizerBars(isPlaying = state.isPlaying, color = YtmAccent, height = 14.dp)
                                                }
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (dailyMixes.isNotEmpty()) {
                    item(contentType = "carousel") {
                        SectionHeader("Daily Mixes", "Made on your device")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = dailyMixes,
                                key = { it.id },
                                contentType = { "daily_mix_card" }
                            ) { mix ->
                                Column(
                                    modifier = Modifier
                                        .width(156.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.04f))
                                        .clickable(role = Role.Button) {
                                            mix.tracks.firstOrNull()?.let { first ->
                                                vm.playTrack(first, mix.tracks)
                                            }
                                        }
                                        .padding(bottom = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(156.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(YtmSurfaceElevated)
                                    ) {
                                        ArtworkBox(
                                            model = mix.coverUrl,
                                            contentDescription = mix.title,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(YtmAccent)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                "MIX",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(7.dp))
                                    Text(
                                        mix.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    Text(
                                        mix.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = YtmSubtext,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (state.recommendations.isNotEmpty()) {
                    item(contentType = "carousel") {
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
                            items(
                                items = state.recommendations,
                                key = { "rec_${it.url}" },
                                contentType = { "chart_card" }
                            ) { track ->
                                ChartSquareCard(track = track, rank = null) {
                                    vm.playTrack(track, state.recommendations)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (state.regionalCharts.isNotEmpty()) {
                    item(contentType = "carousel") {
                        SectionHeader(state.settings.region.chartTitle, stringResource(R.string.home_youtube_charts))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.regionalCharts,
                                key = { _, t -> "reg_${t.url}" },
                                contentType = { _, _ -> "chart_card" }
                            ) { index, track ->
                                ChartSquareCard(track = track, rank = index + 1) {
                                    vm.playTrack(track, state.regionalCharts)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (state.quickPicks.isNotEmpty()) {
                    item(contentType = "section_header") { SectionHeader(stringResource(R.string.home_quick_picks), stringResource(R.string.home_start_radio)) }
                    items(
                        items = state.quickPicks.take(6),
                        key = { "qp_${it.url}" },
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
                            onClick = { vm.playTrack(track, state.quickPicks) }
                        )
                    }
                    item(contentType = "spacer") { Spacer(modifier = Modifier.height(18.dp)) }
                }

                if (state.globalCharts.isNotEmpty()) {
                    item(contentType = "carousel") {
                        SectionHeader(stringResource(R.string.home_global_charts), stringResource(R.string.home_worldwide_top_100))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.globalCharts,
                                key = { _, t -> "gl_${t.url}" },
                                contentType = { _, _ -> "chart_card" }
                            ) { index, track ->
                                ChartSquareCard(track = track, rank = index + 1) {
                                    vm.playTrack(track, state.globalCharts)
                                }
                            }
                        }
                    }
                }

                if (state.audiusTrending.isNotEmpty()) {
                    item(contentType = "carousel") {
                        Spacer(modifier = Modifier.height(20.dp))
                        SectionHeader("Open Music", "Trending on Audius")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = state.audiusTrending,
                                key = { "aud_${it.url}" },
                                contentType = { "chart_card" }
                            ) { track ->
                                ChartSquareCard(track = track, rank = null) {
                                    vm.playTrack(track, state.audiusTrending)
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
    val barBrush = remember(YtmAccent) {
        Brush.verticalGradient(
            listOf(YtmAccent, YtmAccent.copy(alpha = 0.25f))
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barBrush)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = subtitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = YtmAccent.copy(alpha = 0.9f),
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.25).sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ChartSquareCard(track: TrackItem, rank: Int?, onClick: () -> Unit) {
    val scrimBrush = remember {
        Brush.verticalGradient(
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.55f)
        )
    }
    val badgeBrush = remember(rank, YtmAccent) {
        if (rank != null) rankBadgeBrush(rank, YtmAccent) else null
    }
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(152.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(YtmSurfaceElevated)
        ) {
            ArtworkBox(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimBrush)
            )
            if (rank != null && badgeBrush != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBrush)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        "#$rank",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (rank == 2) Color(0xFF111116) else Color.White
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            track.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Text(
            track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = YtmSubtext,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}

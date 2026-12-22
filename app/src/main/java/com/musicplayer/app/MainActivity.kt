package com.musicplayer.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.musicplayer.app.data.TrackDetails
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.player.PlayerUiState
import com.musicplayer.app.player.PlayerViewModel
import java.util.Locale

private val YtmBg = Color(0xFF0A0A0E)
private val YtmSurface = Color(0xFF16161F)
private val YtmSurfaceElevated = Color(0xFF21212E)
private val YtmAccent = Color(0xFFFF2E55)
private val YtmSubtext = Color(0xFFA0A0B2)

private val YtmDarkScheme = darkColorScheme(
    primary = YtmAccent,
    onPrimary = Color.White,
    background = YtmBg,
    onBackground = Color.White,
    surface = YtmSurface,
    onSurface = Color.White,
    surfaceVariant = YtmSurfaceElevated,
    onSurfaceVariant = YtmSubtext
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            MaterialTheme(colorScheme = YtmDarkScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = YtmBg
                ) {
                    YtmApp()
                }
            }
        }
    }
}

@Composable
fun YtmApp(vm: PlayerViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()

    BackHandler(enabled = state.isPlayerExpanded) {
        vm.collapsePlayer()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = YtmBg,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(YtmBg)
                ) {
                    state.currentTrack?.let { track ->
                        MiniPlayerBar(
                            track = track,
                            isPlaying = state.isPlaying,
                            isBuffering = state.isBuffering,
                            positionMs = state.currentPositionMs,
                            durationMs = state.durationMs,
                            onClick = vm::expandPlayer,
                            onTogglePlayPause = vm::togglePlayPause,
                            onNext = { vm.playNext() }
                        )
                    }
                    NavigationBar(
                        containerColor = YtmSurface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = state.selectedTab == 0,
                            onClick = { vm.selectTab(0) },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                            label = { Text("Home") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = YtmAccent.copy(alpha = 0.25f),
                                unselectedIconColor = YtmSubtext,
                                unselectedTextColor = YtmSubtext
                            )
                        )
                        NavigationBarItem(
                            selected = state.selectedTab == 1,
                            onClick = { vm.selectTab(1) },
                            icon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                            label = { Text("Search") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = YtmAccent.copy(alpha = 0.25f),
                                unselectedIconColor = YtmSubtext,
                                unselectedTextColor = YtmSubtext
                            )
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
                if (state.selectedTab == 0) {
                    HomeScreen(state = state, vm = vm)
                } else {
                    SearchScreen(state = state, vm = vm)
                }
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
                    vm = vm
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(state: PlayerUiState, vm: PlayerViewModel) {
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
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "YTM Floss",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = vm::loadHome) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Charts")
                }
                IconButton(onClick = { vm.selectTab(1) }) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search")
                }
            }
        }

        // Mood & Genre Chips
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    color = YtmAccent
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        state.homeError?.let { err ->
            item {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        if (state.selectedMood != "All") {
            item {
                SectionHeader(
                    title = "${state.selectedMood} Mix",
                    subtitle = "CURATED FOR YOUR MOOD"
                )
            }
            items(state.moodTracks, key = { "mood_${it.url}" }) { track ->
                TrackListRow(
                    track = track,
                    isCurrent = state.currentTrack?.url == track.url,
                    onClick = { vm.playTrack(track, state.moodTracks) }
                )
            }
        } else {
            if (state.recommendations.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Recommended For You",
                        subtitle = state.recommendationSeedTitle?.let { "SIMILAR TO $it" }
                            ?: "BASED ON YOUR LISTENING"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.recommendations, key = { "rec_${it.url}" }) { track ->
                            ChartSquareCard(
                                track = track,
                                rank = null,
                                onClick = { vm.playTrack(track, state.recommendations) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            if (state.indiaCharts.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Top Charts • India",
                        subtitle = "YOUTUBE MUSIC CHARTS"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = state.indiaCharts,
                            key = { _, item -> "in_${item.url}" }
                        ) { index, track ->
                            ChartSquareCard(
                                track = track,
                                rank = index + 1,
                                onClick = { vm.playTrack(track, state.indiaCharts) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            if (state.quickPicks.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Quick Picks",
                        subtitle = "START RADIO FROM A SONG"
                    )
                }
                items(state.quickPicks.take(6), key = { "qp_${it.url}" }) { track ->
                    TrackListRow(
                        track = track,
                        isCurrent = state.currentTrack?.url == track.url,
                        onClick = { vm.playTrack(track, state.quickPicks) }
                    )
                }
                item { Spacer(modifier = Modifier.height(18.dp)) }
            }

            if (state.globalCharts.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Top Charts • Global",
                        subtitle = "WORLDWIDE TOP 100"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = state.globalCharts,
                            key = { _, item -> "gl_${item.url}" }
                        ) { index, track ->
                            ChartSquareCard(
                                track = track,
                                rank = index + 1,
                                onClick = { vm.playTrack(track, state.globalCharts) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(state: PlayerUiState, vm: PlayerViewModel) {
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = state.query,
            onValueChange = vm::onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search songs, artists, albums...") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = YtmSurfaceElevated,
                unfocusedContainerColor = YtmSurface,
                focusedBorderColor = YtmAccent,
                unfocusedBorderColor = Color.Transparent
            ),
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = YtmSubtext)
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = vm::clearQuery) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    vm.search()
                }
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (state.isSearching) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = YtmAccent
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        state.searchError?.let { errorMsg ->
            Text(
                text = errorMsg,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (state.searchResults.isEmpty() && !state.isSearching) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = YtmSubtext.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Search YouTube Music",
                        style = MaterialTheme.typography.titleMedium,
                        color = YtmSubtext
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(state.searchResults, key = { "sr_${it.url}" }) { track ->
                    TrackListRow(
                        track = track,
                        isCurrent = state.currentTrack?.url == track.url,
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

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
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
private fun ChartSquareCard(
    track: TrackItem,
    rank: Int?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(146.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(YtmSurfaceElevated)
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (rank != null) {
                Box(
                    modifier = Modifier
               .clip(RoundedCornerShape(10.dp))
            .background(if (selected) YtmSurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else YtmSubtext
        )
    }
}

@Composable
private fun SongDetailsPane(track: TrackItem, details: TrackDetails?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (details == null) {
            DetailRow("Title", track.title)
            DetailRow("Artist / Channel", track.artist)
            Text(
                text = "Loading full track details...",
                color = YtmSubtext,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            DetailRow("Title", details.title)
            DetailRow("Artist / Channel", details.artist)
            DetailRow("Duration", formatTime(details.durationSeconds * 1000L))
            if (details.viewCount > 0) DetailRow("Views", formatCount(details.viewCount))
            if (details.likeCount > 0) DetailRow("Likes", formatCount(details.likeCount))
            DetailRow("Published", details.uploadDate)
            DetailRow("Audio Stream", "${details.audioBitrateKbps} kbps (${details.audioFormat})")
            DetailRow("Source", details.url)

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Text(
                text = "Description",
                style = MaterialTheme.typography.labelMedium,
                color = YtmSubtext
            )
            Text(
                text = details.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = YtmSubtext
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White
        )
    }
}

@Composable
private fun MetaPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun formatCount(count: Long): String = when {
    count >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", count / 1_000_000_000.0)
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

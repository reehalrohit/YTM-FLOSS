package com.musicplayer.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import coil.compose.AsyncImage
import com.musicplayer.app.data.TrackItem
import com.musicplayer.app.player.PlayerUiState
import com.musicplayer.app.player.PlayerViewModel
import com.musicplayer.app.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            MaterialTheme(colorScheme = YtmDarkScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = YtmBg) {
                    YtmApp()
                }
            }
        }
    }
}

@Composable
fun YtmApp(vm: PlayerViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

    BackHandler(enabled = state.isPlayerExpanded) {
        vm.collapsePlayer()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = YtmBg,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth().background(YtmBg)) {
                    state.currentTrack?.let { track ->
                        MiniPlayerBar(
                            track = track,
                            isPlaying = state.isPlaying,
                            isBuffering = state.isBuffering,
                            isLiked = state.likedUrls.contains(track.url),
                            positionState = vm.playbackPosition,
                            onClick = vm::expandPlayer,
                            onToggleLike = { vm.toggleLike(track) },
                            onTogglePlayPause = vm::togglePlayPause,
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
                            icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                            label = { Text("Home") },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = state.selectedTab == 1,
                            onClick = { vm.selectTab(1) },
                            icon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                            label = { Text("Search") },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = state.selectedTab == 2,
                            onClick = { vm.selectTab(2) },
                            icon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = "Library") },
                            label = { Text("Library") },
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
                    0 -> HomeScreen(state = state, vm = vm)
                    1 -> SearchScreen(state = state, vm = vm)
                    else -> LibraryScreen(state = state, vm = vm)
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
                    positionState = vm.playbackPosition,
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
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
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
                            vm.loadHome()
                        }
                    }) {
                        Text("Retry", color = Color.White)
                    }
                }
            }
        }

        if (state.selectedMood != "All") {
            item { SectionHeader("${state.selectedMood} Mix", "CURATED FOR YOUR MOOD") }
            if (state.moodTracks.isEmpty() && !state.isMoodLoading && state.homeError == null) {
                item {
                    Text(
                        text = "No tracks found for ${state.selectedMood}.",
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
                        onToggleLike = { vm.toggleLike(track) },
                        onClick = { vm.playTrack(track, state.moodTracks) }
                    )
                }
            }
        } else {
            val allEmpty = !state.isHomeLoading &&
                state.homeError == null &&
                state.recentTracks.isEmpty() &&
                state.recommendations.isEmpty() &&
                state.indiaCharts.isEmpty() &&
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
                        OutlinedButton(onClick = vm::loadHome) {
                            Text("Retry", color = Color.White)
                        }
                    }
                }
            }

            if (state.recentTracks.isNotEmpty()) {
                item {
                    SectionHeader("Keep Listening", "SPEED DIAL")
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
                        title = "Recommended For You",
                        subtitle = state.recommendationSeedTitle?.let { "SIMILAR TO $it" } ?: "FOR YOU"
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

            if (state.indiaCharts.isNotEmpty()) {
                item {
                    SectionHeader("Top Charts • India", "YOUTUBE MUSIC CHARTS")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(state.indiaCharts, key = { _, t -> "in_${t.url}" }) { index, track ->
                            ChartSquareCard(track = track, rank = index + 1) {
                                vm.playTrack(track, state.indiaCharts)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            if (state.quickPicks.isNotEmpty()) {
                item { SectionHeader("Quick Picks", "START RADIO FROM A SONG") }
                items(state.quickPicks.take(6), key = { "qp_${it.url}" }) { track ->
                    TrackListRow(
                        track = track,
                        isCurrent = state.currentTrack?.url == track.url,
                        isLiked = state.likedUrls.contains(track.url),
                        onToggleLike = { vm.toggleLike(track) },
                        onClick = { vm.playTrack(track, state.quickPicks) }
                    )
                }
                item { Spacer(modifier = Modifier.height(18.dp)) }
            }

            if (state.globalCharts.isNotEmpty()) {
                item {
                    SectionHeader("Top Charts • Global", "WORLDWIDE TOP 100")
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

@Composable
private fun SearchScreen(state: PlayerUiState, vm: PlayerViewModel) {
    val focusManager = LocalFocusManager.current

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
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
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = YtmSubtext) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = vm::clearQuery) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focusManager.clearFocus()
                vm.search()
            })
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (state.isSearching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = YtmAccent)
            Spacer(modifier = Modifier.height(8.dp))
        }

        state.searchError?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
        }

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
                        onToggleLike = { vm.toggleLike(track) },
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
private fun LibraryScreen(state: PlayerUiState, vm: PlayerViewModel) {
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) } // 0 = Liked, 1 = History
    val tracks = if (selectedFilter == 0) state.likedTracks else state.recentTracks

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Your Library",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (selectedFilter == 1 && state.recentTracks.isNotEmpty()) {
                TextButton(onClick = vm::clearHistory) {
                    Text("Clear", color = YtmAccent)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFilter == 0,
                onClick = { selectedFilter = 0 },
                label = { Text("Liked Songs (${state.likedTracks.size})") },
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
            FilterChip(
                selected = selectedFilter == 1,
                onClick = { selectedFilter = 1 },
                label = { Text("History (${state.recentTracks.size})") },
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

        Spacer(modifier = Modifier.height(10.dp))

        if (tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (selectedFilter == 0) "Tap the heart on any song to save it here" else "Songs you play will appear here",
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
                        onToggleLike = { vm.toggleLike(track) },
                        onClick = { vm.playTrack(track, tracks) }
                    )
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
                .background(YtmSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = YtmSubtext.copy(alpha = 0.35f),
                modifier = Modifier.size(40.dp)
            )
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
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

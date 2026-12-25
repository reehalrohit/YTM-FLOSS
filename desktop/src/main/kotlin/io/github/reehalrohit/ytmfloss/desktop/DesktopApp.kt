package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.net.URI
import java.util.UUID
import kotlin.random.Random

private val AccentRed = Color(0xFFFF0033)
private val TextSecondary = Color(0xFFAAAAAA)

enum class DesktopPage { HOME, SEARCH, LIBRARY, SETTINGS, ABOUT }

@Composable
fun YtmFlossDesktopApp(
    audioPlayer: DesktopAudioPlayer,
    libraryStore: DesktopLibraryStore
) {
    val scope = rememberCoroutineScope()
    val playback by audioPlayer.state.collectAsState()

    var library by remember { mutableStateOf(libraryStore.load()) }
    fun updateLibrary(transform: (DesktopLibraryData) -> DesktopLibraryData) {
        val next = transform(library)
        library = next
        libraryStore.save(next)
    }

    val bgColor = if (library.settings.amoledTheme) Color(0xFF000000) else Color(0xFF0B0B0F)
    val sidebarColor = if (library.settings.amoledTheme) Color(0xFF050507) else Color(0xFF121218)
    val surfaceColor = if (library.settings.amoledTheme) Color(0xFF0E0E12) else Color(0xFF181820)
    val elevatedColor = if (library.settings.amoledTheme) Color(0xFF16161C) else Color(0xFF22222C)

    var page by remember { mutableStateOf(DesktopPage.HOME) }
    var libraryTab by remember { mutableStateOf(0) } // 0=Liked, 1=History, 2=Playlists
    var activePlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistPickerTrack by remember { mutableStateOf<DesktopTrack?>(null) }

    // Home feed
    var charts by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var quickPicks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var isHomeLoading by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var selectedMood by remember { mutableStateOf("All") }
    val moods = remember {
        listOf(
            "All" to "",
            "Punjabi" to "Top Punjabi Songs Hits",
            "Hindi" to "Top Bollywood Hindi Songs",
            "Hip-Hop" to "Desi Hip Hop Rap Hits",
            "Lo-Fi" to "Hindi Lofi Chill Beats",
            "Workout" to "Gym Workout Energy Songs"
        )
    }

    // Search
    var searchQuery by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(0) } // 0=Songs, 1=Artists
    var searchTracks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var searchArtists by remember { mutableStateOf<List<DesktopArtist>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // Artist overlay
    var activeArtist by remember { mutableStateOf<DesktopArtistDetails?>(null) }
    var isArtistLoading by remember { mutableStateOf(false) }

    // Playback queue & lyrics
    var currentTrack by remember { mutableStateOf<DesktopTrack?>(null) }
    var queue by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(-1) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(DesktopRepeatMode.OFF) }
    var isResolving by remember { mutableStateOf(false) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    var showRightPanel by remember { mutableStateOf(true) }
    var rightTab by remember { mutableStateOf(1) } // 0=Queue, 1=Lyrics
    var lyrics by remember { mutableStateOf(DesktopLyricsResult()) }
    var isLyricsLoading by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    fun playTrack(track: DesktopTrack, sourceList: List<DesktopTrack>) {
        val nextQueue = if (sourceList.isNotEmpty()) {
            if (sourceList.any { it.url == track.url }) sourceList else listOf(track) + sourceList
        } else {
            listOf(track)
        }
        queue = nextQueue
        currentIndex = nextQueue.indexOfFirst { it.url == track.url }.coerceAtLeast(0)
        currentTrack = track
        resolveError = null
        isResolving = true
        updateLibrary { data ->
            val deduped = listOf(track) + data.recentTracks.filter { it.url != track.url }
            data.copy(recentTracks = deduped.take(100))
        }
        scope.launch {
            isLyricsLoading = true
            lyrics = DesktopLyricsRepo.fetchLyrics(track.title, track.artist)
            isLyricsLoading = false
        }
        scope.launch {
            runCatching { DesktopYtmRepository.resolveStream(track, library.settings.audioQuality) }
                .onSuccess { resolved ->
                    isResolving = false
                    audioPlayer.playStream(resolved, library.settings.volume)
                }
                .onFailure { err ->
                    isResolving = false
                    resolveError = err.message ?: "Failed to extract stream"
                }
        }
    }

    fun playNext() {
        val cur = currentTrack
        if (repeatMode == DesktopRepeatMode.ONE && cur != null) {
            audioPlayer.seekTo(0L)
            return
        }
        if (queue.isEmpty()) return
        when {
            shuffleEnabled && queue.size > 1 -> {
                var idx = Random.nextInt(queue.size)
                if (idx == currentIndex) idx = (idx + 1) % queue.size
                playTrack(queue[idx], queue)
            }
            currentIndex + 1 < queue.size -> playTrack(queue[currentIndex + 1], queue)
            repeatMode == DesktopRepeatMode.ALL -> playTrack(queue.first(), queue)
            library.settings.autoplayRelated && cur != null -> {
                scope.launch {
                    val related = DesktopYtmRepository.getRelatedTracks(cur.url)
                        .filter { rel -> queue.none { it.url == rel.url } }
                    if (related.isNotEmpty()) {
                        val combined = queue + related
                        playTrack(related.first(), combined)
                    }
                }
            }
        }
    }

    fun playPrevious() {
        if (playback.positionMs > 3000L) {
            audioPlayer.seekTo(0L)
            return
        }
        if (currentIndex > 0 && currentIndex - 1 in queue.indices) {
            playTrack(queue[currentIndex - 1], queue)
        }
    }

    // Wire track-ended callback cleanly via state holder (JavaFX invokes on FX thread)
    val playNextRef = rememberUpdatedState(::playNext)
    DisposableEffect(Unit) {
        audioPlayer.setVolume(library.settings.volume)
        audioPlayer.onTrackEnded = {
            scope.launch { playNextRef.value() }
        }
        onDispose {
            audioPlayer.onTrackEnded = {}
        }
    }

    fun loadHome(moodLabel: String = selectedMood) {
        val region = library.settings.region
        val moodQuery = moods.firstOrNull { it.first == moodLabel }?.second.orEmpty()
        isHomeLoading = true
        homeError = null
        scope.launch {
            runCatching {
                val c = DesktopYtmRepository.searchSongs(moodQuery.ifBlank { region.chartQuery })
                val q = if (moodQuery.isBlank()) DesktopYtmRepository.searchSongs(region.quickPicksQuery) else emptyList()
                c to q
            }.onSuccess { (c, q) ->
                charts = c
                quickPicks = q
                isHomeLoading = false
            }.onFailure { err ->
                homeError = err.message ?: "Could not load charts"
                isHomeLoading = false
            }
        }
    }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) return
        isSearching = true
        searchError = null
        activeArtist = null
        scope.launch {
            runCatching {
                if (searchMode == 0) {
                    searchTracks = DesktopYtmRepository.searchSongs(q)
                } else {
                    searchArtists = DesktopYtmRepository.searchArtists(q)
                }
            }.onFailure { err ->
                searchError = err.message ?: "Search failed"
            }
            isSearching = false
        }
    }

    fun openArtist(url: String) {
        isArtistLoading = true
        activeArtist = null
        scope.launch {
            runCatching { DesktopYtmRepository.getArtistDetails(url) }
                .onSuccess { activeArtist = it }
                .onFailure { statusBanner = it.message ?: "Could not load artist" }
            isArtistLoading = false
        }
    }

    fun toggleLike(track: DesktopTrack) {
        updateLibrary { data ->
            val exists = data.likedTracks.any { it.url == track.url }
            val next = if (exists) data.likedTracks.filter { it.url != track.url }
            else listOf(track) + data.likedTracks
            data.copy(likedTracks = next)
        }
    }

    val likedUrls = remember(library.likedTracks) { library.likedTracks.map { it.url }.toSet() }

    LaunchedEffect(library.settings.regionCode) {
        loadHome(selectedMood)
    }

    val colorScheme = darkColorScheme(
        primary = AccentRed,
        background = bgColor,
        surface = surfaceColor,
        surfaceVariant = elevatedColor,
        onPrimary = Color.White,
        onBackground = Color.White,
        onSurface = Color.White
    )

    MaterialTheme(colorScheme = colorScheme) {
        Column(modifier = Modifier.fillMaxSize().background(bgColor)) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Left Navigation Sidebar
                Column(
                    modifier = Modifier
                        .width(216.dp)
                        .fillMaxHeight()
                        .background(sidebarColor)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(30.dp).clip(CircleShape).background(AccentRed),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("YTM Floss", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SidebarItem("Home", Icons.Rounded.Home, page == DesktopPage.HOME) { activeArtist = null; page = DesktopPage.HOME }
                    SidebarItem("Search", Icons.Rounded.Search, page == DesktopPage.SEARCH) { activeArtist = null; page = DesktopPage.SEARCH }
                    SidebarItem("Library", Icons.Rounded.LibraryMusic, page == DesktopPage.LIBRARY) { activeArtist = null; page = DesktopPage.LIBRARY }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("PLAYLISTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "New playlist",
                            tint = AccentRed,
                            modifier = Modifier.size(18.dp).clickable { showCreatePlaylist = true }
                        )
                    }
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(library.playlists, key = { it.id }) { pl ->
                            Text(
                                text = pl.name,
                                color = if (page == DesktopPage.LIBRARY && activePlaylistId == pl.id) AccentRed else TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        page = DesktopPage.LIBRARY
                                        libraryTab = 2
                                        activePlaylistId = pl.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(4.dp))
                    SidebarItem("Settings", Icons.Rounded.Settings, page == DesktopPage.SETTINGS) { activeArtist = null; page = DesktopPage.SETTINGS }
                    SidebarItem("About", Icons.Rounded.Info, page == DesktopPage.ABOUT) { activeArtist = null; page = DesktopPage.ABOUT }
                }

                // Main Content Area
                Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 24.dp, vertical = 18.dp)) {
                    when {
                        isArtistLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = AccentRed)
                        }
                        activeArtist != null -> {
                            val artist = activeArtist!!
                            Column(Modifier.fillMaxSize()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { activeArtist = null }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    DesktopArt(artist.avatarUrl, 56.dp, CircleShape)
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(artist.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        if (artist.subscriberCount > 0) {
                                            Text("${DesktopFormat.count(artist.subscriberCount)} subscribers", fontSize = 13.sp, color = TextSecondary)
                                        }
                                    }
                                    if (artist.topTracks.isNotEmpty()) {
                                        Button(
                                            onClick = { playTrack(artist.topTracks.first(), artist.topTracks) },
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                                        ) { Text("Play All") }
                                    }
                                }
                                if (artist.description.isNotBlank()) {
                                    Text(artist.description, fontSize = 12.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 8.dp))
                                }
                                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    items(artist.topTracks, key = { "art_${it.url}" }) { t ->
                                        DesktopTrackRow(
                                            track = t,
                                            isCurrent = currentTrack?.url == t.url,
                                            isLiked = t.url in likedUrls,
                                            surfaceColor = elevatedColor,
                                            onPlay = { playTrack(t, artist.topTracks) },
                                            onToggleLike = { toggleLike(t) },
                                            onAddToPlaylist = { playlistPickerTrack = t }
                                        )
                                    }
                                }
                            }
                        }
                        page == DesktopPage.HOME -> Column(Modifier.fillMaxSize()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Top Charts • ${library.settings.region.label}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                                IconButton(onClick = { loadHome(selectedMood) }) {
                                    Icon(Icons.Rounded.Refresh, "Refresh", tint = TextSecondary)
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                                items(moods, key = { it.first }) { (label, _) ->
                                    FilterChip(
                                        selected = selectedMood == label,
                                        onClick = { selectedMood = label; loadHome(label) },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentRed, selectedLabelColor = Color.White)
                                    )
                                }
                            }
                            when {
                                isHomeLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = AccentRed)
                                }
                                homeError != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(homeError!!, color = TextSecondary)
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedButton(onClick = { loadHome(selectedMood) }) { Text("Retry") }
                                    }
                                }
                                else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    items(charts, key = { "ch_${it.url}" }) { t ->
                                        DesktopTrackRow(
                                            track = t,
                                            isCurrent = currentTrack?.url == t.url,
                                            isLiked = t.url in likedUrls,
                                            surfaceColor = elevatedColor,
                                            onPlay = { playTrack(t, charts) },
                                            onToggleLike = { toggleLike(t) },
                                            onAddToPlaylist = { playlistPickerTrack = t }
                                        )
                                    }
                                    if (quickPicks.isNotEmpty()) {
                                        item {
                                            Text("Quick Picks", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                                        }
                                        items(quickPicks, key = { "qp_${it.url}" }) { t ->
                                            DesktopTrackRow(
                                                track = t,
                                                isCurrent = currentTrack?.url == t.url,
                                                isLiked = t.url in likedUrls,
                                                surfaceColor = elevatedColor,
                                                onPlay = { playTrack(t, quickPicks) },
                                                onToggleLike = { toggleLike(t) },
                                                onAddToPlaylist = { playlistPickerTrack = t }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        page == DesktopPage.SEARCH -> Column(Modifier.fillMaxSize()) {
                            Text("Search", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search songs, artists, albums...") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = { runSearch() },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                                ) {
                                    Icon(Icons.Rounded.Search, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Search")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                                FilterChip(selected = searchMode == 0, onClick = { searchMode = 0; if (searchQuery.isNotBlank()) runSearch() }, label = { Text("Songs") })
                                FilterChip(selected = searchMode == 1, onClick = { searchMode = 1; if (searchQuery.isNotBlank()) runSearch() }, label = { Text("Artists") })
                            }
                            when {
                                isSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AccentRed) }
                                searchError != null -> Text(searchError!!, color = AccentRed)
                                searchMode == 0 -> LazyColumn(Modifier.fillMaxSize()) {
                                    items(searchTracks, key = { "sr_${it.url}" }) { t ->
                                        DesktopTrackRow(
                                            track = t,
                                            isCurrent = currentTrack?.url == t.url,
                                            isLiked = t.url in likedUrls,
                                            surfaceColor = elevatedColor,
                                            onPlay = { playTrack(t, searchTracks) },
                                            onToggleLike = { toggleLike(t) },
                                            onAddToPlaylist = { playlistPickerTrack = t }
                                        )
                                    }
                                }
                                else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(searchArtists, key = { "sa_${it.url}" }) { artist ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(surfaceColor)
                                                .clickable { openArtist(artist.url) }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            DesktopArt(artist.thumbnailUrl, 48.dp, CircleShape)
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(artist.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                                if (artist.subscriberCount > 0) {
                                                    Text("${DesktopFormat.count(artist.subscriberCount)} subscribers", color = TextSecondary, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        page == DesktopPage.LIBRARY -> Column(Modifier.fillMaxSize()) {
                            Text("Library", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                                FilterChip(selected = libraryTab == 0, onClick = { libraryTab = 0; activePlaylistId = null }, label = { Text("Liked (${library.likedTracks.size})") })
                                FilterChip(selected = libraryTab == 1, onClick = { libraryTab = 1; activePlaylistId = null }, label = { Text("History (${library.recentTracks.size})") })
                                FilterChip(selected = libraryTab == 2, onClick = { libraryTab = 2 }, label = { Text("Playlists (${library.playlists.size})") })
                            }
                            when (libraryTab) {
                                0 -> TrackListOrEmpty(library.likedTracks, "No liked songs yet", currentTrack?.url, likedUrls, elevatedColor, { t, list -> playTrack(t, list) }, ::toggleLike) { playlistPickerTrack = it }
                                1 -> TrackListOrEmpty(library.recentTracks, "Play a song to build your history", currentTrack?.url, likedUrls, elevatedColor, { t, list -> playTrack(t, list) }, ::toggleLike) { playlistPickerTrack = it }
                                else -> {
                                    val selectedPl = library.playlists.firstOrNull { it.id == activePlaylistId }
                                    if (selectedPl != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                                            IconButton(onClick = { activePlaylistId = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                                            Text(selectedPl.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                                            if (selectedPl.tracks.isNotEmpty()) {
                                                Button(onClick = { playTrack(selectedPl.tracks.first(), selectedPl.tracks) }, colors = ButtonDefaults.buttonColors(containerColor = AccentRed)) { Text("Play All") }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            IconButton(onClick = {
                                                updateLibrary { d -> d.copy(playlists = d.playlists.filter { it.id != selectedPl.id }) }
                                                activePlaylistId = null
                                            }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = TextSecondary) }
                                        }
                                        TrackListOrEmpty(selectedPl.tracks, "Playlist is empty", currentTrack?.url, likedUrls, elevatedColor, { t, list -> playTrack(t, list) }, ::toggleLike) { playlistPickerTrack = it }
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            item {
                                                OutlinedButton(onClick = { showCreatePlaylist = true }) {
                                                    Icon(Icons.Rounded.Add, null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Create Playlist")
                                                }
                                            }
                                            items(library.playlists, key = { it.id }) { pl ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(surfaceColor)
                                                        .clickable { activePlaylistId = pl.id }
                                                        .padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = AccentRed)
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(pl.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                                        Text("${pl.tracks.size} tracks", color = TextSecondary, fontSize = 12.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        page == DesktopPage.SETTINGS -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Chart Region", fontWeight = FontWeight.SemiBold, color = Color.White)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DesktopRegion.SUPPORTED, key = { it.code }) { reg ->
                                    FilterChip(
                                        selected = library.settings.regionCode == reg.code,
                                        onClick = { updateLibrary { it.copy(settings = it.settings.copy(regionCode = reg.code)) } },
                                        label = { Text(reg.label) }
                                    )
                                }
                            }
                            Text("Audio Quality", fontWeight = FontWeight.SemiBold, color = Color.White)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DesktopAudioQuality.entries.forEach { q ->
                                    FilterChip(
                                        selected = library.settings.audioQuality == q,
                                        onClick = { updateLibrary { it.copy(settings = it.settings.copy(audioQuality = q)) } },
                                        label = { Text(q.label) }
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Autoplay Related Tracks", color = Color.White, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = library.settings.autoplayRelated,
                                    onCheckedChange = { v -> updateLibrary { it.copy(settings = it.settings.copy(autoplayRelated = v)) } }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("AMOLED Pure Black Theme", color = Color.White, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = library.settings.amoledTheme,
                                    onCheckedChange = { v -> updateLibrary { it.copy(settings = it.settings.copy(amoledTheme = v)) } }
                                )
                            }
                            Text("Library stored locally at ~/.ytm-floss/library.json", fontSize = 12.sp, color = TextSecondary)
                        }
                        page == DesktopPage.ABOUT -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("About YTM Floss Desktop", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Version: v1.7.0", color = AccentRed, fontWeight = FontWeight.SemiBold)
                            Text("Ad-free, open-source YouTube Music player for Windows, Linux, and macOS powered by NewPipeExtractor and embedded JavaFX audio.", color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { openExternal("https://github.com/reehalrohit/YTM-FLOSS") },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                                ) { Text("GitHub Repo") }
                                OutlinedButton(onClick = { openExternal("https://t.me/modzone01") }) { Text("Telegram Channel") }
                            }
                            Text("License: GNU General Public License v3.0 (GPL-3.0)", color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }

                // Right Panel: Queue & Synced Lyrics
                if (showRightPanel) {
                    Column(
                        modifier = Modifier
                            .width(310.dp)
                            .fillMaxHeight()
                            .background(sidebarColor)
                            .padding(14.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(selected = rightTab == 0, onClick = { rightTab = 0 }, label = { Text("Queue (${queue.size})") }, modifier = Modifier.weight(1f))
                            FilterChip(selected = rightTab == 1, onClick = { rightTab = 1 }, label = { Text("Lyrics") }, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        if (rightTab == 0) {
                            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                itemsIndexed(queue, key = { idx, t -> "q_${idx}_${t.url}" }) { idx, t ->
                                    val isCur = idx == currentIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isCur) AccentRed.copy(alpha = 0.2f) else Color.Transparent)
                                            .clickable { playTrack(t, queue) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        DesktopArt(t.thumbnailUrl, 38.dp, RoundedCornerShape(6.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(t.title, fontSize = 13.sp, color = if (isCur) AccentRed else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(t.artist, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        } else {
                            when {
                                isLyricsLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AccentRed) }
                                lyrics.syncedLines.isNotEmpty() -> {
                                    val listState = rememberLazyListState()
                                    val activeIdx = remember(playback.positionMs, lyrics.syncedLines) {
                                        DesktopLyricsRepo.findActiveIndex(lyrics.syncedLines, playback.positionMs)
                                    }
                                    LaunchedEffect(activeIdx) {
                                        if (activeIdx >= 0) listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                                    }
                                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        itemsIndexed(lyrics.syncedLines, key = { i, l -> "${i}_${l.timeMs}" }) { i, line ->
                                            val active = i == activeIdx
                                            Text(
                                                text = line.text,
                                                fontSize = if (active) 16.sp else 13.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                                color = if (active) Color.White else TextSecondary.copy(alpha = 0.55f),
                                                modifier = Modifier.clickable { audioPlayer.seekTo(line.timeMs) }.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                                !lyrics.plainLyrics.isNullOrBlank() -> LazyColumn(Modifier.fillMaxSize()) {
                                    item { Text(lyrics.plainLyrics!!, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 20.sp) }
                                }
                                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (currentTrack == null) "Play a song for synced lyrics" else "No lyrics found", color = TextSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Player Bar
            Surface(color = surfaceColor, tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth().height(86.dp)) {
                Column(Modifier.fillMaxSize()) {
                    val err = resolveError ?: playback.errorMessage ?: statusBanner
                    if (err != null) {
                        Text(err, color = AccentRed, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Now Playing Metadata
                        Row(modifier = Modifier.width(260.dp), verticalAlignment = Alignment.CenterVertically) {
                            DesktopArt(currentTrack?.thumbnailUrl, 52.dp, RoundedCornerShape(8.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(currentTrack?.title ?: "Nothing playing", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildString {
                                    append(currentTrack?.artist ?: "Pick a track to start")
                                    if (playback.bitrateKbps > 0) append(" • ${playback.formatLabel} ${playback.bitrateKbps}k")
                                }
                                Text(sub, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            currentTrack?.let { ct ->
                                IconButton(onClick = { toggleLike(ct) }) {
                                    Icon(
                                        if (ct.url in likedUrls) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        null,
                                        tint = if (ct.url in likedUrls) AccentRed else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Center Controls + Seekbar
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(onClick = { shuffleEnabled = !shuffleEnabled }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Shuffle, null, tint = if (shuffleEnabled) AccentRed else TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { playPrevious() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .clickable {
                                            if (currentTrack != null && (playback.isPlaying || playback.positionMs > 0L)) {
                                                audioPlayer.togglePlayPause()
                                            } else if (currentTrack != null) {
                                                playTrack(currentTrack!!, queue)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isResolving || playback.isBuffering) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { playNext() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.SkipNext, null, tint = Color.White)
                                }
                                IconButton(onClick = { repeatMode = repeatMode.next() }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        if (repeatMode == DesktopRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        null,
                                        tint = if (repeatMode != DesktopRepeatMode.OFF) AccentRed else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(DesktopFormat.time(playback.positionMs), fontSize = 11.sp, color = TextSecondary)
                                val dur = playback.durationMs.coerceAtLeast(1L)
                                Slider(
                                    value = (playback.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                                    onValueChange = { audioPlayer.seekTo((it * dur).toLong()) },
                                    modifier = Modifier.weight(1f).height(20.dp).padding(horizontal = 8.dp),
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = AccentRed)
                                )
                                Text(DesktopFormat.time(playback.durationMs), fontSize = 11.sp, color = TextSecondary)
                            }
                        }

                        // Volume + Panel toggle
                        Row(modifier = Modifier.width(190.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            Slider(
                                value = library.settings.volume,
                                onValueChange = { v ->
                                    audioPlayer.setVolume(v)
                                    updateLibrary { it.copy(settings = it.settings.copy(volume = v)) }
                                },
                                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = AccentRed)
                            )
                            IconButton(onClick = { showRightPanel = !showRightPanel }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = if (showRightPanel) AccentRed else TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        if (showCreatePlaylist) {
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showCreatePlaylist = false },
                title = { Text("New Playlist") },
                text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist name") }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            updateLibrary { d ->
                                d.copy(playlists = d.playlists + DesktopPlaylist(UUID.randomUUID().toString(), trimmed))
                            }
                        }
                        showCreatePlaylist = false
                    }) { Text("Create", color = AccentRed) }
                },
                dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } }
            )
        }

        playlistPickerTrack?.let { target ->
            AlertDialog(
                onDismissRequest = { playlistPickerTrack = null },
                title = { Text("Add to Playlist") },
                text = {
                    if (library.playlists.isEmpty()) {
                        Text("Create a playlist first from the sidebar.", color = TextSecondary)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            library.playlists.forEach { pl ->
                                Text(
                                    text = "${pl.name} (${pl.tracks.size})",
                                    color = Color.White,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            updateLibrary { d ->
                                                d.copy(
                                                    playlists = d.playlists.map {
                                                        if (it.id == pl.id && it.tracks.none { t -> t.url == target.url }) {
                                                            it.copy(tracks = it.tracks + target)
                                                        } else it
                                                    }
                                                )
                                            }
                                            playlistPickerTrack = null
                                        }
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { playlistPickerTrack = null }) { Text("Close") } }
            )
        }
    }
}

@Composable
private fun SidebarItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) AccentRed.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) AccentRed else TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) Color.White else TextSecondary, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp)
    }
}

@Composable
private fun DesktopTrackRow(
    track: DesktopTrack,
    isCurrent: Boolean,
    isLiked: Boolean,
    surfaceColor: Color,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrent) surfaceColor else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DesktopArt(track.thumbnailUrl, 44.dp, RoundedCornerShape(6.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = if (isCurrent) AccentRed else Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (track.durationSeconds > 0L) {
            Text(DesktopFormat.time(track.durationSeconds * 1000L), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
            Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = if (isLiked) AccentRed else TextSecondary, modifier = Modifier.size(17.dp))
        }
        IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TrackListOrEmpty(
    tracks: List<DesktopTrack>,
    emptyText: String,
    currentUrl: String?,
    likedUrls: Set<String>,
    surfaceColor: Color,
    onPlay: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack) -> Unit
) {
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyText, color = TextSecondary)
        }
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            items(tracks, key = { it.url }) { t ->
                DesktopTrackRow(
                    track = t,
                    isCurrent = currentUrl == t.url,
                    isLiked = t.url in likedUrls,
                    surfaceColor = surfaceColor,
                    onPlay = { onPlay(t, tracks) },
                    onToggleLike = { onToggleLike(t) },
                    onAddToPlaylist = { onAddToPlaylist(t) }
                )
            }
        }
    }
}

@Composable
private fun DesktopArt(url: String?, size: androidx.compose.ui.unit.Dp, shape: androidx.compose.ui.graphics.Shape) {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { bmp = DesktopImageLoader.load(url) }
    Box(
        modifier = Modifier.size(size).clip(shape).background(Color(0xFF23232E)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(bitmap = bmp!!, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = TextSecondary.copy(alpha = 0.6f), modifier = Modifier.size(size * 0.45f))
        }
    }
}

private fun openExternal(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    }
}

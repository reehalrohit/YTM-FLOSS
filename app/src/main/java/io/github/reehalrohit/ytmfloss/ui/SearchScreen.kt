package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.TrackItem
import io.github.reehalrohit.ytmfloss.player.PlayerUiState
import io.github.reehalrohit.ytmfloss.player.PlayerViewModel

@Composable
fun SearchScreen(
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
            placeholder = { Text(stringResource(R.string.search_placeholder), color = YtmSubtext) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = YtmSurfaceElevated,
                unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                focusedBorderColor = YtmAccent,
                unfocusedBorderColor = YtmHairline
            ),
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = if (state.query.isNotEmpty()) YtmAccent else YtmSubtext) },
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
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.searchFilter == 0,
                onClick = { vm.selectSearchFilter(0) },
                label = { Text(stringResource(R.string.search_filter_songs), fontWeight = if (state.searchFilter == 0) FontWeight.Bold else FontWeight.Medium) },
                leadingIcon = { Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(16.dp)) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color.White,
                    selectedLabelColor = Color.Black,
                    selectedLeadingIconColor = YtmAccent,
                    containerColor = Color.White.copy(alpha = 0.07f),
                    labelColor = Color.White
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = state.searchFilter == 0,
                    borderColor = YtmHairline,
                    selectedBorderColor = Color.White
                )
            )
            FilterChip(
                selected = state.searchFilter == 1,
                onClick = { vm.selectSearchFilter(1) },
                label = { Text(stringResource(R.string.search_filter_artists), fontWeight = if (state.searchFilter == 1) FontWeight.Bold else FontWeight.Medium) },
                leadingIcon = { Icon(Icons.Rounded.Person, null, modifier = Modifier.size(16.dp)) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color.White,
                    selectedLabelColor = Color.Black,
                    selectedLeadingIconColor = YtmAccent,
                    containerColor = Color.White.copy(alpha = 0.07f),
                    labelColor = Color.White
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = state.searchFilter == 1,
                    borderColor = YtmHairline,
                    selectedBorderColor = Color.White
                )
            )
            FilterChip(
                selected = state.searchFilter == 2,
                onClick = { vm.selectSearchFilter(2) },
                label = { Text("Audius Open", fontWeight = if (state.searchFilter == 2) FontWeight.Bold else FontWeight.Medium) },
                leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(16.dp)) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFCC0FE0),
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White,
                    containerColor = Color.White.copy(alpha = 0.07f),
                    labelColor = Color.White
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = state.searchFilter == 2,
                    borderColor = YtmHairline,
                    selectedBorderColor = Color(0xFFCC0FE0)
                )
            )
            FilterChip(
                selected = state.searchFilter == 3,
                onClick = { vm.selectSearchFilter(3) },
                label = { Text("Offline", fontWeight = if (state.searchFilter == 3) FontWeight.Bold else FontWeight.Medium) },
                leadingIcon = { Icon(Icons.Rounded.DownloadDone, null, modifier = Modifier.size(16.dp)) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = YtmAccent,
                    selectedLabelColor = YtmOnAccent,
                    selectedLeadingIconColor = YtmOnAccent,
                    containerColor = Color.White.copy(alpha = 0.07f),
                    labelColor = Color.White
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = state.searchFilter == 3,
                    borderColor = YtmHairline,
                    selectedBorderColor = YtmAccent
                )
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (state.searchFilter == 3) {
            val localPool = androidx.compose.runtime.remember(state.downloads, state.likedTracks, state.recentTracks) {
                (state.downloads.map { it.toTrackItem() } + state.likedTracks + state.recentTracks)
                    .distinctBy { it.url }
            }
            val offlineMatches = androidx.compose.runtime.remember(localPool, state.query) {
                io.github.reehalrohit.ytmfloss.data.LibraryFilter.filterTracks(localPool, state.query)
            }
            if (offlineMatches.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.SearchOff,
                            contentDescription = null,
                            tint = YtmSubtext.copy(alpha = 0.45f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (state.query.isBlank()) "Search downloads & liked tracks offline"
                            else "No offline matches for \"${state.query}\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = YtmSubtext
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(
                        items = offlineMatches,
                        key = { "off_${it.url}" },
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
                            onClick = {
                                focusManager.clearFocus()
                                vm.playTrack(track, offlineMatches)
                            }
                        )
                    }
                }
            }
            return@Column
        }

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
                    items(
                        items = state.searchResults,
                        key = { "sr_${it.url}" },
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

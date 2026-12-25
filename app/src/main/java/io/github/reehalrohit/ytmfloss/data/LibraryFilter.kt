package io.github.reehalrohit.ytmfloss.data

/**
 * Pure-Kotlin case-insensitive filter helper for Library lists (Liked Songs, Playlists,
 * History, Downloads, and Local Audio).
 */
object LibraryFilter {
    fun filterTracks(tracks: List<TrackItem>, rawQuery: String): List<TrackItem> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return tracks
        return tracks.filter { track ->
            track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true)
        }
    }
}

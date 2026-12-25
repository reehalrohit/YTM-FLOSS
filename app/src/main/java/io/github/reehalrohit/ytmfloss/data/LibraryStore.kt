package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray

class LibraryStore(context: Context) {

    private val appContext = context.applicationContext
    private val dao = AppDatabase.getInstance(appContext).libraryDao()

    val likedTracksFlow: Flow<List<TrackItem>> =
        dao.observeLikedTracks().map { list -> list.map { it.toTrackItem() } }

    val recentTracksFlow: Flow<List<TrackItem>> =
        dao.observeRecentTracks().map { list -> list.map { it.toTrackItem() } }

    val playlistsFlow: Flow<List<PlaylistSummary>> = dao.observePlaylists()

    fun observePlaylistTracks(playlistId: Long): Flow<List<TrackItem>> =
        dao.observePlaylistTracks(playlistId).map { list -> list.map { it.toTrackItem() } }

    suspend fun migrateLegacyPrefsIfNeeded() = withContext(Dispatchers.IO) {
        val prefs = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MIGRATED, false)) return@withContext

        val now = System.currentTimeMillis()
        val legacyLiked = readLegacyList(prefs.getString(KEY_LIKED, null))
        if (legacyLiked.isNotEmpty()) {
            val entities = legacyLiked.mapIndexed { idx, t ->
                LikedTrackEntity(
                    url = t.url,
                    title = t.title,
                    artist = t.artist,
                    thumbnailUrl = t.thumbnailUrl,
                    durationSeconds = t.durationSeconds,
                    viewCount = t.viewCount,
                    likedAtMs = now - idx
                )
            }
            dao.insertAllLikedIgnore(entities)
        }

        val legacyRecent = readLegacyList(prefs.getString(KEY_RECENT, null)).take(MAX_RECENT)
        if (legacyRecent.isNotEmpty()) {
            val entities = legacyRecent.mapIndexed { idx, t ->
                RecentTrackEntity(
                    url = t.url,
                    title = t.title,
                    artist = t.artist,
                    thumbnailUrl = t.thumbnailUrl,
                    durationSeconds = t.durationSeconds,
                    viewCount = t.viewCount,
                    playedAtMs = now - idx
                )
            }
            dao.insertAllRecentIgnore(entities)
        }

        prefs.edit {
            remove(KEY_LIKED)
            remove(KEY_RECENT)
            putBoolean(KEY_MIGRATED, true)
        }
    }

    suspend fun toggleLike(track: TrackItem): Boolean = withContext(Dispatchers.IO) {
        dao.toggleLike(
            LikedTrackEntity(
                url = track.url,
                title = track.title,
                artist = track.artist,
                thumbnailUrl = track.thumbnailUrl,
                durationSeconds = track.durationSeconds,
                viewCount = track.viewCount,
                likedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordRecent(track: TrackItem) = withContext(Dispatchers.IO) {
        dao.recordRecentAndTrim(
            RecentTrackEntity(
                url = track.url,
                title = track.title,
                artist = track.artist,
                thumbnailUrl = track.thumbnailUrl,
                durationSeconds = track.durationSeconds,
                viewCount = track.viewCount,
                playedAtMs = System.currentTimeMillis()
            ),
            MAX_RECENT
        )
    }

    suspend fun clearRecent() = withContext(Dispatchers.IO) {
        dao.clearRecent()
    }

    suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Playlist name cannot be empty" }
        dao.insertPlaylist(PlaylistEntity(name = trimmed, createdAtMs = System.currentTimeMillis()))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) dao.renamePlaylist(playlistId, trimmed)
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: TrackItem): Boolean =
        withContext(Dispatchers.IO) {
            dao.addTrackToPlaylist(playlistId, track)
        }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackUrl: String) =
        withContext(Dispatchers.IO) {
            dao.deletePlaylistTrack(playlistId, trackUrl)
        }

    suspend fun movePlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) =
        withContext(Dispatchers.IO) {
            dao.movePlaylistTrack(playlistId, fromIndex, toIndex)
        }

    suspend fun deduplicatePlaylist(playlistId: Long): Int =
        withContext(Dispatchers.IO) {
            dao.deduplicatePlaylistTracks(playlistId)
        }

    suspend fun reorderPlaylistTracks(playlistId: Long, orderedUrls: List<String>) =
        withContext(Dispatchers.IO) {
            dao.reorderPlaylistTracks(playlistId, orderedUrls)
        }

    // --- Downloads ---

    val downloadsFlow: Flow<List<DownloadedTrackEntity>> = dao.observeDownloads()

    suspend fun getAllDownloadsOldestFirst(): List<DownloadedTrackEntity> =
        withContext(Dispatchers.IO) {
            dao.getAllDownloadsOldestFirst()
        }

    suspend fun getDownloadByUrl(url: String): DownloadedTrackEntity? = withContext(Dispatchers.IO) {
        dao.getDownloadByUrl(url)
    }

    suspend fun saveDownload(entity: DownloadedTrackEntity) = withContext(Dispatchers.IO) {
        dao.upsertDownload(entity)
    }

    suspend fun deleteDownload(url: String) = withContext(Dispatchers.IO) {
        dao.deleteDownloadByUrl(url)
    }

    // --- Account Sync Batch Merge ---

    suspend fun mergeSyncedLiked(tracks: List<TrackItem>) = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val entities = tracks.mapIndexed { idx, t ->
            LikedTrackEntity(
                url = t.url,
                title = t.title,
                artist = t.artist,
                thumbnailUrl = t.thumbnailUrl,
                durationSeconds = t.durationSeconds,
                viewCount = t.viewCount,
                likedAtMs = now - idx
            )
        }
        dao.insertAllLikedIgnore(entities)
    }

    suspend fun mergeSyncedRecent(tracks: List<TrackItem>) = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val entities = tracks.take(MAX_RECENT).mapIndexed { idx, t ->
            RecentTrackEntity(
                url = t.url,
                title = t.title,
                artist = t.artist,
                thumbnailUrl = t.thumbnailUrl,
                durationSeconds = t.durationSeconds,
                viewCount = t.viewCount,
                playedAtMs = now - idx
            )
        }
        dao.insertAllRecentIgnore(entities)
        dao.trimRecent(MAX_RECENT)
    }

    suspend fun mergeSyncedPlaylist(name: String, tracks: List<TrackItem>) =
        withContext(Dispatchers.IO) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || tracks.isEmpty()) return@withContext
            val existing = dao.getPlaylistByName(trimmed)
            val playlistId = existing?.id
                ?: dao.insertPlaylist(PlaylistEntity(name = trimmed, createdAtMs = System.currentTimeMillis()))
            tracks.forEach { track ->
                dao.addTrackToPlaylist(playlistId, track)
            }
        }

    // --- One-shot reads for Backup / Export & Android Auto ---

    suspend fun getLikedTracksOnce(): List<TrackItem> = withContext(Dispatchers.IO) {
        dao.observeLikedTracks().first().map { it.toTrackItem() }
    }

    suspend fun getRecentTracksOnce(): List<TrackItem> = withContext(Dispatchers.IO) {
        dao.observeRecentTracks().first().map { it.toTrackItem() }
    }

    suspend fun getPlaylistsOnce(): List<PlaylistSummary> = withContext(Dispatchers.IO) {
        dao.observePlaylists().first()
    }

    suspend fun getPlaylistTracksOnce(playlistId: Long): List<TrackItem> = withContext(Dispatchers.IO) {
        dao.getPlaylistTracks(playlistId).map { it.toTrackItem() }
    }

    suspend fun getDownloadsOnce(): List<TrackItem> = withContext(Dispatchers.IO) {
        dao.observeDownloads().first().map { it.toTrackItem() }
    }

    private fun readLegacyList(raw: String?): List<TrackItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        TrackItem(
                            title = obj.optString("title", "Unknown Title"),
                            artist = obj.optString("artist", "Unknown Artist"),
                            url = obj.optString("url", ""),
                            thumbnailUrl = obj.optString("thumbnailUrl", "").ifBlank { null },
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            viewCount = obj.optLong("viewCount", -1L)
                        )
                    )
                }
            }.filter { it.url.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val LEGACY_PREFS_NAME = "ytm_floss_library"
        private const val KEY_LIKED = "liked_tracks"
        private const val KEY_RECENT = "recent_tracks"
        private const val KEY_MIGRATED = "migrated_to_room_v1"
        private const val MAX_RECENT = 50
    }
}

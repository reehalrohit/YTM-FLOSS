package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "liked_tracks")
data class LikedTrackEntity(
    @PrimaryKey val url: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val likedAtMs: Long
) {
    fun toTrackItem() = TrackItem(
        title = title,
        artist = artist,
        url = url,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        viewCount = viewCount
    )
}

@Entity(tableName = "recent_tracks")
data class RecentTrackEntity(
    @PrimaryKey val url: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val playedAtMs: Long
) {
    fun toTrackItem() = TrackItem(
        title = title,
        artist = artist,
        url = url,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        viewCount = viewCount
    )
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "url"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"])]
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val url: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val position: Int
) {
    fun toTrackItem() = TrackItem(
        title = title,
        artist = artist,
        url = url,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        viewCount = viewCount
    )
}

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val url: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val localPath: String,
    val fileSizeBytes: Long,
    val bitrateKbps: Int,
    val audioFormat: String,
    val downloadedAtMs: Long
) {
    fun toTrackItem() = TrackItem(
        title = title,
        artist = artist,
        url = url,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        viewCount = viewCount
    )
}

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val trackCount: Int
)

@Dao
interface LibraryDao {

    @Query("SELECT * FROM liked_tracks ORDER BY likedAtMs DESC")
    fun observeLikedTracks(): Flow<List<LikedTrackEntity>>

    @Query("SELECT * FROM liked_tracks WHERE url = :url LIMIT 1")
    suspend fun getLikedByUrl(url: String): LikedTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLiked(track: LikedTrackEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllLikedIgnore(tracks: List<LikedTrackEntity>)

    @Query("DELETE FROM liked_tracks WHERE url = :url")
    suspend fun deleteLikedByUrl(url: String)

    @Query("SELECT * FROM recent_tracks ORDER BY playedAtMs DESC")
    fun observeRecentTracks(): Flow<List<RecentTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecent(track: RecentTrackEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllRecentIgnore(tracks: List<RecentTrackEntity>)

    @Query(
        "DELETE FROM recent_tracks WHERE url NOT IN " +
            "(SELECT url FROM recent_tracks ORDER BY playedAtMs DESC LIMIT :limit)"
    )
    suspend fun trimRecent(limit: Int)

    @Query("DELETE FROM recent_tracks")
    suspend fun clearRecent()

    @Transaction
    suspend fun recordRecentAndTrim(track: RecentTrackEntity, limit: Int) {
        upsertRecent(track)
        trimRecent(limit)
    }

    @Transaction
    suspend fun toggleLike(track: LikedTrackEntity): Boolean {
        val existing = getLikedByUrl(track.url)
        return if (existing != null) {
            deleteLikedByUrl(track.url)
            false
        } else {
            upsertLiked(track)
            true
        }
    }

    @Query(
        "SELECT p.id, p.name, p.createdAtMs, COUNT(pt.url) AS trackCount " +
            "FROM playlists p LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId " +
            "GROUP BY p.id ORDER BY p.createdAtMs DESC"
    )
    fun observePlaylists(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getPlaylistByName(name: String): PlaylistEntity?

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistTracks(playlistId: Long): List<PlaylistTrackEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrack(track: PlaylistTrackEntity): Long

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND url = :url")
    suspend fun deletePlaylistTrack(playlistId: Long, url: String)

    @Query("UPDATE playlist_tracks SET position = :position WHERE playlistId = :playlistId AND url = :url")
    suspend fun updatePlaylistTrackPosition(playlistId: Long, url: String, position: Int)

    @Transaction
    suspend fun addTrackToPlaylist(playlistId: Long, track: TrackItem): Boolean {
        val nextPos = getMaxPlaylistPosition(playlistId) + 1
        val entity = PlaylistTrackEntity(
            playlistId = playlistId,
            url = track.url,
            title = track.title,
            artist = track.artist,
            thumbnailUrl = track.thumbnailUrl,
            durationSeconds = track.durationSeconds,
            viewCount = track.viewCount,
            position = nextPos
        )
        return insertPlaylistTrack(entity) != -1L
    }

    @Transaction
    suspend fun movePlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val list = getPlaylistTracks(playlistId).toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        list.forEachIndexed { idx, entry ->
            updatePlaylistTrackPosition(playlistId, entry.url, idx)
        }
    }

    @Transaction
    suspend fun deduplicatePlaylistTracks(playlistId: Long): Int {
        val current = getPlaylistTracks(playlistId)
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<PlaylistTrackEntity>()
        val removed = mutableListOf<PlaylistTrackEntity>()
        for (entry in current) {
            val key = PlaylistTools.duplicateKey(entry.toTrackItem())
            if (seen.add(key)) kept.add(entry) else removed.add(entry)
        }
        if (removed.isEmpty()) return 0
        removed.forEach { deletePlaylistTrack(playlistId, it.url) }
        kept.forEachIndexed { idx, entry ->
            updatePlaylistTrackPosition(playlistId, entry.url, idx)
        }
        return removed.size
    }

    @Transaction
    suspend fun reorderPlaylistTracks(playlistId: Long, orderedUrls: List<String>) {
        orderedUrls.forEachIndexed { idx, url ->
            updatePlaylistTrackPosition(playlistId, url, idx)
        }
    }

    // --- Downloads ---

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAtMs DESC")
    fun observeDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAtMs ASC")
    suspend fun getAllDownloadsOldestFirst(): List<DownloadedTrackEntity>

    @Query("SELECT * FROM downloaded_tracks WHERE url = :url LIMIT 1")
    suspend fun getDownloadByUrl(url: String): DownloadedTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadedTrackEntity)

    @Query("DELETE FROM downloaded_tracks WHERE url = :url")
    suspend fun deleteDownloadByUrl(url: String)
}

@Database(
    entities = [
        LikedTrackEntity::class,
        RecentTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        DownloadedTrackEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_tracks` (
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `thumbnailUrl` TEXT,
                        `durationSeconds` INTEGER NOT NULL,
                        `viewCount` INTEGER NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `bitrateKbps` INTEGER NOT NULL,
                        `audioFormat` TEXT NOT NULL,
                        `downloadedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`url`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ytm_floss.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}

package io.github.reehalrohit.ytmfloss.data

import java.util.Locale

enum class PlaylistSortOrder(val label: String) {
    CUSTOM("Custom Order"),
    TITLE("Title (A–Z)"),
    ARTIST("Artist (A–Z)"),
    DURATION_DESC("Longest First"),
    DURATION_ASC("Shortest First")
}

data class SmartPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<TrackItem>
)

/**
 * Pure-Kotlin helpers for playlist sorting, duplicate detection/cleanup, smart playlists,
 * and oldest-first download storage eviction.
 */
object PlaylistTools {
    fun sortTracks(tracks: List<TrackItem>, order: PlaylistSortOrder): List<TrackItem> = when (order) {
        PlaylistSortOrder.CUSTOM -> tracks
        PlaylistSortOrder.TITLE -> tracks.sortedBy { it.title.lowercase(Locale.US) }
        PlaylistSortOrder.ARTIST -> tracks.sortedWith(
            compareBy<TrackItem> { it.artist.lowercase(Locale.US) }.thenBy { it.title.lowercase(Locale.US) }
        )
        PlaylistSortOrder.DURATION_DESC -> tracks.sortedByDescending { it.durationSeconds }
        PlaylistSortOrder.DURATION_ASC -> tracks.sortedBy {
            if (it.durationSeconds <= 0L) Long.MAX_VALUE else it.durationSeconds
        }
    }

    /**
     * Canonical key for spotting duplicates even when two entries come from slightly different
     * YouTube URLs (e.g. music.youtube.com vs youtu.be or identical title+artist).
     */
    fun duplicateKey(track: TrackItem): String {
        val cleanTitle = track.title
            .lowercase(Locale.US)
            .replace(Regex("\\[[^\\]]*]|\\([^)]*\\)"), " ")
            .replace(Regex("\\b(official|audio|video|music|lyrics?|lyric|visualizer|hd|4k|feat\\.?|ft\\.?)\\b"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val cleanArtist = track.artist
            .lowercase(Locale.US)
            .replace(Regex("\\s*-\\s*topic$"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty()) return "ta:$cleanTitle|$cleanArtist"
        val videoId = YtAccountStore.extractVideoIdFromUrl(track.url)
        if (!videoId.isNullOrBlank()) return "id:$videoId"
        return if (cleanTitle.isNotEmpty()) "t:$cleanTitle" else "url:${track.url.trim()}"
    }

    fun countDuplicates(tracks: List<TrackItem>): Int =
        (tracks.size - deduplicateTracks(tracks).size).coerceAtLeast(0)

    fun deduplicateTracks(tracks: List<TrackItem>): List<TrackItem> {
        val seen = mutableSetOf<String>()
        return tracks.filter { seen.add(duplicateKey(it)) }
    }
}

object SmartPlaylistBuilder {
    const val ID_MOST_PLAYED = "smart_most_played"
    const val ID_FORGOTTEN_FAVORITES = "smart_forgotten_favorites"
    const val ID_RECENTLY_ADDED = "smart_recently_added"
    const val ID_OFFLINE_READY = "smart_offline_ready"

    private const val FORGOTTEN_MIN_AGE_MS = 7L * 24L * 60L * 60L * 1000L

    fun build(
        statsMap: Map<String, TrackStat>,
        likedTracks: List<TrackItem>,
        recentTracks: List<TrackItem>,
        downloadedTracks: List<TrackItem>,
        nowMs: Long = System.currentTimeMillis()
    ): List<SmartPlaylist> {
        val lookupByUrl = buildMap<String, TrackItem> {
            downloadedTracks.forEach { put(it.url, it) }
            recentTracks.forEach { put(it.url, it) }
            likedTracks.forEach { put(it.url, it) }
        }
        val recentTopUrls = recentTracks.take(15).map { it.url }.toSet()

        val mostPlayed = statsMap.values
            .sortedWith(compareByDescending<TrackStat> { it.playCount }.thenByDescending { it.totalListenMs })
            .take(30)
            .map { stat ->
                lookupByUrl[stat.url] ?: TrackItem(
                    title = stat.title,
                    artist = stat.artist,
                    url = stat.url,
                    thumbnailUrl = null,
                    durationSeconds = (stat.totalListenMs / stat.playCount.coerceAtLeast(1) / 1000L).coerceAtLeast(0L)
                )
            }

        val forgotten = statsMap.values
            .filter { stat ->
                val isOld = stat.lastPlayedAtMs > 0L && (nowMs - stat.lastPlayedAtMs) >= FORGOTTEN_MIN_AGE_MS
                val notRecent = stat.url !in recentTopUrls
                (isOld || (stat.lastPlayedAtMs == 0L && notRecent)) && stat.playCount >= 1
            }
            .sortedWith(compareByDescending<TrackStat> { it.playCount }.thenBy { it.lastPlayedAtMs })
            .take(25)
            .map { stat ->
                lookupByUrl[stat.url] ?: TrackItem(
                    title = stat.title,
                    artist = stat.artist,
                    url = stat.url,
                    thumbnailUrl = null,
                    durationSeconds = (stat.totalListenMs / stat.playCount.coerceAtLeast(1) / 1000L).coerceAtLeast(0L)
                )
            }

        return buildList {
            if (mostPlayed.isNotEmpty()) {
                add(
                    SmartPlaylist(
                        id = ID_MOST_PLAYED,
                        title = "Most Played",
                        subtitle = "${mostPlayed.size} tracks by play count",
                        tracks = mostPlayed
                    )
                )
            }
            if (forgotten.isNotEmpty()) {
                add(
                    SmartPlaylist(
                        id = ID_FORGOTTEN_FAVORITES,
                        title = "Forgotten Favorites",
                        subtitle = "${forgotten.size} tracks to rediscover",
                        tracks = forgotten
                    )
                )
            }
            if (likedTracks.isNotEmpty()) {
                add(
                    SmartPlaylist(
                        id = ID_RECENTLY_ADDED,
                        title = "Recently Liked",
                        subtitle = "${likedTracks.take(30).size} latest likes",
                        tracks = likedTracks.take(30)
                    )
                )
            }
            if (downloadedTracks.isNotEmpty()) {
                add(
                    SmartPlaylist(
                        id = ID_OFFLINE_READY,
                        title = "Offline Ready",
                        subtitle = "${downloadedTracks.size} downloaded tracks",
                        tracks = downloadedTracks
                    )
                )
            }
        }
    }
}

object DownloadEvictionPolicy {
    val STORAGE_LIMIT_OPTIONS_MB = listOf(0, 250, 500, 1024, 2048, 4096)

    fun formatLimitLabel(limitMb: Int): String = when {
        limitMb <= 0 -> "Unlimited"
        limitMb >= 1024 -> "${limitMb / 1024} GB"
        else -> "$limitMb MB"
    }

    /**
     * Returns URLs of the oldest downloads to remove so total size fits within [maxStorageMb],
     * skipping [protectedUrl] (e.g. currently playing track).
     */
    fun selectUrlsToEvict(
        downloads: List<DownloadedTrackEntity>,
        maxStorageMb: Int,
        protectedUrl: String? = null
    ): List<String> {
        if (maxStorageMb <= 0 || downloads.isEmpty()) return emptyList()
        val maxBytes = maxStorageMb.toLong() * 1024L * 1024L
        var totalBytes = downloads.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        if (totalBytes <= maxBytes) return emptyList()

        val candidates = downloads
            .filter { it.url != protectedUrl }
            .sortedBy { it.downloadedAtMs }
        val toEvict = mutableListOf<String>()
        for (entity in candidates) {
            if (totalBytes <= maxBytes) break
            toEvict.add(entity.url)
            totalBytes -= entity.fileSizeBytes.coerceAtLeast(0L)
        }
        return toEvict
    }
}

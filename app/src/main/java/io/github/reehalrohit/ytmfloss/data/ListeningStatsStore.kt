package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class TrackStat(
    val url: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long,
    val lastPlayedAtMs: Long = 0L
)

data class ArtistStat(
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long
)

enum class StatsTimeRange(val label: String, val durationMs: Long?) {
    LAST_7_DAYS("7D", 7L * 24L * 60L * 60L * 1000L),
    LAST_30_DAYS("30D", 30L * 24L * 60L * 60L * 1000L),
    ALL_TIME("All", null)
}

data class ListeningStatsSummary(
    val totalPlays: Int = 0,
    val totalListenMs: Long = 0L,
    val topTracks: List<TrackStat> = emptyList(),
    val topArtists: List<ArtistStat> = emptyList(),
    val range: StatsTimeRange = StatsTimeRange.ALL_TIME
) {
    val isEmpty: Boolean get() = totalPlays == 0
}

/**
 * Pure-Kotlin codec & aggregation logic for strictly on-device listening statistics.
 */
object ListeningStatsCodec {
    internal const val MAX_TRACKED_ITEMS = 200

    fun recordPlay(
        existing: Map<String, TrackStat>,
        track: TrackItem,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, TrackStat> {
        if (track.url.isBlank()) return existing
        val estimatedListenMs = (track.durationSeconds.coerceAtLeast(0L) * 1000L)
            .let { if (it in 1L..900_000L) it else 180_000L }
        val prev = existing[track.url]
        val updated = if (prev != null) {
            prev.copy(
                title = track.title.ifBlank { prev.title },
                artist = track.artist.ifBlank { prev.artist },
                playCount = prev.playCount + 1,
                totalListenMs = prev.totalListenMs + estimatedListenMs,
                lastPlayedAtMs = nowMs
            )
        } else {
            TrackStat(
                url = track.url,
                title = track.title,
                artist = track.artist,
                playCount = 1,
                totalListenMs = estimatedListenMs,
                lastPlayedAtMs = nowMs
            )
        }
        val next = existing.toMutableMap().apply { put(track.url, updated) }
        if (next.size > MAX_TRACKED_ITEMS) {
            val evictKey = next.values.minByOrNull { it.playCount }?.url
            if (evictKey != null && evictKey != track.url) {
                next.remove(evictKey)
            }
        }
        return next
    }

    fun summarize(
        stats: Map<String, TrackStat>,
        range: StatsTimeRange = StatsTimeRange.ALL_TIME,
        nowMs: Long = System.currentTimeMillis()
    ): ListeningStatsSummary {
        if (stats.isEmpty()) return ListeningStatsSummary(range = range)
        val cutoff = range.durationMs?.let { nowMs - it }
        val values = if (cutoff != null) {
            stats.values.filter { it.lastPlayedAtMs >= cutoff }
        } else {
            stats.values.toList()
        }
        if (values.isEmpty()) return ListeningStatsSummary(range = range)
        val totalPlays = values.sumOf { it.playCount }
        val totalListenMs = values.sumOf { it.totalListenMs }
        val topTracks = values
            .sortedWith(compareByDescending<TrackStat> { it.playCount }.thenByDescending { it.totalListenMs })
            .take(5)
        val topArtists = values
            .groupBy { it.artist.trim().ifBlank { "Unknown Artist" } }
            .map { (artist, tracks) ->
                ArtistStat(
                    artist = artist,
                    playCount = tracks.sumOf { it.playCount },
                    totalListenMs = tracks.sumOf { it.totalListenMs }
                )
            }
            .sortedWith(compareByDescending<ArtistStat> { it.playCount }.thenByDescending { it.totalListenMs })
            .take(5)
        return ListeningStatsSummary(
            totalPlays = totalPlays,
            totalListenMs = totalListenMs,
            topTracks = topTracks,
            topArtists = topArtists,
            range = range
        )
    }

    fun encode(stats: Map<String, TrackStat>): String = JSONArray().apply {
        stats.values.forEach { t ->
            put(
                JSONObject().apply {
                    put("url", t.url)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("playCount", t.playCount)
                    put("totalListenMs", t.totalListenMs)
                    put("lastPlayedAtMs", t.lastPlayedAtMs)
                }
            )
        }
    }.toString()

    fun decode(rawJson: String?): Map<String, TrackStat> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "").trim()
                    if (url.isEmpty()) continue
                    val count = obj.optInt("playCount", 0)
                    if (count <= 0) continue
                    put(
                        url,
                        TrackStat(
                            url = url,
                            title = obj.optString("title", "Unknown Title").ifBlank { "Unknown Title" },
                            artist = obj.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
                            playCount = count,
                            totalListenMs = obj.optLong("totalListenMs", 0L).coerceAtLeast(0L),
                            lastPlayedAtMs = obj.optLong("lastPlayedAtMs", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun formatDurationSummary(totalMs: Long): String {
        val totalMinutes = (totalMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L -> "${hours}h ${mins}m"
            else -> "${totalMinutes}m"
        }
    }
}

class ListeningStatsStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var rawMap: Map<String, TrackStat> = ListeningStatsCodec.decode(prefs.getString(KEY_STATS, null))

    private val _summary = MutableStateFlow(ListeningStatsCodec.summarize(rawMap))
    val summary: StateFlow<ListeningStatsSummary> = _summary.asStateFlow()

    private val _rawStats = MutableStateFlow(rawMap)
    val rawStats: StateFlow<Map<String, TrackStat>> = _rawStats.asStateFlow()

    @Synchronized
    fun recordPlay(track: TrackItem) {
        val updated = ListeningStatsCodec.recordPlay(rawMap, track)
        persist(updated)
    }

    @Synchronized
    fun importSpotifyJson(rawJson: String): SpotifyHistoryImporter.ImportResult {
        val res = SpotifyHistoryImporter.parseAndMerge(rawJson, rawMap)
        if (res.importedPlays > 0) {
            persist(res.stats)
        }
        return res
    }

    @Synchronized
    private fun persist(updated: Map<String, TrackStat>) {
        rawMap = updated
        prefs.edit { putString(KEY_STATS, ListeningStatsCodec.encode(updated)) }
        _rawStats.value = updated
        _summary.value = ListeningStatsCodec.summarize(updated)
    }

    @Synchronized
    fun clear() {
        rawMap = emptyMap()
        prefs.edit { remove(KEY_STATS) }
        _rawStats.value = emptyMap()
        _summary.value = ListeningStatsSummary()
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_stats"
        private const val KEY_STATS = "stats_v1"

        @Volatile
        private var instance: ListeningStatsStore? = null

        fun getInstance(context: Context): ListeningStatsStore =
            instance ?: synchronized(this) {
                instance ?: ListeningStatsStore(context).also { instance = it }
            }
    }
}

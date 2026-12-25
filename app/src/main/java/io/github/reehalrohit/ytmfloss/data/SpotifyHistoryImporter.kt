package io.github.reehalrohit.ytmfloss.data

import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin parser for Spotify privacy data exports (`StreamingHistory*.json` and
 * extended `Streaming_History_Audio_*.json`). Imports strictly into on-device stats.
 */
object SpotifyHistoryImporter {

    data class ImportResult(
        val stats: Map<String, TrackStat>,
        val importedPlays: Int,
        val importedTracks: Int,
        val totalMsAdded: Long
    )

    fun parseAndMerge(
        rawJson: String,
        existing: Map<String, TrackStat>
    ): ImportResult {
        val arr = runCatching { JSONArray(rawJson.trim()) }.getOrNull()
            ?: return ImportResult(existing, 0, 0, 0L)

        val merged = existing.toMutableMap()
        val seenKeys = mutableSetOf<String>()
        var playsAdded = 0
        var msAdded = 0L

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue

            val title = obj.optString("master_metadata_track_name", "")
                .ifBlank { obj.optString("trackName", "") }
                .trim()
            val artist = obj.optString("master_metadata_album_artist_name", "")
                .ifBlank { obj.optString("artistName", "") }
                .trim()
            val msPlayed = obj.optLong("ms_played", -1L)
                .takeIf { it >= 0L }
                ?: obj.optLong("msPlayed", 0L)

            // Skip empty items (e.g. podcasts or very short skips < 15s)
            if (title.isEmpty() || artist.isEmpty() || msPlayed < 15_000L) continue

            val timestampRaw = obj.optString("ts", "")
                .ifBlank { obj.optString("endTime", "") }
            val timestampMs = parseTimestampMs(timestampRaw)

            val key = "spotify:${artist.lowercase(Locale.ROOT)}|${title.lowercase(Locale.ROOT)}"
            val prev = merged[key]
            val updated = if (prev != null) {
                prev.copy(
                    playCount = prev.playCount + 1,
                    totalListenMs = prev.totalListenMs + msPlayed,
                    lastPlayedAtMs = maxOf(prev.lastPlayedAtMs, timestampMs)
                )
            } else {
                TrackStat(
                    url = key,
                    title = title,
                    artist = artist,
                    playCount = 1,
                    totalListenMs = msPlayed,
                    lastPlayedAtMs = timestampMs
                )
            }
            merged[key] = updated
            seenKeys.add(key)
            playsAdded++
            msAdded += msPlayed
        }

        // Keep map bounded cleanly by playCount
        val bounded = if (merged.size > ListeningStatsCodec.MAX_TRACKED_ITEMS) {
            merged.values
                .sortedWith(compareByDescending<TrackStat> { it.playCount }.thenByDescending { it.totalListenMs })
                .take(ListeningStatsCodec.MAX_TRACKED_ITEMS)
                .associateBy { it.url }
        } else {
            merged
        }

        return ImportResult(
            stats = bounded,
            importedPlays = playsAdded,
            importedTracks = seenKeys.size,
            totalMsAdded = msAdded
        )
    }

    private fun parseTimestampMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm"
        )
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw.trim())?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }
}

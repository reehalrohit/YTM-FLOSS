package io.github.reehalrohit.ytmfloss.data

import kotlin.math.abs

/**
 * Pure-Kotlin queue blender inspired by Prism's DJ mode.
 * Spreads songs from the same artist apart and prefers smooth duration transitions
 * between consecutive tracks so playback feels like a curated mix.
 */
object SmartQueueBuilder {

    fun blendQueue(
        tracks: List<TrackItem>,
        keepFirst: TrackItem? = null
    ): List<TrackItem> {
        if (tracks.size <= 2) return tracks

        val pool = tracks.toMutableList()
        val result = ArrayList<TrackItem>(tracks.size)

        if (keepFirst != null) {
            val idx = pool.indexOfFirst { it.url == keepFirst.url }
            if (idx >= 0) {
                result.add(pool.removeAt(idx))
            }
        }
        if (result.isEmpty()) {
            result.add(pool.removeAt(0))
        }

        while (pool.isNotEmpty()) {
            val prev = result.last()
            val prevArtist = normalizeArtist(prev.artist)
            val recentArtists = result.takeLast(3).map { normalizeArtist(it.artist) }.toSet()

            // Pick best next track: strongly prefer a different artist (ideally not in last 3)
            // and gently prefer a similar duration for smoother flow.
            val nextIdx = pool.indices.minByOrNull { i ->
                val candidate = pool[i]
                val candArtist = normalizeArtist(candidate.artist)
                val artistPenalty = when {
                    candArtist == prevArtist -> 10_000L
                    candArtist in recentArtists -> 2_000L
                    else -> 0L
                }
                val durationDiff = if (prev.durationSeconds > 0 && candidate.durationSeconds > 0) {
                    abs(prev.durationSeconds - candidate.durationSeconds).coerceAtMost(300L)
                } else {
                    60L
                }
                artistPenalty + durationDiff
            } ?: 0

            result.add(pool.removeAt(nextIdx))
        }
        return result
    }

    private fun normalizeArtist(raw: String): String =
        raw.trim().lowercase()
            .removeSuffix(" - topic")
            .substringBefore(",")
            .substringBefore("&")
            .trim()
}

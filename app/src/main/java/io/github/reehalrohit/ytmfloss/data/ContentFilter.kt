package io.github.reehalrohit.ytmfloss.data

/**
 * Pure-Kotlin explicit content detector for search results and autoplay filtering.
 * Uses conservative marker matching so clean tracks are not falsely hidden.
 */
object ContentFilter {
    private val EXPLICIT_MARKER_REGEX = Regex(
        pattern = "(?i)(?:\\[|\\(|\\b)(?:explicit|parental\\s+advisory|dirty\\s+version|explicit\\s+version)(?:\\]|\\)|\\b)"
    )

    private val AI_MARKER_REGEX = Regex(
        pattern = "(?i)(?:\\[|\\(|\\b)(?:ai\\s+generated|ai\\s+cover|ai\\s+version|made\\s+with\\s+ai|made\\s+by\\s+ai|suno\\s+ai|udio\\s+ai|ai\\s+music|ai\\s+song|generated\\s+by\\s+suno|generated\\s+by\\s+udio)(?:\\]|\\)|\\b)"
    )

    fun isLikelyExplicit(track: TrackItem): Boolean =
        EXPLICIT_MARKER_REGEX.containsMatchIn(track.title)

    fun isLikelyAiTrack(track: TrackItem): Boolean =
        AI_MARKER_REGEX.containsMatchIn(track.title) || AI_MARKER_REGEX.containsMatchIn(track.artist)

    fun filterTracks(
        tracks: List<TrackItem>,
        hideExplicit: Boolean,
        skipAiSongs: Boolean = false
    ): List<TrackItem> = tracks.filter { track ->
        (!hideExplicit || !isLikelyExplicit(track)) &&
            (!skipAiSongs || !isLikelyAiTrack(track))
    }
}

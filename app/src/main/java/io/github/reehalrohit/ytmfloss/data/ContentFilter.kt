package io.github.reehalrohit.ytmfloss.data

/**
 * Pure-Kotlin explicit content detector for search results and autoplay filtering.
 * Uses conservative marker matching so clean tracks are not falsely hidden.
 */
object ContentFilter {
    private val EXPLICIT_MARKER_REGEX = Regex(
        pattern = "(?i)(?:\\[|\\(|\\b)(?:explicit|parental\\s+advisory|dirty\\s+version|explicit\\s+version)(?:\\]|\\)|\\b)"
    )

    fun isLikelyExplicit(track: TrackItem): Boolean =
        EXPLICIT_MARKER_REGEX.containsMatchIn(track.title)

    fun filterTracks(tracks: List<TrackItem>, hideExplicit: Boolean): List<TrackItem> =
        if (!hideExplicit) tracks else tracks.filterNot(::isLikelyExplicit)
}

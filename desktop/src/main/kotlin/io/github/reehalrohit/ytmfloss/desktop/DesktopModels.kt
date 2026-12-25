package io.github.reehalrohit.ytmfloss.desktop

import java.util.Locale

data class DesktopTrack(
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val uploaderUrl: String? = null
)

data class DesktopArtist(
    val name: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val subscriberCount: Long = -1L
)

data class DesktopAlbum(
    val title: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val uploaderName: String = ""
)

data class DesktopArtistDetails(
    val name: String,
    val url: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = -1L,
    val description: String = "",
    val topTracks: List<DesktopTrack> = emptyList(),
    val albums: List<DesktopAlbum> = emptyList()
)

data class DesktopResolvedStream(
    val streamUrl: String,
    val fallbackUrls: List<String> = emptyList(),
    val contentType: String = "audio/mp4",
    val extension: String = "m4a",
    val bitrateKbps: Int = 128,
    val formatLabel: String = "M4A",
    val durationSeconds: Long = 0L
)

data class DesktopLyricLine(val timeMs: Long, val text: String)

data class DesktopLyricsResult(
    val syncedLines: List<DesktopLyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val source: String = ""
) {
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLyrics.isNullOrBlank()
}

data class DesktopPlaylist(
    val id: String,
    val name: String,
    val tracks: List<DesktopTrack> = emptyList()
)

enum class DesktopAudioQuality(val label: String, val targetBitrateKbps: Int) {
    HIGH("High (Best M4A)", Int.MAX_VALUE),
    MEDIUM("Balanced (~128 kbps)", 128),
    LOW("Data Saver (Lowest)", 0)
}

enum class DesktopRepeatMode {
    OFF, ALL, ONE;

    fun next(): DesktopRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

data class DesktopRegion(
    val code: String,
    val label: String,
    val chartQuery: String,
    val quickPicksQuery: String
) {
    companion object {
        val SUPPORTED = listOf(
            DesktopRegion("IN", "India", "Top Punjabi Hindi Trending Songs India", "Latest Bollywood and Punjabi Hit Songs"),
            DesktopRegion("US", "United States", "Top US Billboard Hit Songs Official Audio", "Trending Pop Hip Hop Songs US"),
            DesktopRegion("GB", "United Kingdom", "Top UK Singles Chart Official Audio", "Trending UK Pop Rap Songs"),
            DesktopRegion("CA", "Canada", "Top Canada Trending Songs Official Audio", "Latest Canadian Pop Hip Hop Hits"),
            DesktopRegion("AU", "Australia", "Top Australia ARIA Hit Songs Official Audio", "Trending Songs Australia"),
            DesktopRegion("JP", "Japan", "Top Japan J-Pop Hit Songs Official Audio", "Trending Japanese Songs")
        )
    }
}

data class DesktopSettings(
    val regionCode: String = "IN",
    val audioQuality: DesktopAudioQuality = DesktopAudioQuality.HIGH,
    val autoplayRelated: Boolean = true,
    val amoledTheme: Boolean = false,
    val volume: Float = 0.85f
) {
    val region: DesktopRegion
        get() = DesktopRegion.SUPPORTED.firstOrNull { it.code == regionCode } ?: DesktopRegion.SUPPORTED.first()
}

object DesktopFormat {
    fun time(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    fun count(value: Long): String = when {
        value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
        value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
        value >= 0L -> value.toString()
        else -> ""
    }
}

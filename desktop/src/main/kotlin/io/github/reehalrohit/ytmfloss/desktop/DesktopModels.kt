package io.github.reehalrohit.ytmfloss.desktop

import java.util.Locale

data class DesktopTrack(
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val uploaderUrl: String? = null,
    val isExplicit: Boolean = false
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

data class DesktopAlbumDetails(
    val name: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val tracks: List<DesktopTrack> = emptyList()
)

data class DesktopArtistDetails(
    val name: String,
    val url: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = -1L,
    val description: String = "",
    val topTracks: List<DesktopTrack> = emptyList(),
    val videos: List<DesktopTrack> = emptyList(),
    val albums: List<DesktopAlbum> = emptyList(),
    val playlists: List<DesktopAlbum> = emptyList()
)

data class DesktopTrackDetails(
    val title: String,
    val artist: String,
    val url: String,
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val likeCount: Long = -1L,
    val uploadDate: String = "",
    val description: String = "",
    val bitrateKbps: Int = 0,
    val formatLabel: String = "",
    val uploaderUrl: String? = null,
    val hasVideo: Boolean = false,
    val videoQualityLabel: String? = null
)

data class DesktopResolvedStream(
    val streamUrl: String,
    val fallbackUrls: List<String> = emptyList(),
    val contentType: String = "audio/mp4",
    val extension: String = "m4a",
    val bitrateKbps: Int = 128,
    val formatLabel: String = "M4A",
    val durationSeconds: Long = 0L,
    val details: DesktopTrackDetails? = null,
    val isLocal: Boolean = false,
    val sourceLabel: String = "Stream",
    val hasVideo: Boolean = false,
    val isVideoStream: Boolean = false,
    val videoQualityLabel: String? = null
)

data class DesktopDownloadedTrack(
    val track: DesktopTrack,
    val localPath: String,
    val fileSizeBytes: Long,
    val bitrateKbps: Int,
    val formatLabel: String,
    val downloadedAtMs: Long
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

data class DesktopTrackStat(
    val url: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long,
    val lastPlayedAtMs: Long = 0L
)

data class DesktopArtistStat(
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long
)

data class DesktopStatsSummary(
    val totalPlays: Int = 0,
    val totalListenMs: Long = 0L,
    val topTracks: List<DesktopTrackStat> = emptyList(),
    val topArtists: List<DesktopArtistStat> = emptyList()
) {
    val isEmpty: Boolean get() = totalPlays == 0
}

data class DesktopSmartPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<DesktopTrack>
)

enum class DesktopPlaylistSort(val label: String) {
    CUSTOM("Custom Order"),
    TITLE("Title (A-Z)"),
    ARTIST("Artist (A-Z)"),
    DURATION_DESC("Longest First"),
    DURATION_ASC("Shortest First")
}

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

enum class DesktopEqPreset(val label: String, val gainsDb: List<Double>) {
    FLAT("Flat", List(10) { 0.0 }),
    BASS("Bass Boost", listOf(7.0, 6.0, 4.5, 2.0, 0.0, 0.0, 0.5, 1.0, 1.5, 1.5)),
    VOCAL("Vocal", listOf(-2.0, -1.5, 0.0, 2.0, 4.0, 4.5, 3.0, 1.5, 0.0, -1.0)),
    ROCK("Rock", listOf(5.0, 4.0, 2.5, -1.0, -2.0, -0.5, 2.5, 4.0, 5.0, 5.0)),
    POP("Pop", listOf(-1.0, 1.5, 3.5, 4.0, 2.0, 0.0, 1.5, 2.5, 1.5, -0.5)),
    NIGHT("Late Night", listOf(3.0, 2.5, 1.5, 0.5, 0.0, -0.5, -2.0, -3.5, -4.5, -5.0)),
    CUSTOM("Custom", List(10) { 0.0 })
}

data class DesktopEqSettings(
    val enabled: Boolean = false,
    val preset: DesktopEqPreset = DesktopEqPreset.FLAT,
    val gainsDb: List<Double> = DesktopEqPreset.FLAT.gainsDb
)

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
            DesktopRegion("DE", "Germany", "Top Germany Charts Hit Songs Official Audio", "Trending German Pop Songs"),
            DesktopRegion("JP", "Japan", "Top Japan J-Pop Hit Songs Official Audio", "Trending Japanese Songs")
        )
    }
}

enum class DesktopThemePreset(
    val label: String,
    val bgHex: Long,
    val sidebarHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val accentHex: Long,
    val secondaryHex: Long,
    val category: String = "Dark"
) {
    OBSIDIAN("Obsidian Glass", 0xFF0B0B0F, 0xFF121218, 0xFF181820, 0xFF22222C, 0xFFFF0033, 0xFFFF6B8A, "Dark"),
    AMOLED("AMOLED Black", 0xFF000000, 0xFF050507, 0xFF0E0E12, 0xFF16161C, 0xFFFF0033, 0xFFFF6B8A, "Dark"),
    MIDNIGHT_OCEAN("Midnight Ocean", 0xFF070D18, 0xFF0B1322, 0xFF0E1A2B, 0xFF16263E, 0xFF38BDF8, 0xFF7DD3FC, "Dark"),
    EMERALD_FOREST("Emerald Forest", 0xFF07120E, 0xFF0B1A14, 0xFF0E2119, 0xFF153126, 0xFF10B981, 0xFF6EE7B7, "Dark"),
    NORD_SLATE("Nord Slate", 0xFF0D1117, 0xFF121821, 0xFF161D27, 0xFF212B3A, 0xFF88C0D0, 0xFFB4D9E4, "Dark"),
    SUNSET_AMBER("Sunset Amber", 0xFF150E08, 0xFF1C130B, 0xFF22170D, 0xFF322214, 0xFFF59E0B, 0xFFFCD34D, "Vibrant"),
    CYBER_CYAN("Cyber Cyan", 0xFF061014, 0xFF09171E, 0xFF0C1E26, 0xFF142E3A, 0xFF06B6D4, 0xFF67E8F9, "Vibrant"),
    ROYAL_GOLD("Royal Gold", 0xFF12100A, 0xFF18150D, 0xFF1E1A10, 0xFF2C2618, 0xFFEAB308, 0xFFFDE047, "Vibrant"),
    SAKURA_BLOSSOM("Sakura Blossom", 0xFF170C14, 0xFF1E0F1A, 0xFF241320, 0xFF331B2D, 0xFFFF85B3, 0xFFFFB7D5, "Soft"),
    ROSE_VELVET("Rose Velvet", 0xFF190D12, 0xFF211117, 0xFF28151C, 0xFF381F28, 0xFFF472B6, 0xFFFBCFE8, "Soft"),
    LAVENDER_DREAM("Lavender Dream", 0xFF120D1B, 0xFF181123, 0xFF1D152B, 0xFF2B1F3F, 0xFFC084FC, 0xFFE9D5FF, "Soft"),
    COTTON_CANDY("Cotton Candy", 0xFF120D1C, 0xFF181124, 0xFF1D152B, 0xFF2B2040, 0xFFFF7EC8, 0xFF67D2FF, "Vibrant"),
    SATIN_MAGENTA("Satin Magenta", 0xFF1B0917, 0xFF230D1E, 0xFF2B1125, 0xFF3E1A35, 0xFFFF5CC8, 0xFFFFA8DF, "Vibrant"),
    PLUM_ORCHID("Plum Orchid", 0xFF140B16, 0xFF1B0F1E, 0xFF221325, 0xFF311C36, 0xFFE879F9, 0xFFF9A8D4, "Soft");

    companion object {
        fun fromStored(raw: String?, fallbackAmoled: Boolean = false): DesktopThemePreset {
            val match = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            return match ?: if (fallbackAmoled) AMOLED else OBSIDIAN
        }
    }
}

enum class DesktopPlaybackMode(val label: String) {
    AUDIO("Audio"),
    VIDEO("Video");

    companion object {
        fun fromStored(raw: String?): DesktopPlaybackMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUDIO
    }
}

data class DesktopSettings(
    val regionCode: String = "IN",
    val audioQuality: DesktopAudioQuality = DesktopAudioQuality.HIGH,
    val autoplayRelated: Boolean = true,
    val dynamicColors: Boolean = true,
    val amoledTheme: Boolean = false,
    val themePreset: DesktopThemePreset = DesktopThemePreset.OBSIDIAN,
    val customAccentHex: Long = 0L,
    val sponsorBlockEnabled: Boolean = false,
    val hideExplicit: Boolean = false,
    val romanizeLyrics: Boolean = false,
    val autoDownloadLiked: Boolean = false,
    val maxDownloadStorageMb: Int = 0,
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateVersion: String = "",
    val localMusicFolder: String = "",
    val volume: Float = 0.85f,
    val eqSettings: DesktopEqSettings = DesktopEqSettings(),
    val batterySaverMode: DesktopBatterySaverMode = DesktopBatterySaverMode.AUTO,
    val ecoLowerAudioQuality: Boolean = true,
    val ecoPauseDecorations: Boolean = true,
    val playbackMode: DesktopPlaybackMode = DesktopPlaybackMode.AUDIO,
    val automixEnabled: Boolean = false,
    val crossfadeSeconds: Int = 0
) {
    val region: DesktopRegion
        get() = DesktopRegion.SUPPORTED.firstOrNull { it.code == regionCode } ?: DesktopRegion.SUPPORTED.first()

    fun effectiveThemePreset(): DesktopThemePreset =
        if (amoledTheme && themePreset == DesktopThemePreset.OBSIDIAN) DesktopThemePreset.AMOLED else themePreset
}

data class DesktopUpdateInfo(
    val version: String,
    val tagName: String,
    val releaseUrl: String,
    val notes: String,
    val windowsInstallerUrl: String? = null
)

data class DesktopCrashReport(
    val id: String,
    val timestampMs: Long,
    val threadName: String,
    val summary: String,
    val stackTrace: String
)

data class DesktopQueueSnapshot(
    val queue: List<DesktopTrack> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L
)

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

    fun bytes(value: Long): String {
        if (value < 1024L) return "$value B"
        val kb = value / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun speed(value: Float): String =
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.') + "x"

    fun durationSummary(totalMs: Long): String {
        val totalMinutes = (totalMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return if (hours > 0L) "${hours}h ${mins}m" else "${totalMinutes}m"
    }
}

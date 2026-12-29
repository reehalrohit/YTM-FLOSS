package io.github.reehalrohit.ytmfloss.data

import org.json.JSONArray
import org.json.JSONObject

data class BackupPlaylist(
    val name: String,
    val tracks: List<TrackItem>
)

data class LibraryBackup(
    val likedTracks: List<TrackItem> = emptyList(),
    val recentTracks: List<TrackItem> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val settings: AppSettings? = null
)

data class RestoreSummary(
    val likedImported: Int,
    val recentImported: Int,
    val playlistsImported: Int,
    val settingsRestored: Boolean
)

/**
 * Pure-Kotlin JSON serializer/deserializer for portable YTM Floss backups and single-playlist
 * exports. Never includes account cookies, session tokens, or local file paths.
 */
object BackupCodec {

    private const val SCHEMA_VERSION = 1
    private const val APP_ID = "YTM-FLOSS"
    private const val TYPE_BACKUP = "backup"
    private const val TYPE_PLAYLIST = "playlist"

    fun encodeFullBackup(
        likedTracks: List<TrackItem>,
        recentTracks: List<TrackItem>,
        playlists: List<BackupPlaylist>,
        settings: AppSettings,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", APP_ID)
            put("type", TYPE_BACKUP)
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMs", exportedAtMs)
            put("likedTracks", encodeTrackArray(likedTracks))
            put("recentTracks", encodeTrackArray(recentTracks))
            put(
                "playlists",
                JSONArray().apply {
                    playlists.forEach { pl ->
                        put(
                            JSONObject().apply {
                                put("name", pl.name)
                                put("tracks", encodeTrackArray(pl.tracks))
                            }
                        )
                    }
                }
            )
            put(
                "settings",
                JSONObject().apply {
                    put("regionCode", settings.regionCode)
                    put("audioQuality", settings.audioQuality.name)
                    put("mobileAudioQuality", settings.mobileAudioQuality.name)
                    put("crossfadeSeconds", settings.crossfadeSeconds.coerceIn(0, 12))
                    put("autoplayRelated", settings.autoplayRelated)
                    put("dynamicColors", settings.dynamicColors)
                    put("skipSilence", settings.skipSilence)
                    put("amoledTheme", settings.amoledTheme)
                    put("themePreset", settings.themePreset.name)
                    put("customAccentHex", settings.customAccentHex)
                    put("fontFamily", settings.fontFamily.name)
                    put("sponsorBlockEnabled", settings.sponsorBlockEnabled)
                    put("wifiOnlyDownloads", settings.wifiOnlyDownloads)
                    put("audioOffloadEnabled", settings.audioOffloadEnabled)
                    put("hideExplicit", settings.hideExplicit)
                    put("romanizeLyrics", settings.romanizeLyrics)
                    put("autoCheckUpdates", settings.autoCheckUpdates)
                    put("stopOnTaskRemoved", settings.stopOnTaskRemoved)
                    put("resumeOnBluetooth", settings.resumeOnBluetooth)
                    put("autoDownloadLiked", settings.autoDownloadLiked)
                    put("maxDownloadStorageMb", settings.maxDownloadStorageMb.coerceAtLeast(0))
                    put("skipAiSongs", settings.skipAiSongs)
                    put("playbackMode", settings.playbackMode.name)
                    put("automixEnabled", settings.automixEnabled)
                    put("lockScreenPlayerEnabled", settings.lockScreenPlayerEnabled)
                    put("downloadQuality", settings.downloadQuality.name)
                }
            )
        }
        return root.toString(2)
    }

    fun encodeSinglePlaylist(
        name: String,
        tracks: List<TrackItem>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", APP_ID)
            put("type", TYPE_PLAYLIST)
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMs", exportedAtMs)
            put("name", name)
            put("tracks", encodeTrackArray(tracks))
        }
        return root.toString(2)
    }

    /**
     * Encodes a playlist as an extended M3U file compatible with standard media players.
     */
    fun encodePlaylistM3u(name: String, tracks: List<TrackItem>): String = buildString {
        val cleanName = name.replace(Regex("[\\r\\n]+"), " ").trim().ifBlank { "Playlist" }
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:$cleanName")
        tracks.forEach { t ->
            val dur = t.durationSeconds.coerceAtLeast(-1L).let { if (it == 0L) -1L else it }
            val cleanArtist = t.artist.replace(Regex("[\\r\\n]+"), " ").trim()
            val cleanTitle = t.title.replace(Regex("[\\r\\n]+"), " ").trim()
            appendLine("#EXTINF:$dur,$cleanArtist - $cleanTitle")
            appendLine(t.url)
        }
    }

    /**
     * Formats a playlist as readable plain text suitable for sharing via chat or notes.
     */
    fun encodePlaylistText(name: String, tracks: List<TrackItem>): String = buildString {
        val cleanName = name.trim().ifBlank { "Playlist" }
        appendLine(cleanName)
        if (tracks.isEmpty()) {
            append("(Empty playlist)")
            return@buildString
        }
        appendLine()
        tracks.forEachIndexed { idx, t ->
            appendLine("${idx + 1}. ${t.title} — ${t.artist}")
            append(t.url)
            if (idx < tracks.lastIndex) appendLine()
        }
    }

    /**
     * Encodes a playlist as RFC-4180 CSV (`Title,Artist,URL,DurationSeconds,ThumbnailUrl`).
     */
    fun encodePlaylistCsv(tracks: List<TrackItem>): String = buildString {
        appendLine("Title,Artist,URL,DurationSeconds,ThumbnailUrl")
        tracks.forEach { t ->
            appendLine(
                listOf(
                    escapeCsv(t.title),
                    escapeCsv(t.artist),
                    escapeCsv(t.url),
                    t.durationSeconds.coerceAtLeast(0L).toString(),
                    escapeCsv(t.thumbnailUrl.orEmpty())
                ).joinToString(",")
            )
        }
    }

    /**
     * Parses a CSV playlist exported by [encodePlaylistCsv] (or compatible 2+ column CSV with URL).
     */
    fun decodePlaylistCsv(rawCsv: String, fallbackName: String = "Imported Playlist"): LibraryBackup {
        val lines = rawCsv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return LibraryBackup()
        val startIdx = if (lines.first().lowercase().startsWith("title,")) 1 else 0
        val tracks = buildList {
            for (i in startIdx until lines.size) {
                val cols = parseCsvRow(lines[i])
                if (cols.size < 3) continue
                val title = cols[0].trim()
                val artist = cols[1].trim()
                val url = cols[2].trim()
                if (title.isEmpty() || url.isEmpty()) continue
                val dur = cols.getOrNull(3)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val thumb = cols.getOrNull(4)?.trim()?.ifBlank { null }
                add(
                    TrackItem(
                        title = title,
                        artist = artist.ifBlank { "Unknown Artist" },
                        url = url,
                        thumbnailUrl = thumb,
                        durationSeconds = dur
                    )
                )
            }
        }
        return if (tracks.isEmpty()) LibraryBackup()
        else LibraryBackup(playlists = listOf(BackupPlaylist(name = fallbackName.ifBlank { "Imported Playlist" }, tracks = tracks)))
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun parseCsvRow(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    sb.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        out.add(sb.toString())
                        sb.clear()
                    }
                    else -> sb.append(ch)
                }
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    /**
     * Parses either a full backup JSON or a single exported playlist JSON into a [LibraryBackup].
     */
    fun decode(rawJson: String): LibraryBackup {
        val root = JSONObject(rawJson)
        val type = root.optString("type", "")
        return if (type == TYPE_PLAYLIST || (root.has("name") && root.has("tracks") && !root.has("likedTracks"))) {
            val name = root.optString("name", "").trim().ifBlank { "Imported Playlist" }
            val tracks = decodeTrackArray(root.optJSONArray("tracks"))
            LibraryBackup(playlists = listOf(BackupPlaylist(name = name, tracks = tracks)))
        } else {
            val liked = decodeTrackArray(root.optJSONArray("likedTracks"))
            val recent = decodeTrackArray(root.optJSONArray("recentTracks"))
            val plArray = root.optJSONArray("playlists")
            val playlists = buildList {
                if (plArray != null) {
                    for (i in 0 until plArray.length()) {
                        val obj = plArray.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        if (name.isEmpty()) continue
                        add(BackupPlaylist(name = name, tracks = decodeTrackArray(obj.optJSONArray("tracks"))))
                    }
                }
            }
            val settingsObj = root.optJSONObject("settings")
            val settings = settingsObj?.let { s ->
                val region = s.optString("regionCode", AppSettings.DEFAULT_REGION_CODE)
                    .takeIf { code -> AppSettings.SUPPORTED_REGIONS.any { it.code == code } }
                    ?: AppSettings.DEFAULT_REGION_CODE
                val qualityName = s.optString("audioQuality", AudioQuality.HIGH.name)
                val quality = AudioQuality.entries.firstOrNull { it.name == qualityName } ?: AudioQuality.HIGH
                val mobileQualityName = s.optString("mobileAudioQuality", AudioQuality.MEDIUM.name)
                val mobileQuality = AudioQuality.entries.firstOrNull { it.name == mobileQualityName }
                    ?: AudioQuality.MEDIUM
                AppSettings(
                    regionCode = region,
                    audioQuality = quality,
                    mobileAudioQuality = mobileQuality,
                    crossfadeSeconds = s.optInt("crossfadeSeconds", 0).coerceIn(0, 12),
                    autoplayRelated = s.optBoolean("autoplayRelated", true),
                    dynamicColors = s.optBoolean("dynamicColors", true),
                    skipSilence = s.optBoolean("skipSilence", false),
                    amoledTheme = s.optBoolean("amoledTheme", false),
                    themePreset = AppThemePreset.fromStored(
                        raw = s.optString("themePreset", ""),
                        fallbackAmoled = s.optBoolean("amoledTheme", false)
                    ),
                    customAccentHex = s.optLong("customAccentHex", 0L),
                    fontFamily = AppFontFamily.fromStored(s.optString("fontFamily", "")),
                    sponsorBlockEnabled = s.optBoolean("sponsorBlockEnabled", false),
                    wifiOnlyDownloads = s.optBoolean("wifiOnlyDownloads", false),
                    audioOffloadEnabled = s.optBoolean("audioOffloadEnabled", false),
                    hideExplicit = s.optBoolean("hideExplicit", false),
                    romanizeLyrics = s.optBoolean("romanizeLyrics", false),
                    autoCheckUpdates = s.optBoolean("autoCheckUpdates", true),
                    stopOnTaskRemoved = s.optBoolean("stopOnTaskRemoved", false),
                    resumeOnBluetooth = s.optBoolean("resumeOnBluetooth", false),
                    autoDownloadLiked = s.optBoolean("autoDownloadLiked", false),
                    maxDownloadStorageMb = s.optInt("maxDownloadStorageMb", 0).coerceAtLeast(0),
                    skipAiSongs = s.optBoolean("skipAiSongs", false),
                    playbackMode = PlaybackMode.fromStored(s.optString("playbackMode", "")),
                    automixEnabled = s.optBoolean("automixEnabled", false),
                    lockScreenPlayerEnabled = s.optBoolean("lockScreenPlayerEnabled", false),
                    downloadQuality = AudioQuality.entries.firstOrNull {
                        it.name == s.optString("downloadQuality", AudioQuality.HIGH.name)
                    } ?: AudioQuality.HIGH
                )
            }
            LibraryBackup(
                likedTracks = liked,
                recentTracks = recent,
                playlists = playlists,
                settings = settings
            )
        }
    }

    fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "-")
            .trim('-')
            .take(40)
        return cleaned.ifBlank { "playlist" }
    }

    private fun encodeTrackArray(tracks: List<TrackItem>): JSONArray = JSONArray().apply {
        tracks.forEach { t ->
            put(
                JSONObject().apply {
                    put("title", t.title)
                    put("artist", t.artist)
                    put("url", t.url)
                    t.thumbnailUrl?.let { put("thumbnailUrl", it) }
                    put("durationSeconds", t.durationSeconds)
                    put("viewCount", t.viewCount)
                    t.uploaderUrl?.let { put("uploaderUrl", it) }
                }
            )
        }
    }

    private fun decodeTrackArray(array: JSONArray?): List<TrackItem> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url", "").trim()
                if (url.isEmpty()) continue
                add(
                    TrackItem(
                        title = obj.optString("title", "Unknown Title").ifBlank { "Unknown Title" },
                        artist = obj.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
                        url = url,
                        thumbnailUrl = obj.optString("thumbnailUrl", "").ifBlank { null },
                        durationSeconds = obj.optLong("durationSeconds", 0L),
                        viewCount = obj.optLong("viewCount", -1L),
                        uploaderUrl = obj.optString("uploaderUrl", "").ifBlank { null }
                    )
                )
            }
        }
    }
}

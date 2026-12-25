package io.github.reehalrohit.ytmfloss.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

object DesktopContentFilter {
    private val explicitRegex = Regex("\\b(explicit|dirty version|parental advisory)\\b|\\[e]|\\(e\\)", RegexOption.IGNORE_CASE)

    fun isExplicit(track: DesktopTrack): Boolean =
        track.isExplicit || explicitRegex.containsMatchIn("${track.title} ${track.artist}")

    fun filter(tracks: List<DesktopTrack>, hideExplicit: Boolean): List<DesktopTrack> =
        if (!hideExplicit) tracks else tracks.filterNot(::isExplicit)
}

object DesktopPlaylistTools {
    fun sort(tracks: List<DesktopTrack>, order: DesktopPlaylistSort): List<DesktopTrack> = when (order) {
        DesktopPlaylistSort.CUSTOM -> tracks
        DesktopPlaylistSort.TITLE -> tracks.sortedBy { it.title.lowercase(Locale.US) }
        DesktopPlaylistSort.ARTIST -> tracks.sortedWith(
            compareBy<DesktopTrack> { it.artist.lowercase(Locale.US) }.thenBy { it.title.lowercase(Locale.US) }
        )
        DesktopPlaylistSort.DURATION_DESC -> tracks.sortedByDescending { it.durationSeconds }
        DesktopPlaylistSort.DURATION_ASC -> tracks.sortedBy { if (it.durationSeconds <= 0L) Long.MAX_VALUE else it.durationSeconds }
    }

    fun duplicateKey(track: DesktopTrack): String {
        val vid = DesktopLinks.extractVideoId(track.url)
        if (!vid.isNullOrBlank()) return "id:$vid"
        val t = track.title.trim().lowercase(Locale.US)
        val a = track.artist.trim().lowercase(Locale.US)
        return if (t.isNotEmpty()) "ta:$t|$a" else "url:${track.url.trim()}"
    }

    fun countDuplicates(tracks: List<DesktopTrack>): Int =
        (tracks.size - deduplicate(tracks).size).coerceAtLeast(0)

    fun deduplicate(tracks: List<DesktopTrack>): List<DesktopTrack> {
        val seen = mutableSetOf<String>()
        return tracks.filter { seen.add(duplicateKey(it)) }
    }

    fun moveItem(tracks: List<DesktopTrack>, from: Int, to: Int): List<DesktopTrack> {
        if (from !in tracks.indices || to !in tracks.indices || from == to) return tracks
        return tracks.toMutableList().apply {
            val item = removeAt(from)
            add(to, item)
        }
    }

    fun filterTracks(tracks: List<DesktopTrack>, query: String): List<DesktopTrack> {
        val q = query.trim()
        if (q.isEmpty()) return tracks
        return tracks.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }
}

object DesktopSmartPlaylists {
    fun build(
        stats: Map<String, DesktopTrackStat>,
        liked: List<DesktopTrack>,
        recent: List<DesktopTrack>,
        downloads: List<DesktopDownloadedTrack>,
        nowMs: Long = System.currentTimeMillis()
    ): List<DesktopSmartPlaylist> {
        val lookup = buildMap<String, DesktopTrack> {
            downloads.forEach { put(it.track.url, it.track) }
            recent.forEach { put(it.url, it) }
            liked.forEach { put(it.url, it) }
        }
        val recentTop = recent.take(15).map { it.url }.toSet()
        val weekMs = 7L * 24 * 60 * 60 * 1000L

        val mostPlayed = stats.values
            .sortedWith(compareByDescending<DesktopTrackStat> { it.playCount }.thenByDescending { it.totalListenMs })
            .take(30)
            .map { s -> lookup[s.url] ?: DesktopTrack(s.title, s.artist, s.url) }

        val forgotten = stats.values
            .filter { s -> ((s.lastPlayedAtMs > 0L && nowMs - s.lastPlayedAtMs >= weekMs) || (s.lastPlayedAtMs == 0L && s.url !in recentTop)) }
            .sortedWith(compareByDescending<DesktopTrackStat> { it.playCount }.thenBy { s -> s.lastPlayedAtMs })
            .take(25)
            .map { s -> lookup[s.url] ?: DesktopTrack(s.title, s.artist, s.url) }

        return buildList {
            if (mostPlayed.isNotEmpty()) add(DesktopSmartPlaylist("smart_most", "Most Played", "${mostPlayed.size} tracks by play count", mostPlayed))
            if (forgotten.isNotEmpty()) add(DesktopSmartPlaylist("smart_forgotten", "Forgotten Favorites", "${forgotten.size} tracks to rediscover", forgotten))
            if (liked.isNotEmpty()) add(DesktopSmartPlaylist("smart_liked", "Recently Liked", "${liked.take(30).size} latest likes", liked.take(30)))
            if (downloads.isNotEmpty()) add(DesktopSmartPlaylist("smart_offline", "Offline Ready", "${downloads.size} downloaded tracks", downloads.map { it.track }))
        }
    }
}

object DesktopStatsMath {
    fun recordPlay(map: Map<String, DesktopTrackStat>, track: DesktopTrack, nowMs: Long = System.currentTimeMillis()): Map<String, DesktopTrackStat> {
        if (track.url.isBlank()) return map
        val estMs = (track.durationSeconds * 1000L).let { if (it in 1L..900_000L) it else 180_000L }
        val prev = map[track.url]
        val next = prev?.copy(
            title = track.title.ifBlank { prev.title },
            artist = track.artist.ifBlank { prev.artist },
            playCount = prev.playCount + 1,
            totalListenMs = prev.totalListenMs + estMs,
            lastPlayedAtMs = nowMs
        ) ?: DesktopTrackStat(track.url, track.title, track.artist, 1, estMs, nowMs)
        return map.toMutableMap().apply { put(track.url, next) }
    }

    fun summarize(stats: Map<String, DesktopTrackStat>): DesktopStatsSummary {
        if (stats.isEmpty()) return DesktopStatsSummary()
        val vals = stats.values
        val topTracks = vals.sortedWith(compareByDescending<DesktopTrackStat> { it.playCount }.thenByDescending { it.totalListenMs }).take(5)
        val topArtists = vals.groupBy { it.artist.trim().ifBlank { "Unknown Artist" } }
            .map { (artist, list) -> DesktopArtistStat(artist, list.sumOf { it.playCount }, list.sumOf { it.totalListenMs }) }
            .sortedWith(compareByDescending<DesktopArtistStat> { it.playCount }.thenByDescending { it.totalListenMs })
            .take(5)
        return DesktopStatsSummary(vals.sumOf { it.playCount }, vals.sumOf { it.totalListenMs }, topTracks, topArtists)
    }
}

object DesktopBackupCodec {
    fun exportFullJson(data: DesktopLibraryData): String = JSONObject().apply {
        put("app", "YTM-FLOSS")
        put("type", "backup")
        put("schemaVersion", 1)
        put("exportedAtMs", System.currentTimeMillis())
        put("likedTracks", encodeTracks(data.likedTracks))
        put("recentTracks", encodeTracks(data.recentTracks))
        put("playlists", JSONArray().apply {
            data.playlists.forEach { pl ->
                put(JSONObject().apply {
                    put("name", pl.name)
                    put("tracks", encodeTracks(pl.tracks))
                })
            }
        })
        put("settings", JSONObject().apply {
            put("regionCode", data.settings.regionCode)
            put("audioQuality", data.settings.audioQuality.name)
            put("autoplayRelated", data.settings.autoplayRelated)
            put("dynamicColors", data.settings.dynamicColors)
            put("amoledTheme", data.settings.amoledTheme)
            put("sponsorBlockEnabled", data.settings.sponsorBlockEnabled)
            put("hideExplicit", data.settings.hideExplicit)
            put("romanizeLyrics", data.settings.romanizeLyrics)
            put("autoDownloadLiked", data.settings.autoDownloadLiked)
            put("maxDownloadStorageMb", data.settings.maxDownloadStorageMb)
            put("autoCheckUpdates", data.settings.autoCheckUpdates)
        })
    }.toString(2)

    fun exportPlaylistM3u(name: String, tracks: List<DesktopTrack>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${name.replace(Regex("[\\r\\n]+"), " ").trim()}")
        tracks.forEach { t ->
            val dur = if (t.durationSeconds > 0L) t.durationSeconds else -1L
            appendLine("#EXTINF:$dur,${t.artist} - ${t.title}")
            appendLine(t.url)
        }
    }

    fun exportPlaylistText(name: String, tracks: List<DesktopTrack>): String = buildString {
        appendLine(name)
        tracks.forEachIndexed { idx, t ->
            appendLine("${idx + 1}. ${t.title} — ${t.artist} (${t.url})")
        }
    }

    /**
     * Parses Android YTM Floss JSON backups, single-playlist JSON, M3U/M3U8, or CSV playlists.
     */
    fun parseImport(raw: String, fallbackName: String = "Imported Playlist"): Pair<List<DesktopTrack>, List<DesktopPlaylist>> {
        val trimmed = raw.trim().removePrefix("\uFEFF")
        if (trimmed.startsWith("{")) {
            val root = JSONObject(trimmed)
            val liked = decodeTracks(root.optJSONArray("likedTracks"))
            val playlists = buildList {
                if (root.has("playlists")) {
                    val arr = root.optJSONArray("playlists")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val name = obj.optString("name", "").trim()
                            if (name.isNotEmpty()) add(DesktopPlaylist(UUID.randomUUID().toString(), name, decodeTracks(obj.optJSONArray("tracks"))))
                        }
                    }
                } else if (root.has("tracks")) {
                    val name = root.optString("name", fallbackName).ifBlank { fallbackName }
                    add(DesktopPlaylist(UUID.randomUUID().toString(), name, decodeTracks(root.optJSONArray("tracks"))))
                }
            }
            return liked to playlists
        }
        if (trimmed.startsWith("#EXTM3U", ignoreCase = true) || trimmed.contains("#EXTINF:")) {
            var pendingTitle = ""
            var pendingArtist = ""
            var pendingDur = 0L
            val tracks = mutableListOf<DesktopTrack>()
            trimmed.lineSequence().forEach { line ->
                val l = line.trim()
                when {
                    l.startsWith("#EXTINF:") -> {
                        val meta = l.substringAfter(":")
                        pendingDur = meta.substringBefore(",").toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val label = meta.substringAfter(",", "").trim()
                        if (" - " in label) {
                            pendingArtist = label.substringBefore(" - ").trim()
                            pendingTitle = label.substringAfter(" - ").trim()
                        } else {
                            pendingTitle = label
                            pendingArtist = ""
                        }
                    }
                    l.isNotEmpty() && !l.startsWith("#") -> {
                        tracks.add(DesktopTrack(pendingTitle.ifBlank { l }, pendingArtist.ifBlank { "Unknown Artist" }, l, durationSeconds = pendingDur))
                        pendingTitle = ""; pendingArtist = ""; pendingDur = 0L
                    }
                }
            }
            return emptyList<DesktopTrack>() to listOf(DesktopPlaylist(UUID.randomUUID().toString(), fallbackName, tracks))
        }
        // Simple RFC-4180 CSV parser (expects title,artist[,url])
        val csvTracks = trimmed.lineSequence().dropWhile { it.isBlank() }.toList()
        if (csvTracks.isNotEmpty()) {
            val start = if (csvTracks.first().contains("title", ignoreCase = true) || csvTracks.first().contains("track", ignoreCase = true)) 1 else 0
            val tracks = csvTracks.drop(start).mapNotNull { line ->
                val cols = parseCsvLine(line)
                if (cols.isEmpty() || cols[0].isBlank()) return@mapNotNull null
                val title = cols[0].trim()
                val artist = cols.getOrNull(1)?.trim().orEmpty().ifBlank { "Unknown Artist" }
                val url = cols.getOrNull(2)?.trim().orEmpty()
                DesktopTrack(title, artist, url)
            }.filter { it.url.isNotBlank() }
            if (tracks.isNotEmpty()) {
                return emptyList<DesktopTrack>() to listOf(DesktopPlaylist(UUID.randomUUID().toString(), fallbackName, tracks))
            }
        }
        return emptyList<DesktopTrack>() to emptyList()
    }

    fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && line.getOrNull(i + 1) == '"' -> { cur.append('"'); i++ }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> { out.add(cur.toString()); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    private fun encodeTracks(tracks: List<DesktopTrack>): JSONArray = JSONArray().apply {
        tracks.forEach { t ->
            put(JSONObject().apply {
                put("title", t.title)
                put("artist", t.artist)
                put("url", t.url)
                t.thumbnailUrl?.let { put("thumbnailUrl", it) }
                put("durationSeconds", t.durationSeconds)
                put("viewCount", t.viewCount)
                t.uploaderUrl?.let { put("uploaderUrl", it) }
            })
        }
    }

    private fun decodeTracks(arr: JSONArray?): List<DesktopTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "").trim()
                if (url.isEmpty()) continue
                add(DesktopTrack(
                    title = o.optString("title", "Unknown Title").ifBlank { "Unknown Title" },
                    artist = o.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
                    url = url,
                    thumbnailUrl = o.optString("thumbnailUrl", "").ifBlank { null },
                    durationSeconds = o.optLong("durationSeconds", 0L),
                    viewCount = o.optLong("viewCount", -1L),
                    uploaderUrl = o.optString("uploaderUrl", "").ifBlank { null }
                ))
            }
        }
    }
}

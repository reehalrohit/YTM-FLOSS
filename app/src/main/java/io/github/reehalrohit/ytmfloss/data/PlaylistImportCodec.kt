package io.github.reehalrohit.ytmfloss.data

data class ImportedPlaylistEntry(
    val title: String,
    val artist: String,
    val durationSeconds: Long = 0L,
    val directUrl: String? = null
)

data class ParsedPlaylistImport(
    val name: String,
    val entries: List<ImportedPlaylistEntry>
)

/**
 * Pure-Kotlin parser for `.m3u` / `.m3u8` and Spotify/Exportify `.csv` playlist imports.
 */
object PlaylistImportCodec {
    const val MAX_IMPORT_ENTRIES = 100

    fun detectAndParse(rawText: String, fallbackName: String = "Imported Playlist"): ParsedPlaylistImport? {
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) return null
        val firstLine = trimmed.lineSequence().firstOrNull()?.trim().orEmpty()
        return when {
            firstLine.startsWith("#EXTM3U", ignoreCase = true) ||
                firstLine.startsWith("#EXTINF", ignoreCase = true) ->
                parseM3u(trimmed, fallbackName)
            firstLine.contains(",") &&
                (firstLine.contains("Track Name", ignoreCase = true) ||
                    firstLine.contains("Artist", ignoreCase = true) ||
                    firstLine.contains("title", ignoreCase = true)) ->
                parseCsv(trimmed, fallbackName)
            else -> null
        }
    }

    fun parseM3u(rawText: String, fallbackName: String = "Imported M3U"): ParsedPlaylistImport {
        var name = fallbackName.trim().ifBlank { "Imported M3U" }
        val entries = mutableListOf<ImportedPlaylistEntry>()
        var pendingArtist = ""
        var pendingTitle = ""
        var pendingDuration = 0L

        rawText.lineSequence().forEach { rawLine ->
            if (entries.size >= MAX_IMPORT_ENTRIES) return@forEach
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val plName = line.substringAfter(":").trim()
                    if (plName.isNotEmpty()) name = plName
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substringAfter(":")
                    val durRaw = body.substringBefore(",").trim().toLongOrNull() ?: 0L
                    pendingDuration = durRaw.coerceAtLeast(0L)
                    val label = body.substringAfter(",", "").trim()
                    if (label.contains(" - ")) {
                        pendingArtist = label.substringBefore(" - ").trim()
                        pendingTitle = label.substringAfter(" - ").trim()
                    } else {
                        pendingArtist = ""
                        pendingTitle = label
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val isYtUrl = line.contains("youtube.com", ignoreCase = true) ||
                        line.contains("youtu.be", ignoreCase = true)
                    val title = pendingTitle.ifBlank {
                        line.substringAfterLast('/').substringBeforeLast('.').ifBlank { line }
                    }
                    entries.add(
                        ImportedPlaylistEntry(
                            title = title,
                            artist = pendingArtist.ifBlank { "Unknown Artist" },
                            durationSeconds = pendingDuration,
                            directUrl = if (isYtUrl) line else null
                        )
                    )
                    pendingArtist = ""
                    pendingTitle = ""
                    pendingDuration = 0L
                }
            }
        }
        return ParsedPlaylistImport(name = name, entries = entries)
    }

    fun parseCsv(rawText: String, fallbackName: String = "Imported CSV"): ParsedPlaylistImport {
        val lines = rawText.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return ParsedPlaylistImport(fallbackName, emptyList())
        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val titleIdx = headers.indexOfFirst { it == "track name" || it == "title" || it == "song" || it == "name" }
        val artistIdx = headers.indexOfFirst { it.contains("artist") }
        val durMsIdx = headers.indexOfFirst { it.contains("duration (ms)") || it == "duration_ms" }
        val durSecIdx = headers.indexOfFirst { it == "duration" || it == "duration_sec" }
        val urlIdx = headers.indexOfFirst { it == "url" || it == "youtube url" || it == "link" }

        if (titleIdx < 0) return ParsedPlaylistImport(fallbackName, emptyList())
        val entries = buildList {
            for (rowIdx in 1 until lines.size) {
                if (size >= MAX_IMPORT_ENTRIES) break
                val cols = splitCsvLine(lines[rowIdx])
                val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
                if (title.isEmpty()) continue
                val artist = if (artistIdx >= 0) cols.getOrNull(artistIdx)?.trim().orEmpty() else ""
                val durSec = when {
                    durMsIdx >= 0 -> (cols.getOrNull(durMsIdx)?.trim()?.toLongOrNull() ?: 0L) / 1000L
                    durSecIdx >= 0 -> cols.getOrNull(durSecIdx)?.trim()?.toLongOrNull() ?: 0L
                    else -> 0L
                }.coerceAtLeast(0L)
                val url = if (urlIdx >= 0) {
                    cols.getOrNull(urlIdx)?.trim()?.takeIf {
                        it.contains("youtube.com", ignoreCase = true) || it.contains("youtu.be", ignoreCase = true)
                    }
                } else null
                add(
                    ImportedPlaylistEntry(
                        title = title,
                        artist = artist.replace(";", ", ").ifBlank { "Unknown Artist" },
                        durationSeconds = durSec,
                        directUrl = url
                    )
                )
            }
        }
        return ParsedPlaylistImport(name = fallbackName.trim().ifBlank { "Imported CSV" }, entries = entries)
    }

    internal fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }
}

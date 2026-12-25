package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Pure-Kotlin LRCLIB synced lyrics client with Lyrics.ovh fallback and binary-search active line lookup.
 */
object DesktopLyricsRepo {
    private val timestampRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    suspend fun fetchLyrics(title: String, artist: String): DesktopLyricsResult = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist)
        if (cleanTitle.isBlank()) return@withContext DesktopLyricsResult()

        fetchFromLrcLib(cleanTitle, cleanArtist)?.let { return@withContext it }
        fetchFromLyricsOvh(cleanTitle, cleanArtist)?.let { return@withContext it }
        DesktopLyricsResult()
    }

    private fun fetchFromLrcLib(title: String, artist: String): DesktopLyricsResult? = runCatching {
        val q = URLEncoder.encode("$artist $title".trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", "YTM-Floss-Desktop/1.7.0")
            .build()
        DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string() ?: return@use null
            val arr = JSONArray(body)
            if (arr.length() == 0) return@use null
            val best = (0 until arr.length())
                .mapNotNull { arr.optJSONObject(it) }
                .firstOrNull { !it.optString("syncedLyrics", "").isNullOrBlank() }
                ?: arr.optJSONObject(0)
                ?: return@use null
            val syncedRaw = best.optString("syncedLyrics", "").takeIf { it.isNotBlank() }
            val plainRaw = best.optString("plainLyrics", "").takeIf { it.isNotBlank() }
            val synced = if (syncedRaw != null) parseLrc(syncedRaw) else emptyList()
            if (synced.isEmpty() && plainRaw.isNullOrBlank()) null
            else DesktopLyricsResult(syncedLines = synced, plainLyrics = plainRaw, source = "LRCLIB")
        }
    }.getOrNull()

    private fun fetchFromLyricsOvh(title: String, artist: String): DesktopLyricsResult? = runCatching {
        if (artist.isBlank()) return@runCatching null
        val encArtist = URLEncoder.encode(artist, "UTF-8").replace("+", "%20")
        val encTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val req = Request.Builder()
            .url("https://api.lyrics.ovh/v1/$encArtist/$encTitle")
            .header("User-Agent", "YTM-Floss-Desktop/1.7.0")
            .build()
        DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val obj = JSONObject(resp.body?.string() ?: return@use null)
            val lyrics = obj.optString("lyrics", "").trim().takeIf { it.isNotEmpty() } ?: return@use null
            DesktopLyricsResult(plainLyrics = lyrics, source = "Lyrics.ovh")
        }
    }.getOrNull()

    fun parseLrc(raw: String): List<DesktopLyricLine> {
        val result = mutableListOf<DesktopLyricLine>()
        raw.lineSequence().forEach { line ->
            val matches = timestampRegex.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = line.replace(timestampRegex, "").trim()
            if (text.isEmpty()) return@forEach
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
                }
                result.add(DesktopLyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun findActiveIndex(lines: List<DesktopLyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var ans = -1
        val target = positionMs + 250L
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= target) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ans
    }

    private fun cleanQuery(raw: String): String =
        raw.replace(Regex("\\((Official|Lyric|Video|Audio|HD|4K|Remix)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[(Official|Lyric|Video|Audio|HD|4K)[^]]*]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}

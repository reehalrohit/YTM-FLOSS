package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64

/**
 * Multi-source desktop lyrics repository: LRCLIB -> SimpMusic -> KuGou -> Lyrics.ovh,
 * plus pure-Kotlin LRC parsing, timing offset formatting, and binary-search active line lookup.
 */
object DesktopLyricsRepo {
    private val timestampRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    suspend fun fetchLyrics(title: String, artist: String): DesktopLyricsResult = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist)
        if (cleanTitle.isBlank()) return@withContext DesktopLyricsResult()

        fetchFromLrcLib(cleanTitle, cleanArtist)?.let { return@withContext it }
        fetchFromSimpMusic(cleanTitle, cleanArtist)?.let { return@withContext it }
        fetchFromKuGou(cleanTitle, cleanArtist)?.let { return@withContext it }
        fetchFromLyricsOvh(cleanTitle, cleanArtist)?.let { return@withContext it }
        DesktopLyricsResult()
    }

    private fun fetchFromLrcLib(title: String, artist: String): DesktopLyricsResult? = runCatching {
        val q = URLEncoder.encode("$artist $title".trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", "YTM-Floss-Desktop/1.9.15")
            .build()
        DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = JSONArray(resp.body?.string() ?: return@use null)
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

    private fun fetchFromSimpMusic(title: String, artist: String): DesktopLyricsResult? = runCatching {
        val q = URLEncoder.encode("$artist $title".trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://api-lyrics.simpmusic.org/v1/search?q=$q")
            .header("User-Agent", "YTM-Floss-Desktop/1.9.15")
            .build()
        DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string() ?: return@use null
            val root = if (body.trimStart().startsWith("[")) JSONArray(body) else JSONObject(body).optJSONArray("data")
            val obj = root?.optJSONObject(0) ?: return@use null
            val syncedRaw = obj.optString("syncedLyrics", "").ifBlank { obj.optString("lrc", "") }.takeIf { it.isNotBlank() }
            val plainRaw = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() }
            val synced = if (syncedRaw != null) parseLrc(syncedRaw) else emptyList()
            if (synced.isEmpty() && plainRaw.isNullOrBlank()) null
            else DesktopLyricsResult(syncedLines = synced, plainLyrics = plainRaw, source = "SimpMusic")
        }
    }.getOrNull()

    private fun fetchFromKuGou(title: String, artist: String): DesktopLyricsResult? = runCatching {
        val q = URLEncoder.encode("$artist - $title".trim(), "UTF-8")
        val searchReq = Request.Builder()
            .url("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=$q")
            .header("User-Agent", "YTM-Floss-Desktop/1.9.15")
            .build()
        val candidate = DesktopHttpClient.sharedClient.newCall(searchReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = JSONObject(resp.body?.string() ?: return@use null).optJSONArray("candidates")
            val first = arr?.optJSONObject(0) ?: return@use null
            val id = first.optString("id", "")
            val key = first.optString("accesskey", "")
            if (id.isBlank() || key.isBlank()) null else id to key
        } ?: return@runCatching null

        val dlReq = Request.Builder()
            .url("https://lyrics.kugou.com/download?ver=1&client=pc&id=${candidate.first}&accesskey=${candidate.second}&fmt=lrc&charset=utf8")
            .header("User-Agent", "YTM-Floss-Desktop/1.9.15")
            .build()
        DesktopHttpClient.sharedClient.newCall(dlReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val contentB64 = JSONObject(resp.body?.string() ?: return@use null).optString("content", "")
            if (contentB64.isBlank()) return@use null
            val rawLrc = String(Base64.getDecoder().decode(contentB64), Charsets.UTF_8)
            val synced = parseLrc(rawLrc)
            if (synced.isEmpty()) null else DesktopLyricsResult(syncedLines = synced, source = "KuGou")
        }
    }.getOrNull()

    private fun fetchFromLyricsOvh(title: String, artist: String): DesktopLyricsResult? = runCatching {
        if (artist.isBlank()) return@runCatching null
        val encArtist = URLEncoder.encode(artist, "UTF-8").replace("+", "%20")
        val encTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val req = Request.Builder()
            .url("https://api.lyrics.ovh/v1/$encArtist/$encTitle")
            .header("User-Agent", "YTM-Floss-Desktop/1.9.15")
            .build()
        DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val lyrics = JSONObject(resp.body?.string() ?: return@use null).optString("lyrics", "").trim()
            if (lyrics.isEmpty()) null else DesktopLyricsResult(plainLyrics = lyrics, source = "Lyrics.ovh")
        }
    }.getOrNull()

    fun parseLrcOrPlain(raw: String, source: String = "Custom"): DesktopLyricsResult {
        val synced = parseLrc(raw)
        return if (synced.isNotEmpty()) DesktopLyricsResult(syncedLines = synced, source = source)
        else DesktopLyricsResult(plainLyrics = raw.trim().takeIf { it.isNotEmpty() }, source = source)
    }

    fun formatOffset(offsetMs: Long): String {
        val sec = offsetMs / 1000.0
        return when {
            offsetMs == 0L -> "0.0s"
            offsetMs > 0L -> "+%.1fs".format(java.util.Locale.US, sec)
            else -> "%.1fs".format(java.util.Locale.US, sec)
        }
    }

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

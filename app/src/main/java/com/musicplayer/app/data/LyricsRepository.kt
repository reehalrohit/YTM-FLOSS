package com.musicplayer.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null
) {
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLyrics.isNullOrBlank()
}

class LyricsRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(title: String, artist: String): LyricsResult =
        withContext(Dispatchers.IO) {
            val cleanTitle = cleanQueryText(title)
            val cleanArtist = cleanArtistText(artist)

            val exact = fetchExact(cleanTitle, cleanArtist)
            if (exact != null && !exact.isEmpty) return@withContext exact

            fetchSearch("$cleanTitle $cleanArtist")
                ?: fetchSearch(cleanTitle)
                ?: LyricsResult()
        }

    private fun fetchExact(title: String, artist: String): LyricsResult? {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        return runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                parseJsonRecord(JSONObject(body))
            }
        }.getOrNull()
    }

    private fun fetchSearch(query: String): LyricsResult? {
        if (query.isBlank()) return null
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        return runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                val array = JSONArray(body)
                var plainFallback: LyricsResult? = null
                for (i in 0 until array.length()) {
                    val parsed = parseJsonRecord(array.getJSONObject(i))
                    if (parsed.syncedLines.isNotEmpty()) return@use parsed
                    if (plainFallback == null && !parsed.isEmpty) plainFallback = parsed
                }
                plainFallback
            }
        }.getOrNull()
    }

    private fun parseJsonRecord(obj: JSONObject): LyricsResult {
        val syncedRaw = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val synced = syncedRaw?.let(::parseLrc).orEmpty()
        return LyricsResult(syncedLines = synced, plainLyrics = plainRaw)
    }

    private fun parseLrc(lrc: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { rawLine ->
            val matches = LRC_TAG_REGEX.findAll(rawLine).toList()
            if (matches.isEmpty()) return@forEach
            val text = rawLine.replace(LRC_TAG_REGEX, "").trim()
            if (text.isBlank()) return@forEach

            matches.forEach { match ->
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val millis = if (fracRaw.isNotEmpty()) {
                    fracRaw.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                } else 0L
                lines.add(LyricLine(timeMs = (min * 60 + sec) * 1000L + millis, text = text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun cleanQueryText(raw: String): String = raw
        .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
        .replace(Regex("\\|.*$"), " ")
        .replace(Regex("(?i)\\b(official|video|audio|lyrics|lyric|hd|4k|full song|feat\\.?|ft\\.?)\\b"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun cleanArtistText(raw: String): String = raw
        .replace(Regex("(?i)\\s*-\\s*topic$"), "")
        .replace(Regex("(?i)\\b(vevo|official|music)\\b"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    companion object {
        private const val USER_AGENT = "YTM-Floss/1.0 (https://github.com/reehalrohit/YTM-FLOSS)"
        private val LRC_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\]")
    }
}

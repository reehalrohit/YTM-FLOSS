package com.musicplayer.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val source: String = ""
) {
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLyrics.isNullOrBlank()
}

class LyricsRepository(
    baseClient: OkHttpClient = OkHttpDownloader.getInstance().sharedClient
) {

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(title: String, artist: String): LyricsResult =
        withContext(Dispatchers.IO) {
            val cleanTitle = cleanQueryText(title)
            val cleanArtist = cleanArtistText(artist)

            val exact = fetchExact(cleanTitle, cleanArtist)
            if (exact != null && exact.syncedLines.isNotEmpty()) return@withContext exact

            val lrclibSearch = fetchSearch("$cleanTitle $cleanArtist")
                ?: fetchSearch(cleanTitle)
            if (lrclibSearch != null && lrclibSearch.syncedLines.isNotEmpty()) {
                return@withContext lrclibSearch
            }

            // Secondary synced/plain provider inspired by BitChord's multi-provider stack
            val simp = fetchSimpMusic("$cleanTitle $cleanArtist".trim())
            if (simp != null && simp.syncedLines.isNotEmpty()) return@withContext simp

            val plainBest = exact?.takeUnless { it.isEmpty }
                ?: lrclibSearch?.takeUnless { it.isEmpty }
                ?: simp?.takeUnless { it.isEmpty }
            if (plainBest != null) return@withContext plainBest

            fetchLyricsOvh(cleanArtist, cleanTitle) ?: LyricsResult()
        }

    private suspend fun fetchExact(title: String, artist: String): LyricsResult? {
        if (title.isBlank()) return null
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        val body = executeCancellable(request) ?: return null
        return try {
            parseJsonRecord(JSONObject(body))
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchSearch(query: String): LyricsResult? {
        if (query.isBlank()) return null
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        val body = executeCancellable(request) ?: return null
        return try {
            val array = JSONArray(body)
            var plainFallback: LyricsResult? = null
            for (i in 0 until array.length()) {
                val parsed = parseJsonRecord(array.getJSONObject(i))
                if (parsed.syncedLines.isNotEmpty()) return parsed
                if (plainFallback == null && !parsed.isEmpty) plainFallback = parsed
            }
            plainFallback
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchSimpMusic(query: String): LyricsResult? {
        if (query.isBlank()) return null
        val url = "https://api-lyrics.simpmusic.org/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        val body = executeCancellable(request) ?: return null
        return try {
            parseSimpMusicResponse(body)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchLyricsOvh(artist: String, title: String): LyricsResult? {
        if (artist.isBlank() || title.isBlank()) return null
        val url = "https://api.lyrics.ovh/v1".toHttpUrl().newBuilder()
            .addPathSegment(artist.trim())
            .addPathSegment(title.trim())
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        val body = executeCancellable(request) ?: return null
        return try {
            parseLyricsOvhResponse(body)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun executeCancellable(request: Request): String? =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val body = if (res.isSuccessful) res.body?.string() else null
                        if (cont.isActive) cont.resume(body)
                    }
                }
            })
        }

    private fun parseJsonRecord(obj: JSONObject): LyricsResult {
        val syncedRaw = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val synced = syncedRaw?.let(::parseLrc).orEmpty()
        return LyricsResult(syncedLines = synced, plainLyrics = plainRaw, source = "LRCLIB")
    }

    companion object {
        private const val USER_AGENT = "YTM-Floss/1.0 (https://github.com/reehalrohit/YTM-FLOSS)"
        private val LRC_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\]")
        private val BRACKET_REGEX = Regex("\\(.*?\\)|\\[.*?\\]")
        private val PIPE_SUFFIX_REGEX = Regex("\\|.*$")
        private val NOISE_WORDS_REGEX =
            Regex("(?i)\\b(official|video|audio|lyrics|lyric|hd|4k|full song)\\b")
        private val FEAT_REGEX = Regex("(?i)\\b(?:feat|ft)\\.?(?=\\s|$)")
        private val TOPIC_SUFFIX_REGEX = Regex("(?i)\\s*-\\s*topic$")
        private val ARTIST_NOISE_REGEX = Regex("(?i)\\b(vevo|official)\\b|(?-i:VEVO)$")
        private val TRAILING_MUSIC_REGEX = Regex("(?i)\\s+music$")
        private val WHITESPACE_REGEX = Regex("\\s+")

        internal fun parseLrc(lrc: String): List<LyricLine> {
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

        internal fun cleanQueryText(raw: String): String = raw
            .replace(BRACKET_REGEX, " ")
            .replace(PIPE_SUFFIX_REGEX, " ")
            .replace(NOISE_WORDS_REGEX, " ")
            .replace(FEAT_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        internal fun cleanArtistText(raw: String): String = raw
            .replace(TOPIC_SUFFIX_REGEX, "")
            .replace(ARTIST_NOISE_REGEX, "")
            .replace(TRAILING_MUSIC_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        internal fun parseSimpMusicResponse(body: String): LyricsResult? {
            val array = runCatching { JSONArray(body) }.getOrNull() ?: return null
            var plainFallback: LyricsResult? = null
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val syncedRaw = obj.optString("syncedLyrics", "")
                    .takeIf { it.isNotBlank() && it != "null" }
                val plainRaw = obj.optString("plainLyrics", "")
                    .takeIf { it.isNotBlank() && it != "null" }
                val synced = syncedRaw?.let(::parseLrc).orEmpty()
                if (synced.isNotEmpty()) {
                    return LyricsResult(syncedLines = synced, plainLyrics = plainRaw, source = "SimpMusic")
                }
                if (plainFallback == null && !plainRaw.isNullOrBlank()) {
                    plainFallback = LyricsResult(plainLyrics = plainRaw, source = "SimpMusic")
                }
            }
            return plainFallback
        }

        internal fun parseLyricsOvhResponse(body: String): LyricsResult? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val raw = obj.optString("lyrics", "").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: return null
            return LyricsResult(plainLyrics = raw, source = "Lyrics.ovh")
        }
    }
}

package io.github.reehalrohit.ytmfloss.data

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
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(title: String, artist: String): LyricsResult =
        withContext(Dispatchers.IO) {
            val cleanTitle = cleanQueryText(title)
            val cleanArtist = cleanArtistText(artist)

            val exact = fetchExact(cleanTitle, cleanArtist)
            if (exact != null && exact.syncedLines.isNotEmpty()) return@withContext exact

            val lrclibSearch = fetchSearch("$cleanTitle $cleanArtist", title)
                ?: fetchSearch(cleanTitle, title)
            if (lrclibSearch != null && lrclibSearch.syncedLines.isNotEmpty()) {
                return@withContext lrclibSearch
            }

            // Secondary synced/plain provider inspired by BitChord's multi-provider stack
            val simp = fetchSimpMusic("$cleanTitle $cleanArtist".trim())
            if (simp != null && simp.syncedLines.isNotEmpty()) return@withContext simp

            // KuGou synced fallback inspired by Metrolist (strong Hindi/Punjabi/Asian coverage)
            val kugou = fetchKuGou("$cleanTitle $cleanArtist".trim())
            if (kugou != null && kugou.syncedLines.isNotEmpty()) return@withContext kugou

            // NetEase Cloud Music synced fallback inspired by Prism
            val netease = fetchNetEase("$cleanTitle $cleanArtist".trim())
            if (netease != null && netease.syncedLines.isNotEmpty()) return@withContext netease

            // LyricsPlus (Better Lyrics compatible) synced fallback inspired by Prism
            val lyricsPlus = fetchLyricsPlus(cleanTitle, cleanArtist)
            if (lyricsPlus != null && lyricsPlus.syncedLines.isNotEmpty()) return@withContext lyricsPlus

            val plainBest = exact?.takeUnless { it.isEmpty }
                ?: lrclibSearch?.takeUnless { it.isEmpty }
                ?: simp?.takeUnless { it.isEmpty }
                ?: kugou?.takeUnless { it.isEmpty }
                ?: netease?.takeUnless { it.isEmpty }
                ?: lyricsPlus?.takeUnless { it.isEmpty }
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

    private suspend fun fetchSearch(query: String, requestedTitle: String = query): LyricsResult? {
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
            selectBestLrclibCandidate(JSONArray(body), requestedTitle)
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

    private suspend fun fetchKuGou(query: String): LyricsResult? {
        if (query.isBlank()) return null
        val searchUrl = "https://lyrics.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "pc")
            .addQueryParameter("keyword", query.trim())
            .build()
        val searchBody = executeCancellable(
            Request.Builder().url(searchUrl).header("User-Agent", USER_AGENT).build()
        ) ?: return null
        val candidate = parseKuGouCandidate(searchBody) ?: return null
        val dlUrl = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("client", "pc")
            .addQueryParameter("id", candidate.first)
            .addQueryParameter("accesskey", candidate.second)
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("charset", "utf8")
            .build()
        val dlBody = executeCancellable(
            Request.Builder().url(dlUrl).header("User-Agent", USER_AGENT).build()
        ) ?: return null
        return try {
            parseKuGouDownloadResponse(dlBody)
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

    private suspend fun fetchNetEase(query: String): LyricsResult? {
        if (query.isBlank()) return null
        val searchUrl = "https://music.163.com/api/search/get".toHttpUrl().newBuilder()
            .addQueryParameter("s", query.trim())
            .addQueryParameter("type", "1")
            .addQueryParameter("limit", "3")
            .build()
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://music.163.com/")
            .build()
        val searchBody = executeCancellable(searchReq) ?: return null
        val songId = parseNetEaseSongId(searchBody) ?: return null

        val lyricUrl = "https://music.163.com/api/song/lyric".toHttpUrl().newBuilder()
            .addQueryParameter("id", songId.toString())
            .addQueryParameter("lv", "1")
            .addQueryParameter("tv", "1")
            .build()
        val lyricReq = Request.Builder()
            .url(lyricUrl)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://music.163.com/")
            .build()
        val lyricBody = executeCancellable(lyricReq) ?: return null
        return parseNetEaseLyricResponse(lyricBody)
    }

    private suspend fun fetchLyricsPlus(title: String, artist: String): LyricsResult? {
        if (title.isBlank()) return null
        val url = "https://lyricsplus.prjktla.workers.dev/v2/lyrics/get".toHttpUrl().newBuilder()
            .addQueryParameter("title", title)
            .addQueryParameter("artist", artist)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        val body = executeCancellable(req) ?: return null
        return parseLyricsPlusResponse(body)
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
        private val VERSION_QUALIFIERS_REGEX =
            Regex("(?i)\\b(remix|live|acoustic|slowed|reverb|sped\\s+up|instrumental|karaoke|cover|unplugged)\\b")

        private fun extractVersionQualifiers(rawTitle: String): Set<String> =
            VERSION_QUALIFIERS_REGEX.findAll(rawTitle)
                .map { it.value.lowercase().replace(WHITESPACE_REGEX, " ") }
                .toSet()

        private fun parseJsonRecord(obj: JSONObject): LyricsResult {
            val syncedRaw = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
            val plainRaw = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
            val synced = syncedRaw?.let(::parseLrc).orEmpty()
            return LyricsResult(syncedLines = synced, plainLyrics = plainRaw, source = "LRCLIB")
        }

        internal fun selectBestLrclibCandidate(array: JSONArray, requestedTitle: String): LyricsResult? {
            val wantedQualifiers = extractVersionQualifiers(requestedTitle)
            var bestSynced: LyricsResult? = null
            var bestSyncedScore = Int.MIN_VALUE
            var bestPlain: LyricsResult? = null
            var bestPlainScore = Int.MIN_VALUE

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val parsed = parseJsonRecord(obj)
                if (parsed.isEmpty) continue

                val candTitle = obj.optString("trackName", obj.optString("name", ""))
                val candQualifiers = extractVersionQualifiers(candTitle)
                val exactQualifierMatch = candQualifiers == wantedQualifiers
                val sharedQualifiers = wantedQualifiers.intersect(candQualifiers).size
                val mismatchedQualifiers = (wantedQualifiers - candQualifiers).size + (candQualifiers - wantedQualifiers).size
                val score = (if (exactQualifierMatch) 10 else 0) + (sharedQualifiers * 4) - (mismatchedQualifiers * 5)

                if (parsed.syncedLines.isNotEmpty()) {
                    if (score > bestSyncedScore) {
                        bestSyncedScore = score
                        bestSynced = parsed
                    }
                } else if (score > bestPlainScore) {
                    bestPlainScore = score
                    bestPlain = parsed
                }
            }
            return bestSynced ?: bestPlain
        }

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

        internal fun parseKuGouCandidate(body: String): Pair<String, String>? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val candidates = obj.optJSONArray("candidates") ?: return null
            val first = candidates.optJSONObject(0) ?: return null
            val id = first.optString("id", "").trim()
            val accesskey = first.optString("accesskey", "").trim()
            if (id.isEmpty() || accesskey.isEmpty()) return null
            return id to accesskey
        }

        internal fun parseKuGouDownloadResponse(body: String): LyricsResult? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val encoded = obj.optString("content", "").trim()
            if (encoded.isEmpty()) return null
            val decoded = decodeBase64Utf8(encoded) ?: return null
            val synced = parseLrc(decoded)
            return if (synced.isNotEmpty()) {
                LyricsResult(syncedLines = synced, plainLyrics = decoded, source = "KuGou")
            } else {
                decoded.trim().takeIf { it.isNotEmpty() }?.let {
                    LyricsResult(plainLyrics = it, source = "KuGou")
                }
            }
        }

        internal fun parseNetEaseSongId(body: String): Long? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val songs = obj.optJSONObject("result")?.optJSONArray("songs") ?: return null
            val first = songs.optJSONObject(0) ?: return null
            return first.optLong("id", 0L).takeIf { it > 0L }
        }

        internal fun parseNetEaseLyricResponse(body: String): LyricsResult? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val raw = obj.optJSONObject("lrc")?.optString("lyric", "")
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it != "null" }
                ?: return null
            val synced = parseLrc(raw)
            return if (synced.isNotEmpty()) {
                LyricsResult(syncedLines = synced, plainLyrics = raw, source = "NetEase")
            } else {
                LyricsResult(plainLyrics = raw, source = "NetEase")
            }
        }

        internal fun parseLyricsPlusResponse(body: String): LyricsResult? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val lyricsArr = obj.optJSONArray("lyrics") ?: return null
            val synced = mutableListOf<LyricLine>()
            val plain = mutableListOf<String>()
            for (i in 0 until lyricsArr.length()) {
                val lineObj = lyricsArr.optJSONObject(i) ?: continue
                val text = lineObj.optString("text", "").trim()
                if (text.isEmpty()) continue
                plain.add(text)
                val timeMs = lineObj.optLong("time", -1L)
                if (timeMs >= 0L) {
                    synced.add(LyricLine(timeMs = timeMs, text = text))
                }
            }
            if (plain.isEmpty()) return null
            return LyricsResult(
                syncedLines = synced.sortedBy { it.timeMs },
                plainLyrics = plain.joinToString("\n"),
                source = "LyricsPlus"
            )
        }

        /** Pure-Kotlin Base64 decoder compatible with API 24 and JVM unit tests. */
        internal fun decodeBase64Utf8(encoded: String): String? = runCatching {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val clean = encoded.filter { it == '=' || alphabet.indexOf(it) >= 0 }
            if (clean.isEmpty()) return@runCatching null
            val out = ArrayList<Byte>((clean.length * 3) / 4)
            var i = 0
            while (i + 3 < clean.length) {
                val c0 = alphabet.indexOf(clean[i])
                val c1 = alphabet.indexOf(clean[i + 1])
                if (c0 < 0 || c1 < 0) break
                val c2 = if (clean[i + 2] == '=') -1 else alphabet.indexOf(clean[i + 2])
                val c3 = if (clean[i + 3] == '=') -1 else alphabet.indexOf(clean[i + 3])
                out.add(((c0 shl 2) or (c1 shr 4)).toByte())
                if (c2 >= 0) out.add((((c1 and 0x0F) shl 4) or (c2 shr 2)).toByte())
                if (c3 >= 0) out.add((((c2 and 0x03) shl 6) or c3).toByte())
                i += 4
            }
            String(out.toByteArray(), Charsets.UTF_8)
        }.getOrNull()
    }
}

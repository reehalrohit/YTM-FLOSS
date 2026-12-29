package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Multi-source audio resolver inspired by OuterTune, Piped, Invidious, Spotube,
 * Harmony Music, RiMusic, and Audius Open Audio Protocol.
 *
 * Adds resilient federated fallbacks when YouTube Music / InnerTube fail or return HTTP 403,
 * plus direct independent open-catalog discovery & streaming via Audius.
 */
object MultiSourceResolver {

    val PIPED_INSTANCES = listOf(
        "https://api.piped.private.coffee",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de"
    )

    val INVIDIOUS_INSTANCES = listOf(
        "https://yt.chocolatemoo53.com",
        "https://invidious.nerdvpn.de",
        "https://invidious.tiekoetter.com",
        "https://inv.nadeko.net"
    )

    const val AUDIUS_API_BASE = "https://api.audius.co/v1"
    const val AUDIUS_APP_NAME = "YTMFloss"
    const val AUDIUS_SCHEME = "audius://"
    const val REMOTE_SOURCES_URL =
        "https://raw.githubusercontent.com/reehalrohit/YTM-FLOSS/main/sources/sources.json"
    private const val REMOTE_REFRESH_TTL_MS = 6L * 60L * 60L * 1000L

    @Volatile
    private var activePipedInstances: List<String> = PIPED_INSTANCES

    @Volatile
    private var activeInvidiousInstances: List<String> = INVIDIOUS_INSTANCES

    @Volatile
    private var activeAudiusApiBase: String = AUDIUS_API_BASE

    @Volatile
    private var lastRemoteRefreshMs: Long = 0L

    data class RemoteSourcesConfig(
        val pipedInstances: List<String>,
        val invidiousInstances: List<String>,
        val audiusApiBase: String?
    )

    fun currentPipedInstances(): List<String> = activePipedInstances
    fun currentInvidiousInstances(): List<String> = activeInvidiousInstances
    fun currentAudiusApiBase(): String = activeAudiusApiBase

    /**
     * Refreshes healthy Piped, Invidious, and Audius endpoints from the repository's
     * auto-updated `sources/sources.json` registry (cached for 6 hours).
     */
    fun refreshRemoteSourcesIfStale(force: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        if (!force && lastRemoteRefreshMs > 0L && (now - lastRemoteRefreshMs) < REMOTE_REFRESH_TTL_MS) {
            return false
        }
        val body = tryFetchJson(REMOTE_SOURCES_URL) ?: return false
        val parsed = parseRemoteSourcesConfig(body) ?: return false
        if (parsed.pipedInstances.isNotEmpty()) {
            activePipedInstances = parsed.pipedInstances
        }
        if (parsed.invidiousInstances.isNotEmpty()) {
            activeInvidiousInstances = parsed.invidiousInstances
        }
        if (!parsed.audiusApiBase.isNullOrBlank()) {
            activeAudiusApiBase = parsed.audiusApiBase
        }
        lastRemoteRefreshMs = now
        return true
    }

    internal fun parseRemoteSourcesConfig(jsonBody: String): RemoteSourcesConfig? = runCatching {
        val root = JSONObject(jsonBody)
        val piped = extractHttpsUrlList(root.optJSONArray("pipedInstances"))
        val invidious = extractHttpsUrlList(root.optJSONArray("invidiousInstances"))
        val audius = root.optString("audiusApiBase", "")
            .trim()
            .trimEnd('/')
            .takeIf { it.startsWith("https://", ignoreCase = true) && it.toHttpUrlOrNull() != null }
        if (piped.isEmpty() && invidious.isEmpty() && audius == null) return@runCatching null
        RemoteSourcesConfig(
            pipedInstances = piped,
            invidiousInstances = invidious,
            audiusApiBase = audius
        )
    }.getOrNull()

    private fun extractHttpsUrlList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val url = arr.optString(i, "").trim().trimEnd('/')
                if (url.startsWith("https://", ignoreCase = true) && url.toHttpUrlOrNull() != null) {
                    if (url !in this) add(url)
                }
            }
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    data class SourceStreamResult(
        val streamUrl: String,
        val sourceName: String,
        val formatLabel: String,
        val bitrateKbps: Int,
        val title: String? = null,
        val artist: String? = null,
        val thumbnailUrl: String? = null,
        val durationSeconds: Long = 0L,
        val fallbackUrls: List<AudioStreamCandidate> = emptyList()
    )

    fun isAudiusUrl(url: String): Boolean = url.startsWith(AUDIUS_SCHEME, ignoreCase = true)

    fun extractAudiusTrackId(url: String): String? =
        if (isAudiusUrl(url)) url.removePrefix(AUDIUS_SCHEME).trim().takeIf { it.isNotEmpty() } else null

    fun audiusStreamUrl(trackId: String): String =
        "$activeAudiusApiBase/tracks/$trackId/stream?app_name=$AUDIUS_APP_NAME"

    /**
     * Resolves a YouTube video ID via public federated Piped instances.
     */
    fun resolveViaPiped(
        videoId: String,
        quality: AudioQuality,
        excludeStreamUrls: Set<String> = emptySet(),
        instances: List<String> = activePipedInstances
    ): SourceStreamResult? {
        if (videoId.isBlank()) return null
        for (base in instances) {
            val url = "${base.trimEnd('/')}/streams/$videoId"
            val result = tryFetchJson(url)?.let { body ->
                parsePipedStreams(body, quality, excludeStreamUrls)
            }
            if (result != null) return result
        }
        return null
    }

    /**
     * Resolves a YouTube video ID via public federated Invidious instances.
     * Passes instanceBase & videoId so adaptive audio formats can be proxied with
     * `local=true` instead of returning IP-locked googlevideo.com URLs that HTTP 403.
     */
    fun resolveViaInvidious(
        videoId: String,
        quality: AudioQuality,
        excludeStreamUrls: Set<String> = emptySet(),
        instances: List<String> = activeInvidiousInstances
    ): SourceStreamResult? {
        if (videoId.isBlank()) return null
        for (base in instances) {
            val url = "${base.trimEnd('/')}/api/v1/videos/$videoId"
            val result = tryFetchJson(url)?.let { body ->
                parseInvidiousStreams(
                    jsonBody = body,
                    quality = quality,
                    excludeStreamUrls = excludeStreamUrls,
                    instanceBase = base,
                    videoId = videoId
                )
            }
            if (result != null) return result
        }
        return null
    }

    fun isInvidiousLocalProxyUrl(url: String): Boolean =
        url.contains("/latest_version?", ignoreCase = true) &&
            url.contains("local=true", ignoreCase = true)

    fun detectSourceTag(audioFormat: String?): String? {
        if (audioFormat.isNullOrBlank()) return null
        return when {
            audioFormat.contains("Invidious", ignoreCase = true) -> "Invidious"
            audioFormat.contains("Piped", ignoreCase = true) -> "Piped"
            audioFormat.contains("Audius", ignoreCase = true) -> "Audius"
            audioFormat.contains("Alt source", ignoreCase = true) -> "Alt source"
            else -> null
        }
    }

    /**
     * Resolves a direct Audius stream URL for an `audius://` track or searches for a matching open track.
     */
    fun resolveAudiusForTrack(track: TrackItem): SourceStreamResult? {
        val directId = extractAudiusTrackId(track.url)
        if (directId != null) {
            return SourceStreamResult(
                streamUrl = audiusStreamUrl(directId),
                sourceName = "Audius",
                formatLabel = "MP3 • Audius",
                bitrateKbps = 128,
                title = track.title,
                artist = track.artist,
                thumbnailUrl = track.thumbnailUrl,
                durationSeconds = track.durationSeconds
            )
        }
        val query = "${LyricsRepository.cleanQueryText(track.title)} ${LyricsRepository.cleanArtistText(track.artist)}".trim()
        if (query.isBlank()) return null
        val matches = searchAudiusTracks(query, limit = 5)
        val best = matches.firstOrNull { isGoodMatch(track, it) } ?: return null
        val bestId = extractAudiusTrackId(best.url) ?: return null
        return SourceStreamResult(
            streamUrl = audiusStreamUrl(bestId),
            sourceName = "Audius",
            formatLabel = "MP3 • Audius Open",
            bitrateKbps = 128,
            title = track.title,
            artist = track.artist,
            thumbnailUrl = track.thumbnailUrl ?: best.thumbnailUrl,
            durationSeconds = if (track.durationSeconds > 0L) track.durationSeconds else best.durationSeconds
        )
    }

    fun searchAudiusTracks(query: String, limit: Int = 20): List<TrackItem> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val url = "$activeAudiusApiBase/tracks/search".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("query", clean)
            ?.addQueryParameter("app_name", AUDIUS_APP_NAME)
            ?.build()
            ?.toString()
            ?: return emptyList()
        val body = tryFetchJson(url) ?: return emptyList()
        return parseAudiusTrackList(body).take(limit)
    }

    fun fetchAudiusTrending(limit: Int = 15): List<TrackItem> {
        val url = "$activeAudiusApiBase/tracks/trending".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("app_name", AUDIUS_APP_NAME)
            ?.addQueryParameter("time", "week")
            ?.build()
            ?.toString()
            ?: return emptyList()
        val body = tryFetchJson(url) ?: return emptyList()
        return parseAudiusTrackList(body).take(limit)
    }

    internal fun parsePipedStreams(
        jsonBody: String,
        quality: AudioQuality,
        excludeStreamUrls: Set<String> = emptySet()
    ): SourceStreamResult? = runCatching {
        val root = JSONObject(jsonBody)
        val audioArr = root.optJSONArray("audioStreams") ?: return@runCatching null
        val candidates = ArrayList<AudioStreamCandidate>(audioArr.length())
        for (i in 0 until audioArr.length()) {
            val obj = audioArr.optJSONObject(i) ?: continue
            val url = obj.optString("url", "").trim()
            if (url.isEmpty() || url in excludeStreamUrls) continue
            val bitrateBps = obj.optInt("bitrate", 0)
            val kbps = if (bitrateBps > 1000) bitrateBps / 1000 else bitrateBps
            val fmt = obj.optString("format", "").ifBlank {
                obj.optString("mimeType", "AUDIO").substringAfter("/").substringBefore(";")
            }.uppercase(Locale.US)
            candidates.add(AudioStreamCandidate(url = url, bitrateKbps = kbps, formatName = fmt))
        }
        val ordered = pickOrderedByQuality(candidates, quality)
        val best = ordered.firstOrNull() ?: return@runCatching null
        SourceStreamResult(
            streamUrl = best.url,
            sourceName = "Piped",
            formatLabel = "${best.formatName} • Piped",
            bitrateKbps = best.bitrateKbps,
            title = root.optString("title", "").takeIf { it.isNotBlank() },
            artist = root.optString("uploader", "").takeIf { it.isNotBlank() },
            thumbnailUrl = root.optString("thumbnailUrl", "").takeIf { it.isNotBlank() },
            durationSeconds = root.optLong("duration", 0L).coerceAtLeast(0L),
            fallbackUrls = ordered.drop(1).take(3)
        )
    }.getOrNull()

    internal fun parseInvidiousStreams(
        jsonBody: String,
        quality: AudioQuality,
        excludeStreamUrls: Set<String> = emptySet(),
        instanceBase: String? = null,
        videoId: String? = null
    ): SourceStreamResult? = runCatching {
        val root = JSONObject(jsonBody)
        val formats = root.optJSONArray("adaptiveFormats") ?: return@runCatching null
        val cleanBase = instanceBase?.trim()?.trimEnd('/')?.takeIf { it.startsWith("https://", ignoreCase = true) }
        val cleanVid = videoId?.trim()?.takeIf { it.isNotEmpty() }
        val proxyCandidates = ArrayList<AudioStreamCandidate>()
        val directCandidates = ArrayList<AudioStreamCandidate>()
        for (i in 0 until formats.length()) {
            val obj = formats.optJSONObject(i) ?: continue
            val mime = obj.optString("type", "")
            if (!mime.startsWith("audio/", ignoreCase = true)) continue
            val rawUrl = obj.optString("url", "").trim()
            val bitrateBps = obj.optInt("bitrate", 0)
            val kbps = if (bitrateBps > 1000) bitrateBps / 1000 else bitrateBps
            val fmt = mime.substringAfter("/").substringBefore(";").uppercase(Locale.US)
            val itag = obj.optString("itag", "")
                .ifBlank { InnerTubeStreamFallback.extractQueryParam(rawUrl, "itag").orEmpty() }
                .trim()
            if (cleanBase != null && cleanVid != null && itag.isNotEmpty() && itag.all { it.isDigit() }) {
                val proxyUrl = "$cleanBase/latest_version?id=$cleanVid&itag=$itag&local=true"
                if (proxyUrl !in excludeStreamUrls) {
                    proxyCandidates.add(AudioStreamCandidate(url = proxyUrl, bitrateKbps = kbps, formatName = fmt))
                }
            }
            if (rawUrl.isNotEmpty() && rawUrl !in excludeStreamUrls) {
                directCandidates.add(AudioStreamCandidate(url = rawUrl, bitrateKbps = kbps, formatName = fmt))
            }
        }
        // Prefer Invidious local proxy URLs to avoid IP-locked googlevideo HTTP 403 errors
        val orderedProxy = pickOrderedByQuality(proxyCandidates, quality)
        val orderedDirect = pickOrderedByQuality(directCandidates, quality)
        val ordered = orderedProxy + orderedDirect
        val best = ordered.firstOrNull() ?: return@runCatching null
        val thumb = root.optJSONArray("videoThumbnails")
            ?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                    .firstOrNull { it.optInt("width", 0) in 300..640 }
                    ?.optString("url", "")
                    ?.takeIf { it.isNotBlank() }
            }
        SourceStreamResult(
            streamUrl = best.url,
            sourceName = "Invidious",
            formatLabel = "${best.formatName} • Invidious",
            bitrateKbps = best.bitrateKbps,
            title = root.optString("title", "").takeIf { it.isNotBlank() },
            artist = root.optString("author", "").takeIf { it.isNotBlank() },
            thumbnailUrl = thumb,
            durationSeconds = root.optLong("lengthSeconds", 0L).coerceAtLeast(0L),
            fallbackUrls = ordered.drop(1).take(3)
        )
    }.getOrNull()

    internal fun parseAudiusTrackList(jsonBody: String): List<TrackItem> = runCatching {
        val root = JSONObject(jsonBody)
        val arr: JSONArray = root.optJSONArray("data") ?: return@runCatching emptyList()
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val title = obj.optString("title", "").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val userObj = obj.optJSONObject("user")
                val artist = userObj?.optString("name", "")?.trim().orEmpty().ifBlank { "Audius Artist" }
                val artObj = obj.optJSONObject("artwork")
                val thumb = artObj?.optString("480x480", "")?.takeIf { it.isNotBlank() }
                    ?: artObj?.optString("150x150", "")?.takeIf { it.isNotBlank() }
                add(
                    TrackItem(
                        title = title,
                        artist = artist,
                        url = "$AUDIUS_SCHEME$id",
                        thumbnailUrl = thumb,
                        durationSeconds = obj.optLong("duration", 0L).coerceAtLeast(0L),
                        viewCount = obj.optLong("play_count", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    internal fun pickOrderedByQuality(
        candidates: List<AudioStreamCandidate>,
        quality: AudioQuality
    ): List<AudioStreamCandidate> {
        if (candidates.isEmpty()) return emptyList()
        return when (quality) {
            AudioQuality.HIGH -> candidates.sortedByDescending { it.bitrateKbps }
            AudioQuality.LOW -> candidates.sortedBy { if (it.bitrateKbps > 0) it.bitrateKbps else Int.MAX_VALUE }
            AudioQuality.MEDIUM -> candidates.sortedBy { kotlin.math.abs(it.bitrateKbps - 128) }
        }
    }

    internal fun isGoodMatch(target: TrackItem, candidate: TrackItem): Boolean {
        val tTitle = normalizeForMatch(target.title)
        val cTitle = normalizeForMatch(candidate.title)
        if (tTitle.isEmpty() || cTitle.isEmpty()) return false
        val titleMatches = cTitle == tTitle || cTitle.contains(tTitle) || tTitle.contains(cTitle)
        if (!titleMatches) return false
        val tArtist = normalizeForMatch(target.artist.substringBefore(","))
        val cArtist = normalizeForMatch(candidate.artist)
        val artistOk = tArtist.isEmpty() || cArtist.contains(tArtist) || tArtist.contains(cArtist)
        val durOk = target.durationSeconds <= 0L || candidate.durationSeconds <= 0L ||
            kotlin.math.abs(target.durationSeconds - candidate.durationSeconds) <= 25L
        return artistOk && durOk
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun tryFetchJson(url: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

    fun toResolvedPlayback(track: TrackItem, res: SourceStreamResult): ResolvedPlayback = ResolvedPlayback(
        streamUrl = res.streamUrl,
        details = TrackDetails(
            title = track.title.ifBlank { res.title ?: "Unknown Title" },
            artist = track.artist.ifBlank { res.artist ?: "Unknown Artist" },
            url = track.url,
            thumbnailUrl = track.thumbnailUrl ?: res.thumbnailUrl,
            durationSeconds = if (res.durationSeconds > 0L) res.durationSeconds else track.durationSeconds,
            viewCount = track.viewCount,
            likeCount = -1L,
            uploadDate = "Unknown",
            description = "Streamed via ${res.sourceName} fallback source.",
            audioBitrateKbps = res.bitrateKbps,
            audioFormat = res.formatLabel,
            uploaderUrl = track.uploaderUrl
        ),
        relatedTracks = emptyList(),
        fallbackStreams = res.fallbackUrls
    )
}

package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.CancellationException
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.net.URLDecoder
import java.util.Locale
import kotlin.random.Random

data class StreamRequestHeaders(
    val userAgent: String,
    val origin: String? = null,
    val referer: String? = null
)

sealed interface InnerTubePlayerOutcome {
    data class StreamFound(
        val streamUrl: String,
        val title: String?,
        val artist: String?,
        val thumbnailUrl: String?,
        val durationSeconds: Long,
        val viewCount: Long,
        val bitrateKbps: Int,
        val audioFormat: String,
        val clientLabel: String,
        val userAgent: String,
        val fallbackStreams: List<AudioStreamCandidate> = emptyList(),
        val videoStreamUrl: String? = null,
        val videoQualityLabel: String? = null,
        val videoIsMuxed: Boolean = true
    ) : InnerTubePlayerOutcome

    data class Redirected(val replacementVideoId: String) : InnerTubePlayerOutcome
}

/**
 * Fallback InnerTube resolver & client-header aligner for YouTube / googlevideo.com streams.
 *
 * Addresses two real-world 2026 failure modes in NewPipeExtractor v0.27.2 (VISIONOS/WEB):
 * 1. UNPLAYABLE / redirected YouTube Music video IDs.
 * 2. HTTP 403 Forbidden caused by sending a desktop Firefox User-Agent to VISIONOS/ANDROID/IOS
 *    googlevideo.com URLs, or by missing `params=2AMB` / `cpn` playback parameters.
 */
object InnerTubeStreamFallback {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val CPN_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"

    internal const val ANDROID_USER_AGENT =
        "com.google.android.youtube/21.26.364 (Linux; U; Android 14) gzip"
    internal const val ANDROID_MUSIC_USER_AGENT =
        "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 14) gzip"
    internal const val IOS_USER_AGENT =
        "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    internal const val ANDROID_VR_USER_AGENT =
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    internal const val TV_EMBEDDED_USER_AGENT =
        "Mozilla/5.0 (PlayStation; PlayStation 4/12.00) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15"
    private const val VISIONOS_USER_AGENT_FALLBACK =
        "com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; IN)"

    internal data class ClientSpec(
        val label: String,
        val endpoint: String,
        val userAgent: String,
        val clientName: String,
        val clientVersion: String,
        val clientNameHeaderId: String,
        val params: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null
    )

    // Order prioritizes clients known to return complete, non-403 audio streams without PO tokens.
    internal val FALLBACK_CLIENTS = listOf(
        ClientSpec(
            label = "ANDROID",
            endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = ANDROID_USER_AGENT,
            clientName = "ANDROID",
            clientVersion = "21.26.364",
            clientNameHeaderId = "3",
            params = "2AMB",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34
        ),
        ClientSpec(
            label = "IOS",
            endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = IOS_USER_AGENT,
            clientName = "IOS",
            clientVersion = "20.10.4",
            clientNameHeaderId = "5",
            params = "2AMB",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82"
        ),
        ClientSpec(
            label = "ANDROID_MUSIC",
            endpoint = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = ANDROID_MUSIC_USER_AGENT,
            clientName = "ANDROID_MUSIC",
            clientVersion = "7.27.52",
            clientNameHeaderId = "21",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34
        ),
        ClientSpec(
            label = "ANDROID_VR",
            endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = ANDROID_VR_USER_AGENT,
            clientName = "ANDROID_VR",
            clientVersion = "1.65.10",
            clientNameHeaderId = "28",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L",
            androidSdkVersion = 32
        ),
        ClientSpec(
            label = "VISIONOS",
            endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = VISIONOS_USER_AGENT_FALLBACK,
            clientName = "VISIONOS",
            clientVersion = "1.04",
            clientNameHeaderId = "101",
            deviceMake = "Apple",
            deviceModel = "RealityDevice17,1",
            osName = "visionOS",
            osVersion = "26.6.0"
        )
    )

    fun resolve(
        videoId: String,
        quality: AudioQuality,
        language: String = Locale.getDefault().language.ifBlank { "en" },
        country: String = Locale.getDefault().country.ifBlank { "IN" },
        excludeStreamUrls: Set<String> = emptySet()
    ): InnerTubePlayerOutcome? {
        if (videoId.isBlank()) return null
        val client = OkHttpDownloader.getInstance().sharedClient
        var redirectId: String? = null

        for (spec in FALLBACK_CLIENTS) {
            val outcome = try {
                val payload = buildPlayerPayload(videoId, spec, language, country)
                val request = Request.Builder()
                    .url(spec.endpoint)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("User-Agent", spec.userAgent)
                    .header("X-YouTube-Client-Name", spec.clientNameHeaderId)
                    .header("X-YouTube-Client-Version", spec.clientVersion)
                    .header(
                        "Origin",
                        if (spec.endpoint.contains("music.youtube.com")) {
                            "https://music.youtube.com"
                        } else {
                            "https://www.youtube.com"
                        }
                    )
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val raw = response.body?.string() ?: return@use null
                    parsePlayerResponse(raw, videoId, quality, spec.label, spec.userAgent, excludeStreamUrls)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }

            when (outcome) {
                is InnerTubePlayerOutcome.StreamFound -> return outcome
                is InnerTubePlayerOutcome.Redirected -> {
                    if (redirectId == null) redirectId = outcome.replacementVideoId
                }
                null -> Unit
            }
        }

        return redirectId?.let { InnerTubePlayerOutcome.Redirected(it) }
    }

    /**
     * OkHttp interceptor that aligns User-Agent, Origin, and Referer on googlevideo.com
     * requests with the InnerTube client encoded in the URL's `c=` query parameter.
     */
    fun newClientHeaderInterceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        val host = request.url.host
        if (!host.endsWith("googlevideo.com", ignoreCase = true)) {
            return@Interceptor chain.proceed(request)
        }
        val headers = resolveStreamHeaders(request.url.toString())
        val builder = request.newBuilder()
            .header("User-Agent", headers.userAgent)
        if (headers.origin != null) {
            builder.header("Origin", headers.origin)
        }
        if (headers.referer != null) {
            builder.header("Referer", headers.referer)
        }
        chain.proceed(builder.build())
    }

    fun resolveStreamHeaders(streamUrl: String): StreamRequestHeaders {
        val clientId = extractQueryParam(streamUrl, "c")?.uppercase(Locale.US)
        return when (clientId) {
            "VISIONOS" -> StreamRequestHeaders(userAgent = visionOsUserAgent())
            "ANDROID" -> StreamRequestHeaders(userAgent = ANDROID_USER_AGENT)
            "ANDROID_MUSIC" -> StreamRequestHeaders(userAgent = ANDROID_MUSIC_USER_AGENT)
            "IOS" -> StreamRequestHeaders(userAgent = IOS_USER_AGENT)
            "ANDROID_VR" -> StreamRequestHeaders(userAgent = ANDROID_VR_USER_AGENT)
            "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> StreamRequestHeaders(
                userAgent = TV_EMBEDDED_USER_AGENT,
                origin = "https://www.youtube.com",
                referer = "https://www.youtube.com/"
            )
            "WEB_REMIX" -> StreamRequestHeaders(
                userAgent = OkHttpDownloader.USER_AGENT,
                origin = "https://music.youtube.com",
                referer = "https://music.youtube.com/"
            )
            "WEB", "MWEB", "WEB_EMBEDDED_PLAYER" -> StreamRequestHeaders(
                userAgent = OkHttpDownloader.USER_AGENT,
                origin = "https://www.youtube.com",
                referer = "https://www.youtube.com/"
            )
            else -> StreamRequestHeaders(userAgent = OkHttpDownloader.USER_AGENT)
        }
    }

    /**
     * Returns true when a `googlevideo.com` URL's `expire=` Unix timestamp is already past
     * or within [minRemainingSec] seconds of expiring, preventing stale-cache HTTP 403 errors.
     */
    fun isStreamUrlExpiringSoon(
        streamUrl: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        minRemainingSec: Long = 90L
    ): Boolean {
        if (!streamUrl.contains("googlevideo.com", ignoreCase = true)) return false
        val expireSec = extractQueryParam(streamUrl, "expire")?.toLongOrNull() ?: return false
        return expireSec <= nowEpochSec + minRemainingSec
    }

    /**
     * Appends a 16-char client playback nonce (`cpn`) to VISIONOS/IOS googlevideo.com URLs
     * when missing, preventing premature throttling/403 cutoffs.
     */
    fun ensureCpnParam(streamUrl: String, random: Random = Random.Default): String {
        if (!streamUrl.contains("googlevideo.com", ignoreCase = true)) return streamUrl
        val client = extractQueryParam(streamUrl, "c")?.uppercase(Locale.US)
        if (client != "VISIONOS" && client != "IOS") return streamUrl
        if (!extractQueryParam(streamUrl, "cpn").isNullOrBlank()) return streamUrl
        val cpn = buildString(16) {
            repeat(16) { append(CPN_ALPHABET[random.nextInt(CPN_ALPHABET.length)]) }
        }
        val sep = if (streamUrl.contains('?')) '&' else '?'
        return "$streamUrl${sep}cpn=$cpn"
    }

    internal fun extractQueryParam(url: String, key: String): String? {
        val queryStart = url.indexOf('?')
        if (queryStart < 0 || queryStart + 1 >= url.length) return null
        val fragmentStart = url.indexOf('#', startIndex = queryStart + 1)
        val query = if (fragmentStart >= 0) {
            url.substring(queryStart + 1, fragmentStart)
        } else {
            url.substring(queryStart + 1)
        }
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            val k = if (eq >= 0) pair.substring(0, eq) else pair
            if (k == key) {
                val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
                return runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            }
        }
        return null
    }

    private fun visionOsUserAgent(): String {
        return runCatching {
            val locale = Locale.getDefault()
            val loc = Localization(locale.language.ifBlank { "en" }, locale.country.ifBlank { "IN" })
            YoutubeParsingHelper.getVisionOsUserAgent(loc)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: VISIONOS_USER_AGENT_FALLBACK
    }

    internal fun buildPlayerPayload(
        videoId: String,
        spec: ClientSpec,
        language: String,
        country: String
    ): String {
        val clientObj = JSONObject().apply {
            put("clientName", spec.clientName)
            put("clientVersion", spec.clientVersion)
            put("hl", language)
            put("gl", country)
            spec.deviceMake?.let { put("deviceMake", it) }
            spec.deviceModel?.let { put("deviceModel", it) }
            spec.osName?.let { put("osName", it) }
            spec.osVersion?.let { put("osVersion", it) }
            spec.androidSdkVersion?.let { put("androidSdkVersion", it) }
        }
        return JSONObject().apply {
            put("context", JSONObject().put("client", clientObj))
            put("videoId", videoId)
            spec.params?.let { put("params", it) }
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()
    }

    internal fun parsePlayerResponse(
        rawJson: String,
        requestedVideoId: String,
        quality: AudioQuality,
        clientLabel: String,
        userAgent: String = ANDROID_USER_AGENT,
        excludeStreamUrls: Set<String> = emptySet()
    ): InnerTubePlayerOutcome? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val details = root.optJSONObject("videoDetails")
        val returnedId = details?.optString("videoId", "").orEmpty()
        val playabilityStatus = root.optJSONObject("playabilityStatus")?.optString("status", "").orEmpty()

        // Detect YouTube Music redirected/replacement video IDs even when original is unplayable
        if (returnedId.isNotBlank() && returnedId != requestedVideoId) {
            return InnerTubePlayerOutcome.Redirected(returnedId)
        }

        if (playabilityStatus != "OK") return null

        val adaptive = root.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats") ?: return null
        data class CandidateFormat(
            val url: String,
            val bitrateKbps: Int,
            val formatName: String
        )

        val audioFormats = mutableListOf<CandidateFormat>()
        for (i in 0 until adaptive.length()) {
            val fmt = adaptive.optJSONObject(i) ?: continue
            val mime = fmt.optString("mimeType", "")
            if (!mime.startsWith("audio/", ignoreCase = true)) continue
            val directUrl = fmt.optString("url", "")
            if (directUrl.isBlank() || directUrl in excludeStreamUrls) continue
            val avgBitrateBps = fmt.optInt("averageBitrate", fmt.optInt("bitrate", 0))
            val kbps = if (avgBitrateBps > 0) avgBitrateBps / 1000 else 0
            val formatName = when {
                mime.contains("opus", ignoreCase = true) || mime.contains("webm", ignoreCase = true) -> "OPUS"
                mime.contains("mp4", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "M4A"
                else -> "AUDIO"
            }
            audioFormats.add(CandidateFormat(ensureCpnParam(directUrl), kbps, formatName))
        }

        if (audioFormats.isEmpty()) return null

        val orderedCandidates = YtMusicRepository.orderAudioCandidates(
            candidates = audioFormats.map {
                AudioStreamCandidate(url = it.url, bitrateKbps = it.bitrateKbps, formatName = it.formatName)
            },
            quality = quality,
            excludeUrls = excludeStreamUrls
        )
        if (orderedCandidates.isEmpty()) return null
        val picked = orderedCandidates.first()
        val fallbacks = orderedCandidates.drop(1).take(3)

        // Extract playable video stream (prefer muxed MP4 formats; fall back to video-only adaptive MP4)
        val streamingData = root.optJSONObject("streamingData")
        val videoCandidates = mutableListOf<VideoStreamCandidate>()
        val muxedFormats = streamingData?.optJSONArray("formats")
        if (muxedFormats != null) {
            for (i in 0 until muxedFormats.length()) {
                val fmt = muxedFormats.optJSONObject(i) ?: continue
                val mime = fmt.optString("mimeType", "")
                if (!mime.startsWith("video/", ignoreCase = true)) continue
                val directUrl = fmt.optString("url", "")
                if (directUrl.isBlank() || directUrl in excludeStreamUrls) continue
                val height = fmt.optInt("height", 0)
                val label = fmt.optString("qualityLabel", "").ifBlank { if (height > 0) "${height}p" else "Video" }
                videoCandidates.add(
                    VideoStreamCandidate(
                        url = ensureCpnParam(directUrl),
                        heightPx = height,
                        resolutionLabel = label,
                        isMuxed = true,
                        isMp4 = mime.contains("mp4", ignoreCase = true)
                    )
                )
            }
        }
        for (i in 0 until adaptive.length()) {
            val fmt = adaptive.optJSONObject(i) ?: continue
            val mime = fmt.optString("mimeType", "")
            if (!mime.startsWith("video/", ignoreCase = true)) continue
            val directUrl = fmt.optString("url", "")
            if (directUrl.isBlank() || directUrl in excludeStreamUrls) continue
            val height = fmt.optInt("height", 0)
            val label = fmt.optString("qualityLabel", "").ifBlank { if (height > 0) "${height}p" else "Video" }
            videoCandidates.add(
                VideoStreamCandidate(
                    url = ensureCpnParam(directUrl),
                    heightPx = height,
                    resolutionLabel = label,
                    isMuxed = false,
                    isMp4 = mime.contains("mp4", ignoreCase = true)
                )
            )
        }
        val pickedVideo = YtMusicRepository.pickBestVideoStream(videoCandidates, quality)

        val thumbs = details?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        var bestThumb: String? = null
        var bestWidth = -1
        if (thumbs != null) {
            for (i in 0 until thumbs.length()) {
                val t = thumbs.optJSONObject(i) ?: continue
                val w = t.optInt("width", 0)
                val u = t.optString("url", "")
                if (u.isNotBlank() && w >= bestWidth) {
                    bestWidth = w
                    bestThumb = u
                }
            }
        }

        return InnerTubePlayerOutcome.StreamFound(
            streamUrl = picked.url,
            title = details?.optString("title", "")?.ifBlank { null },
            artist = details?.optString("author", "")?.ifBlank { null },
            thumbnailUrl = bestThumb,
            durationSeconds = details?.optString("lengthSeconds", "0")?.toLongOrNull() ?: 0L,
            viewCount = details?.optString("viewCount", "-1")?.toLongOrNull() ?: -1L,
            bitrateKbps = picked.bitrateKbps,
            audioFormat = picked.formatName,
            clientLabel = clientLabel,
            userAgent = userAgent,
            fallbackStreams = fallbacks,
            videoStreamUrl = pickedVideo?.url,
            videoQualityLabel = pickedVideo?.resolutionLabel,
            videoIsMuxed = pickedVideo?.isMuxed ?: true
        )
    }
}

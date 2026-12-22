package com.musicplayer.app.data

import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale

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
        val clientLabel: String
    ) : InnerTubePlayerOutcome

    data class Redirected(val replacementVideoId: String) : InnerTubePlayerOutcome
}

/**
 * Lightweight fallback resolver for tracks where NewPipeExtractor v0.27.1 (VISIONOS/WEB)
 * throws UNPLAYABLE / "This video is not available" — e.g. redirected YouTube Music IDs
 * or tracks restricted to mobile/VR InnerTube clients.
 */
object InnerTubeStreamFallback {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private data class ClientSpec(
        val label: String,
        val endpoint: String,
        val userAgent: String,
        val clientName: String,
        val clientVersion: String,
        val clientNameHeaderId: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null
    )

    private val FALLBACK_CLIENTS = listOf(
        ClientSpec(
            label = "ANDROID_VR",
            endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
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
            label = "ANDROID_MUSIC",
            endpoint = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = "com.google.android.apps.youtube.music/7.21.50 (Linux; U; Android 14) gzip",
            clientName = "ANDROID_MUSIC",
            clientVersion = "7.21.50",
            clientNameHeaderId = "21",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34
        ),
        ClientSpec(
            label = "IOS",
            endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            clientName = "IOS",
            clientVersion = "20.10.4",
            clientNameHeaderId = "5",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82"
        )
    )

    fun resolve(
        videoId: String,
        quality: AudioQuality,
        language: String = Locale.getDefault().language.ifBlank { "en" },
        country: String = Locale.getDefault().country.ifBlank { "IN" }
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
                    parsePlayerResponse(raw, videoId, quality, spec.label)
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

    private fun buildPlayerPayload(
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
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()
    }

    internal fun parsePlayerResponse(
        rawJson: String,
        requestedVideoId: String,
        quality: AudioQuality,
        clientLabel: String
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
            if (directUrl.isBlank()) continue // Skip ciphered formats requiring JS decryption
            val avgBitrateBps = fmt.optInt("averageBitrate", fmt.optInt("bitrate", 0))
            val kbps = if (avgBitrateBps > 0) avgBitrateBps / 1000 else 0
            val formatName = when {
                mime.contains("opus", ignoreCase = true) || mime.contains("webm", ignoreCase = true) -> "OPUS"
                mime.contains("mp4", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "M4A"
                else -> "AUDIO"
            }
            audioFormats.add(CandidateFormat(directUrl, kbps, formatName))
        }

        if (audioFormats.isEmpty()) return null

        val selectedIdx = YtMusicRepository.pickStreamIndexByQuality(
            bitrates = audioFormats.map { it.bitrateKbps },
            quality = quality
        )
        val picked = audioFormats[selectedIdx]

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
            clientLabel = clientLabel
        )
    }
}

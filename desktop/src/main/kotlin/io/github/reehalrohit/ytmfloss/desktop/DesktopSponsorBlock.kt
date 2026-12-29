package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder

data class DesktopSkipSegment(val startMs: Long, val endMs: Long)

object DesktopSponsorBlock {
    fun parseSegments(rawJson: String?): List<DesktopSkipSegment> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val seg = obj.optJSONArray("segment") ?: continue
                    if (seg.length() < 2) continue
                    val startMs = (seg.optDouble(0, 0.0) * 1000.0).toLong()
                    val endMs = (seg.optDouble(1, 0.0) * 1000.0).toLong()
                    if (endMs > startMs + 500L) {
                        add(DesktopSkipSegment(startMs, endMs))
                    }
                }
            }.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    fun activeSegmentAt(segments: List<DesktopSkipSegment>, positionMs: Long): DesktopSkipSegment? =
        segments.firstOrNull { positionMs in it.startMs until (it.endMs - 300L) }

    suspend fun fetchMusicOfftopic(videoId: String): List<DesktopSkipSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        runCatching {
            val cats = URLEncoder.encode("""["music_offtopic"]""", "UTF-8")
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$cats"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YTM-Floss-Desktop/1.9.14")
                .build()
            DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                parseSegments(resp.body?.string())
            }
        }.getOrDefault(emptyList())
    }
}

package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class SkipSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String
)

/**
 * Opt-in SponsorBlock client for skipping `music_offtopic` non-music intros, outros,
 * and talking segments on YouTube music videos.
 */
object SponsorBlockClient {

    private const val ENDPOINT = "https://sponsor.ajay.app/api/skipSegments"
    private const val MIN_SEGMENT_DURATION_MS = 500L

    private val client by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val cache = TtlLruCache<String, List<SkipSegment>>(
        maxEntries = 64,
        ttlMs = 30 * 60 * 1000L
    )

    suspend fun fetchMusicOfftopicSegments(videoId: String): List<SkipSegment> =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext emptyList()
            cache.get(videoId)?.let { return@withContext it }

            val request = Request.Builder()
                .url("$ENDPOINT?videoID=$videoId&category=music_offtopic")
                .header("Accept", "application/json")
                .build()

            val segments = try {
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> emptyList()
                        !response.isSuccessful -> return@withContext emptyList()
                        else -> parseSegments(response.body?.string().orEmpty())
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return@withContext emptyList()
            }

            cache.put(videoId, segments)
            segments
        }

    fun parseSegments(rawJson: String): List<SkipSegment> {
        if (rawJson.isBlank()) return emptyList()
        val parsed = runCatching {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val range = obj.optJSONArray("segment") ?: continue
                    if (range.length() < 2) continue
                    val startSec = range.optDouble(0, Double.NaN)
                    val endSec = range.optDouble(1, Double.NaN)
                    if (!startSec.isFinite() || !endSec.isFinite()) continue
                    val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
                    val endMs = (endSec * 1000.0).toLong()
                    if (endMs - startMs < MIN_SEGMENT_DURATION_MS) continue
                    add(
                        SkipSegment(
                            startMs = startMs,
                            endMs = endMs,
                            category = obj.optString("category", "music_offtopic")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (parsed.size <= 1) return parsed
        val sorted = parsed.sortedBy { it.startMs }
        val merged = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val prev = merged.last()
            val cur = sorted[i]
            if (cur.startMs <= prev.endMs) {
                merged[merged.lastIndex] = prev.copy(endMs = maxOf(prev.endMs, cur.endMs))
            } else {
                merged.add(cur)
            }
        }
        return merged
    }

    fun findSegmentToSkip(
        segments: List<SkipSegment>,
        positionMs: Long,
        skippedStarts: Set<Long>
    ): SkipSegment? = segments.firstOrNull { seg ->
        seg.startMs !in skippedStarts && positionMs >= seg.startMs && positionMs < seg.endMs - 250L
    }
}

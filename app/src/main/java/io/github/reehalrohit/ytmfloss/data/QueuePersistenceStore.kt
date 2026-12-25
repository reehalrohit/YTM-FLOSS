package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class PersistedQueue(
    val queue: List<TrackItem>,
    val currentIndex: Int,
    val positionMs: Long
)

/**
 * Pure-Kotlin JSON codec for persisting the active playback queue and resume position
 * across process deaths and app restarts.
 */
object QueueSnapshotCodec {

    internal const val MAX_PERSISTED_QUEUE = 50

    fun encode(queue: List<TrackItem>, currentIndex: Int, positionMs: Long): String? {
        if (queue.isEmpty()) return null
        val safeIdx = currentIndex.coerceIn(0, queue.lastIndex)
        val windowStart = when {
            queue.size <= MAX_PERSISTED_QUEUE -> 0
            else -> (safeIdx - MAX_PERSISTED_QUEUE / 2)
                .coerceIn(0, queue.size - MAX_PERSISTED_QUEUE)
        }
        val windowEnd = (windowStart + MAX_PERSISTED_QUEUE).coerceAtMost(queue.size)
        val sliced = queue.subList(windowStart, windowEnd)
        val adjustedIdx = (safeIdx - windowStart).coerceIn(0, sliced.lastIndex)

        val arr = JSONArray().apply {
            sliced.forEach { t ->
                put(
                    JSONObject().apply {
                        put("title", t.title)
                        put("artist", t.artist)
                        put("url", t.url)
                        t.thumbnailUrl?.let { put("thumbnailUrl", it) }
                        put("durationSeconds", t.durationSeconds)
                        put("viewCount", t.viewCount)
                        t.uploaderUrl?.let { put("uploaderUrl", it) }
                    }
                )
            }
        }
        return JSONObject().apply {
            put("currentIndex", adjustedIdx)
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("queue", arr)
        }.toString()
    }

    fun decode(rawJson: String?): PersistedQueue? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("queue") ?: return null
            val tracks = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "").trim()
                    if (url.isEmpty()) continue
                    add(
                        TrackItem(
                            title = obj.optString("title", "Unknown Title").ifBlank { "Unknown Title" },
                            artist = obj.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
                            url = url,
                            thumbnailUrl = obj.optString("thumbnailUrl", "").ifBlank { null },
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            viewCount = obj.optLong("viewCount", -1L),
                            uploaderUrl = obj.optString("uploaderUrl", "").ifBlank { null }
                        )
                    )
                }
            }
            if (tracks.isEmpty()) return null
            val idx = root.optInt("currentIndex", 0).coerceIn(0, tracks.lastIndex)
            val pos = root.optLong("positionMs", 0L).coerceAtLeast(0L)
            PersistedQueue(queue = tracks, currentIndex = idx, positionMs = pos)
        }.getOrNull()
    }
}

class QueuePersistenceStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(queue: List<TrackItem>, currentIndex: Int, positionMs: Long) {
        val encoded = QueueSnapshotCodec.encode(queue, currentIndex, positionMs)
        prefs.edit {
            if (encoded == null) remove(KEY_SNAPSHOT) else putString(KEY_SNAPSHOT, encoded)
        }
    }

    fun load(): PersistedQueue? = QueueSnapshotCodec.decode(prefs.getString(KEY_SNAPSHOT, null))

    companion object {
        private const val PREFS_NAME = "ytm_floss_queue"
        private const val KEY_SNAPSHOT = "snapshot_v1"

        @Volatile
        private var instance: QueuePersistenceStore? = null

        fun getInstance(context: Context): QueuePersistenceStore =
            instance ?: synchronized(this) {
                instance ?: QueuePersistenceStore(context).also { instance = it }
            }
    }
}

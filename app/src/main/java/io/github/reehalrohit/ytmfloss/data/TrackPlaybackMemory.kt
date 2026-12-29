package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject

data class TrackMemoryEntry(
    val resumePositionMs: Long = 0L,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val updatedAtMs: Long = 0L
) {
    val isDefault: Boolean
        get() = resumePositionMs <= 0L && kotlin.math.abs(speed - 1.0f) < 0.01f && kotlin.math.abs(pitch - 1.0f) < 0.01f
}

/**
 * Pure-Kotlin codec & threshold rules for remembering resume position on long mixes/albums
 * and per-track playback speed/pitch.
 */
object TrackPlaybackMemoryCodec {
    const val MIN_RESUME_DURATION_MS = 10L * 60L * 1000L // 10 minutes
    const val MIN_RESUME_POSITION_MS = 15_000L
    const val MAX_RESUME_RATIO = 0.95
    private const val MAX_ENTRIES = 120

    fun shouldSaveResume(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs < MIN_RESUME_DURATION_MS) return false
        if (positionMs < MIN_RESUME_POSITION_MS) return false
        val maxPos = (durationMs.toDouble() * MAX_RESUME_RATIO).toLong()
        return positionMs <= maxPos
    }

    fun clampSpeed(speed: Float): Float = speed.coerceIn(0.25f, 3.0f)
    fun clampPitch(pitch: Float): Float = pitch.coerceIn(0.5f, 2.0f)

    fun encode(entries: Map<String, TrackMemoryEntry>): String {
        val trimmed = entries.entries
            .filter { !it.value.isDefault }
            .sortedByDescending { it.value.updatedAtMs }
            .take(MAX_ENTRIES)
        val root = JSONObject()
        trimmed.forEach { (url, entry) ->
            root.put(
                url,
                JSONObject().apply {
                    put("pos", entry.resumePositionMs.coerceAtLeast(0L))
                    put("spd", clampSpeed(entry.speed).toDouble())
                    put("ptc", clampPitch(entry.pitch).toDouble())
                    put("ts", entry.updatedAtMs)
                }
            )
        }
        return root.toString()
    }

    fun decode(raw: String): MutableMap<String, TrackMemoryEntry> {
        val out = LinkedHashMap<String, TrackMemoryEntry>()
        if (raw.isBlank()) return out
        runCatching {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val url = keys.next()
                val obj = root.optJSONObject(url) ?: continue
                val entry = TrackMemoryEntry(
                    resumePositionMs = obj.optLong("pos", 0L).coerceAtLeast(0L),
                    speed = clampSpeed(obj.optDouble("spd", 1.0).toFloat()),
                    pitch = clampPitch(obj.optDouble("ptc", 1.0).toFloat()),
                    updatedAtMs = obj.optLong("ts", 0L)
                )
                if (!entry.isDefault) out[url] = entry
            }
        }
        return out
    }
}

class TrackPlaybackMemoryStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cache: MutableMap<String, TrackMemoryEntry> =
        TrackPlaybackMemoryCodec.decode(prefs.getString(KEY_DATA, "").orEmpty())

    fun get(trackUrl: String): TrackMemoryEntry? = synchronized(this) { cache[trackUrl] }

    fun recordResume(trackUrl: String, positionMs: Long, durationMs: Long) {
        if (trackUrl.isBlank()) return
        val shouldKeep = TrackPlaybackMemoryCodec.shouldSaveResume(positionMs, durationMs)
        synchronized(this) {
            val current = cache[trackUrl] ?: TrackMemoryEntry()
            val next = current.copy(
                resumePositionMs = if (shouldKeep) positionMs else 0L,
                updatedAtMs = System.currentTimeMillis()
            )
            if (next.isDefault) cache.remove(trackUrl) else cache[trackUrl] = next
            persist()
        }
    }

    fun saveSpeedPitch(trackUrl: String, speed: Float, pitch: Float) {
        if (trackUrl.isBlank()) return
        synchronized(this) {
            val current = cache[trackUrl] ?: TrackMemoryEntry()
            val next = current.copy(
                speed = TrackPlaybackMemoryCodec.clampSpeed(speed),
                pitch = TrackPlaybackMemoryCodec.clampPitch(pitch),
                updatedAtMs = System.currentTimeMillis()
            )
            if (next.isDefault) cache.remove(trackUrl) else cache[trackUrl] = next
            persist()
        }
    }

    private fun persist() {
        prefs.edit { putString(KEY_DATA, TrackPlaybackMemoryCodec.encode(cache)) }
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_playback_memory"
        private const val KEY_DATA = "entries_json"

        @Volatile
        private var instance: TrackPlaybackMemoryStore? = null

        fun getInstance(context: Context): TrackPlaybackMemoryStore =
            instance ?: synchronized(this) {
                instance ?: TrackPlaybackMemoryStore(context).also { instance = it }
            }
    }
}

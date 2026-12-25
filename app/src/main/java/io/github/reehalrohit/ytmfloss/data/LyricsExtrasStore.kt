package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject

/**
 * Lightweight on-device store for per-track lyrics timing offsets (ms) and user-supplied
 * custom/imported LRC or plain lyrics. Avoids Room schema migrations while capping stored entries.
 */
object LyricsExtrasCodec {
    const val MIN_OFFSET_MS = -30_000L
    const val MAX_OFFSET_MS = 30_000L
    const val MAX_ENTRIES = 300

    fun clampOffset(offsetMs: Long): Long = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)

    fun formatOffsetLabel(offsetMs: Long): String {
        if (offsetMs == 0L) return "0.0s"
        val sign = if (offsetMs > 0L) "+" else "-"
        val absTenths = kotlin.math.abs(offsetMs) / 100L
        return "$sign${absTenths / 10}.${absTenths % 10}s"
    }

    fun parseCustomLyrics(rawText: String): LyricsResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return LyricsResult()
        val synced = LyricsRepository.parseLrc(trimmed)
        return if (synced.isNotEmpty()) {
            LyricsResult(syncedLines = synced, plainLyrics = trimmed, source = "Custom")
        } else {
            LyricsResult(plainLyrics = trimmed, source = "Custom")
        }
    }

    fun encodeOffsets(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.entries.toList().takeLast(MAX_ENTRIES).forEach { (k, v) ->
            if (v != 0L) obj.put(k, clampOffset(v))
        }
        return obj.toString()
    }

    fun decodeOffsets(raw: String): LinkedHashMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        if (raw.isBlank()) return out
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = clampOffset(obj.optLong(k, 0L))
                if (v != 0L) out[k] = v
            }
        }
        return out
    }

    fun encodeCustomLyrics(map: Map<String, String>): String {
        val obj = JSONObject()
        map.entries.toList().takeLast(MAX_ENTRIES).forEach { (k, v) ->
            if (v.isNotBlank()) obj.put(k, v)
        }
        return obj.toString()
    }

    fun decodeCustomLyrics(raw: String): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        if (raw.isBlank()) return out
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (v.isNotEmpty()) out[k] = v
            }
        }
        return out
    }
}

class LyricsExtrasStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOffsetMs(trackUrl: String): Long =
        LyricsExtrasCodec.decodeOffsets(prefs.getString(KEY_OFFSETS, "").orEmpty())[trackUrl] ?: 0L

    fun setOffsetMs(trackUrl: String, offsetMs: Long): Long {
        val clamped = LyricsExtrasCodec.clampOffset(offsetMs)
        val map = LyricsExtrasCodec.decodeOffsets(prefs.getString(KEY_OFFSETS, "").orEmpty())
        map.remove(trackUrl)
        if (clamped != 0L) map[trackUrl] = clamped
        prefs.edit { putString(KEY_OFFSETS, LyricsExtrasCodec.encodeOffsets(map)) }
        return clamped
    }

    fun getCustomLyrics(trackUrl: String): LyricsResult? {
        val raw = LyricsExtrasCodec.decodeCustomLyrics(prefs.getString(KEY_CUSTOM, "").orEmpty())[trackUrl]
            ?: return null
        return LyricsExtrasCodec.parseCustomLyrics(raw).takeUnless { it.isEmpty }
    }

    fun getCustomLyricsRaw(trackUrl: String): String =
        LyricsExtrasCodec.decodeCustomLyrics(prefs.getString(KEY_CUSTOM, "").orEmpty())[trackUrl].orEmpty()

    fun saveCustomLyrics(trackUrl: String, rawText: String): LyricsResult {
        val clean = rawText.trim()
        val map = LyricsExtrasCodec.decodeCustomLyrics(prefs.getString(KEY_CUSTOM, "").orEmpty())
        map.remove(trackUrl)
        if (clean.isNotEmpty()) map[trackUrl] = clean
        prefs.edit { putString(KEY_CUSTOM, LyricsExtrasCodec.encodeCustomLyrics(map)) }
        return LyricsExtrasCodec.parseCustomLyrics(clean)
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_lyrics_extras"
        private const val KEY_OFFSETS = "offsets_json"
        private const val KEY_CUSTOM = "custom_lyrics_json"

        @Volatile
        private var instance: LyricsExtrasStore? = null

        fun getInstance(context: Context): LyricsExtrasStore =
            instance ?: synchronized(this) {
                instance ?: LyricsExtrasStore(context).also { instance = it }
            }
    }
}

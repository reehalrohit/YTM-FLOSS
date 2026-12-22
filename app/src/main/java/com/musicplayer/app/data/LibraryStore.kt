package com.musicplayer.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class LibraryStore(context: Context) {

    private val lock = Any()
    private val prefs = context.getSharedPreferences("ytm_floss_library", Context.MODE_PRIVATE)

    fun getLikedTracks(): List<TrackItem> = synchronized(lock) { readList(KEY_LIKED) }

    fun getRecentTracks(): List<TrackItem> = synchronized(lock) { readList(KEY_RECENT) }

    fun toggleLike(track: TrackItem): List<TrackItem> = synchronized(lock) {
        val current = readList(KEY_LIKED).toMutableList()
        val existingIdx = current.indexOfFirst { it.url == track.url }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            current.add(0, track)
        }
        writeList(KEY_LIKED, current)
        current
    }

    fun recordRecent(track: TrackItem): List<TrackItem> = synchronized(lock) {
        val current = readList(KEY_RECENT).toMutableList()
        current.removeAll { it.url == track.url }
        current.add(0, track)
        val trimmed = current.take(MAX_RECENT)
        writeList(KEY_RECENT, trimmed)
        trimmed
    }

    fun clearRecent(): List<TrackItem> = synchronized(lock) {
        writeList(KEY_RECENT, emptyList())
        emptyList()
    }

    private fun readList(key: String): List<TrackItem> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        TrackItem(
                            title = obj.optString("title", "Unknown Title"),
                            artist = obj.optString("artist", "Unknown Artist"),
                            url = obj.optString("url", ""),
                            thumbnailUrl = obj.optString("thumbnailUrl", "").ifBlank { null },
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            viewCount = obj.optLong("viewCount", -1L)
                        )
                    )
                }
            }.filter { it.url.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun writeList(key: String, tracks: List<TrackItem>) {
        val array = JSONArray()
        tracks.forEach { t ->
            array.put(
                JSONObject().apply {
                    put("title", t.title)
                    put("artist", t.artist)
                    put("url", t.url)
                    put("thumbnailUrl", t.thumbnailUrl ?: "")
                    put("durationSeconds", t.durationSeconds)
                    put("viewCount", t.viewCount)
                }
            )
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    companion object {
        private const val KEY_LIKED = "liked_tracks"
        private const val KEY_RECENT = "recent_tracks"
        private const val MAX_RECENT = 30
    }
}

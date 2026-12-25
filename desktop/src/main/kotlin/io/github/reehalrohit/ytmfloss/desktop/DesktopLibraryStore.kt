package io.github.reehalrohit.ytmfloss.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DesktopLibraryData(
    val likedTracks: List<DesktopTrack> = emptyList(),
    val recentTracks: List<DesktopTrack> = emptyList(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val settings: DesktopSettings = DesktopSettings()
)

object DesktopLibraryCodec {
    fun encode(data: DesktopLibraryData): String = JSONObject().apply {
        put("likedTracks", encodeTracks(data.likedTracks))
        put("recentTracks", encodeTracks(data.recentTracks.take(100)))
        put(
            "playlists",
            JSONArray().apply {
                data.playlists.forEach { pl ->
                    put(
                        JSONObject().apply {
                            put("id", pl.id)
                            put("name", pl.name)
                            put("tracks", encodeTracks(pl.tracks))
                        }
                    )
                }
            }
        )
        put(
            "settings",
            JSONObject().apply {
                put("regionCode", data.settings.regionCode)
                put("audioQuality", data.settings.audioQuality.name)
                put("autoplayRelated", data.settings.autoplayRelated)
                put("amoledTheme", data.settings.amoledTheme)
                put("volume", data.settings.volume.toDouble())
            }
        )
    }.toString(2)

    fun decode(rawJson: String?): DesktopLibraryData {
        if (rawJson.isNullOrBlank()) return DesktopLibraryData()
        return runCatching {
            val root = JSONObject(rawJson)
            val liked = decodeTracks(root.optJSONArray("likedTracks"))
            val recent = decodeTracks(root.optJSONArray("recentTracks"))
            val plArr = root.optJSONArray("playlists")
            val playlists = buildList {
                if (plArr != null) {
                    for (i in 0 until plArr.length()) {
                        val obj = plArr.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        if (name.isEmpty()) continue
                        add(
                            DesktopPlaylist(
                                id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
                                name = name,
                                tracks = decodeTracks(obj.optJSONArray("tracks"))
                            )
                        )
                    }
                }
            }
            val sObj = root.optJSONObject("settings")
            val settings = if (sObj != null) {
                val region = sObj.optString("regionCode", "IN")
                    .takeIf { code -> DesktopRegion.SUPPORTED.any { it.code == code } } ?: "IN"
                val qName = sObj.optString("audioQuality", DesktopAudioQuality.HIGH.name)
                val q = DesktopAudioQuality.entries.firstOrNull { it.name == qName } ?: DesktopAudioQuality.HIGH
                DesktopSettings(
                    regionCode = region,
                    audioQuality = q,
                    autoplayRelated = sObj.optBoolean("autoplayRelated", true),
                    amoledTheme = sObj.optBoolean("amoledTheme", false),
                    volume = sObj.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1f)
                )
            } else {
                DesktopSettings()
            }
            DesktopLibraryData(liked, recent, playlists, settings)
        }.getOrDefault(DesktopLibraryData())
    }

    private fun encodeTracks(tracks: List<DesktopTrack>): JSONArray = JSONArray().apply {
        tracks.forEach { t ->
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

    private fun decodeTracks(arr: JSONArray?): List<DesktopTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "").trim()
                if (url.isEmpty()) continue
                add(
                    DesktopTrack(
                        title = o.optString("title", "Unknown Title").ifBlank { "Unknown Title" },
                        artist = o.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
                        url = url,
                        thumbnailUrl = o.optString("thumbnailUrl", "").ifBlank { null },
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        viewCount = o.optLong("viewCount", -1L),
                        uploaderUrl = o.optString("uploaderUrl", "").ifBlank { null }
                    )
                )
            }
        }
    }
}

class DesktopLibraryStore(
    private val file: File = File(System.getProperty("user.home"), ".ytm-floss/library.json")
) {
    fun load(): DesktopLibraryData = runCatching {
        if (file.isFile) DesktopLibraryCodec.decode(file.readText(Charsets.UTF_8)) else DesktopLibraryData()
    }.getOrDefault(DesktopLibraryData())

    fun save(data: DesktopLibraryData) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(DesktopLibraryCodec.encode(data), Charsets.UTF_8)
        }
    }
}

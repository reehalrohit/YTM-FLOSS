package io.github.reehalrohit.ytmfloss.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class DesktopLibraryData(
    val likedTracks: List<DesktopTrack> = emptyList(),
    val recentTracks: List<DesktopTrack> = emptyList(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val downloads: List<DesktopDownloadedTrack> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val stats: Map<String, DesktopTrackStat> = emptyMap(),
    val lyricsOffsetsMs: Map<String, Long> = emptyMap(),
    val customLyrics: Map<String, String> = emptyMap(),
    val lastQueue: DesktopQueueSnapshot = DesktopQueueSnapshot(),
    val lastSeenVersion: String = "",
    val supportPromptLastShownMs: Long = 0L,
    val settings: DesktopSettings = DesktopSettings()
)

object DesktopLibraryCodec {
    fun encode(data: DesktopLibraryData): String = JSONObject().apply {
        put("likedTracks", encodeTracks(data.likedTracks))
        put("recentTracks", encodeTracks(data.recentTracks.take(150)))
        put("playlists", JSONArray().apply {
            data.playlists.forEach { pl ->
                put(JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("tracks", encodeTracks(pl.tracks))
                })
            }
        })
        put("downloads", JSONArray().apply {
            data.downloads.forEach { d ->
                put(JSONObject().apply {
                    put("track", encodeTrack(d.track))
                    put("localPath", d.localPath)
                    put("fileSizeBytes", d.fileSizeBytes)
                    put("bitrateKbps", d.bitrateKbps)
                    put("formatLabel", d.formatLabel)
                    put("downloadedAtMs", d.downloadedAtMs)
                })
            }
        })
        put("searchHistory", JSONArray(data.searchHistory.take(30)))
        put("stats", JSONArray().apply {
            data.stats.values.take(300).forEach { s ->
                put(JSONObject().apply {
                    put("url", s.url)
                    put("title", s.title)
                    put("artist", s.artist)
                    put("playCount", s.playCount)
                    put("totalListenMs", s.totalListenMs)
                    put("lastPlayedAtMs", s.lastPlayedAtMs)
                })
            }
        })
        put("lyricsOffsetsMs", JSONObject().apply {
            data.lyricsOffsetsMs.entries.toList().takeLast(300).forEach { (k, v) -> put(k, v) }
        })
        put("customLyrics", JSONObject().apply {
            data.customLyrics.entries.toList().takeLast(200).forEach { (k, v) -> put(k, v) }
        })
        put("lastQueue", JSONObject().apply {
            put("queue", encodeTracks(data.lastQueue.queue.take(100)))
            put("currentIndex", data.lastQueue.currentIndex)
            put("positionMs", data.lastQueue.positionMs)
        })
        put("lastSeenVersion", data.lastSeenVersion)
        put("supportPromptLastShownMs", data.supportPromptLastShownMs)
        put("settings", JSONObject().apply {
            val s = data.settings
            put("regionCode", s.regionCode)
            put("audioQuality", s.audioQuality.name)
            put("autoplayRelated", s.autoplayRelated)
            put("dynamicColors", s.dynamicColors)
            put("amoledTheme", s.amoledTheme)
            put("themePreset", s.themePreset.name)
            put("customAccentHex", s.customAccentHex)
            put("sponsorBlockEnabled", s.sponsorBlockEnabled)
            put("hideExplicit", s.hideExplicit)
            put("romanizeLyrics", s.romanizeLyrics)
            put("autoDownloadLiked", s.autoDownloadLiked)
            put("maxDownloadStorageMb", s.maxDownloadStorageMb)
            put("autoCheckUpdates", s.autoCheckUpdates)
            put("skippedUpdateVersion", s.skippedUpdateVersion)
            put("localMusicFolder", s.localMusicFolder)
            put("volume", s.volume.toDouble())
            put("eqEnabled", s.eqSettings.enabled)
            put("eqPreset", s.eqSettings.preset.name)
            put("eqGains", JSONArray(DesktopEqMath.clampGains(s.eqSettings.gainsDb)))
            put("batterySaverMode", s.batterySaverMode.name)
            put("ecoLowerAudioQuality", s.ecoLowerAudioQuality)
            put("ecoPauseDecorations", s.ecoPauseDecorations)
            put("playbackMode", s.playbackMode.name)
            put("automixEnabled", s.automixEnabled)
            put("crossfadeSeconds", s.crossfadeSeconds.coerceIn(0, 12))
        })
    }.toString()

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
                        add(DesktopPlaylist(obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() }, name, decodeTracks(obj.optJSONArray("tracks"))))
                    }
                }
            }
            val dlArr = root.optJSONArray("downloads")
            val downloads = buildList {
                if (dlArr != null) {
                    for (i in 0 until dlArr.length()) {
                        val o = dlArr.optJSONObject(i) ?: continue
                        val tObj = o.optJSONObject("track") ?: continue
                        val track = decodeTrack(tObj) ?: continue
                        val path = o.optString("localPath", "")
                        if (path.isNotBlank()) {
                            add(DesktopDownloadedTrack(track, path, o.optLong("fileSizeBytes", 0L), o.optInt("bitrateKbps", 0), o.optString("formatLabel", "M4A"), o.optLong("downloadedAtMs", 0L)))
                        }
                    }
                }
            }
            val historyArr = root.optJSONArray("searchHistory")
            val searchHistory = buildList {
                if (historyArr != null) {
                    for (i in 0 until historyArr.length()) {
                        val item = historyArr.optString(i, "").trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }
            val statsArr = root.optJSONArray("stats")
            val stats = buildMap<String, DesktopTrackStat> {
                if (statsArr != null) {
                    for (i in 0 until statsArr.length()) {
                        val o = statsArr.optJSONObject(i) ?: continue
                        val url = o.optString("url", "")
                        if (url.isNotBlank()) {
                            put(url, DesktopTrackStat(url, o.optString("title"), o.optString("artist"), o.optInt("playCount", 1), o.optLong("totalListenMs", 0L), o.optLong("lastPlayedAtMs", 0L)))
                        }
                    }
                }
            }
            val offsetsObj = root.optJSONObject("lyricsOffsetsMs")
            val offsets = buildMap<String, Long> {
                offsetsObj?.keys()?.forEach { k -> put(k, offsetsObj.optLong(k, 0L)) }
            }
            val customObj = root.optJSONObject("customLyrics")
            val customLyrics = buildMap<String, String> {
                customObj?.keys()?.forEach { k -> put(k, customObj.optString(k, "")) }
            }
            val qObj = root.optJSONObject("lastQueue")
            val queueSnap = if (qObj != null) {
                DesktopQueueSnapshot(decodeTracks(qObj.optJSONArray("queue")), qObj.optInt("currentIndex", -1), qObj.optLong("positionMs", 0L))
            } else DesktopQueueSnapshot()

            val sObj = root.optJSONObject("settings")
            val settings = if (sObj != null) {
                val region = sObj.optString("regionCode", "IN").takeIf { code -> DesktopRegion.SUPPORTED.any { it.code == code } } ?: "IN"
                val q = DesktopAudioQuality.entries.firstOrNull { it.name == sObj.optString("audioQuality") } ?: DesktopAudioQuality.HIGH
                val preset = DesktopEqPreset.entries.firstOrNull { it.name == sObj.optString("eqPreset") } ?: DesktopEqPreset.FLAT
                val ecoMode = DesktopBatterySaverMode.entries.firstOrNull { it.name == sObj.optString("batterySaverMode") } ?: DesktopBatterySaverMode.AUTO
                val gainsArr = sObj.optJSONArray("eqGains")
                val gains = if (gainsArr != null && gainsArr.length() > 0) {
                    List(DesktopEqMath.BAND_COUNT) { idx -> gainsArr.optDouble(idx, 0.0) }
                } else preset.gainsDb
                DesktopSettings(
                    regionCode = region,
                    audioQuality = q,
                    autoplayRelated = sObj.optBoolean("autoplayRelated", true),
                    dynamicColors = sObj.optBoolean("dynamicColors", true),
                    amoledTheme = sObj.optBoolean("amoledTheme", false),
                    themePreset = DesktopThemePreset.fromStored(
                        raw = sObj.optString("themePreset", ""),
                        fallbackAmoled = sObj.optBoolean("amoledTheme", false)
                    ),
                    customAccentHex = sObj.optLong("customAccentHex", 0L),
                    sponsorBlockEnabled = sObj.optBoolean("sponsorBlockEnabled", false),
                    hideExplicit = sObj.optBoolean("hideExplicit", false),
                    romanizeLyrics = sObj.optBoolean("romanizeLyrics", false),
                    autoDownloadLiked = sObj.optBoolean("autoDownloadLiked", false),
                    maxDownloadStorageMb = sObj.optInt("maxDownloadStorageMb", 0).coerceAtLeast(0),
                    autoCheckUpdates = sObj.optBoolean("autoCheckUpdates", true),
                    skippedUpdateVersion = sObj.optString("skippedUpdateVersion", ""),
                    localMusicFolder = sObj.optString("localMusicFolder", ""),
                    volume = sObj.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1f),
                    eqSettings = DesktopEqSettings(sObj.optBoolean("eqEnabled", false), preset, DesktopEqMath.clampGains(gains)),
                    batterySaverMode = ecoMode,
                    ecoLowerAudioQuality = sObj.optBoolean("ecoLowerAudioQuality", true),
                    ecoPauseDecorations = sObj.optBoolean("ecoPauseDecorations", true),
                    playbackMode = DesktopPlaybackMode.fromStored(sObj.optString("playbackMode", "")),
                    automixEnabled = sObj.optBoolean("automixEnabled", false),
                    crossfadeSeconds = sObj.optInt("crossfadeSeconds", 0).coerceIn(0, 12)
                )
            } else DesktopSettings()

            DesktopLibraryData(
                likedTracks = liked,
                recentTracks = recent,
                playlists = playlists,
                downloads = downloads,
                searchHistory = searchHistory,
                stats = stats,
                lyricsOffsetsMs = offsets,
                customLyrics = customLyrics,
                lastQueue = queueSnap,
                lastSeenVersion = root.optString("lastSeenVersion", ""),
                supportPromptLastShownMs = root.optLong("supportPromptLastShownMs", 0L),
                settings = settings
            )
        }.getOrDefault(DesktopLibraryData())
    }

    private fun encodeTrack(t: DesktopTrack): JSONObject = JSONObject().apply {
        put("title", t.title)
        put("artist", t.artist)
        put("url", t.url)
        t.thumbnailUrl?.let { put("thumbnailUrl", it) }
        put("durationSeconds", t.durationSeconds)
        put("viewCount", t.viewCount)
        t.uploaderUrl?.let { put("uploaderUrl", it) }
        if (t.isExplicit) put("isExplicit", true)
    }

    private fun encodeTracks(tracks: List<DesktopTrack>): JSONArray = JSONArray().apply {
        tracks.forEach { put(encodeTrack(it)) }
    }

    private fun decodeTrack(o: JSONObject): DesktopTrack? {
        val url = o.optString("url", "").trim()
        if (url.isEmpty()) return null
        return DesktopTrack(
            title = o.optString("title", "Unknown Title").ifBlank { "Unknown Title" },
            artist = o.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
            url = url,
            thumbnailUrl = o.optString("thumbnailUrl", "").ifBlank { null },
            durationSeconds = o.optLong("durationSeconds", 0L),
            viewCount = o.optLong("viewCount", -1L),
            uploaderUrl = o.optString("uploaderUrl", "").ifBlank { null },
            isExplicit = o.optBoolean("isExplicit", false)
        )
    }

    private fun decodeTracks(arr: JSONArray?): List<DesktopTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { decodeTrack(it)?.let(::add) }
            }
        }
    }
}

/**
 * Persists library JSON asynchronously off the UI thread using compact JSON and atomic temp-file
 * replacement so rapid UI changes (volume sliders, playback skips) never stall the UI or corrupt data.
 */
class DesktopLibraryStore(
    private val file: File = File(System.getProperty("user.home"), ".ytm-floss/library.json")
) {
    private val writer = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "ytm-library-writer").apply { isDaemon = true }
    }
    @Volatile
    private var pending: DesktopLibraryData? = null
    @Volatile
    private var scheduled = false

    fun load(): DesktopLibraryData = runCatching {
        if (file.isFile) DesktopLibraryCodec.decode(file.readText(Charsets.UTF_8)) else DesktopLibraryData()
    }.getOrDefault(DesktopLibraryData())

    fun save(data: DesktopLibraryData) {
        pending = data
        synchronized(this) {
            if (!scheduled) {
                scheduled = true
                writer.schedule({
                    flushInternal()
                }, 400L, TimeUnit.MILLISECONDS)
            }
        }
    }

    fun flush() {
        flushInternal()
    }

    private fun flushInternal() {
        val snapshot: DesktopLibraryData?
        synchronized(this) {
            snapshot = pending
            pending = null
            scheduled = false
        }
        val toWrite = snapshot ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(DesktopLibraryCodec.encode(toWrite), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}

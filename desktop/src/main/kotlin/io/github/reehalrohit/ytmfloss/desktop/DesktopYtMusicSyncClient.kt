package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class DesktopSyncSummary(
    val accountName: String?,
    val likedTracks: List<DesktopTrack>,
    val historyTracks: List<DesktopTrack>,
    val playlists: List<Pair<String, List<DesktopTrack>>>,
    val syncedAtMs: Long
) {
    val likedCount: Int get() = likedTracks.size
    val historyCount: Int get() = historyTracks.size
    val playlistCount: Int get() = playlists.size
}

private data class DesktopAccountProfile(
    val name: String?,
    val handle: String?,
    val avatarUrl: String?
)

private data class DesktopRemotePlaylistRef(
    val id: String,
    val title: String
)

/**
 * Pure-Kotlin YouTube Music InnerTube (WEB_REMIX) sync client for Desktop.
 * Authenticates strictly against `https://music.youtube.com` using the user's encrypted
 * local session cookies and `SAPISIDHASH` authorization header.
 */
class DesktopYtMusicSyncClient(
    private val accountStore: DesktopAccountStore
) {
    private val client = DesktopHttpClient.sharedClient

    suspend fun syncAll(): DesktopSyncSummary = withContext(Dispatchers.IO) {
        val cookieHeader = accountStore.getCookieHeader()
            ?: throw IllegalStateException("Not signed in to YouTube Music.")

        val profile = runCatching { fetchAccountProfile(cookieHeader) }.getOrNull()
        val liked = fetchBrowseTracks(cookieHeader, "FEmusic_liked_videos")
        val history = fetchBrowseTracks(cookieHeader, "FEmusic_history")
        val remotePlaylists = fetchLibraryPlaylists(cookieHeader)

        val fetchedPlaylists = mutableListOf<Pair<String, List<DesktopTrack>>>()
        remotePlaylists.take(15).forEach { pl ->
            val browseId = if (pl.id.startsWith("VL")) pl.id else "VL${pl.id}"
            val tracks = runCatching { fetchBrowseTracks(cookieHeader, browseId) }.getOrDefault(emptyList())
            if (tracks.isNotEmpty()) {
                fetchedPlaylists.add(pl.title to tracks)
            }
        }

        val now = System.currentTimeMillis()
        accountStore.updateProfile(
            name = profile?.name,
            handle = profile?.handle,
            avatarUrl = profile?.avatarUrl,
            lastSyncedMs = now
        )

        DesktopSyncSummary(
            accountName = profile?.name,
            likedTracks = liked,
            historyTracks = history,
            playlists = fetchedPlaylists,
            syncedAtMs = now
        )
    }

    suspend fun syncLikeStatus(trackUrl: String, liked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val cookieHeader = accountStore.getCookieHeader() ?: return@withContext false
            val videoId = DesktopAccountStore.extractVideoIdFromUrl(trackUrl) ?: return@withContext false
            val endpoint = if (liked) "like/like" else "like/removelike"
            val body = baseContextJson().apply {
                put("target", JSONObject().put("videoId", videoId))
            }
            try {
                executeInnerTube(endpoint, body, cookieHeader) != null
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }
        }

    private fun fetchAccountProfile(cookieHeader: String): DesktopAccountProfile? {
        val json = executeInnerTube("account/account_menu", baseContextJson(), cookieHeader) ?: return null
        val root = JSONObject(json)
        val headerObj = findObjectByKey(root, "activeAccountHeaderRenderer") ?: return null
        val name = extractRunsText(headerObj.optJSONObject("accountName"))
        val handle = extractRunsText(headerObj.optJSONObject("channelHandle"))
            ?: extractRunsText(headerObj.optJSONObject("email"))
        val avatar = extractLargestThumbnail(headerObj.optJSONObject("accountPhoto"))
        return DesktopAccountProfile(name = name, handle = handle, avatarUrl = avatar)
    }

    private fun fetchBrowseTracks(cookieHeader: String, browseId: String): List<DesktopTrack> {
        val body = baseContextJson().apply {
            put("browseId", browseId)
        }
        val json = executeInnerTube("browse", body, cookieHeader) ?: return emptyList()
        val root = JSONObject(json)
        val found = LinkedHashMap<String, DesktopTrack>()
        collectMusicItems(root, found)
        return found.values.toList()
    }

    private fun fetchLibraryPlaylists(cookieHeader: String): List<DesktopRemotePlaylistRef> {
        val body = baseContextJson().apply {
            put("browseId", "FEmusic_liked_playlists")
        }
        val json = executeInnerTube("browse", body, cookieHeader) ?: return emptyList()
        val root = JSONObject(json)
        val found = LinkedHashMap<String, DesktopRemotePlaylistRef>()
        collectPlaylistRefs(root, found)
        return found.values.filter {
            it.id.isNotBlank() && it.id != "LM" && it.id != "SE"
        }
    }

    private fun executeInnerTube(
        endpoint: String,
        body: JSONObject,
        cookieHeader: String
    ): String? {
        val sapisid = DesktopAccountStore.extractSapiSid(cookieHeader)
            ?: throw IllegalStateException("Session expired. Please sign in again.")
        val authHeader = DesktopAccountStore.buildSapiSidHash(sapisid, ORIGIN)

        val request = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", DesktopHttpClient.DESKTOP_UA)
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("Cookie", cookieHeader)
            .header("Authorization", authHeader)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { res ->
            if (res.code == 401 || res.code == 403) {
                throw IllegalStateException("YouTube session expired (HTTP ${res.code}). Please sign in again.")
            }
            if (!res.isSuccessful) {
                throw IllegalStateException("Sync request failed (HTTP ${res.code})")
            }
            return res.body?.string()
        }
    }

    private fun baseContextJson(): JSONObject {
        val locale = Locale.getDefault()
        return JSONObject().put(
            "context",
            JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", "WEB_REMIX")
                    .put("clientVersion", "1.20250101.01.00")
                    .put("hl", locale.language.ifBlank { "en" })
                    .put("gl", locale.country.ifBlank { "IN" })
            )
        )
    }

    companion object {
        private const val ORIGIN = "https://music.youtube.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val DURATION_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")

        /**
         * Merges synced liked songs, history, and playlists into [current] without losing local items
         * or creating duplicate track URLs.
         */
        fun mergeIntoLibrary(
            current: DesktopLibraryData,
            summary: DesktopSyncSummary
        ): DesktopLibraryData {
            val mergedLiked = mergeTrackLists(summary.likedTracks, current.likedTracks)
            val mergedRecent = mergeTrackLists(summary.historyTracks, current.recentTracks).take(150)
            val mergedPlaylists = current.playlists.toMutableList()
            for ((title, remoteTracks) in summary.playlists) {
                val existingIdx = mergedPlaylists.indexOfFirst { it.name.equals(title, ignoreCase = true) }
                if (existingIdx >= 0) {
                    val existing = mergedPlaylists[existingIdx]
                    mergedPlaylists[existingIdx] = existing.copy(
                        tracks = mergeTrackLists(existing.tracks, remoteTracks)
                    )
                } else {
                    mergedPlaylists.add(
                        DesktopPlaylist(
                            id = UUID.randomUUID().toString(),
                            name = title,
                            tracks = remoteTracks.distinctBy { it.url }
                        )
                    )
                }
            }
            return current.copy(
                likedTracks = mergedLiked,
                recentTracks = mergedRecent,
                playlists = mergedPlaylists
            )
        }

        private fun mergeTrackLists(
            primary: List<DesktopTrack>,
            secondary: List<DesktopTrack>
        ): List<DesktopTrack> {
            val map = LinkedHashMap<String, DesktopTrack>()
            primary.forEach { map.putIfAbsent(it.url, it) }
            secondary.forEach { map.putIfAbsent(it.url, it) }
            return map.values.toList()
        }

        internal fun collectMusicItems(node: Any?, out: MutableMap<String, DesktopTrack>) {
            when (node) {
                is JSONObject -> {
                    val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                    if (renderer != null) {
                        parseResponsiveListItem(renderer)?.let { out.putIfAbsent(it.url, it) }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        collectMusicItems(node.opt(keys.next()), out)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        collectMusicItems(node.opt(i), out)
                    }
                }
            }
        }

        internal fun parseResponsiveListItem(renderer: JSONObject): DesktopTrack? {
            val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
                ?.takeIf { it.length == 11 }
                ?: findObjectByKey(renderer, "watchEndpoint")?.optString("videoId")
                    ?.takeIf { it.length == 11 }
                ?: return null

            val flexCols = renderer.optJSONArray("flexColumns") ?: return null
            val title = flexCols.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.let(::extractRunsText)
                ?.takeIf { it.isNotBlank() }
                ?: return null

            val subtitleParts = flexCols.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")

            var artist = "Unknown Artist"
            var artistUrl: String? = null
            var durationSeconds = 0L

            if (subtitleParts != null) {
                val firstTextRun = (0 until subtitleParts.length())
                    .mapNotNull { subtitleParts.optJSONObject(it) }
                    .firstOrNull {
                        val t = it.optString("text", "").trim()
                        t.isNotEmpty() && t != "•" && !t.equals("Song", true) && !t.equals("Video", true)
                    }
                if (firstTextRun != null) {
                    artist = firstTextRun.optString("text", "Unknown Artist").trim()
                    val browseId = firstTextRun.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                        ?.optString("browseId")
                        ?.takeIf { it.startsWith("UC") }
                    if (browseId != null) {
                        artistUrl = "https://www.youtube.com/channel/$browseId"
                    }
                }
                for (i in 0 until subtitleParts.length()) {
                    val txt = subtitleParts.optJSONObject(i)?.optString("text", "").orEmpty().trim()
                    if (DURATION_REGEX.matches(txt)) {
                        durationSeconds = parseDurationToSeconds(txt)
                    }
                }
            }

            val thumb = renderer.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.let(::extractLargestThumbnail)

            return DesktopTrack(
                title = title,
                artist = artist,
                url = "https://www.youtube.com/watch?v=$videoId",
                thumbnailUrl = thumb,
                durationSeconds = durationSeconds,
                uploaderUrl = artistUrl
            )
        }

        private fun collectPlaylistRefs(node: Any?, out: MutableMap<String, DesktopRemotePlaylistRef>) {
            when (node) {
                is JSONObject -> {
                    val twoRow = node.optJSONObject("musicTwoRowItemRenderer")
                    if (twoRow != null) {
                        val browseId = twoRow.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId")
                            .orEmpty()
                        if (browseId.startsWith("VLPL") || browseId.startsWith("PL")) {
                            val title = extractRunsText(twoRow.optJSONObject("title")).orEmpty().trim()
                            if (title.isNotEmpty()) {
                                val cleanId = browseId.removePrefix("VL")
                                out.putIfAbsent(cleanId, DesktopRemotePlaylistRef(id = cleanId, title = title))
                            }
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        collectPlaylistRefs(node.opt(keys.next()), out)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        collectPlaylistRefs(node.opt(i), out)
                    }
                }
            }
        }

        private fun findObjectByKey(node: Any?, targetKey: String): JSONObject? {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject(targetKey)?.let { return it }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        findObjectByKey(node.opt(keys.next()), targetKey)?.let { return it }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        findObjectByKey(node.opt(i), targetKey)?.let { return it }
                    }
                }
            }
            return null
        }

        private fun extractRunsText(obj: JSONObject?): String? {
            if (obj == null) return null
            val simple = obj.optString("simpleText", "").takeIf { it.isNotBlank() }
            if (simple != null) return simple
            val runs = obj.optJSONArray("runs") ?: return null
            return buildString {
                for (i in 0 until runs.length()) {
                    append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
                }
            }.trim().ifBlank { null }
        }

        private fun extractLargestThumbnail(thumbnailObj: JSONObject?): String? {
            val arr = thumbnailObj?.optJSONArray("thumbnails") ?: return null
            var bestUrl: String? = null
            var bestWidth = -1
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val w = item.optInt("width", 0)
                val url = item.optString("url", "")
                if (url.isBlank()) continue
                if (w >= bestWidth) {
                    bestWidth = w
                    bestUrl = url
                }
            }
            return bestUrl
        }

        internal fun parseDurationToSeconds(text: String): Long {
            val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
            return when (parts.size) {
                2 -> parts[0] * 60L + parts[1]
                3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
                else -> 0L
            }
        }
    }
}

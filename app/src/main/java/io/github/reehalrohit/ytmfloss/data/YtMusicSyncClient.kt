package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SyncSummary(
    val accountName: String?,
    val likedCount: Int,
    val playlistCount: Int,
    val historyCount: Int,
    val syncedAtMs: Long
)

private data class AccountProfile(
    val name: String?,
    val handle: String?,
    val avatarUrl: String?
)

private data class RemotePlaylistRef(
    val id: String,
    val title: String
)

/**
 * Lightweight on-device YouTube Music InnerTube (WEB_REMIX) sync client.
 * Authenticates directly against music.youtube.com using the user's session cookies
 * and SAPISIDHASH authorization header.
 */
class YtMusicSyncClient(
    private val accountStore: YtAccountStore,
    private val libraryStore: LibraryStore
) {
    private val client = OkHttpDownloader.getInstance().sharedClient

    suspend fun syncAll(): SyncSummary = withContext(Dispatchers.IO) {
        val cookieHeader = accountStore.getCookieHeader()
            ?: throw IllegalStateException("Not signed in to YouTube Music")

        val profile = runCatching { fetchAccountProfile(cookieHeader) }.getOrNull()
        val liked = fetchBrowseTracks(cookieHeader, "FEmusic_liked_videos")
        val history = fetchBrowseTracks(cookieHeader, "FEmusic_history")
        val remotePlaylists = fetchLibraryPlaylists(cookieHeader)

        if (liked.isNotEmpty()) libraryStore.mergeSyncedLiked(liked)
        if (history.isNotEmpty()) libraryStore.mergeSyncedRecent(history)

        var syncedPlaylists = 0
        remotePlaylists.take(15).forEach { pl ->
            val browseId = if (pl.id.startsWith("VL")) pl.id else "VL${pl.id}"
            val tracks = runCatching { fetchBrowseTracks(cookieHeader, browseId) }.getOrDefault(emptyList())
            if (tracks.isNotEmpty()) {
                libraryStore.mergeSyncedPlaylist(pl.title, tracks)
                syncedPlaylists++
            }
        }

        val now = System.currentTimeMillis()
        accountStore.updateProfile(
            name = profile?.name,
            handle = profile?.handle,
            avatarUrl = profile?.avatarUrl,
            lastSyncedMs = now
        )

        SyncSummary(
            accountName = profile?.name,
            likedCount = liked.size,
            playlistCount = syncedPlaylists,
            historyCount = history.size,
            syncedAtMs = now
        )
    }

    suspend fun syncLikeStatus(trackUrl: String, liked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val cookieHeader = accountStore.getCookieHeader() ?: return@withContext false
            val videoId = YtAccountStore.extractVideoIdFromUrl(trackUrl) ?: return@withContext false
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

    private fun fetchAccountProfile(cookieHeader: String): AccountProfile? {
        val json = executeInnerTube("account/account_menu", baseContextJson(), cookieHeader) ?: return null
        val root = JSONObject(json)
        val headerObj = findObjectByKey(root, "activeAccountHeaderRenderer") ?: return null
        val name = extractRunsText(headerObj.optJSONObject("accountName"))
        val handle = extractRunsText(headerObj.optJSONObject("channelHandle"))
            ?: extractRunsText(headerObj.optJSONObject("email"))
        val avatar = extractLargestThumbnail(headerObj.optJSONObject("accountPhoto"))
        return AccountProfile(name = name, handle = handle, avatarUrl = avatar)
    }

    private fun fetchBrowseTracks(cookieHeader: String, browseId: String): List<TrackItem> {
        val body = baseContextJson().apply {
            put("browseId", browseId)
        }
        val json = executeInnerTube("browse", body, cookieHeader) ?: return emptyList()
        val root = JSONObject(json)
        val found = LinkedHashMap<String, TrackItem>()
        collectMusicItems(root, found)
        return found.values.toList()
    }

    private fun fetchLibraryPlaylists(cookieHeader: String): List<RemotePlaylistRef> {
        val body = baseContextJson().apply {
            put("browseId", "FEmusic_liked_playlists")
        }
        val json = executeInnerTube("browse", body, cookieHeader) ?: return emptyList()
        val root = JSONObject(json)
        val found = LinkedHashMap<String, RemotePlaylistRef>()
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
        val sapisid = YtAccountStore.extractSapiSid(cookieHeader)
            ?: throw IllegalStateException("Session expired. Please sign in again.")
        val authHeader = YtAccountStore.buildSapiSidHash(sapisid, ORIGIN)

        val request = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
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

    private fun collectMusicItems(node: Any?, out: MutableMap<String, TrackItem>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    parseResponsiveListItem(renderer)?.let { out.putIfAbsent(it.url, it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectMusicItems(node.opt(key), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectMusicItems(node.opt(i), out)
                }
            }
        }
    }

    private fun parseResponsiveListItem(renderer: JSONObject): TrackItem? {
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

        return TrackItem(
            title = title,
            artist = artist,
            url = "https://www.youtube.com/watch?v=$videoId",
            thumbnailUrl = thumb,
            durationSeconds = durationSeconds,
            uploaderUrl = artistUrl
        )
    }

    private fun collectPlaylistRefs(node: Any?, out: MutableMap<String, RemotePlaylistRef>) {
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
                            out.putIfAbsent(cleanId, RemotePlaylistRef(id = cleanId, title = title))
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
                    val key = keys.next()
                    findObjectByKey(node.opt(key), targetKey)?.let { return it }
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

    companion object {
        private const val ORIGIN = "https://music.youtube.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val DURATION_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")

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

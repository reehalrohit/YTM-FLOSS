package io.github.reehalrohit.ytmfloss.data

import java.net.URI
import java.net.URLDecoder

sealed interface DeepLinkTarget {
    data class Track(val url: String) : DeepLinkTarget
    data class Playlist(val url: String) : DeepLinkTarget
    data class Artist(val url: String) : DeepLinkTarget
    data class ExternalSearch(val url: String, val provider: String) : DeepLinkTarget
}

/**
 * Pure-Kotlin parser for YouTube, YouTube Music, Spotify, and Apple Music URLs
 * received via ACTION_VIEW or ACTION_SEND.
 */
object DeepLinkParser {

    private val URL_IN_TEXT_REGEX = Regex("https?://[^\\s<>\"']+")
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be"
    )
    private val SPOTIFY_HOSTS = setOf("open.spotify.com", "spotify.link")
    private val APPLE_MUSIC_HOSTS = setOf("music.apple.com", "geo.music.apple.com")

    fun parseFromText(rawText: String?): DeepLinkTarget? {
        if (rawText.isNullOrBlank()) return null
        val trimmed = rawText.trim()
        val direct = parseUrl(trimmed)
        if (direct != null) return direct
        return URL_IN_TEXT_REGEX.findAll(trimmed)
            .mapNotNull { parseUrl(it.value.trimEnd('.', ',', ')', ']')) }
            .firstOrNull()
    }

    fun parseUrl(rawUrl: String?): DeepLinkTarget? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        val path = uri.path.orEmpty()
        if (host in SPOTIFY_HOSTS && (path.contains("/track/") || path.contains("/album/") || path.contains("/playlist/") || host == "spotify.link")) {
            return DeepLinkTarget.ExternalSearch(trimmed, "Spotify")
        }
        if (host in APPLE_MUSIC_HOSTS && path.length > 2) {
            return DeepLinkTarget.ExternalSearch(trimmed, "Apple Music")
        }
        if (host !in ALLOWED_HOSTS) return null

        val queryParams = parseQueryParams(uri.rawQuery)

        // Short youtu.be/<id> links
        if (host == "youtu.be") {
            val id = path.trim('/').substringBefore('/')
            if (VIDEO_ID_REGEX.matches(id)) {
                return DeepLinkTarget.Track("https://www.youtube.com/watch?v=$id")
            }
            return null
        }

        // /watch?v=<id> (even if also inside a playlist, prefer the clicked song)
        val videoId = queryParams["v"]
        if (path.startsWith("/watch") && !videoId.isNullOrBlank() && VIDEO_ID_REGEX.matches(videoId)) {
            return DeepLinkTarget.Track("https://www.youtube.com/watch?v=$videoId")
        }

        // /shorts/<id>
        if (path.startsWith("/shorts/")) {
            val id = path.removePrefix("/shorts/").substringBefore('/').trim()
            if (VIDEO_ID_REGEX.matches(id)) {
                return DeepLinkTarget.Track("https://www.youtube.com/watch?v=$id")
            }
        }

        // /playlist?list=<id>
        val listId = queryParams["list"]
        if (path.startsWith("/playlist") && !listId.isNullOrBlank()) {
            return DeepLinkTarget.Playlist("https://www.youtube.com/playlist?list=$listId")
        }

        // /channel/UC..., /@handle, /c/..., /user/...
        if (path.startsWith("/channel/") ||
            path.startsWith("/@") ||
            path.startsWith("/c/") ||
            path.startsWith("/user/")
        ) {
            val cleanPath = path.trimEnd('/')
            if (cleanPath.count { it == '/' } >= 1 && cleanPath.length > 2) {
                return DeepLinkTarget.Artist("https://www.youtube.com$cleanPath")
            }
        }

        return null
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
            if (key.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                map[key] = decoded
            }
        }
        return map
    }
}

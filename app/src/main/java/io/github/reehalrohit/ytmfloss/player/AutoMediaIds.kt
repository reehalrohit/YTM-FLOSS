package io.github.reehalrohit.ytmfloss.player

/**
 * Pure-Kotlin media ID helpers for Android Auto / MediaLibraryService browsing.
 */
object AutoMediaIds {
    const val ROOT = "ytm_root"
    const val LIKED = "ytm_liked"
    const val RECENT = "ytm_recent"
    const val DOWNLOADS = "ytm_downloads"
    const val PLAYLISTS = "ytm_playlists"
    const val SEARCH = "ytm_search"
    private const val PLAYLIST_PREFIX = "ytm_pl_"
    private const val TRACK_PREFIX = "ytm_track|"

    data class ParsedTrackId(val source: String, val url: String)

    fun playlistFolderId(playlistId: Long): String = "$PLAYLIST_PREFIX$playlistId"

    fun parsePlaylistId(mediaId: String): Long? =
        if (mediaId.startsWith(PLAYLIST_PREFIX)) mediaId.removePrefix(PLAYLIST_PREFIX).toLongOrNull() else null

    fun trackMediaId(source: String, url: String): String = "$TRACK_PREFIX$source|$url"

    fun parseTrackMediaId(mediaId: String): ParsedTrackId? {
        if (!mediaId.startsWith(TRACK_PREFIX)) return null
        val rest = mediaId.removePrefix(TRACK_PREFIX)
        val sep = rest.indexOf('|')
        if (sep <= 0 || sep + 1 >= rest.length) return null
        val source = rest.substring(0, sep)
        val url = rest.substring(sep + 1)
        return ParsedTrackId(source = source, url = url)
    }

    fun paginate(items: List<*>, page: Int, pageSize: Int): IntRange {
        if (items.isEmpty() || page < 0 || pageSize <= 0) return IntRange.EMPTY
        val from = (page.toLong() * pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
        val to = (from.toLong() + pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
        return if (from >= to) IntRange.EMPTY else from until to
    }
}

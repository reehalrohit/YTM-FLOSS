package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import kotlin.math.abs

object DesktopYtmRepository {
    private data class TimedEntry<T>(val value: T, val expiresAtMs: Long)

    @Volatile
    private var initialized = false
    private val suggestionCache = java.util.Collections.synchronizedMap(LinkedHashMap<String, TimedEntry<List<String>>>(40, 0.75f, true))
    private val songCache = java.util.Collections.synchronizedMap(LinkedHashMap<String, TimedEntry<List<DesktopTrack>>>(24, 0.75f, true))
    private val relatedCache = java.util.Collections.synchronizedMap(LinkedHashMap<String, TimedEntry<List<DesktopTrack>>>(20, 0.75f, true))

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(DesktopHttpClient.newPipeDownloader, Localization("en", "US"))
                initialized = true
            }
        }
    }

    fun clearCaches() {
        suggestionCache.clear()
        songCache.clear()
        relatedCache.clear()
    }

    private fun <T> getCached(map: MutableMap<String, TimedEntry<T>>, key: String): T? {
        val e = map[key] ?: return null
        return if (System.currentTimeMillis() < e.expiresAtMs) e.value else {
            map.remove(key)
            null
        }
    }

    private fun <T> putCached(map: MutableMap<String, TimedEntry<T>>, key: String, value: T, ttlMs: Long, maxSize: Int) {
        synchronized(map) {
            map[key] = TimedEntry(value, System.currentTimeMillis() + ttlMs)
            val it = map.entries.iterator()
            while (map.size > maxSize && it.hasNext()) {
                it.next(); it.remove()
            }
        }
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val key = trimmed.lowercase(Locale.US)
        getCached(suggestionCache, key)?.let { return@withContext it }
        ensureInitialized()
        val result = runCatching {
            ServiceList.YouTube.suggestionExtractor.suggestionList(trimmed)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(8)
        }.getOrDefault(emptyList())
        if (result.isNotEmpty()) putCached(suggestionCache, key, result, 60_000L, 40)
        result
    }

    suspend fun searchSongs(query: String, useCache: Boolean = true): List<DesktopTrack> = withContext(Dispatchers.IO) {
        val key = query.trim().lowercase(Locale.US)
        if (useCache) getCached(songCache, key)?.let { return@withContext it }
        ensureInitialized()
        val yt = ServiceList.YouTube
        val handler = yt.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        val results = SearchInfo.getInfo(yt, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toDesktopTrack() }
            .distinctBy { it.url }
        val finalList = if (results.isNotEmpty()) results else {
            val fallback = yt.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
            SearchInfo.getInfo(yt, fallback).relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toDesktopTrack() }
                .distinctBy { it.url }
        }
        if (finalList.isNotEmpty()) putCached(songCache, key, finalList, 5 * 60_000L, 24)
        finalList
    }

    suspend fun searchArtists(query: String): List<DesktopArtist> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val yt = ServiceList.YouTube
        val handler = yt.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS), "")
        SearchInfo.getInfo(yt, handler).relatedItems
            .filterIsInstance<org.schabi.newpipe.extractor.channel.ChannelInfoItem>()
            .map {
                DesktopArtist(
                    name = it.name.orEmpty().ifBlank { "Unknown Artist" },
                    url = it.url.orEmpty(),
                    thumbnailUrl = it.thumbnails.maxByOrNull { t -> t.width }?.url,
                    subscriberCount = it.subscriberCount
                )
            }
            .distinctBy { it.url }
    }

    suspend fun getArtistDetails(artistUrl: String): DesktopArtistDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val yt = ServiceList.YouTube
        val info = ChannelInfo.getInfo(yt, artistUrl)
        val tracksTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.TRACKS) }
        val videosTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
        val albumsTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.ALBUMS) }
        val playlistsTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.PLAYLISTS) }

        val topTracks = tracksTab?.let { tab ->
            runCatching {
                ChannelTabInfo.getInfo(yt, tab).relatedItems.filterIsInstance<StreamInfoItem>().map { it.toDesktopTrack() }.distinctBy { it.url }.take(25)
            }.getOrDefault(emptyList())
        }.orEmpty()
        val videos = videosTab?.let { tab ->
            runCatching {
                ChannelTabInfo.getInfo(yt, tab).relatedItems.filterIsInstance<StreamInfoItem>().map { it.toDesktopTrack() }.distinctBy { it.url }.take(20)
            }.getOrDefault(emptyList())
        }.orEmpty()
        val albums = albumsTab?.let { tab ->
            runCatching {
                ChannelTabInfo.getInfo(yt, tab).relatedItems.filterIsInstance<PlaylistInfoItem>().map {
                    DesktopAlbum(it.name.orEmpty(), it.url.orEmpty(), it.thumbnails.maxByOrNull { t -> t.width }?.url, it.uploaderName.orEmpty())
                }.distinctBy { it.url }.take(15)
            }.getOrDefault(emptyList())
        }.orEmpty()
        val playlists = playlistsTab?.let { tab ->
            runCatching {
                ChannelTabInfo.getInfo(yt, tab).relatedItems.filterIsInstance<PlaylistInfoItem>().map {
                    DesktopAlbum(it.name.orEmpty(), it.url.orEmpty(), it.thumbnails.maxByOrNull { t -> t.width }?.url, it.uploaderName.orEmpty())
                }.distinctBy { it.url }.take(15)
            }.getOrDefault(emptyList())
        }.orEmpty()

        DesktopArtistDetails(
            name = info.name.orEmpty().ifBlank { "Unknown Artist" },
            url = info.url.orEmpty().ifBlank { artistUrl },
            avatarUrl = info.avatars.maxByOrNull { it.width }?.url,
            subscriberCount = info.subscriberCount,
            description = info.description.orEmpty().trim(),
            topTracks = topTracks.ifEmpty { videos },
            videos = if (topTracks.isEmpty()) emptyList() else videos,
            albums = albums,
            playlists = playlists
        )
    }

    suspend fun getAlbumDetails(album: DesktopAlbum): DesktopAlbumDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = PlaylistInfo.getInfo(ServiceList.YouTube, album.url)
        val tracks = info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toDesktopTrack() }.distinctBy { it.url }
        DesktopAlbumDetails(
            name = info.name.orEmpty().ifBlank { album.title },
            artist = info.uploaderName.orEmpty().ifBlank { album.uploaderName },
            url = info.url.orEmpty().ifBlank { album.url },
            thumbnailUrl = info.thumbnails.maxByOrNull { it.width }?.url ?: album.thumbnailUrl,
            tracks = tracks
        )
    }

    suspend fun getTrackByUrl(trackUrl: String): DesktopTrack = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, trackUrl)
        DesktopTrack(
            title = info.name.orEmpty().ifBlank { "Unknown Title" },
            artist = info.uploaderName.orEmpty().ifBlank { "Unknown Artist" },
            url = info.url.orEmpty().ifBlank { trackUrl },
            thumbnailUrl = info.thumbnails.maxByOrNull { it.width }?.url,
            durationSeconds = info.duration.coerceAtLeast(0L),
            viewCount = info.viewCount,
            uploaderUrl = info.uploaderUrl?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getRelatedTracks(trackUrl: String): List<DesktopTrack> = withContext(Dispatchers.IO) {
        getCached(relatedCache, trackUrl)?.let { return@withContext it }
        ensureInitialized()
        val result = runCatching {
            val info = StreamInfo.getInfo(ServiceList.YouTube, trackUrl)
            info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toDesktopTrack() }.distinctBy { it.url }.take(15)
        }.getOrDefault(emptyList())
        if (result.isNotEmpty()) putCached(relatedCache, trackUrl, result, 5 * 60_000L, 20)
        result
    }

    suspend fun resolveStream(
        track: DesktopTrack,
        quality: DesktopAudioQuality,
        mode: DesktopPlaybackMode = DesktopPlaybackMode.AUDIO
    ): DesktopResolvedStream = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, track.url)
        val audioStreams = info.audioStreams.filter { !it.content.isNullOrBlank() }
        val muxedVideoStreams = info.videoStreams.filter { vs ->
            !vs.content.isNullOrBlank() &&
                !vs.isVideoOnly &&
                vs.format?.suffix.orEmpty().lowercase(Locale.US) == "mp4"
        }
        val rankedVideo = rankVideoByQuality(muxedVideoStreams, quality)
        val bestVideo = rankedVideo.firstOrNull()
        val hasVideo = bestVideo != null
        val videoLabel = bestVideo?.resolution?.takeIf { it.isNotBlank() }

        val m4aStreams = audioStreams.filter { isM4aCompatible(it) }
        val audioPool = if (m4aStreams.isNotEmpty()) m4aStreams else audioStreams
        val rankedAudio = rankByQuality(audioPool, quality)

        if (mode == DesktopPlaybackMode.VIDEO && bestVideo != null) {
            val fallbacks = (rankedVideo.drop(1).map { it.content } + rankedAudio.map { it.content }).distinct()
            val label = listOfNotNull("MP4", videoLabel).joinToString(" ")
            val audioBitrate = rankedAudio.firstOrNull()?.averageBitrate?.coerceAtLeast(0) ?: 128
            return@withContext DesktopResolvedStream(
                streamUrl = bestVideo.content,
                fallbackUrls = fallbacks,
                contentType = "video/mp4",
                extension = "mp4",
                bitrateKbps = audioBitrate,
                formatLabel = label,
                durationSeconds = info.duration.coerceAtLeast(track.durationSeconds),
                details = DesktopTrackDetails(
                    title = info.name.orEmpty().ifBlank { track.title },
                    artist = info.uploaderName.orEmpty().ifBlank { track.artist },
                    url = info.url.orEmpty().ifBlank { track.url },
                    durationSeconds = info.duration.coerceAtLeast(track.durationSeconds),
                    viewCount = info.viewCount,
                    likeCount = info.likeCount,
                    uploadDate = info.textualUploadDate.orEmpty(),
                    description = info.description?.content.orEmpty(),
                    bitrateKbps = audioBitrate,
                    formatLabel = label,
                    uploaderUrl = info.uploaderUrl?.takeIf { it.isNotBlank() },
                    hasVideo = true,
                    videoQualityLabel = videoLabel
                ),
                sourceLabel = "Video",
                hasVideo = true,
                isVideoStream = true,
                videoQualityLabel = videoLabel
            )
        }

        if (audioStreams.isEmpty()) throw IllegalStateException("No playable audio streams found for \"${track.title}\"")
        val primary = rankedAudio.first()
        val isMp4 = isM4aCompatible(primary)
        val formatSuffix = primary.format?.suffix?.lowercase(Locale.US)?.ifBlank { if (isMp4) "m4a" else "webm" } ?: if (isMp4) "m4a" else "webm"
        val mime = primary.format?.mimeType?.takeIf { it.isNotBlank() } ?: if (isMp4) "audio/mp4" else "audio/webm"
        val bitrate = primary.averageBitrate.coerceAtLeast(0)
        val label = if (isMp4) "M4A" else primary.format?.name?.uppercase(Locale.US).orEmpty().ifBlank { "AUDIO" }
        DesktopResolvedStream(
            streamUrl = primary.content,
            fallbackUrls = rankedAudio.drop(1).map { it.content }.distinct(),
            contentType = mime,
            extension = formatSuffix,
            bitrateKbps = bitrate,
            formatLabel = label,
            durationSeconds = info.duration.coerceAtLeast(track.durationSeconds),
            details = DesktopTrackDetails(
                title = info.name.orEmpty().ifBlank { track.title },
                artist = info.uploaderName.orEmpty().ifBlank { track.artist },
                url = info.url.orEmpty().ifBlank { track.url },
                durationSeconds = info.duration.coerceAtLeast(track.durationSeconds),
                viewCount = info.viewCount,
                likeCount = info.likeCount,
                uploadDate = info.textualUploadDate.orEmpty(),
                description = info.description?.content.orEmpty(),
                bitrateKbps = bitrate,
                formatLabel = label,
                uploaderUrl = info.uploaderUrl?.takeIf { it.isNotBlank() },
                hasVideo = hasVideo,
                videoQualityLabel = videoLabel
            ),
            sourceLabel = "Stream",
            hasVideo = hasVideo,
            isVideoStream = false,
            videoQualityLabel = videoLabel
        )
    }

    private fun rankVideoByQuality(
        streams: List<org.schabi.newpipe.extractor.stream.VideoStream>,
        quality: DesktopAudioQuality
    ): List<org.schabi.newpipe.extractor.stream.VideoStream> {
        fun heightOf(res: String?): Int = res.orEmpty().filter { it.isDigit() }.toIntOrNull() ?: 0
        return when (quality) {
            DesktopAudioQuality.HIGH -> streams.sortedByDescending { heightOf(it.resolution) }
            DesktopAudioQuality.MEDIUM -> streams.sortedBy { abs(heightOf(it.resolution) - 480) }
            DesktopAudioQuality.LOW -> streams.sortedBy { if (heightOf(it.resolution) <= 0) Int.MAX_VALUE else heightOf(it.resolution) }
        }
    }

    private fun isM4aCompatible(stream: AudioStream): Boolean {
        val mime = stream.format?.mimeType.orEmpty().lowercase(Locale.US)
        val suffix = stream.format?.suffix.orEmpty().lowercase(Locale.US)
        return mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") || suffix == "m4a" || suffix == "mp4"
    }

    private fun rankByQuality(streams: List<AudioStream>, quality: DesktopAudioQuality): List<AudioStream> =
        when (quality) {
            DesktopAudioQuality.HIGH -> streams.sortedByDescending { it.averageBitrate }
            DesktopAudioQuality.LOW -> streams.sortedBy { if (it.averageBitrate <= 0) Int.MAX_VALUE else it.averageBitrate }
            DesktopAudioQuality.MEDIUM -> streams.sortedBy {
                val br = if (it.averageBitrate <= 0) 128 else it.averageBitrate
                abs(br - quality.targetBitrateKbps)
            }
        }

    private fun StreamInfoItem.toDesktopTrack(): DesktopTrack = DesktopTrack(
        title = name.orEmpty().ifBlank { "Unknown Title" },
        artist = uploaderName.orEmpty().ifBlank { "Unknown Artist" },
        url = url.orEmpty(),
        thumbnailUrl = thumbnails.maxByOrNull { it.width }?.url,
        durationSeconds = duration.coerceAtLeast(0L),
        viewCount = viewCount,
        uploaderUrl = uploaderUrl?.takeIf { it.isNotBlank() }
    )
}

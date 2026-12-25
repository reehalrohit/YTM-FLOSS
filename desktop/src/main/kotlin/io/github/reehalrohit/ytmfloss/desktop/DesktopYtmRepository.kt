package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-JVM YouTube Music extractor powered by NewPipeExtractor (shared v0.27.1 with Android).
 * Prioritizes M4A/AAC streams for native cross-platform playback in JavaFX MediaPlayer.
 */
object DesktopYtmRepository {
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(DesktopHttpClient.newPipeDownloader, Localization("en", "US"))
                initialized = true
            }
        }
    }

    suspend fun searchSongs(query: String): List<DesktopTrack> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val yt = ServiceList.YouTube
        val handler = yt.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            ""
        )
        val results = SearchInfo.getInfo(yt, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toDesktopTrack() }
            .distinctBy { it.url }
        if (results.isNotEmpty()) return@withContext results

        val fallback = yt.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
            ""
        )
        SearchInfo.getInfo(yt, fallback).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toDesktopTrack() }
            .distinctBy { it.url }
    }

    suspend fun searchArtists(query: String): List<DesktopArtist> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val yt = ServiceList.YouTube
        val handler = yt.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS),
            ""
        )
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
            ?: info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
        val albumsTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.ALBUMS) }

        val topTracks = tracksTab?.let { tab ->
            runCatching {
                ChannelTabInfo.getInfo(yt, tab).relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toDesktopTrack() }
                    .distinctBy { it.url }
                    .take(25)
            }.getOrDefault(emptyList())
        }.orEmpty()

        val albums = albumsTab?.let { tab ->
            runCatching {
                ChannelTabInfo.getInfo(yt, tab).relatedItems
                    .filterIsInstance<PlaylistInfoItem>()
                    .map {
                        DesktopAlbum(
                            title = it.name.orEmpty(),
                            url = it.url.orEmpty(),
                            thumbnailUrl = it.thumbnails.maxByOrNull { t -> t.width }?.url,
                            uploaderName = it.uploaderName.orEmpty()
                        )
                    }
                    .distinctBy { it.url }
                    .take(15)
            }.getOrDefault(emptyList())
        }.orEmpty()

        DesktopArtistDetails(
            name = info.name.orEmpty().ifBlank { "Unknown Artist" },
            url = info.url.orEmpty().ifBlank { artistUrl },
            avatarUrl = info.avatars.maxByOrNull { it.width }?.url,
            subscriberCount = info.subscriberCount,
            description = info.description.orEmpty().trim(),
            topTracks = topTracks,
            albums = albums
        )
    }

    suspend fun getRelatedTracks(trackUrl: String): List<DesktopTrack> = withContext(Dispatchers.IO) {
        ensureInitialized()
        runCatching {
            val info = StreamInfo.getInfo(ServiceList.YouTube, trackUrl)
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toDesktopTrack() }
                .distinctBy { it.url }
                .take(15)
        }.getOrDefault(emptyList())
    }

    suspend fun resolveStream(
        track: DesktopTrack,
        quality: DesktopAudioQuality
    ): DesktopResolvedStream = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, track.url)
        val audioStreams = info.audioStreams.filter { !it.content.isNullOrBlank() }
        if (audioStreams.isEmpty()) {
            throw IllegalStateException("No playable audio streams found for \"${track.title}\"")
        }

        // JavaFX MediaPlayer natively plays M4A (AAC/MP4) across Windows, macOS, and Linux
        val m4aStreams = audioStreams.filter { isM4aCompatible(it) }
        val pool = if (m4aStreams.isNotEmpty()) m4aStreams else audioStreams
        val ranked = rankByQuality(pool, quality)
        val primary = ranked.first()
        val isMp4 = isM4aCompatible(primary)
        val formatSuffix = primary.format?.suffix?.lowercase(Locale.US)?.ifBlank { if (isMp4) "m4a" else "webm" }
            ?: if (isMp4) "m4a" else "webm"
        val mime = primary.format?.mimeType?.takeIf { it.isNotBlank() }
            ?: if (isMp4) "audio/mp4" else "audio/webm"

        DesktopResolvedStream(
            streamUrl = primary.content,
            fallbackUrls = ranked.drop(1).map { it.content }.distinct(),
            contentType = mime,
            extension = formatSuffix,
            bitrateKbps = primary.averageBitrate.coerceAtLeast(0),
            formatLabel = if (isMp4) "M4A" else primary.format?.name?.uppercase(Locale.US).orEmpty().ifBlank { "AUDIO" },
            durationSeconds = info.duration.coerceAtLeast(track.durationSeconds)
        )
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

package io.github.reehalrohit.ytmfloss.data

import androidx.core.text.HtmlCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale

data class TrackItem(
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long = -1L,
    val uploaderUrl: String? = null
)

data class ArtistItem(
    val name: String,
    val url: String,
    val avatarUrl: String?,
    val subscriberCount: Long,
    val description: String
)

data class AlbumItem(
    val title: String,
    val url: String,
    val thumbnailUrl: String?,
    val uploaderName: String,
    val streamCount: Long
)

data class ArtistDetails(
    val name: String,
    val url: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long,
    val isVerified: Boolean,
    val description: String,
    val topTracks: List<TrackItem>,
    val albums: List<AlbumItem>,
    val videos: List<TrackItem>,
    val playlists: List<AlbumItem>
)

data class AlbumDetails(
    val name: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String?,
    val tracks: List<TrackItem>
)

data class TrackDetails(
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val likeCount: Long,
    val uploadDate: String,
    val description: String,
    val audioBitrateKbps: Int,
    val audioFormat: String,
    val uploaderUrl: String? = null,
    val hasVideo: Boolean = false,
    val videoQualityLabel: String? = null
)

data class AudioStreamCandidate(
    val url: String,
    val bitrateKbps: Int,
    val formatName: String
)

data class VideoStreamCandidate(
    val url: String,
    val heightPx: Int,
    val resolutionLabel: String,
    val isMuxed: Boolean,
    val isMp4: Boolean = true
)

data class ResolvedPlayback(
    val streamUrl: String,
    val details: TrackDetails,
    val relatedTracks: List<TrackItem>,
    val fallbackStreams: List<AudioStreamCandidate> = emptyList(),
    val videoStreamUrl: String? = null,
    val videoQualityLabel: String? = null,
    val videoIsMuxed: Boolean = true
)

data class HomeFeed(
    val regionalCharts: List<TrackItem>,
    val globalCharts: List<TrackItem>,
    val quickPicks: List<TrackItem>
)

class YtMusicRepository {

    init {
        ensureNewPipeInitialized()
    }

    suspend fun loadHomeFeed(
        region: ChartRegion = AppSettings.SUPPORTED_REGIONS.first(),
        forceRefresh: Boolean = false
    ): HomeFeed = coroutineScope {
        if (!forceRefresh) {
            homeFeedCache.get(region.code)?.let { return@coroutineScope it }
        }
        val regionalDeferred = async {
            runCatchingCancellable {
                val playlistUrl = region.playlistUrl
                if (playlistUrl != null) {
                    getChartTracks(
                        playlistUrl = playlistUrl,
                        fallbackQuery = region.fallbackQuery
                    )
                } else {
                    searchSongs(region.fallbackQuery)
                }
            }
        }
        val globalDeferred = async {
            runCatchingCancellable {
                getChartTracks(
                    playlistUrl = AppSettings.GLOBAL_CHART_URL,
                    fallbackQuery = AppSettings.GLOBAL_CHART_FALLBACK
                )
            }
        }
        val quickPicksDeferred = async {
            runCatchingCancellable {
                searchSongs(region.quickPicksQuery).take(12)
            }
        }

        val regionalRes = regionalDeferred.await()
        val globalRes = globalDeferred.await()
        val quickRes = quickPicksDeferred.await()

        val regionalTracks = regionalRes.getOrDefault(emptyList()).take(20)
        val globalTracks = globalRes.getOrDefault(emptyList()).take(20)
        val quickTracks = quickRes.getOrDefault(emptyList())

        if (regionalTracks.isEmpty() && globalTracks.isEmpty() && quickTracks.isEmpty()) {
            val failure = regionalRes.exceptionOrNull()
                ?: globalRes.exceptionOrNull()
                ?: quickRes.exceptionOrNull()
            if (failure != null) throw mapReadableError(failure)
        }

        val feed = HomeFeed(
            regionalCharts = regionalTracks,
            globalCharts = globalTracks,
            quickPicks = quickTracks
        )
        if (regionalTracks.isNotEmpty() || globalTracks.isNotEmpty() || quickTracks.isNotEmpty()) {
            homeFeedCache.put(region.code, feed)
        }
        feed
    }

    suspend fun getChartTracks(
        playlistUrl: String,
        fallbackQuery: String
    ): List<TrackItem> = withContext(Dispatchers.IO) {
        val playlistResult = runCatchingCancellable {
            val playlistInfo = PlaylistInfo.getInfo(ServiceList.YouTube, playlistUrl)
            playlistInfo.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toTrackItem() }
                .distinctBy { it.url }
        }

        val fromPlaylist = playlistResult.getOrNull().orEmpty()
        if (fromPlaylist.isNotEmpty()) {
            fromPlaylist
        } else {
            runCatchingCancellable { searchSongs(fallbackQuery) }
                .getOrElse { fallbackError ->
                    throw playlistResult.exceptionOrNull() ?: fallbackError
                }
        }
    }

    suspend fun getPlaylistTracks(playlistUrl: String): List<TrackItem> =
        withContext(Dispatchers.IO) {
            try {
                val playlistInfo = PlaylistInfo.getInfo(ServiceList.YouTube, playlistUrl)
                playlistInfo.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toTrackItem() }
                    .distinctBy { it.url }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                throw mapReadableError(t)
            }
        }

    suspend fun getAlbumDetails(album: AlbumItem): AlbumDetails =
        withContext(Dispatchers.IO) {
            try {
                val info = PlaylistInfo.getInfo(ServiceList.YouTube, album.url)
                val tracks = info.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toTrackItem() }
                    .distinctBy { it.url }
                AlbumDetails(
                    name = info.name.orEmpty().ifBlank { album.title },
                    artist = info.uploaderName.orEmpty().ifBlank { album.uploaderName },
                    url = info.url.orEmpty().ifBlank { album.url },
                    thumbnailUrl = info.thumbnails.maxByOrNull { it.width }?.url ?: album.thumbnailUrl,
                    tracks = tracks
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                throw mapReadableError(t)
            }
        }

    suspend fun searchSongs(query: String): List<TrackItem> = withContext(Dispatchers.IO) {
        try {
            val youtube = ServiceList.YouTube
            val handler = youtube.searchQHFactory.fromQuery(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                ""
            )
            val searchInfo = SearchInfo.getInfo(youtube, handler)

            searchInfo.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toTrackItem() }
                .distinctBy { it.url }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw mapReadableError(t)
        }
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val key = trimmed.lowercase(Locale.US)
        suggestionCache.get(key)?.let { return@withContext it }
        val results = runCatchingCancellable {
            ServiceList.YouTube.suggestionExtractor
                .suggestionList(trimmed)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(8)
        }.getOrDefault(emptyList())
        if (results.isNotEmpty()) {
            suggestionCache.put(key, results)
        }
        results
    }

    suspend fun searchArtists(query: String): List<ArtistItem> = withContext(Dispatchers.IO) {
        try {
            val youtube = ServiceList.YouTube
            val musicHandler = youtube.searchQHFactory.fromQuery(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS),
                ""
            )
            val musicResults = runCatchingCancellable {
                SearchInfo.getInfo(youtube, musicHandler).relatedItems
                    .filterIsInstance<ChannelInfoItem>()
                    .map { it.toArtistItem() }
                    .distinctBy { it.url }
            }.getOrDefault(emptyList())

            if (musicResults.isNotEmpty()) {
                musicResults
            } else {
                val channelHandler = youtube.searchQHFactory.fromQuery(
                    query,
                    listOf(YoutubeSearchQueryHandlerFactory.CHANNELS),
                    ""
                )
                SearchInfo.getInfo(youtube, channelHandler).relatedItems
                    .filterIsInstance<ChannelInfoItem>()
                    .map { it.toArtistItem() }
                    .distinctBy { it.url }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw mapReadableError(t)
        }
    }

    suspend fun getArtistDetails(artistUrl: String, forceRefresh: Boolean = false): ArtistDetails =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                artistCache.get(artistUrl)?.let { return@withContext it }
            }
            try {
            val youtube = ServiceList.YouTube
            val info = ChannelInfo.getInfo(youtube, artistUrl)
            val tabs = info.tabs

            val tracksTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.TRACKS) }
            val videosTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
            val albumsTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.ALBUMS) }
            val playlistsTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.PLAYLISTS) }

            val (topTracks, videos, albums, playlists) = coroutineScope {
                val tracksDeferred = async {
                    tracksTab?.let { tab ->
                        runCatchingCancellable {
                            ChannelTabInfo.getInfo(youtube, tab).relatedItems
                                .filterIsInstance<StreamInfoItem>()
                                .map { it.toTrackItem() }
                                .distinctBy { it.url }
                                .take(25)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val videosDeferred = async {
                    videosTab?.let { tab ->
                        runCatchingCancellable {
                            ChannelTabInfo.getInfo(youtube, tab).relatedItems
                                .filterIsInstance<StreamInfoItem>()
                                .map { it.toTrackItem() }
                                .distinctBy { it.url }
                                .take(25)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val albumsDeferred = async {
                    albumsTab?.let { tab ->
                        runCatchingCancellable {
                            ChannelTabInfo.getInfo(youtube, tab).relatedItems
                                .filterIsInstance<PlaylistInfoItem>()
                                .map { it.toAlbumItem() }
                                .distinctBy { it.url }
                                .take(20)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val playlistsDeferred = async {
                    playlistsTab?.let { tab ->
                        runCatchingCancellable {
                            ChannelTabInfo.getInfo(youtube, tab).relatedItems
                                .filterIsInstance<PlaylistInfoItem>()
                                .map { it.toAlbumItem() }
                                .distinctBy { it.url }
                                .take(20)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                listOf(
                    tracksDeferred.await(),
                    videosDeferred.await(),
                    albumsDeferred.await(),
                    playlistsDeferred.await()
                )
            }

            @Suppress("UNCHECKED_CAST")
            val resolvedTopTracks = (topTracks as List<TrackItem>).ifEmpty { videos as List<TrackItem> }
            @Suppress("UNCHECKED_CAST")
            val resolvedVideos = videos as List<TrackItem>
            @Suppress("UNCHECKED_CAST")
            val resolvedAlbums = albums as List<AlbumItem>
            @Suppress("UNCHECKED_CAST")
            val resolvedPlaylists = playlists as List<AlbumItem>

            val details = ArtistDetails(
                name = info.name.orEmpty().ifBlank { "Unknown Artist" },
                url = info.url.orEmpty().ifBlank { artistUrl },
                avatarUrl = info.avatars.maxByOrNull { it.width }?.url,
                bannerUrl = info.banners.maxByOrNull { it.width }?.url,
                subscriberCount = info.subscriberCount,
                isVerified = info.isVerified,
                description = info.description.orEmpty().trim(),
                topTracks = resolvedTopTracks,
                albums = resolvedAlbums,
                videos = if (resolvedTopTracks === resolvedVideos) emptyList() else resolvedVideos,
                playlists = resolvedPlaylists
            )
            artistCache.put(artistUrl, details)
            if (details.url != artistUrl) artistCache.put(details.url, details)
            details
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw mapReadableError(t)
        }
    }

    suspend fun resolvePlayback(
        track: TrackItem,
        audioQuality: AudioQuality = AudioQuality.HIGH,
        useCache: Boolean = true,
        preferAlternateClient: Boolean = false,
        excludeStreamUrls: Set<String> = emptySet(),
        excludeSources: Set<String> = emptySet()
    ): ResolvedPlayback = withContext(Dispatchers.IO) {
        val cacheKey = playbackCacheKey(track.url, audioQuality)
        if (useCache && !preferAlternateClient && excludeStreamUrls.isEmpty() && excludeSources.isEmpty()) {
            playbackCache.get(cacheKey)?.let { cached ->
                if (!InnerTubeStreamFallback.isStreamUrlExpiringSoon(cached.streamUrl)) {
                    return@withContext cached
                }
                playbackCache.remove(cacheKey)
            }
        }

        // Direct open-catalog playback for Audius tracks
        if (MultiSourceResolver.isAudiusUrl(track.url)) {
            val audius = MultiSourceResolver.resolveAudiusForTrack(track)
                ?: throw IllegalStateException("Could not load Audius stream")
            val resolved = MultiSourceResolver.toResolvedPlayback(track, audius)
            playbackCache.put(cacheKey, resolved)
            return@withContext resolved
        }

        val triedUrls = mutableSetOf(track.url)
        var primaryError: Throwable? = null

        // Tier 1: Direct extraction via NewPipeExtractor (skipped when retrying with alternate client)
        if (!preferAlternateClient) {
            val primaryResult = runCatchingCancellable {
                resolveDirectViaNewPipe(
                    track = track,
                    audioQuality = audioQuality,
                    targetUrl = track.url,
                    formatSuffix = null,
                    excludeStreamUrls = excludeStreamUrls
                )
            }
            primaryResult.getOrNull()?.let { resolved ->
                playbackCache.put(cacheKey, resolved)
                return@withContext resolved
            }

            primaryError = primaryResult.exceptionOrNull()
            if (primaryError is ReCaptchaException) {
                throw mapReadableError(primaryError)
            }
        }

        // Tier 2: InnerTube alternate clients (ANDROID 2AMB / IOS 2AMB / ANDROID_MUSIC / ANDROID_VR / VISIONOS) + redirect follow
        val videoId = YtAccountStore.extractVideoIdFromUrl(track.url)
        if (!videoId.isNullOrBlank()) {
            val outcome = InnerTubeStreamFallback.resolve(
                videoId = videoId,
                quality = audioQuality,
                excludeStreamUrls = excludeStreamUrls
            )
            when (outcome) {
                is InnerTubePlayerOutcome.Redirected -> {
                    val redirectUrl = "https://www.youtube.com/watch?v=${outcome.replacementVideoId}"
                    triedUrls.add(redirectUrl)
                    val redirectedInnerTube = InnerTubeStreamFallback.resolve(
                        videoId = outcome.replacementVideoId,
                        quality = audioQuality,
                        excludeStreamUrls = excludeStreamUrls
                    ) as? InnerTubePlayerOutcome.StreamFound
                    if (redirectedInnerTube != null) {
                        val resolved = redirectedInnerTube.toResolvedPlayback(track, redirectUrl)
                        playbackCache.put(cacheKey, resolved)
                        return@withContext resolved
                    }
                    val redirected = runCatchingCancellable {
                        resolveDirectViaNewPipe(
                            track = track,
                            audioQuality = audioQuality,
                            targetUrl = redirectUrl,
                            formatSuffix = null,
                            excludeStreamUrls = excludeStreamUrls
                        )
                    }.getOrNull()
                    if (redirected != null) {
                        playbackCache.put(cacheKey, redirected)
                        return@withContext redirected
                    }
                }
                is InnerTubePlayerOutcome.StreamFound -> {
                    val resolved = outcome.toResolvedPlayback(track, track.url)
                    playbackCache.put(cacheKey, resolved)
                    return@withContext resolved
                }
                null -> Unit
            }
        }

        // Tier 3: Piped public federated instances fallback (zero PO-token issues)
        if (!videoId.isNullOrBlank()) {
            if ("Piped" !in excludeSources) {
                val viaPiped = MultiSourceResolver.resolveViaPiped(
                    videoId = videoId,
                    quality = audioQuality,
                    excludeStreamUrls = excludeStreamUrls
                )
                if (viaPiped != null) {
                    val resolved = MultiSourceResolver.toResolvedPlayback(track, viaPiped)
                    playbackCache.put(cacheKey, resolved)
                    return@withContext resolved
                }
            }

            // Tier 4: Invidious public federated instances fallback (proxied via local=true)
            if ("Invidious" !in excludeSources) {
                val viaInvidious = MultiSourceResolver.resolveViaInvidious(
                    videoId = videoId,
                    quality = audioQuality,
                    excludeStreamUrls = excludeStreamUrls
                )
                if (viaInvidious != null) {
                    val resolved = MultiSourceResolver.toResolvedPlayback(track, viaInvidious)
                    playbackCache.put(cacheKey, resolved)
                    return@withContext resolved
                }
            }
        }

        // Tier 5: Alternate YouTube upload search fallback when the original ID is UNPLAYABLE / blocked
        val alternate = resolveViaAlternateUpload(
            track = track,
            audioQuality = audioQuality,
            triedUrls = triedUrls,
            preferAlternateClient = preferAlternateClient,
            excludeStreamUrls = excludeStreamUrls
        )
        if (alternate != null) {
            playbackCache.put(cacheKey, alternate)
            return@withContext alternate
        }

        // Tier 6: Audius Open Audio Protocol match fallback
        if ("Audius" !in excludeSources) {
            val viaAudius = MultiSourceResolver.resolveAudiusForTrack(track)
            if (viaAudius != null) {
                val resolved = MultiSourceResolver.toResolvedPlayback(track, viaAudius)
                playbackCache.put(cacheKey, resolved)
                return@withContext resolved
            }
        }

        throw mapReadableError(primaryError ?: IllegalStateException("No playable audio stream found"))
    }

    private fun resolveDirectViaNewPipe(
        track: TrackItem,
        audioQuality: AudioQuality,
        targetUrl: String,
        formatSuffix: String?,
        excludeStreamUrls: Set<String> = emptySet()
    ): ResolvedPlayback {
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, targetUrl)
        val rawCandidates = streamInfo.audioStreams
            .filter { !it.content.isNullOrBlank() }
            .map { stream ->
                AudioStreamCandidate(
                    url = InnerTubeStreamFallback.ensureCpnParam(stream.content),
                    bitrateKbps = stream.averageBitrate,
                    formatName = stream.format?.name ?: "AUDIO"
                )
            }
        val ordered = orderAudioCandidates(
            candidates = rawCandidates,
            quality = audioQuality,
            excludeUrls = excludeStreamUrls
        )
        if (ordered.isEmpty()) {
            throw IllegalStateException("No playable audio stream found")
        }
        val selectedAudio = ordered.first()
        val fallbacks = ordered.drop(1).take(3)

        val videoCandidates = buildList {
            streamInfo.videoStreams
                .filter { !it.content.isNullOrBlank() }
                .forEach { vs ->
                    val h = vs.height.coerceAtLeast(0)
                    val isMp4 = vs.format?.name?.contains("MPEG_4", ignoreCase = true) == true ||
                        vs.format?.suffix?.equals("mp4", ignoreCase = true) == true
                    add(
                        VideoStreamCandidate(
                            url = InnerTubeStreamFallback.ensureCpnParam(vs.content),
                            heightPx = h,
                            resolutionLabel = vs.getResolution().orEmpty().ifBlank { if (h > 0) "${h}p" else "Video" },
                            isMuxed = true,
                            isMp4 = isMp4
                        )
                    )
                }
            streamInfo.videoOnlyStreams
                .filter { !it.content.isNullOrBlank() }
                .forEach { vs ->
                    val h = vs.height.coerceAtLeast(0)
                    val isMp4 = vs.format?.name?.contains("MPEG_4", ignoreCase = true) == true ||
                        vs.format?.suffix?.equals("mp4", ignoreCase = true) == true
                    add(
                        VideoStreamCandidate(
                            url = InnerTubeStreamFallback.ensureCpnParam(vs.content),
                            heightPx = h,
                            resolutionLabel = vs.getResolution().orEmpty().ifBlank { if (h > 0) "${h}p" else "Video" },
                            isMuxed = false,
                            isMp4 = isMp4
                        )
                    )
                }
        }
        val selectedVideo = pickBestVideoStream(videoCandidates, audioQuality, excludeStreamUrls)

        val rawDescription = streamInfo.description?.content.orEmpty()
        val cleanDescription = if (rawDescription.isNotBlank()) {
            HtmlCompat.fromHtml(rawDescription, HtmlCompat.FROM_HTML_MODE_COMPACT)
                .toString()
                .trim()
        } else {
            "No description available."
        }

        val relatedTracks = streamInfo.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toTrackItem() }
            .filter { it.url != track.url && it.url != targetUrl }
            .distinctBy { it.url }
            .take(20)

        val baseFormat = selectedAudio.formatName
        val details = TrackDetails(
            title = if (formatSuffix != null) track.title else streamInfo.name.orEmpty().ifBlank { track.title },
            artist = if (formatSuffix != null) track.artist else streamInfo.uploaderName.orEmpty().ifBlank { track.artist },
            url = streamInfo.url.orEmpty().ifBlank { targetUrl },
            thumbnailUrl = if (formatSuffix != null) {
                track.thumbnailUrl ?: streamInfo.thumbnails.maxByOrNull { it.width }?.url
            } else {
                streamInfo.thumbnails.maxByOrNull { it.width }?.url ?: track.thumbnailUrl
            },
            durationSeconds = if (streamInfo.duration > 0) streamInfo.duration else track.durationSeconds,
            viewCount = streamInfo.viewCount,
            likeCount = streamInfo.likeCount,
            uploadDate = streamInfo.textualUploadDate.orEmpty().ifBlank { "Unknown" },
            description = cleanDescription,
            audioBitrateKbps = selectedAudio.bitrateKbps,
            audioFormat = if (formatSuffix != null) "$baseFormat • $formatSuffix" else baseFormat,
            uploaderUrl = track.uploaderUrl ?: streamInfo.uploaderUrl?.ifBlank { null },
            hasVideo = selectedVideo != null,
            videoQualityLabel = selectedVideo?.resolutionLabel
        )

        return ResolvedPlayback(
            streamUrl = selectedAudio.url,
            details = details,
            relatedTracks = relatedTracks,
            fallbackStreams = fallbacks,
            videoStreamUrl = selectedVideo?.url,
            videoQualityLabel = selectedVideo?.resolutionLabel,
            videoIsMuxed = selectedVideo?.isMuxed ?: true
        )
    }

    private suspend fun resolveViaAlternateUpload(
        track: TrackItem,
        audioQuality: AudioQuality,
        triedUrls: MutableSet<String>,
        preferAlternateClient: Boolean = false,
        excludeStreamUrls: Set<String> = emptySet()
    ): ResolvedPlayback? {
        val cleanTitle = LyricsRepository.cleanQueryText(track.title)
        val cleanArtist = LyricsRepository.cleanArtistText(track.artist)
        val query = "$cleanTitle $cleanArtist".trim()
        if (query.isBlank()) return null

        val youtube = ServiceList.YouTube
        val filters = listOf(
            YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
            YoutubeSearchQueryHandlerFactory.VIDEOS
        )
        for (filter in filters) {
            val candidates = runCatchingCancellable {
                val handler = youtube.searchQHFactory.fromQuery(query, listOf(filter), "")
                SearchInfo.getInfo(youtube, handler).relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toTrackItem() }
            }.getOrDefault(emptyList())

            val ranked = candidates
                .filter { it.url !in triedUrls }
                .map { candidate -> candidate to scoreFallbackCandidate(track, candidate) }
                .filter { (_, score) -> score >= MIN_FALLBACK_SCORE }
                .sortedByDescending { (_, score) -> score }
                .take(3)

            for ((candidate, _) in ranked) {
                triedUrls.add(candidate.url)
                val candidateId = YtAccountStore.extractVideoIdFromUrl(candidate.url)
                if (preferAlternateClient && !candidateId.isNullOrBlank()) {
                    val viaInnerTube = InnerTubeStreamFallback.resolve(
                        videoId = candidateId,
                        quality = audioQuality,
                        excludeStreamUrls = excludeStreamUrls
                    ) as? InnerTubePlayerOutcome.StreamFound
                    if (viaInnerTube != null) {
                        return viaInnerTube.toResolvedPlayback(track, candidate.url, formatSuffix = "Alt source")
                    }
                }

                val viaNewPipe = runCatchingCancellable {
                    resolveDirectViaNewPipe(
                        track = track,
                        audioQuality = audioQuality,
                        targetUrl = candidate.url,
                        formatSuffix = "Alt source",
                        excludeStreamUrls = excludeStreamUrls
                    )
                }.getOrNull()
                if (viaNewPipe != null) return viaNewPipe

                if (!preferAlternateClient && !candidateId.isNullOrBlank()) {
                    val viaInnerTube = InnerTubeStreamFallback.resolve(
                        videoId = candidateId,
                        quality = audioQuality,
                        excludeStreamUrls = excludeStreamUrls
                    ) as? InnerTubePlayerOutcome.StreamFound
                    if (viaInnerTube != null) {
                        return viaInnerTube.toResolvedPlayback(track, candidate.url, formatSuffix = "Alt source")
                    }
                }
            }
        }
        return null
    }

    private fun InnerTubePlayerOutcome.StreamFound.toResolvedPlayback(
        track: TrackItem,
        sourceUrl: String,
        formatSuffix: String? = null
    ): ResolvedPlayback {
        val label = if (formatSuffix != null) "$audioFormat • $formatSuffix" else "$audioFormat • $clientLabel"
        return ResolvedPlayback(
            streamUrl = streamUrl,
            details = TrackDetails(
                title = if (formatSuffix != null) track.title else title ?: track.title,
                artist = if (formatSuffix != null) track.artist else artist ?: track.artist,
                url = sourceUrl,
                thumbnailUrl = track.thumbnailUrl ?: thumbnailUrl,
                durationSeconds = if (durationSeconds > 0L) durationSeconds else track.durationSeconds,
                viewCount = if (viewCount >= 0L) viewCount else track.viewCount,
                likeCount = -1L,
                uploadDate = "Unknown",
                description = "Stream resolved via alternate YouTube client ($clientLabel).",
                audioBitrateKbps = bitrateKbps,
                audioFormat = label,
                uploaderUrl = track.uploaderUrl,
                hasVideo = !videoStreamUrl.isNullOrBlank(),
                videoQualityLabel = videoQualityLabel
            ),
            relatedTracks = emptyList(),
            fallbackStreams = fallbackStreams,
            videoStreamUrl = videoStreamUrl,
            videoQualityLabel = videoQualityLabel,
            videoIsMuxed = videoIsMuxed
        )
    }

    private fun pickCardThumbnail(thumbnails: List<org.schabi.newpipe.extractor.Image>): String? {
        if (thumbnails.isEmpty()) return null
        // Prefer crisp medium-res art (~320–640px) for list rows & square cards instead of huge 1280px+ images
        val preferred = thumbnails
            .filter { it.width in 300..640 && !it.url.isNullOrBlank() }
            .maxByOrNull { it.width }
        return preferred?.url
            ?: thumbnails.filter { it.width > 0 && !it.url.isNullOrBlank() }.minByOrNull { it.width }?.url
            ?: thumbnails.maxByOrNull { it.width }?.url
    }

    private fun StreamInfoItem.toTrackItem(): TrackItem = TrackItem(
        title = name.orEmpty().ifBlank { "Unknown Title" },
        artist = uploaderName.orEmpty().ifBlank { "Unknown Artist" },
        url = url,
        thumbnailUrl = pickCardThumbnail(thumbnails),
        durationSeconds = duration,
        viewCount = viewCount,
        uploaderUrl = uploaderUrl?.ifBlank { null }
    )

    private fun ChannelInfoItem.toArtistItem(): ArtistItem = ArtistItem(
        name = name.orEmpty().ifBlank { "Unknown Artist" },
        url = url,
        avatarUrl = pickCardThumbnail(thumbnails),
        subscriberCount = subscriberCount,
        description = description.orEmpty().trim()
    )

    private fun PlaylistInfoItem.toAlbumItem(): AlbumItem = AlbumItem(
        title = name.orEmpty().ifBlank { "Untitled" },
        url = url,
        thumbnailUrl = pickCardThumbnail(thumbnails),
        uploaderName = uploaderName.orEmpty(),
        streamCount = streamCount
    )

    companion object {
        private val initLock = Any()

        private val homeFeedCache = TtlLruCache<String, HomeFeed>(
            maxEntries = 6,
            ttlMs = 5 * 60 * 1000L
        )
        private val artistCache = TtlLruCache<String, ArtistDetails>(
            maxEntries = 16,
            ttlMs = 5 * 60 * 1000L
        )
        private val playbackCache = TtlLruCache<String, ResolvedPlayback>(
            maxEntries = 24,
            ttlMs = 15 * 60 * 1000L
        )
        private val suggestionCache = TtlLruCache<String, List<String>>(
            maxEntries = 32,
            ttlMs = 5 * 60 * 1000L
        )

        private fun playbackCacheKey(trackUrl: String, quality: AudioQuality): String =
            "$trackUrl|${quality.name}"

        fun hasCachedPlayback(trackUrl: String, quality: AudioQuality): Boolean {
            val cached = playbackCache.get(playbackCacheKey(trackUrl, quality)) ?: return false
            if (InnerTubeStreamFallback.isStreamUrlExpiringSoon(cached.streamUrl)) {
                playbackCache.remove(playbackCacheKey(trackUrl, quality))
                return false
            }
            return true
        }

        fun invalidatePlaybackCache(trackUrl: String, quality: AudioQuality) {
            playbackCache.remove(playbackCacheKey(trackUrl, quality))
        }

        internal fun pickStreamIndexByQuality(
            bitrates: List<Int>,
            quality: AudioQuality
        ): Int {
            require(bitrates.isNotEmpty()) { "Bitrates list must not be empty" }
            return when (quality) {
                AudioQuality.HIGH -> bitrates.indices.maxByOrNull { bitrates[it] } ?: 0
                AudioQuality.LOW -> bitrates.indices.minByOrNull {
                    if (bitrates[it] > 0) bitrates[it] else Int.MAX_VALUE
                } ?: 0
                AudioQuality.MEDIUM -> bitrates.indices.minByOrNull {
                    kotlin.math.abs((if (bitrates[it] > 0) bitrates[it] else 0) - quality.targetBitrateKbps)
                } ?: 0
            }
        }

        /**
         * Returns candidates ordered with the primary quality pick first, followed immediately
         * by a distinct container/codec format (e.g. M4A after WebM Opus) so HTTP 403 retries
         * can switch formats instantly before re-extracting.
         */
        internal fun orderAudioCandidates(
            candidates: List<AudioStreamCandidate>,
            quality: AudioQuality,
            excludeUrls: Set<String> = emptySet()
        ): List<AudioStreamCandidate> {
            val usable = candidates.filter { it.url.isNotBlank() && it.url !in excludeUrls }
            if (usable.isEmpty()) return emptyList()
            val primaryIdx = pickStreamIndexByQuality(usable.map { it.bitrateKbps }, quality)
            val primary = usable[primaryIdx]
            val remaining = usable.filterIndexed { idx, _ -> idx != primaryIdx }
            val differentFormat = remaining.filter {
                !it.formatName.equals(primary.formatName, ignoreCase = true)
            }.sortedByDescending { it.bitrateKbps }
            val sameFormat = remaining.filter {
                it.formatName.equals(primary.formatName, ignoreCase = true)
            }.sortedByDescending { it.bitrateKbps }
            return listOf(primary) + differentFormat + sameFormat
        }

        /**
         * Selects the best video stream for [quality]. Prefers muxed MP4 (H.264 + AAC) streams
         * for rock-solid compatibility; falls back to video-only adaptive MP4 paired with audio.
         * Targets <=360p (LOW), <=480p (MEDIUM), <=720p (HIGH).
         */
        internal fun pickBestVideoStream(
            candidates: List<VideoStreamCandidate>,
            quality: AudioQuality,
            excludeUrls: Set<String> = emptySet()
        ): VideoStreamCandidate? {
            val usable = candidates.filter { it.url.isNotBlank() && it.url !in excludeUrls }
            if (usable.isEmpty()) return null
            val targetMaxHeight = when (quality) {
                AudioQuality.LOW -> 360
                AudioQuality.MEDIUM -> 480
                AudioQuality.HIGH -> 720
            }
            val muxedPool = usable.filter { it.isMuxed }
            val pool = when {
                muxedPool.any { it.isMp4 } -> muxedPool.filter { it.isMp4 }
                muxedPool.isNotEmpty() -> muxedPool
                usable.any { it.isMp4 } -> usable.filter { it.isMp4 }
                else -> usable
            }
            val withinTarget = pool.filter { it.heightPx in 1..targetMaxHeight }
            return withinTarget.maxByOrNull { it.heightPx }
                ?: pool.filter { it.heightPx > 0 }.minByOrNull { it.heightPx }
                ?: pool.firstOrNull()
        }

        private fun ensureNewPipeInitialized() {
            synchronized(initLock) {
                if (NewPipe.getDownloader() == null) {
                    val locale = Locale.getDefault()
                    val lang = locale.language.ifBlank { "en" }
                    val country = locale.country.ifBlank { "IN" }
                    NewPipe.init(OkHttpDownloader.getInstance(), Localization(lang, country))
                }
            }
        }

        private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

        internal const val MIN_FALLBACK_SCORE = 0.45

        private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

        private fun normalizeTokens(raw: String): Set<String> = raw
            .lowercase(Locale.US)
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.length >= 2 }
            .toSet()

        /**
         * Scores how closely [candidate] matches [target] (0.0..1.0), or -1.0 if disqualified.
         */
        internal fun scoreFallbackCandidate(target: TrackItem, candidate: TrackItem): Double {
            if (candidate.url.isBlank() || candidate.url == target.url) return -1.0
            val targetTitleTokens = normalizeTokens(LyricsRepository.cleanQueryText(target.title))
            val candTitleTokens = normalizeTokens(LyricsRepository.cleanQueryText(candidate.title))
            if (targetTitleTokens.isEmpty() || candTitleTokens.isEmpty()) return -1.0

            val titleOverlap = targetTitleTokens.count { it in candTitleTokens }.toDouble() /
                targetTitleTokens.size.toDouble()
            if (titleOverlap < 0.5) return -1.0

            val targetArtistTokens = normalizeTokens(LyricsRepository.cleanArtistText(target.artist))
            val candArtistCombined = normalizeTokens(
                "${LyricsRepository.cleanArtistText(candidate.artist)} ${candidate.title}"
            )
            val artistScore = if (targetArtistTokens.isEmpty()) {
                0.5
            } else {
                targetArtistTokens.count { it in candArtistCombined }.toDouble() /
                    targetArtistTokens.size.toDouble()
            }

            val durationScore = if (target.durationSeconds > 0L && candidate.durationSeconds > 0L) {
                val diff = kotlin.math.abs(target.durationSeconds - candidate.durationSeconds)
                when {
                    diff <= 5L -> 1.0
                    diff <= 15L -> 0.85
                    diff <= 30L -> 0.6
                    diff <= 45L -> 0.3
                    else -> 0.0
                }
            } else {
                0.5
            }

            return (titleOverlap * 0.60) + (artistScore * 0.25) + (durationScore * 0.15)
        }

        internal fun mapReadableError(error: Throwable): Throwable = when (error) {
            is ReCaptchaException ->
                IllegalStateException("YouTube rate-limited requests (HTTP 429). Please wait a moment and try again.", error)
            is ContentNotAvailableException ->
                IllegalStateException("This track is currently unavailable on YouTube. Try skipping to the next song.", error)
            else -> {
                val msg = error.message.orEmpty()
                if (msg.contains("UNPLAYABLE", ignoreCase = true) ||
                    msg.contains("This video is not available", ignoreCase = true)
                ) {
                    IllegalStateException("This track is currently unavailable on YouTube. Try skipping to the next song.", error)
                } else {
                    error
                }
            }
        }
    }
}

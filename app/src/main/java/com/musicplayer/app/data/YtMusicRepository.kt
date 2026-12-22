package com.musicplayer.app.data

import androidx.core.text.HtmlCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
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
    val viewCount: Long = -1L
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
    val audioFormat: String
)

data class ResolvedPlayback(
    val streamUrl: String,
    val details: TrackDetails,
    val relatedTracks: List<TrackItem>
)

data class HomeFeed(
    val indiaCharts: List<TrackItem>,
    val globalCharts: List<TrackItem>,
    val quickPicks: List<TrackItem>
)

class YtMusicRepository {

    init {
        ensureNewPipeInitialized()
    }

    suspend fun loadHomeFeed(): HomeFeed = coroutineScope {
        val indiaDeferred = async {
            runCatchingCancellable {
                getChartTracks(
                    playlistUrl = CHART_INDIA_TOP_100,
                    fallbackQuery = "Top Punjabi Hindi Trending Songs India"
                )
            }
        }
        val globalDeferred = async {
            runCatchingCancellable {
                getChartTracks(
                    playlistUrl = CHART_GLOBAL_TOP_100,
                    fallbackQuery = "Top Global Hit Songs Official Audio"
                )
            }
        }
        val quickPicksDeferred = async {
            runCatchingCancellable {
                searchSongs("Latest Punjabi and Bollywood Hit Songs").take(12)
            }
        }

        val indiaRes = indiaDeferred.await()
        val globalRes = globalDeferred.await()
        val quickRes = quickPicksDeferred.await()

        val indiaTracks = indiaRes.getOrDefault(emptyList()).take(20)
        val globalTracks = globalRes.getOrDefault(emptyList()).take(20)
        val quickTracks = quickRes.getOrDefault(emptyList())

        if (indiaTracks.isEmpty() && globalTracks.isEmpty() && quickTracks.isEmpty()) {
            val failure = indiaRes.exceptionOrNull()
                ?: globalRes.exceptionOrNull()
                ?: quickRes.exceptionOrNull()
            if (failure != null) throw mapReadableError(failure)
        }

        HomeFeed(
            indiaCharts = indiaTracks,
            globalCharts = globalTracks,
            quickPicks = quickTracks
        )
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

    suspend fun resolvePlayback(track: TrackItem): ResolvedPlayback = withContext(Dispatchers.IO) {
        try {
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, track.url)
            val bestAudio = streamInfo.audioStreams
                .filter { !it.content.isNullOrBlank() }
                .maxByOrNull { it.averageBitrate }
                ?: throw IllegalStateException("No playable audio stream found")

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
                .filter { it.url != track.url }
                .distinctBy { it.url }
                .take(20)

            val details = TrackDetails(
                title = streamInfo.name.orEmpty().ifBlank { track.title },
                artist = streamInfo.uploaderName.orEmpty().ifBlank { track.artist },
                url = streamInfo.url.orEmpty().ifBlank { track.url },
                thumbnailUrl = streamInfo.thumbnails.maxByOrNull { it.width }?.url ?: track.thumbnailUrl,
                durationSeconds = if (streamInfo.duration > 0) streamInfo.duration else track.durationSeconds,
                viewCount = streamInfo.viewCount,
                likeCount = streamInfo.likeCount,
                uploadDate = streamInfo.textualUploadDate.orEmpty().ifBlank { "Unknown" },
                description = cleanDescription,
                audioBitrateKbps = bestAudio.averageBitrate,
                audioFormat = bestAudio.format?.name ?: "AUDIO"
            )

            ResolvedPlayback(
                streamUrl = bestAudio.content,
                details = details,
                relatedTracks = relatedTracks
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw mapReadableError(t)
        }
    }

    private fun StreamInfoItem.toTrackItem(): TrackItem = TrackItem(
        title = name.orEmpty().ifBlank { "Unknown Title" },
        artist = uploaderName.orEmpty().ifBlank { "Unknown Artist" },
        url = url,
        thumbnailUrl = thumbnails.maxByOrNull { it.width }?.url,
        durationSeconds = duration,
        viewCount = viewCount
    )

    companion object {
        private val initLock = Any()

        // Official YouTube Charts Playlists
        private const val CHART_INDIA_TOP_100 =
            "https://www.youtube.com/playlist?list=PL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq"
        private const val CHART_GLOBAL_TOP_100 =
            "https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"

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

        private fun mapReadableError(error: Throwable): Throwable = when (error) {
            is ReCaptchaException ->
                IllegalStateException("YouTube rate-limited requests (HTTP 429). Please wait a moment and try again.", error)
            else -> error
        }
    }
}

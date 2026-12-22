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
    val regionalCharts: List<TrackItem>,
    val globalCharts: List<TrackItem>,
    val quickPicks: List<TrackItem>
)

class YtMusicRepository {

    init {
        ensureNewPipeInitialized()
    }

    suspend fun loadHomeFeed(
        region: ChartRegion = AppSettings.SUPPORTED_REGIONS.first()
    ): HomeFeed = coroutineScope {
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

        HomeFeed(
            regionalCharts = regionalTracks,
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

    suspend fun resolvePlayback(
        track: TrackItem,
        audioQuality: AudioQuality = AudioQuality.HIGH
    ): ResolvedPlayback = withContext(Dispatchers.IO) {
        try {
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, track.url)
            val validStreams = streamInfo.audioStreams
                .filter { !it.content.isNullOrBlank() }
            if (validStreams.isEmpty()) {
                throw IllegalStateException("No playable audio stream found")
            }
            val selectedIndex = pickStreamIndexByQuality(
                bitrates = validStreams.map { it.averageBitrate },
                quality = audioQuality
            )
            val selectedAudio = validStreams[selectedIndex]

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
                audioBitrateKbps = selectedAudio.averageBitrate,
                audioFormat = selectedAudio.format?.name ?: "AUDIO"
            )

            ResolvedPlayback(
                streamUrl = selectedAudio.content,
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

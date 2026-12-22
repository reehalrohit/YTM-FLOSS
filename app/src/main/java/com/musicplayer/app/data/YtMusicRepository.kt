package com.musicplayer.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class TrackItem(
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long
)

class YtMusicRepository {

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpDownloader.getInstance(), Localization("en", "IN"))
        }
    }

    suspend fun searchSongs(query: String): List<TrackItem> = withContext(Dispatchers.IO) {
        val youtube = ServiceList.YouTube
        val handler = youtube.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            ""
        )
        val searchInfo = SearchInfo.getInfo(youtube, handler)

        searchInfo.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { item ->
                TrackItem(
                    title = item.name,
                    artist = item.uploaderName ?: "Unknown Artist",
                    url = item.url,
                    thumbnailUrl = item.thumbnails.maxByOrNull { it.width }?.url,
                    durationSeconds = item.duration
                )
            }
    }

    suspend fun getBestAudioStreamUrl(trackUrl: String): String? = withContext(Dispatchers.IO) {
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, trackUrl)
        streamInfo.audioStreams
            .filter { !it.content.isNullOrBlank() }
            .maxByOrNull { it.averageBitrate }
            ?.content
    }
}

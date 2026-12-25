package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismUpgradesTest {

    private fun track(url: String, title: String, artist: String, dur: Long = 200L) = TrackItem(
        title = title,
        artist = artist,
        url = url,
        thumbnailUrl = "https://i.ytimg.com/vi/abc123/hqdefault.jpg",
        durationSeconds = dur
    )

    @Test
    fun smartQueueBuilderAvoidsBackToBackSameArtist() {
        val t1 = track("1", "Song 1", "Artist A", 200)
        val t2 = track("2", "Song 2", "Artist A", 205)
        val t3 = track("3", "Song 3", "Artist A", 210)
        val t4 = track("4", "Song 4", "Artist B", 198)
        val t5 = track("5", "Song 5", "Artist C", 202)

        val blended = SmartQueueBuilder.blendQueue(listOf(t1, t2, t3, t4, t5), keepFirst = t1)
        assertEquals("1", blended.first().url)
        assertEquals(5, blended.size)
        // Second track should not be Artist A
        assertTrue(blended[1].artist != "Artist A")
        assertTrue(blended[2].artist != blended[1].artist)
    }

    @Test
    fun dailyMixBuilderCreatesArtistAndDiscoveryMixes() {
        val liked = listOf(
            track("1", "A1", "Diljit"),
            track("2", "A2", "Diljit"),
            track("3", "B1", "Arijit")
        )
        val stats = mapOf(
            "1" to TrackStat("1", "A1", "Diljit", playCount = 10, totalListenMs = 1_800_000L),
            "3" to TrackStat("3", "B1", "Arijit", playCount = 5, totalListenMs = 900_000L)
        )
        val charts = listOf(
            track("4", "C1", "Shubh"),
            track("5", "C2", "AP Dhillon"),
            track("6", "C3", "Karan Aujla")
        )
        val mixes = DailyMixBuilder.buildMixes(stats, liked, emptyList(), charts)
        assertTrue(mixes.isNotEmpty())
        assertEquals("Daily Mix 1", mixes.first().title)
        assertEquals("Diljit", mixes.first().subtitle)
        assertTrue(mixes.any { it.id == "daily_discovery" })
    }

    @Test
    fun contentFilterDetectsAiTracksOnlyWhenEnabled() {
        val ai1 = track("1", "Midnight Rain (AI Generated)", "SynthLab")
        val ai2 = track("2", "Love Song", "Suno AI Studio")
        val real = track("3", "Real Song", "Real Artist")

        assertTrue(ContentFilter.isLikelyAiTrack(ai1))
        assertTrue(ContentFilter.isLikelyAiTrack(ai2))
        assertFalse(ContentFilter.isLikelyAiTrack(real))

        val unfiltered = ContentFilter.filterTracks(listOf(ai1, ai2, real), hideExplicit = false, skipAiSongs = false)
        assertEquals(3, unfiltered.size)

        val filtered = ContentFilter.filterTracks(listOf(ai1, ai2, real), hideExplicit = false, skipAiSongs = true)
        assertEquals(listOf("3"), filtered.map { it.url })
    }

    @Test
    fun netEaseAndLyricsPlusParsersWork() {
        val id = LyricsRepository.parseNetEaseSongId("""{"result":{"songs":[{"id":123456}]}}""")
        assertEquals(123456L, id)

        val ne = LyricsRepository.parseNetEaseLyricResponse("""{"lrc":{"lyric":"[00:01.00]Hello\n[00:05.50]World"}}""")
        assertNotNull(ne)
        assertEquals("NetEase", ne!!.source)
        assertEquals(2, ne.syncedLines.size)

        val lp = LyricsRepository.parseLyricsPlusResponse(
            """{"lyrics":[{"time":1000,"text":"Line 1"},{"time":3500,"text":"Line 2"}]}"""
        )
        assertNotNull(lp)
        assertEquals("LyricsPlus", lp!!.source)
        assertEquals(2, lp.syncedLines.size)
        assertEquals(3500L, lp.syncedLines[1].timeMs)
    }

    @Test
    fun lyricsTranslatorParsesSegments() {
        val parsed = LyricsTranslator.parseTranslateResponse(
            """[[["Hello ","नमस्ते ",null,null,10],["world","दुनिया",null,null,10]],null,"hi"]"""
        )
        assertEquals("Hello world", parsed)
    }

    @Test
    fun artistWikiParsesExtractAndSkipsDisambiguation() {
        val valid = ArtistWikiClient.parseSummaryExtract(
            """{"type":"standard","extract":"Arijit Singh is an Indian playback singer and music composer known for romantic ballads."}"""
        )
        assertNotNull(valid)
        val disambig = ArtistWikiClient.parseSummaryExtract(
            """{"type":"disambiguation","extract":"May refer to multiple artists with the same name across different countries."}"""
        )
        assertNull(disambig)
    }

    @Test
    fun spotifyHistoryImporterMergesBothFormatsAndSkipsShortPlays() {
        val json = """
            [
              {"ts":"2026-12-20T10:00:00Z","master_metadata_track_name":"Track A","master_metadata_album_artist_name":"Artist 1","ms_played":180000},
              {"ts":"2026-12-21T10:00:00Z","master_metadata_track_name":"Track A","master_metadata_album_artist_name":"Artist 1","ms_played":180000},
              {"ts":"2026-12-22T10:00:00Z","master_metadata_track_name":"Skip","master_metadata_album_artist_name":"Artist 1","ms_played":5000},
              {"endTime":"2026-12-23 12:30","trackName":"Track B","artistName":"Artist 2","msPlayed":210000}
            ]
        """.trimIndent()
        val res = SpotifyHistoryImporter.parseAndMerge(json, emptyMap())
        assertEquals(3, res.importedPlays)
        assertEquals(2, res.importedTracks)
        assertEquals(570_000L, res.totalMsAdded)
        assertEquals(2, res.stats["spotify:artist 1|track a"]?.playCount)
    }

    @Test
    fun listeningStatsSummarizeRespectsTimeRanges() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 100L * dayMs
        val stats = mapOf(
            "recent" to TrackStat("recent", "Recent", "A", playCount = 3, totalListenMs = 300_000L, lastPlayedAtMs = now - 2L * dayMs),
            "month" to TrackStat("month", "Month", "B", playCount = 2, totalListenMs = 200_000L, lastPlayedAtMs = now - 15L * dayMs),
            "old" to TrackStat("old", "Old", "C", playCount = 10, totalListenMs = 900_000L, lastPlayedAtMs = now - 60L * dayMs)
        )
        assertEquals(3, ListeningStatsCodec.summarize(stats, StatsTimeRange.LAST_7_DAYS, now).totalPlays)
        assertEquals(5, ListeningStatsCodec.summarize(stats, StatsTimeRange.LAST_30_DAYS, now).totalPlays)
        assertEquals(15, ListeningStatsCodec.summarize(stats, StatsTimeRange.ALL_TIME, now).totalPlays)
    }
}

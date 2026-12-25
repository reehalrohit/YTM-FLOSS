package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockAndStatsTest {

    @Test
    fun sponsorBlockParsesMergesAndFiltersShortSegments() {
        val raw = """
            [
              {"segment": [30.0, 42.5], "category": "music_offtopic"},
              {"segment": [0.0, 12.0], "category": "music_offtopic"},
              {"segment": [10.0, 18.0], "category": "music_offtopic"},
              {"segment": [50.0, 50.2], "category": "music_offtopic"},
              {"segment": [60.0], "category": "music_offtopic"}
            ]
        """.trimIndent()
        val segments = SponsorBlockClient.parseSegments(raw)
        assertEquals(2, segments.size)
        assertEquals(SkipSegment(0L, 18_000L, "music_offtopic"), segments[0])
        assertEquals(SkipSegment(30_000L, 42_500L, "music_offtopic"), segments[1])
    }

    @Test
    fun sponsorBlockFindSegmentRespectsAlreadySkippedAndEndMargin() {
        val segments = listOf(SkipSegment(10_000L, 20_000L, "music_offtopic"))
        assertNull(SponsorBlockClient.findSegmentToSkip(segments, 5_000L, emptySet()))
        assertNotNull(SponsorBlockClient.findSegmentToSkip(segments, 12_000L, emptySet()))
        assertNull(SponsorBlockClient.findSegmentToSkip(segments, 12_000L, setOf(10_000L)))
        assertNull(SponsorBlockClient.findSegmentToSkip(segments, 19_900L, emptySet()))
    }

    @Test
    fun sponsorBlockHandlesMalformedAndBlankJson() {
        assertTrue(SponsorBlockClient.parseSegments("").isEmpty())
        assertTrue(SponsorBlockClient.parseSegments("{bad").isEmpty())
    }

    @Test
    fun listeningStatsRoundTripAndSummary() {
        val trackA = TrackItem("Song A", "Artist 1", "https://yt/a", null, 200L)
        val trackB = TrackItem("Song B", "Artist 1", "https://yt/b", null, 180L)
        val trackC = TrackItem("Song C", "Artist 2", "https://yt/c", null, 0L)

        var map: Map<String, TrackStat> = emptyMap()
        map = ListeningStatsCodec.recordPlay(map, trackA)
        map = ListeningStatsCodec.recordPlay(map, trackA)
        map = ListeningStatsCodec.recordPlay(map, trackB)
        map = ListeningStatsCodec.recordPlay(map, trackC)

        val encoded = ListeningStatsCodec.encode(map)
        val decoded = ListeningStatsCodec.decode(encoded)
        val summary = ListeningStatsCodec.summarize(decoded)

        assertEquals(4, summary.totalPlays)
        assertEquals((200L + 200L + 180L + 180L) * 1000L, summary.totalListenMs)
        assertEquals("Song A", summary.topTracks.first().title)
        assertEquals(2, summary.topTracks.first().playCount)
        assertEquals("Artist 1", summary.topArtists.first().artist)
        assertEquals(3, summary.topArtists.first().playCount)
        assertEquals("12m", ListeningStatsCodec.formatDurationSummary(summary.totalListenMs))
        assertEquals("1h 5m", ListeningStatsCodec.formatDurationSummary(65L * 60_000L))
    }

    @Test
    fun localAudioScannerIdentifiesContentUris() {
        assertTrue(LocalAudioScanner.isLocalContentUri("content://media/external/audio/media/42"))
        assertFalse(LocalAudioScanner.isLocalContentUri("https://music.youtube.com/watch?v=abc"))
    }

    @Test
    fun backupCodecPreservesSponsorBlockAndWifiSettings() {
        val settings = AppSettings(sponsorBlockEnabled = true, wifiOnlyDownloads = true)
        val json = BackupCodec.encodeFullBackup(emptyList(), emptyList(), emptyList(), settings)
        val decoded = BackupCodec.decode(json)
        assertEquals(true, decoded.settings?.sponsorBlockEnabled)
        assertEquals(true, decoded.settings?.wifiOnlyDownloads)
    }
}

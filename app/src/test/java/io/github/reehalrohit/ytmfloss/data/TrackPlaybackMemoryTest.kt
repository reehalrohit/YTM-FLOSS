package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackPlaybackMemoryTest {

    @Test
    fun savesResumeOnlyForLongTracksInMiddleRange() {
        val thirtyMin = 30L * 60_000L
        assertFalse(TrackPlaybackMemoryCodec.shouldSaveResume(60_000L, 4L * 60_000L))
        assertFalse(TrackPlaybackMemoryCodec.shouldSaveResume(5_000L, thirtyMin))
        assertTrue(TrackPlaybackMemoryCodec.shouldSaveResume(600_000L, thirtyMin))
        assertFalse(TrackPlaybackMemoryCodec.shouldSaveResume(29L * 60_000L, thirtyMin))
    }

    @Test
    fun encodesAndDecodesMemoryEntriesWithClamping() {
        val map = mapOf(
            "https://youtu.be/abc" to TrackMemoryEntry(
                resumePositionMs = 120_000L,
                speed = 1.5f,
                pitch = 0.9f,
                updatedAtMs = 1000L
            ),
            "https://youtu.be/default" to TrackMemoryEntry()
        )
        val decoded = TrackPlaybackMemoryCodec.decode(TrackPlaybackMemoryCodec.encode(map))
        assertEquals(1, decoded.size)
        val entry = decoded["https://youtu.be/abc"]!!
        assertEquals(120_000L, entry.resumePositionMs)
        assertEquals(1.5f, entry.speed, 0.001f)
        assertEquals(0.9f, entry.pitch, 0.001f)

        assertEquals(0.25f, TrackPlaybackMemoryCodec.clampSpeed(0.1f), 0.001f)
        assertEquals(3.0f, TrackPlaybackMemoryCodec.clampSpeed(5.0f), 0.001f)
        assertEquals(0.5f, TrackPlaybackMemoryCodec.clampPitch(0.1f), 0.001f)
        assertEquals(2.0f, TrackPlaybackMemoryCodec.clampPitch(3.0f), 0.001f)
    }

    @Test
    fun deduplicatesNoisyTitlesAcrossDifferentUrls() {
        val tracks = listOf(
            TrackItem("So High (Official Video)", "Sidhu Moose Wala - Topic", "https://youtube.com/watch?v=1", null, 200L),
            TrackItem("So High [Lyrics]", "Sidhu Moose Wala", "https://youtu.be/2", null, 200L),
            TrackItem("295", "Sidhu Moose Wala", "https://youtu.be/3", null, 270L)
        )
        assertEquals(1, PlaylistTools.countDuplicates(tracks))
        val deduped = PlaylistTools.deduplicateTracks(tracks)
        assertEquals(2, deduped.size)
        assertEquals("https://youtube.com/watch?v=1", deduped[0].url)
    }

    @Test
    fun csvRoundTripsCommasAndQuotesSafely() {
        val tracks = listOf(
            TrackItem(
                title = "Hello, \"World\"",
                artist = "A, B & C",
                url = "https://youtu.be/xyz",
                thumbnailUrl = "https://img/thumb.jpg",
                durationSeconds = 215L
            )
        )
        val csv = BackupCodec.encodePlaylistCsv(tracks)
        val decoded = BackupCodec.decodePlaylistCsv(csv, "Road Trip")
        assertEquals(1, decoded.playlists.size)
        val pl = decoded.playlists.first()
        assertEquals("Road Trip", pl.name)
        assertEquals(1, pl.tracks.size)
        assertEquals("Hello, \"World\"", pl.tracks[0].title)
        assertEquals("A, B & C", pl.tracks[0].artist)
        assertEquals("https://youtu.be/xyz", pl.tracks[0].url)
        assertEquals(215L, pl.tracks[0].durationSeconds)
        assertEquals("https://img/thumb.jpg", pl.tracks[0].thumbnailUrl)
    }
}

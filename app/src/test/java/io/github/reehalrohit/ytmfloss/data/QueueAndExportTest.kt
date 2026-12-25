package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueAndExportTest {

    private fun sampleTrack(idx: Int, duration: Long = 180L) = TrackItem(
        title = "Track $idx",
        artist = "Artist $idx",
        url = "https://music.youtube.com/watch?v=id_$idx",
        thumbnailUrl = "https://example.com/$idx.jpg",
        durationSeconds = duration,
        viewCount = idx * 100L
    )

    @Test
    fun queueCodecRoundTripAndClamp() {
        val tracks = (0 until 5).map { sampleTrack(it) }
        val json = QueueSnapshotCodec.encode(tracks, currentIndex = 2, positionMs = 45_500L)
        assertNotNull(json)
        val decoded = QueueSnapshotCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(tracks, decoded?.queue)
        assertEquals(2, decoded?.currentIndex)
        assertEquals(45_500L, decoded?.positionMs)
    }

    @Test
    fun queueCodecCapsWindowAroundCurrentIndex() {
        val tracks = (0 until 120).map { sampleTrack(it) }
        val json = QueueSnapshotCodec.encode(tracks, currentIndex = 90, positionMs = 10_000L)
        val decoded = QueueSnapshotCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(QueueSnapshotCodec.MAX_PERSISTED_QUEUE, decoded?.queue?.size)
        val current = decoded!!.queue[decoded.currentIndex]
        assertEquals("https://music.youtube.com/watch?v=id_90", current.url)
        assertEquals(10_000L, decoded.positionMs)
    }

    @Test
    fun queueCodecHandlesEmptyAndMalformedInput() {
        assertNull(QueueSnapshotCodec.encode(emptyList(), 0, 0L))
        assertNull(QueueSnapshotCodec.decode(null))
        assertNull(QueueSnapshotCodec.decode(""))
        assertNull(QueueSnapshotCodec.decode("{invalid"))
        assertNull(QueueSnapshotCodec.decode("""{"queue": [{"title": "No URL"}]}"""))
    }

    @Test
    fun m3uExportFormatsStandardHeadersAndTracks() {
        val tracks = listOf(
            sampleTrack(1, duration = 215L).copy(artist = "A\nB", title = "Song\r\nOne"),
            sampleTrack(2, duration = 0L)
        )
        val m3u = BackupCodec.encodePlaylistM3u("Road\nTrip", tracks)
        val lines = m3u.lines().filter { it.isNotEmpty() }
        assertEquals("#EXTM3U", lines[0])
        assertEquals("#PLAYLIST:Road Trip", lines[1])
        assertEquals("#EXTINF:215,A B - Song One", lines[2])
        assertEquals("https://music.youtube.com/watch?v=id_1", lines[3])
        assertEquals("#EXTINF:-1,Artist 2 - Track 2", lines[4])
        assertEquals("https://music.youtube.com/watch?v=id_2", lines[5])
    }

    @Test
    fun plainTextExportFormatsReadableTrackList() {
        val tracks = listOf(sampleTrack(1), sampleTrack(2))
        val text = BackupCodec.encodePlaylistText("Favorites", tracks)
        assertTrue(text.startsWith("Favorites"))
        assertTrue(text.contains("1. Track 1 — Artist 1"))
        assertTrue(text.contains("https://music.youtube.com/watch?v=id_1"))
        assertTrue(text.contains("2. Track 2 — Artist 2"))
        assertTrue(BackupCodec.encodePlaylistText("Empty", emptyList()).contains("(Empty playlist)"))
    }

    @Test
    fun backupCodecPreservesAmoledThemeSetting() {
        val settings = AppSettings(amoledTheme = true)
        val json = BackupCodec.encodeFullBackup(
            likedTracks = emptyList(),
            recentTracks = emptyList(),
            playlists = emptyList(),
            settings = settings
        )
        val decoded = BackupCodec.decode(json)
        assertEquals(true, decoded.settings?.amoledTheme)
    }
}

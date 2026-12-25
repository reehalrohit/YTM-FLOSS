package io.github.reehalrohit.ytmfloss.data

import io.github.reehalrohit.ytmfloss.player.AutoMediaIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndAutoTest {

    private val trackA = TrackItem(
        title = "Song A",
        artist = "Artist A",
        url = "https://music.youtube.com/watch?v=aaaaaaaaaaa",
        thumbnailUrl = "https://example.com/a.jpg",
        durationSeconds = 185L,
        viewCount = 12345L,
        uploaderUrl = "https://www.youtube.com/channel/UC123"
    )

    private val trackB = TrackItem(
        title = "Song B",
        artist = "Artist B",
        url = "https://music.youtube.com/watch?v=bbbbbbbbbbb",
        thumbnailUrl = null,
        durationSeconds = 210L,
        viewCount = -1L
    )

    @Test
    fun fullBackupRoundTripExcludesSecrets() {
        val settings = AppSettings(
            regionCode = "US",
            audioQuality = AudioQuality.MEDIUM,
            autoplayRelated = false,
            dynamicColors = false,
            skipSilence = true
        )
        val json = BackupCodec.encodeFullBackup(
            likedTracks = listOf(trackA),
            recentTracks = listOf(trackB),
            playlists = listOf(BackupPlaylist(name = "Road Trip", tracks = listOf(trackA, trackB))),
            settings = settings,
            exportedAtMs = 1_700_000_000_000L
        )
        assertFalse(json.contains("SAPISID", ignoreCase = true))
        assertFalse(json.contains("cookie", ignoreCase = true))
        assertFalse(json.contains("localPath", ignoreCase = true))

        val decoded = BackupCodec.decode(json)
        assertEquals(listOf(trackA), decoded.likedTracks)
        assertEquals(listOf(trackB), decoded.recentTracks)
        assertEquals(1, decoded.playlists.size)
        assertEquals("Road Trip", decoded.playlists[0].name)
        assertEquals(listOf(trackA, trackB), decoded.playlists[0].tracks)
        assertNotNull(decoded.settings)
        assertEquals("US", decoded.settings?.regionCode)
        assertEquals(AudioQuality.MEDIUM, decoded.settings?.audioQuality)
        assertEquals(false, decoded.settings?.autoplayRelated)
        assertEquals(false, decoded.settings?.dynamicColors)
        assertEquals(true, decoded.settings?.skipSilence)
    }

    @Test
    fun singlePlaylistRoundTrip() {
        val json = BackupCodec.encodeSinglePlaylist(
            name = "Chill Mix",
            tracks = listOf(trackA, trackB),
            exportedAtMs = 1_700_000_000_000L
        )
        val decoded = BackupCodec.decode(json)
        assertTrue(decoded.likedTracks.isEmpty())
        assertTrue(decoded.recentTracks.isEmpty())
        assertNull(decoded.settings)
        assertEquals(1, decoded.playlists.size)
        assertEquals("Chill Mix", decoded.playlists[0].name)
        assertEquals(listOf(trackA, trackB), decoded.playlists[0].tracks)
    }

    @Test
    fun decodeSkipsInvalidTracksAndFallsBackForUnsupportedRegion() {
        val raw = """
            {
              "app": "YTM-FLOSS",
              "type": "backup",
              "likedTracks": [
                {"title": "Missing URL"},
                {"url": "https://music.youtube.com/watch?v=ccccccccccc"}
              ],
              "settings": {
                "regionCode": "ZZ",
                "audioQuality": "ULTRA"
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(raw)
        assertEquals(1, decoded.likedTracks.size)
        assertEquals("Unknown Title", decoded.likedTracks[0].title)
        assertEquals("Unknown Artist", decoded.likedTracks[0].artist)
        assertEquals(AppSettings.DEFAULT_REGION_CODE, decoded.settings?.regionCode)
        assertEquals(AudioQuality.HIGH, decoded.settings?.audioQuality)
    }

    @Test
    fun decodeLegacyPlaylistWithoutTypeField() {
        val raw = """
            {
              "name": "   ",
              "tracks": [{"title": "T", "artist": "A", "url": "https://youtu.be/abc"}]
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(raw)
        assertEquals(1, decoded.playlists.size)
        assertEquals("Imported Playlist", decoded.playlists[0].name)
        assertEquals(1, decoded.playlists[0].tracks.size)
    }

    @Test
    fun sanitizeFileNameCleansSpecialCharacters() {
        assertEquals("My-Road-Trip", BackupCodec.sanitizeFileName("  My / Road : Trip!  "))
        assertEquals("playlist", BackupCodec.sanitizeFileName("///"))
        assertTrue(BackupCodec.sanitizeFileName("a".repeat(80)).length <= 40)
    }

    @Test
    fun autoMediaIdsEncodeAndDecodeCorrectly() {
        val plId = AutoMediaIds.playlistFolderId(42L)
        assertEquals("ytm_pl_42", plId)
        assertEquals(42L, AutoMediaIds.parsePlaylistId(plId))
        assertNull(AutoMediaIds.parsePlaylistId(AutoMediaIds.LIKED))
        assertNull(AutoMediaIds.parsePlaylistId("ytm_pl_notanumber"))

        val trackUrl = "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD|1"
        val encoded = AutoMediaIds.trackMediaId(AutoMediaIds.LIKED, trackUrl)
        val parsed = AutoMediaIds.parseTrackMediaId(encoded)
        assertNotNull(parsed)
        assertEquals(AutoMediaIds.LIKED, parsed?.source)
        assertEquals(trackUrl, parsed?.url)
        assertNull(AutoMediaIds.parseTrackMediaId("ytm_root"))
        assertNull(AutoMediaIds.parseTrackMediaId("ytm_track|onlysource|"))
    }

    @Test
    fun autoMediaIdsPaginateBounds() {
        val items = (0 until 10).toList()
        assertEquals(0 until 4, AutoMediaIds.paginate(items, page = 0, pageSize = 4))
        assertEquals(4 until 8, AutoMediaIds.paginate(items, page = 1, pageSize = 4))
        assertEquals(8 until 10, AutoMediaIds.paginate(items, page = 2, pageSize = 4))
        assertTrue(AutoMediaIds.paginate(items, page = 3, pageSize = 4).isEmpty())
        assertTrue(AutoMediaIds.paginate(items, page = -1, pageSize = 4).isEmpty())
        assertTrue(AutoMediaIds.paginate(items, page = 0, pageSize = 0).isEmpty())
        assertTrue(AutoMediaIds.paginate(emptyList<Int>(), page = 0, pageSize = 4).isEmpty())
    }
}

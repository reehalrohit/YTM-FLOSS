package io.github.reehalrohit.ytmfloss.data

import io.github.reehalrohit.ytmfloss.player.RepeatMode
import io.github.reehalrohit.ytmfloss.player.SleepTimerMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioLibraryUxUpgradesTest {

    private fun sampleTrack(
        id: String,
        title: String,
        artist: String = "Artist",
        durationSec: Long = 180L
    ) = TrackItem(
        title = title,
        artist = artist,
        url = "https://music.youtube.com/watch?v=$id",
        thumbnailUrl = null,
        durationSeconds = durationSec
    )

    @Test
    fun repeatModeCyclesOffAllOneOff() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
    }

    @Test
    fun sleepTimerFadeOutScalesLinearlyInLastTenSeconds() {
        assertEquals(1f, SleepTimerMath.volumeForRemainingSeconds(30), 0.001f)
        assertEquals(1f, SleepTimerMath.volumeForRemainingSeconds(10), 0.001f)
        assertEquals(0.5f, SleepTimerMath.volumeForRemainingSeconds(5), 0.001f)
        assertEquals(0.1f, SleepTimerMath.volumeForRemainingSeconds(1), 0.001f)
        assertEquals(0f, SleepTimerMath.volumeForRemainingSeconds(0), 0.001f)
    }

    @Test
    fun audioFxMathClampsEncodesDecodesAndMapsBands() {
        val raw = listOf(-2500, 300, 0, 1900, 100, -100, 200, 300, 400, 500)
        val clamped = AudioFxMath.clampBands(raw)
        assertEquals(listOf(-1500, 300, 0, 1500, 100, -100, 200, 300, 400, 500), clamped)
        val decoded = AudioFxMath.decodeBands(AudioFxMath.encodeBands(raw))
        assertEquals(clamped, decoded)
        assertEquals(AudioFxMath.BAND_COUNT, decoded.size)
        val migrated = AudioFxMath.decodeBands("650,400,0,0,150")
        assertEquals(AudioFxMath.BAND_COUNT, migrated.size)
        assertEquals(650, migrated.first())
        assertEquals(150, migrated.last())
        assertEquals("+3.0 dB", AudioFxMath.formatDb(300))
        assertEquals("-15.0 dB", AudioFxMath.formatDb(-1500))
        val mapped = AudioFxMath.mapBandLevel(0, 5, EqPreset.BASS_BOOST.bandsMb, -1500, 1500)
        assertEquals(700.toShort(), mapped)
    }

    @Test
    fun playlistToolsSortAndDeduplicate() {
        val t1 = sampleTrack("abc12345678", "Zeta", "B Artist", 200L)
        val t2 = sampleTrack("def12345678", "Alpha", "A Artist", 120L)
        val dup = t1.copy(url = "https://youtu.be/abc12345678")

        assertEquals(listOf("Alpha", "Zeta"), PlaylistTools.sortTracks(listOf(t1, t2), PlaylistSortOrder.TITLE).map { it.title })
        assertEquals(listOf("A Artist", "B Artist"), PlaylistTools.sortTracks(listOf(t1, t2), PlaylistSortOrder.ARTIST).map { it.artist })
        assertEquals(listOf(200L, 120L), PlaylistTools.sortTracks(listOf(t2, t1), PlaylistSortOrder.DURATION_DESC).map { it.durationSeconds })
        assertEquals(listOf(120L, 200L), PlaylistTools.sortTracks(listOf(t1, t2), PlaylistSortOrder.DURATION_ASC).map { it.durationSeconds })

        val withDup = listOf(t1, t2, dup)
        assertEquals(1, PlaylistTools.countDuplicates(withDup))
        assertEquals(2, PlaylistTools.deduplicateTracks(withDup).size)
    }

    @Test
    fun smartPlaylistBuilderGeneratesAllFourCollections() {
        val now = 100L * 24 * 60 * 60 * 1000L
        val oldTime = now - (14L * 24 * 60 * 60 * 1000L)
        val tHot = sampleTrack("hot11111111", "Hot Song")
        val tOld = sampleTrack("old22222222", "Old Gem")
        val tDl = sampleTrack("dl333333333", "Offline Track")

        val stats = mapOf(
            tHot.url to TrackStat(tHot.url, tHot.title, tHot.artist, 10, 1800_000L, lastPlayedAtMs = now),
            tOld.url to TrackStat(tOld.url, tOld.title, tOld.artist, 5, 900_000L, lastPlayedAtMs = oldTime)
        )
        val playlists = SmartPlaylistBuilder.build(
            statsMap = stats,
            likedTracks = listOf(tHot),
            recentTracks = listOf(tHot),
            downloadedTracks = listOf(tDl),
            nowMs = now
        )
        val byId = playlists.associateBy { it.id }
        assertTrue(byId.containsKey(SmartPlaylistBuilder.ID_MOST_PLAYED))
        assertEquals(tHot.url, byId[SmartPlaylistBuilder.ID_MOST_PLAYED]!!.tracks.first().url)
        assertTrue(byId.containsKey(SmartPlaylistBuilder.ID_FORGOTTEN_FAVORITES))
        assertEquals(listOf(tOld.url), byId[SmartPlaylistBuilder.ID_FORGOTTEN_FAVORITES]!!.tracks.map { it.url })
        assertTrue(byId.containsKey(SmartPlaylistBuilder.ID_RECENTLY_ADDED))
        assertTrue(byId.containsKey(SmartPlaylistBuilder.ID_OFFLINE_READY))
    }

    @Test
    fun downloadEvictionPolicyEvictsOldestAndProtectsActive() {
        val mb = 1024L * 1024L
        val d1 = DownloadedTrackEntity("u1", "Old1", "A", null, 100, 0, "/p1", 100L * mb, 128, "m4a", 10L)
        val d2 = DownloadedTrackEntity("u2", "Old2", "A", null, 100, 0, "/p2", 100L * mb, 128, "m4a", 20L)
        val d3 = DownloadedTrackEntity("u3", "New3", "A", null, 100, 0, "/p3", 100L * mb, 128, "m4a", 30L)

        // Cap 200 MB, protect u1 -> should evict u2 instead of u1
        val evicted = DownloadEvictionPolicy.selectUrlsToEvict(listOf(d1, d2, d3), maxStorageMb = 200, protectedUrl = "u1")
        assertEquals(listOf("u2"), evicted)
        assertEquals(emptyList<String>(), DownloadEvictionPolicy.selectUrlsToEvict(listOf(d1, d2, d3), maxStorageMb = 0))
        assertEquals("1 GB", DownloadEvictionPolicy.formatLimitLabel(1024))
        assertEquals("Unlimited", DownloadEvictionPolicy.formatLimitLabel(0))
    }

    @Test
    fun listeningStatsCodecBackwardsCompatibleLastPlayedAtMs() {
        val legacyJson = """[{"url":"https://music.youtube.com/watch?v=abc12345678","title":"Song","artist":"Art","playCount":3,"totalListenMs":540000}]"""
        val decoded = ListeningStatsCodec.decode(legacyJson)
        assertEquals(1, decoded.size)
        assertEquals(0L, decoded.values.first().lastPlayedAtMs)

        val updated = ListeningStatsCodec.recordPlay(decoded, sampleTrack("abc12345678", "Song", "Art"), nowMs = 9999L)
        val roundTripped = ListeningStatsCodec.decode(ListeningStatsCodec.encode(updated))
        assertEquals(9999L, roundTripped.values.first().lastPlayedAtMs)
        assertEquals(4, roundTripped.values.first().playCount)
    }

    @Test
    fun backupCodecRoundTripsNewSettings() {
        val settings = AppSettings(
            stopOnTaskRemoved = true,
            resumeOnBluetooth = true,
            autoDownloadLiked = true,
            maxDownloadStorageMb = 500
        )
        val json = BackupCodec.encodeFullBackup(emptyList(), emptyList(), emptyList(), settings, exportedAtMs = 1L)
        val decoded = BackupCodec.decode(json).settings!!
        assertEquals(true, decoded.stopOnTaskRemoved)
        assertEquals(true, decoded.resumeOnBluetooth)
        assertEquals(true, decoded.autoDownloadLiked)
        assertEquals(500, decoded.maxDownloadStorageMb)
    }
}

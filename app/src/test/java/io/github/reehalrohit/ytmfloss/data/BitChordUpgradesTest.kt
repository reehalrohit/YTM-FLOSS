package io.github.reehalrohit.ytmfloss.data

import io.github.reehalrohit.ytmfloss.player.CrossfadeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BitChordUpgradesTest {

    @Test
    fun youtubeThumbnailFallbackRewritesHighResVariants() {
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            YouTubeThumbnailFallback.resolveFallback("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg")
        )
        assertEquals(
            "https://i.ytimg.com/vi_webp/dQw4w9WgXcQ/hqdefault.webp",
            YouTubeThumbnailFallback.resolveFallback("https://i.ytimg.com/vi_webp/dQw4w9WgXcQ/sddefault.webp?sqp=123")
        )
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg",
            YouTubeThumbnailFallback.resolveFallback("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg")
        )
        assertNull(YouTubeThumbnailFallback.resolveFallback("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg"))
        assertNull(YouTubeThumbnailFallback.resolveFallback("https://example.com/cover.jpg"))
    }

    @Test
    fun updateVersionCodecComparesAndParsesSignedAsset() {
        assertTrue(UpdateVersionCodec.isNewer("v1.4.0", "1.3.0"))
        assertTrue(UpdateVersionCodec.isNewer("1.3.1", "1.3.0"))
        assertFalse(UpdateVersionCodec.isNewer("v1.3.0", "1.3.0"))
        assertFalse(UpdateVersionCodec.isNewer("v1.2.9", "1.3.0"))

        val json = """
            {
              "tag_name": "v1.4.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v1.4.0",
              "body": "Bug fixes and improvements",
              "assets": [
                {
                  "name": "ytm-floss-v1.4.0-unsigned.apk",
                  "browser_download_url": "https://example.com/unsigned.apk",
                  "size": 100
                },
                {
                  "name": "ytm-floss-v1.4.0.apk",
                  "browser_download_url": "https://example.com/signed.apk",
                  "size": 200,
                  "digest": "sha256:ABCDEF1234"
                }
              ]
            }
        """.trimIndent()
        val parsed = UpdateVersionCodec.parseLatestRelease(json, "1.3.0")
        assertNotNull(parsed)
        assertEquals("1.4.0", parsed!!.version)
        assertEquals("https://example.com/signed.apk", parsed.apkUrl)
        assertEquals("abcdef1234", parsed.apkSha256)
        assertEquals(200L, parsed.apkSizeBytes)
        assertNull(UpdateVersionCodec.parseLatestRelease(json, "1.4.0"))

        val encoded = UpdateVersionCodec.encodeRequiredUpdate(parsed)
        val restored = UpdateVersionCodec.decodeRequiredUpdate(encoded, "1.3.0")
        assertNotNull(restored)
        assertEquals("1.4.0", restored!!.version)
        assertEquals("https://example.com/signed.apk", restored.apkUrl)
        assertEquals("abcdef1234", restored.apkSha256)
        assertNull(UpdateVersionCodec.decodeRequiredUpdate(encoded, "1.4.0"))
        assertNull(UpdateVersionCodec.decodeRequiredUpdate(encoded, "1.5.0"))
        assertNull(UpdateVersionCodec.decodeRequiredUpdate("{bad json", "1.3.0"))

        val noApkJson = """{"tag_name":"v1.5.0","html_url":"https://example.com/r","assets":[{"name":"app.exe","browser_download_url":"https://example.com/app.exe"}]}"""
        assertNull(UpdateVersionCodec.parseLatestRelease(noApkJson, "1.3.0"))
        assertNull(UpdateVersionCodec.decodeRequiredUpdate("""{"version":"1.5.0","releaseUrl":"https://example.com/r"}""", "1.3.0"))
    }

    @Test
    fun perNetworkQualityAndCrossfadeRoundTripInBackup() {
        val settings = AppSettings(
            regionCode = "IN",
            audioQuality = AudioQuality.HIGH,
            mobileAudioQuality = AudioQuality.LOW,
            crossfadeSeconds = 6,
            sponsorBlockEnabled = true,
            wifiOnlyDownloads = true
        )
        assertEquals(AudioQuality.HIGH, settings.effectiveAudioQuality(isUnmetered = true))
        assertEquals(AudioQuality.LOW, settings.effectiveAudioQuality(isUnmetered = false))

        val encoded = BackupCodec.encodeFullBackup(emptyList(), emptyList(), emptyList(), settings)
        val decoded = BackupCodec.decode(encoded)
        assertEquals(AudioQuality.HIGH, decoded.settings?.audioQuality)
        assertEquals(AudioQuality.LOW, decoded.settings?.mobileAudioQuality)
        assertEquals(6, decoded.settings?.crossfadeSeconds)
    }

    @Test
    fun libraryFilterMatchesTitleAndArtistCaseInsensitively() {
        val tracks = listOf(
            TrackItem("Midnight City", "M83", "https://youtu.be/1", null, 240L),
            TrackItem("Blinding Lights", "The Weeknd", "https://youtu.be/2", null, 200L)
        )
        assertEquals(2, LibraryFilter.filterTracks(tracks, "  ").size)
        assertEquals(1, LibraryFilter.filterTracks(tracks, "weeknd").size)
        assertEquals("Midnight City", LibraryFilter.filterTracks(tracks, "MIDNIGHT").first().title)
        assertTrue(LibraryFilter.filterTracks(tracks, "nomatch").isEmpty())
    }

    @Test
    fun scrobbleCodecRoundTripsOutboxAndClassifiesErrors() {
        val item = PendingScrobble(
            id = "id-1",
            target = ScrobbleTarget.LISTENBRAINZ,
            artist = "Artist",
            title = "Track",
            durationSeconds = 210,
            listenedAtSec = 1_700_000_000L,
            attempts = 2,
            nextRetryAtMs = 5000L
        )
        val decoded = ScrobbleCodec.decodeOutbox(ScrobbleCodec.encodeOutbox(listOf(item)))
        assertEquals(1, decoded.size)
        assertEquals(item, decoded.first())

        assertTrue(ScrobbleCodec.isRetryableStatus(ScrobbleCodec.HTTP_TRANSPORT_FAILURE))
        assertTrue(ScrobbleCodec.isRetryableStatus(503))
        assertTrue(ScrobbleCodec.isRetryableStatus(429))
        assertFalse(ScrobbleCodec.isRetryableStatus(401))
        assertTrue(ScrobbleCodec.isPermanentAuthError(401))
        assertTrue(ScrobbleCodec.isPermanentAuthError(403))
        assertEquals(30_000L, ScrobbleCodec.nextBackoffMs(0))

        val payload = ScrobbleCodec.buildListenBrainzPayload("single", "Artist", "Track", 180, 1_700_000_000L)
        assertTrue(payload.contains("\"listen_type\":\"single\""))
        assertTrue(payload.contains("\"listened_at\":1700000000"))

        val sig = ScrobbleCodec.buildLastFmSignature(mapOf("b" to "2", "a" to "1", "format" to "json"), "secret")
        assertEquals(32, sig.length)
    }

    @Test
    fun lyricsFallbackParsersHandleSimpMusicAndLyricsOvh() {
        val simp = LyricsRepository.parseSimpMusicResponse(
            """[{"syncedLyrics":"[00:05.00]Hello line","plainLyrics":"Hello line"}]"""
        )
        assertNotNull(simp)
        assertEquals("SimpMusic", simp!!.source)
        assertEquals(1, simp.syncedLines.size)

        val ovh = LyricsRepository.parseLyricsOvhResponse("""{"lyrics":"Line one\nLine two"}""")
        assertNotNull(ovh)
        assertEquals("Lyrics.ovh", ovh!!.source)
        assertEquals("Line one\nLine two", ovh.plainLyrics)
    }

    @Test
    fun crossfadeMathUsesEqualPowerCurve() {
        assertFalse(CrossfadeMath.shouldArmCrossfade(10_000L, 120_000L, crossfadeSeconds = 0, isRepeatOne = false))
        assertFalse(CrossfadeMath.shouldArmCrossfade(116_000L, 120_000L, crossfadeSeconds = 6, isRepeatOne = true))
        assertTrue(CrossfadeMath.shouldArmCrossfade(115_000L, 120_000L, crossfadeSeconds = 6, isRepeatOne = false))
        assertFalse(CrossfadeMath.shouldArmCrossfade(100_000L, 120_000L, crossfadeSeconds = 6, isRepeatOne = false))

        val outMid = CrossfadeMath.fadeOutGain(0.5f)
        val inMid = CrossfadeMath.fadeInGain(0.5f)
        val powerSum = outMid * outMid + inMid * inMid
        assertTrue(abs(powerSum - 1f) < 0.001f)
        assertEquals(1f, CrossfadeMath.fadeOutGain(0f), 0.001f)
        assertEquals(0f, CrossfadeMath.fadeOutGain(1f), 0.001f)
        assertEquals(0f, CrossfadeMath.fadeInGain(0f), 0.001f)
        assertEquals(1f, CrossfadeMath.fadeInGain(1f), 0.001f)
    }
}

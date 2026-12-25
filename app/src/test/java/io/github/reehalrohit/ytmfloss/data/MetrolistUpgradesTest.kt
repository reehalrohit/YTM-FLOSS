package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class MetrolistUpgradesTest {

    @Test
    fun contentFilterHidesOnlyExplicitMarkedTracks() {
        val clean = TrackItem("Sunset Drive", "Artist", "https://youtu.be/1", null, 180L)
        val explicitBracket = TrackItem("Night Out [Explicit]", "Artist", "https://youtu.be/2", null, 180L)
        val explicitParen = TrackItem("City Lights (explicit version)", "Artist", "https://youtu.be/3", null, 180L)
        val list = listOf(clean, explicitBracket, explicitParen)

        assertEquals(3, ContentFilter.filterTracks(list, hideExplicit = false).size)
        val filtered = ContentFilter.filterTracks(list, hideExplicit = true)
        assertEquals(1, filtered.size)
        assertEquals("Sunset Drive", filtered.first().title)
    }

    @Test
    fun lyricsExtrasCodecClampsFormatsAndParsesCustomLrc() {
        assertEquals(LyricsExtrasCodec.MAX_OFFSET_MS, LyricsExtrasCodec.clampOffset(999_999L))
        assertEquals(LyricsExtrasCodec.MIN_OFFSET_MS, LyricsExtrasCodec.clampOffset(-999_999L))
        assertEquals("0.0s", LyricsExtrasCodec.formatOffsetLabel(0L))
        assertEquals("+1.5s", LyricsExtrasCodec.formatOffsetLabel(1500L))
        assertEquals("-0.5s", LyricsExtrasCodec.formatOffsetLabel(-500L))

        val offsets = mapOf("https://youtu.be/a" to 1500L, "https://youtu.be/b" to -500L)
        assertEquals(offsets, LyricsExtrasCodec.decodeOffsets(LyricsExtrasCodec.encodeOffsets(offsets)))

        val synced = LyricsExtrasCodec.parseCustomLyrics("[00:05.00]Hello\n[00:10.00]World")
        assertEquals("Custom", synced.source)
        assertEquals(2, synced.syncedLines.size)

        val plain = LyricsExtrasCodec.parseCustomLyrics("Just plain lyrics")
        assertEquals("Custom", plain.source)
        assertTrue(plain.syncedLines.isEmpty())
        assertEquals("Just plain lyrics", plain.plainLyrics)
    }

    @Test
    fun lyricsRomanizerHandlesDevanagariGurmukhiAndHangul() {
        assertFalse(LyricsRomanizer.hasNonLatinScript("Hello world"))
        assertTrue(LyricsRomanizer.hasNonLatinScript("नमस्ते"))
        assertTrue(LyricsRomanizer.hasNonLatinScript("ਸਤ ਸ੍ਰੀ ਅਕਾਲ"))
        assertTrue(LyricsRomanizer.hasNonLatinScript("안녕하세요"))

        assertEquals("Hello world", LyricsRomanizer.romanize("Hello world"))
        val hindi = LyricsRomanizer.romanize("नमस्ते")
        assertTrue(hindi.contains("n") && hindi.contains("m") && hindi.contains("s"))
        val korean = LyricsRomanizer.romanize("사랑")
        assertEquals("sarang", korean)
        val punjabi = LyricsRomanizer.romanize("ਦਿਲ")
        assertTrue(punjabi.contains("d") && punjabi.contains("l"))
    }

    @Test
    fun kuGouParserDecodesBase64Lrc() {
        val searchJson = """{"candidates":[{"id":"12345","accesskey":"abcde"}]}"""
        val candidate = LyricsRepository.parseKuGouCandidate(searchJson)
        assertEquals("12345" to "abcde", candidate)

        val lrc = "[00:02.50]First line\n[00:06.00]Second line"
        val b64 = Base64.getEncoder().encodeToString(lrc.toByteArray(Charsets.UTF_8))
        val parsed = LyricsRepository.parseKuGouDownloadResponse("""{"content":"$b64"}""")
        assertNotNull(parsed)
        assertEquals("KuGou", parsed!!.source)
        assertEquals(2, parsed.syncedLines.size)
        assertEquals("First line", parsed.syncedLines.first().text)
    }

    @Test
    fun externalLinkParserAndResolverHandleSpotifyAndAppleMusic() {
        val sp = DeepLinkParser.parseFromText("Check this out https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=abc")
        assertTrue(sp is DeepLinkTarget.ExternalSearch && sp.provider == "Spotify")

        val ap = DeepLinkParser.parseFromText("https://music.apple.com/us/album/starboy/1440871397?i=1440871399")
        assertTrue(ap is DeepLinkTarget.ExternalSearch && ap.provider == "Apple Music")

        val spHtml = """
            <html><head>
            <meta property="og:title" content="Starboy - song and lyrics by The Weeknd | Spotify" />
            </head></html>
        """.trimIndent()
        assertEquals("Starboy The Weeknd", ExternalLinkResolver.extractQueryFromHtml(spHtml, "Spotify"))

        val apHtml = """
            <html><head>
            <meta property="og:title" content="Blinding Lights - Single by The Weeknd on Apple Music" />
            </head></html>
        """.trimIndent()
        assertEquals("Blinding Lights The Weeknd", ExternalLinkResolver.extractQueryFromHtml(apHtml, "Apple Music"))
        assertNull(ExternalLinkResolver.extractQueryFromHtml("<html><title>Spotify</title></html>", "Spotify"))
    }

    @Test
    fun playlistImportCodecParsesM3uAndCsv() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:Road Trip
            #EXTINF:210,The Weeknd - Blinding Lights
            https://www.youtube.com/watch?v=4NRXx6U8ABQ
            #EXTINF:180,Daft Punk - One More Time
            /local/one_more_time.mp3
        """.trimIndent()
        val parsedM3u = PlaylistImportCodec.detectAndParse(m3u)
        assertNotNull(parsedM3u)
        assertEquals("Road Trip", parsedM3u!!.name)
        assertEquals(2, parsedM3u.entries.size)
        assertEquals("Blinding Lights", parsedM3u.entries[0].title)
        assertNotNull(parsedM3u.entries[0].directUrl)
        assertNull(parsedM3u.entries[1].directUrl)

        val csv = """
            Track Name,Artist Name(s),Duration (ms)
            "Midnight City, Live","M83;Anthony Gonzalez",243000
            Starboy,The Weeknd,230000
        """.trimIndent()
        val parsedCsv = PlaylistImportCodec.detectAndParse(csv, "Spotify Export")
        assertNotNull(parsedCsv)
        assertEquals(2, parsedCsv!!.entries.size)
        assertEquals("Midnight City, Live", parsedCsv.entries[0].title)
        assertEquals("M83, Anthony Gonzalez", parsedCsv.entries[0].artist)
        assertEquals(243L, parsedCsv.entries[0].durationSeconds)
    }

    @Test
    fun backupCodecRoundTripsNewMetrolistSettings() {
        val settings = AppSettings(
            audioOffloadEnabled = true,
            hideExplicit = true,
            romanizeLyrics = true,
            autoCheckUpdates = false
        )
        val decoded = BackupCodec.decode(
            BackupCodec.encodeFullBackup(emptyList(), emptyList(), emptyList(), settings)
        )
        assertEquals(true, decoded.settings?.audioOffloadEnabled)
        assertEquals(true, decoded.settings?.hideExplicit)
        assertEquals(true, decoded.settings?.romanizeLyrics)
        assertEquals(false, decoded.settings?.autoCheckUpdates)
    }

    @Test
    fun updateNoticePolicyThrottlesAndRespectsSkip() {
        val now = 100_000_000L
        assertTrue(UpdateNoticePolicy.shouldAutoCheck(0L, now))
        assertFalse(UpdateNoticePolicy.shouldAutoCheck(now - 60_000L, now))
        assertTrue(UpdateNoticePolicy.shouldAutoCheck(now - UpdateNoticePolicy.AUTO_CHECK_INTERVAL_MS, now))

        assertTrue(UpdateNoticePolicy.shouldShowPopup("1.5.0", skippedVersion = null, manual = false))
        assertFalse(UpdateNoticePolicy.shouldShowPopup("v1.5.0", skippedVersion = "1.5.0", manual = false))
        assertTrue(UpdateNoticePolicy.shouldShowPopup("v1.5.0", skippedVersion = "1.5.0", manual = true))
        assertTrue(UpdateNoticePolicy.shouldShowPopup("1.6.0", skippedVersion = "1.5.0", manual = false))

        assertTrue(UpdateNoticePolicy.shouldNotify("1.5.0", skippedVersion = null, lastNotifiedVersion = null))
        assertFalse(UpdateNoticePolicy.shouldNotify("1.5.0", skippedVersion = null, lastNotifiedVersion = "v1.5.0"))
        assertFalse(UpdateNoticePolicy.shouldNotify("1.5.0", skippedVersion = "1.5.0", lastNotifiedVersion = null))
        assertTrue(UpdateNoticePolicy.shouldNotify("1.6.0", skippedVersion = "1.5.0", lastNotifiedVersion = "1.5.0"))
    }
}

package io.github.reehalrohit.ytmfloss.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopCoreTest {

    @Test
    fun parseLrcAndFindActiveLine() {
        val raw = """
            [00:05.00]First line
            [00:12.50]Second line
            [01:02.100]Chorus line
        """.trimIndent()
        val lines = DesktopLyricsRepo.parseLrc(raw)
        assertEquals(3, lines.size)
        assertEquals(5_000L, lines[0].timeMs)
        assertEquals(12_500L, lines[1].timeMs)
        assertEquals(62_100L, lines[2].timeMs)
        assertEquals(0, DesktopLyricsRepo.findActiveIndex(lines, 6_000L))
        assertEquals(1, DesktopLyricsRepo.findActiveIndex(lines, 15_000L))
        assertEquals(2, DesktopLyricsRepo.findActiveIndex(lines, 70_000L))
    }

    @Test
    fun libraryCodecRoundTrip() {
        val t = DesktopTrack("Song", "Artist", "https://music.youtube.com/watch?v=abc12345678", null, 200L)
        val data = DesktopLibraryData(
            likedTracks = listOf(t),
            recentTracks = listOf(t),
            playlists = listOf(DesktopPlaylist("p1", "Favorites", listOf(t))),
            settings = DesktopSettings(
                regionCode = "US",
                audioQuality = DesktopAudioQuality.MEDIUM,
                autoplayRelated = false,
                amoledTheme = true,
                volume = 0.6f
            )
        )
        val decoded = DesktopLibraryCodec.decode(DesktopLibraryCodec.encode(data))
        assertEquals(1, decoded.likedTracks.size)
        assertEquals("Favorites", decoded.playlists.first().name)
        assertEquals("US", decoded.settings.regionCode)
        assertEquals(DesktopAudioQuality.MEDIUM, decoded.settings.audioQuality)
        assertEquals(false, decoded.settings.autoplayRelated)
        assertEquals(true, decoded.settings.amoledTheme)
        assertEquals(0.6f, decoded.settings.volume, 0.01f)
    }

    @Test
    fun streamHeadersMatchClientParam() {
        val ios = DesktopHttpClient.resolveStreamHeaders("https://rr1.googlevideo.com/videoplayback?c=IOS&itag=140")
        assertTrue(ios.userAgent.contains("ios"))
        val android = DesktopHttpClient.resolveStreamHeaders("https://rr1.googlevideo.com/videoplayback?c=ANDROID_MUSIC&itag=140")
        assertTrue(android.userAgent.contains("Android"))
        val web = DesktopHttpClient.resolveStreamHeaders("https://rr1.googlevideo.com/videoplayback?c=WEB_REMIX&itag=140")
        assertEquals("https://music.youtube.com", web.origin)
    }

    @Test
    fun repeatModeAndFormatters() {
        assertEquals(DesktopRepeatMode.ALL, DesktopRepeatMode.OFF.next())
        assertEquals(DesktopRepeatMode.ONE, DesktopRepeatMode.ALL.next())
        assertEquals(DesktopRepeatMode.OFF, DesktopRepeatMode.ONE.next())
        assertEquals("3:05", DesktopFormat.time(185_000L))
        assertEquals("1.5M", DesktopFormat.count(1_500_000L))
    }
}

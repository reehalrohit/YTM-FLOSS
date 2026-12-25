package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountAndDownloadHelpersTest {

    @Test
    fun extractCookieValue_andHasAuthCookies() {
        val cookie = "SID=abc; SAPISID=xyz123/def; __Secure-3PAPISID=sec987/uvw; PREF=tz=Asia.Kolkata"
        assertEquals("abc", YtAccountStore.extractCookieValue(cookie, "SID"))
        assertEquals("sec987/uvw", YtAccountStore.extractSapiSid(cookie))
        assertTrue(YtAccountStore.hasAuthCookies(cookie))
        assertNull(YtAccountStore.extractCookieValue(cookie, "MISSING"))
        assertFalse(YtAccountStore.hasAuthCookies("PREF=tz=UTC; SID=abc"))
    }

    @Test
    fun buildSapiSidHash_matchesKnownSha1Format() {
        val header = YtAccountStore.buildSapiSidHash(
            sapisid = "test_sapisid",
            origin = "https://music.youtube.com",
            timestampSeconds = 1_700_000_000L
        )
        assertTrue(header.startsWith("SAPISIDHASH 1700000000_"))
        val hashPart = header.substringAfter("_")
        assertEquals(40, hashPart.length)
        assertTrue(hashPart.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun extractVideoIdFromUrl_handlesWatchShortAndShorts() {
        assertEquals("dQw4w9WgXcQ", YtAccountStore.extractVideoIdFromUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123"))
        assertEquals("dQw4w9WgXcQ", YtAccountStore.extractVideoIdFromUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YtAccountStore.extractVideoIdFromUrl("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertNull(YtAccountStore.extractVideoIdFromUrl("https://example.com/not-a-video"))
    }

    @Test
    fun parseDurationToSeconds_handlesMmSsAndHhMmSs() {
        assertEquals(225L, YtMusicSyncClient.parseDurationToSeconds("3:45"))
        assertEquals(3723L, YtMusicSyncClient.parseDurationToSeconds("1:02:03"))
        assertEquals(0L, YtMusicSyncClient.parseDurationToSeconds("invalid"))
    }

    @Test
    fun downloadManager_helpersFormatAndMapExtensions() {
        assertEquals("webm", DownloadManager.extensionForAudioFormat("OPUS"))
        assertEquals("m4a", DownloadManager.extensionForAudioFormat("M4A"))
        assertEquals("512 B", DownloadManager.formatBytes(512L))
        assertEquals("2 KB", DownloadManager.formatBytes(2048L))
        assertEquals("3.5 MB", DownloadManager.formatBytes((3.5 * 1024 * 1024).toLong()))
        assertEquals(64, DownloadManager.sha256Hex("https://youtube.com/watch?v=abc").length)
    }
}

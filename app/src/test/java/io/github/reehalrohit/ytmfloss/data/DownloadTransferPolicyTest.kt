package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTransferPolicyTest {

    @Test
    fun rangeHeaderAndContentRangeParsing() {
        assertNull(DownloadTransferPolicy.rangeHeaderFor(0L))
        assertEquals("bytes=4096-", DownloadTransferPolicy.rangeHeaderFor(4096L))
        assertEquals(123456L, DownloadTransferPolicy.parseContentRangeTotal("bytes 4096-123455/123456"))
        assertEquals(-1L, DownloadTransferPolicy.parseContentRangeTotal("bytes 4096-123455/*"))
        assertEquals(-1L, DownloadTransferPolicy.parseContentRangeTotal(null))
    }

    @Test
    fun completenessRetryAndConcurrencyRules() {
        assertFalse(DownloadTransferPolicy.isTransferComplete(0L, 1000L))
        assertFalse(DownloadTransferPolicy.isTransferComplete(400L, 1000L))
        assertTrue(DownloadTransferPolicy.isTransferComplete(1000L, 1000L))
        assertTrue(DownloadTransferPolicy.isTransferComplete(512L, -1L))

        assertTrue(DownloadTransferPolicy.isRetryableHttpCode(429))
        assertTrue(DownloadTransferPolicy.isRetryableHttpCode(503))
        assertTrue(DownloadTransferPolicy.isRetryableHttpCode(408))
        assertFalse(DownloadTransferPolicy.isRetryableHttpCode(403))
        assertFalse(DownloadTransferPolicy.isRetryableHttpCode(404))

        assertEquals(700L, DownloadTransferPolicy.retryBackoffMs(0))
        assertEquals(1400L, DownloadTransferPolicy.retryBackoffMs(1))
        assertEquals(3, DownloadTransferPolicy.batchConcurrency(isUnmetered = true))
        assertEquals(1, DownloadTransferPolicy.batchConcurrency(isUnmetered = false))
    }

    @Test
    fun sanitizeFileNameAndFormatSpeed() {
        assertEquals(
            "Arijit Singh - Tum Hi Ho_Live_.m4a",
            DownloadTransferPolicy.sanitizeFileName("Arijit Singh", "Tum Hi Ho/Live?", ".M4A")
        )
        assertEquals("YTM Floss Track.mp3", DownloadTransferPolicy.sanitizeFileName("", "", "mp3"))
        assertEquals("", DownloadTransferPolicy.formatSpeed(0L))
        assertEquals("512 B/s", DownloadTransferPolicy.formatSpeed(512L))
        assertEquals("250 KB/s", DownloadTransferPolicy.formatSpeed(250L * 1024L))
        assertEquals("2.5 MB/s", DownloadTransferPolicy.formatSpeed((2.5 * 1024 * 1024).toLong()))
    }
}

package io.github.reehalrohit.ytmfloss.data

import java.util.Locale

data class DownloadTransferInfo(
    val url: String,
    val title: String,
    val artist: String,
    val progressPct: Int = -1,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val isPaused: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Pure-Kotlin helper rules for resumable HTTP downloads, integrity verification,
 * filename sanitization, and human-readable speed formatting.
 */
object DownloadTransferPolicy {
    const val MAX_RETRY_ATTEMPTS = 2
    private const val BASE_BACKOFF_MS = 700L

    fun rangeHeaderFor(existingBytes: Long): String? =
        if (existingBytes > 0L) "bytes=$existingBytes-" else null

    fun isRetryableHttpCode(code: Int): Boolean =
        code == 408 || code == 429 || code in 500..599

    fun retryBackoffMs(attemptIndex: Int): Long =
        BASE_BACKOFF_MS * (1L shl attemptIndex.coerceIn(0, 3))

    fun isTransferComplete(writtenBytes: Long, expectedTotalBytes: Long): Boolean {
        if (writtenBytes <= 0L) return false
        return if (expectedTotalBytes > 0L) writtenBytes >= expectedTotalBytes else true
    }

    fun parseContentRangeTotal(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        val totalPart = header.substringAfterLast('/', "").trim()
        return if (totalPart == "*" || totalPart.isEmpty()) -1L else totalPart.toLongOrNull() ?: -1L
    }

    fun sanitizeFileName(artist: String, title: String, ext: String): String {
        val raw = listOf(artist.trim(), title.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" - ")
            .ifBlank { "YTM Floss Track" }
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', ' ')
            .take(120)
            .ifBlank { "YTM Floss Track" }
        val safeExt = ext.trim().trimStart('.').lowercase(Locale.US).ifBlank { "m4a" }
        return "$cleaned.$safeExt"
    }

    fun formatSpeed(bytesPerSec: Long): String = when {
        bytesPerSec <= 0L -> ""
        bytesPerSec < 1024L -> "$bytesPerSec B/s"
        bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
    }

    fun batchConcurrency(isUnmetered: Boolean): Int = if (isUnmetered) 3 else 1
}

package io.github.reehalrohit.ytmfloss.ui

import io.github.reehalrohit.ytmfloss.data.LyricLine
import java.util.Locale

/**
 * Pure-Kotlin helpers for lock-screen lyrics synchronization, mismatch detection on
 * full-album/long-mix uploads, and offset formatting.
 */
object LockScreenLyricsSync {
    private const val LONG_MIX_THRESHOLD_MS = 10L * 60L * 1000L // 10 minutes
    private val LONG_MIX_HINTS = listOf(
        "full album", "non-stop", "nonstop", "jukebox", "megamix", "audio jukebox",
        "full audio", "back to back", "1 hour", "2 hour", "hour mix"
    )

    fun effectivePositionMs(positionMs: Long, offsetMs: Long): Long =
        (positionMs + offsetMs).coerceAtLeast(0L)

    /**
     * Returns true when synced lyrics appear to be from a single song while playback is
     * a full album / jukebox / long mix (so a wrong line doesn't freeze on screen for 25 minutes).
     */
    fun isLikelyMismatched(
        lines: List<LyricLine>,
        trackDurationMs: Long,
        title: String
    ): Boolean {
        if (lines.isEmpty() || trackDurationMs < LONG_MIX_THRESHOLD_MS) return false
        val lastLyricMs = lines.last().timeMs
        val looksLikeMix = LONG_MIX_HINTS.any { title.lowercase(Locale.US).contains(it) }
        val coverageRatio = lastLyricMs.toFloat() / trackDurationMs.toFloat()
        return (looksLikeMix && coverageRatio < 0.65f) || coverageRatio < 0.35f
    }

    /**
     * Returns true when playback has passed well beyond the last synced lyric line (outro).
     */
    fun isPastFinalLyric(lines: List<LyricLine>, effectivePosMs: Long, tailGraceMs: Long = 15_000L): Boolean {
        if (lines.isEmpty()) return false
        return effectivePosMs > lines.last().timeMs + tailGraceMs
    }

    fun formatOffset(offsetMs: Long): String {
        if (offsetMs == 0L) return "0.0s"
        val sec = offsetMs / 1000.0
        return if (sec > 0) String.format(Locale.US, "+%.1fs", sec)
        else String.format(Locale.US, "%.1fs", sec)
    }

    fun clampOffset(offsetMs: Long): Long = offsetMs.coerceIn(-10_000L, 10_000L)
}

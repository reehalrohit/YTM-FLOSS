package io.github.reehalrohit.ytmfloss.ui

import io.github.reehalrohit.ytmfloss.data.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenLyricsSyncTest {

    @Test
    fun detectsMismatchedLyricsOnFullAlbumUploads() {
        val singleSongLyrics = listOf(
            LyricLine(5_000L, "(Byg Byrd on the beat)"),
            LyricLine(180_000L, "Last chorus line")
        )
        // 33:25 full album with 3-minute lyrics -> mismatched!
        assertTrue(
            LockScreenLyricsSync.isLikelyMismatched(
                lines = singleSongLyrics,
                trackDurationMs = 33L * 60_000L + 25_000L,
                title = "PBX 1 (Full Album): Sidhu Moose Wala"
            )
        )
        // Normal 3:30 single song -> valid!
        assertFalse(
            LockScreenLyricsSync.isLikelyMismatched(
                lines = singleSongLyrics,
                trackDurationMs = 210_000L,
                title = "So High"
            )
        )
    }

    @Test
    fun detectsPastFinalLyricAndFormatsOffsets() {
        val lines = listOf(LyricLine(1_000L, "A"), LyricLine(60_000L, "B"))
        assertFalse(LockScreenLyricsSync.isPastFinalLyric(lines, 65_000L))
        assertTrue(LockScreenLyricsSync.isPastFinalLyric(lines, 80_000L))

        assertEquals(0L, LockScreenLyricsSync.effectivePositionMs(1_000L, -5_000L))
        assertEquals(6_500L, LockScreenLyricsSync.effectivePositionMs(5_000L, 1_500L))
        assertEquals("0.0s", LockScreenLyricsSync.formatOffset(0L))
        assertEquals("+0.5s", LockScreenLyricsSync.formatOffset(500L))
        assertEquals("-1.0s", LockScreenLyricsSync.formatOffset(-1000L))
        assertEquals(10_000L, LockScreenLyricsSync.clampOffset(15_000L))
        assertEquals(-10_000L, LockScreenLyricsSync.clampOffset(-15_000L))
    }
}

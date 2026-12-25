package io.github.reehalrohit.ytmfloss.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {

    @Test
    fun formatTime_handlesNegativeZeroAndMinutes() {
        assertEquals("0:00", formatTime(-500L))
        assertEquals("0:00", formatTime(0L))
        assertEquals("0:09", formatTime(9_400L))
        assertEquals("3:45", formatTime(225_000L))
    }

    @Test
    fun formatCount_scalesCorrectly() {
        assertEquals("999", formatCount(999L))
        assertEquals("1.5K", formatCount(1_500L))
        assertEquals("2.3M", formatCount(2_340_000L))
        assertEquals("1.2B", formatCount(1_230_000_000L))
    }

    @Test
    fun formatSpeed_trimsTrailingZeros() {
        assertEquals("1x", formatSpeed(1.0f))
        assertEquals("1.25x", formatSpeed(1.25f))
        assertEquals("1.5x", formatSpeed(1.5f))
        assertEquals("2x", formatSpeed(2.0f))
    }
}

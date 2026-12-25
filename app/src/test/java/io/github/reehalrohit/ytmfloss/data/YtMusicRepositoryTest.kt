package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Test

class YtMusicRepositoryTest {

    @Test
    fun pickStreamIndexByQuality_selectsExpectedBitrate() {
        val bitrates = listOf(48, 128, 160, 256)

        assertEquals(3, YtMusicRepository.pickStreamIndexByQuality(bitrates, AudioQuality.HIGH))
        assertEquals(1, YtMusicRepository.pickStreamIndexByQuality(bitrates, AudioQuality.MEDIUM))
        assertEquals(0, YtMusicRepository.pickStreamIndexByQuality(bitrates, AudioQuality.LOW))
    }

    @Test
    fun pickStreamIndexByQuality_ignoresZeroBitrateForLow() {
        val bitrates = listOf(0, 64, 192)
        assertEquals(1, YtMusicRepository.pickStreamIndexByQuality(bitrates, AudioQuality.LOW))
    }
}

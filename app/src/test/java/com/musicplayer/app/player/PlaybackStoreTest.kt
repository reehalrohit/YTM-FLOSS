package com.musicplayer.app.player

import com.musicplayer.app.data.TrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStoreTest {

    private fun track(id: String) = TrackItem(
        title = "Track $id",
        artist = "Artist $id",
        url = "https://youtube.com/watch?v=$id",
        thumbnailUrl = null,
        durationSeconds = 180L
    )

    @Test
    fun selectNextTrack_appendsRelatedTracksInsteadOfReplacingQueue() {
        val a = track("a")
        val b = track("b")
        val rel = track("c")

        PlaybackStore.update {
            PlaybackSnapshot(
                currentTrack = b,
                queue = listOf(a, b),
                currentIndex = 1,
                relatedTracks = listOf(b, rel),
                isShuffleEnabled = false
            )
        }

        val next = PlaybackStore.selectNextTrack()
        assertNotNull(next)
        assertEquals(rel.url, next?.url)

        val updated = PlaybackStore.state.value
        assertEquals(listOf(a, b, rel), updated.queue)
        assertEquals(2, updated.currentIndex)
    }

    @Test
    fun selectNextTrack_wrapsToStartWhenNoRelatedTracks() {
        val a = track("a")
        val b = track("b")

        PlaybackStore.update {
            PlaybackSnapshot(
                currentTrack = b,
                queue = listOf(a, b),
                currentIndex = 1,
                relatedTracks = emptyList(),
                isShuffleEnabled = false
            )
        }

        val next = PlaybackStore.selectNextTrack()
        assertEquals(a.url, next?.url)
        assertEquals(0, PlaybackStore.state.value.currentIndex)
        assertTrue(PlaybackStore.hasNext())
    }

    @Test
    fun selectPreviousTrack_movesBackwardWithinQueue() {
        val a = track("a")
        val b = track("b")

        PlaybackStore.update {
            PlaybackSnapshot(
                currentTrack = b,
                queue = listOf(a, b),
                currentIndex = 1
            )
        }

        val prev = PlaybackStore.selectPreviousTrack()
        assertEquals(a.url, prev?.url)
        assertEquals(0, PlaybackStore.state.value.currentIndex)
    }
}

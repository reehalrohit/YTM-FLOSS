package io.github.reehalrohit.ytmfloss.player

import io.github.reehalrohit.ytmfloss.data.TrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

        val next = PlaybackStore.selectNextTrack(autoplayRelated = true)
        assertNotNull(next)
        assertEquals(rel.url, next?.url)

        val updated = PlaybackStore.state.value
        assertEquals(listOf(a, b, rel), updated.queue)
        assertEquals(2, updated.currentIndex)
    }

    @Test
    fun selectNextTrack_stopsAtEndWhenAutoplayDisabled() {
        val a = track("a")
        val b = track("b")
        val rel = track("c")

        PlaybackStore.update {
            PlaybackSnapshot(
                currentTrack = b,
                queue = listOf(a, b),
                currentIndex = 1,
                relatedTracks = listOf(rel),
                isShuffleEnabled = false
            )
        }

        assertNull(PlaybackStore.selectNextTrack(autoplayRelated = false))
        assertEquals(1, PlaybackStore.state.value.currentIndex)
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

        val next = PlaybackStore.selectNextTrack(autoplayRelated = true)
        assertEquals(a.url, next?.url)
        assertEquals(0, PlaybackStore.state.value.currentIndex)
        assertTrue(PlaybackStore.hasNext(autoplayRelated = true))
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

    @Test
    fun playNextInQueue_insertsImmediatelyAfterCurrentTrack() {
        val a = track("a")
        val b = track("b")
        val c = track("c")

        PlaybackStore.update {
            PlaybackSnapshot(
                currentTrack = a,
                queue = listOf(a, b),
                currentIndex = 0
            )
        }

        PlaybackStore.playNextInQueue(c)
        assertEquals(listOf(a, c, b), PlaybackStore.state.value.queue)
        assertEquals(0, PlaybackStore.state.value.currentIndex)
    }

    @Test
    fun addToQueue_appendsOnlyUniqueTracks() {
        val a = track("a")
        val b = track("b")

        PlaybackStore.update {
            PlaybackSnapshot(currentTrack = a, queue = listOf(a), currentIndex = 0)
        }

        assertTrue(PlaybackStore.addToQueue(b))
        assertFalse(PlaybackStore.addToQueue(b))
        assertEquals(listOf(a, b), PlaybackStore.state.value.queue)
    }

    @Test
    fun moveQueueItem_reordersAndUpdatesCurrentIndex() {
        val a = track("a")
        val b = track("b")
        val c = track("c")

        PlaybackStore.update {
            PlaybackSnapshot(currentTrack = a, queue = listOf(a, b, c), currentIndex = 0)
        }

        PlaybackStore.moveQueueItem(0, 2)
        val s = PlaybackStore.state.value
        assertEquals(listOf(b, c, a), s.queue)
        assertEquals(2, s.currentIndex)
    }

    @Test
    fun removeFromQueue_preventsRemovingActiveTrackAndUpdatesIndex() {
        val a = track("a")
        val b = track("b")
        val c = track("c")

        PlaybackStore.update {
            PlaybackSnapshot(currentTrack = b, queue = listOf(a, b, c), currentIndex = 1)
        }

        assertFalse(PlaybackStore.removeFromQueue(b.url))
        assertTrue(PlaybackStore.removeFromQueue(a.url))
        val s = PlaybackStore.state.value
        assertEquals(listOf(b, c), s.queue)
        assertEquals(0, s.currentIndex)
    }
}

package com.musicplayer.app.player

import com.musicplayer.app.data.TrackDetails
import com.musicplayer.app.data.TrackItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/**
 * Pure in-memory playback state shared between [MusicPlaybackService] and [PlayerViewModel].
 * Holds only immutable data models (no Context, View, or Player references) so background
 * playback survives Activity/ViewModel recreation without leaks or Binder size limits.
 */
data class PlaybackSnapshot(
    val currentTrack: TrackItem? = null,
    val currentDetails: TrackDetails? = null,
    val queue: List<TrackItem> = emptyList(),
    val currentIndex: Int = -1,
    val relatedTracks: List<TrackItem> = emptyList(),
    val recommendations: List<TrackItem> = emptyList(),
    val recommendationSeedTitle: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val isRepeatOne: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val playerError: String? = null
)

data class PlaybackPosition(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

object PlaybackStore {
    const val CMD_PLAY_CURRENT = "com.musicplayer.app.CMD_PLAY_CURRENT"
    const val CMD_PLAY_NEXT = "com.musicplayer.app.CMD_PLAY_NEXT"
    const val CMD_PLAY_PREVIOUS = "com.musicplayer.app.CMD_PLAY_PREVIOUS"
    const val CMD_SET_SPEED = "com.musicplayer.app.CMD_SET_SPEED"
    const val CMD_SET_SLEEP_TIMER = "com.musicplayer.app.CMD_SET_SLEEP_TIMER"
    const val EXTRA_SPEED = "speed"
    const val EXTRA_MINUTES = "minutes"

    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private val _position = MutableStateFlow(PlaybackPosition())
    val position: StateFlow<PlaybackPosition> = _position.asStateFlow()

    fun update(transform: (PlaybackSnapshot) -> PlaybackSnapshot) {
        _state.update(transform)
    }

    fun updatePosition(positionMs: Long, durationMs: Long) {
        val clampedPos = positionMs.coerceAtLeast(0L)
        val clampedDur = durationMs.coerceAtLeast(0L)
        _position.update { current ->
            if (current.positionMs == clampedPos && current.durationMs == clampedDur) {
                current
            } else {
                PlaybackPosition(positionMs = clampedPos, durationMs = clampedDur)
            }
        }
    }

    fun prepareTrack(track: TrackItem, sourceList: List<TrackItem>) {
        _state.update { currentState ->
            val newQueue = when {
                sourceList.isNotEmpty() -> {
                    if (sourceList.any { it.url == track.url }) sourceList
                    else listOf(track) + sourceList
                }
                currentState.queue.any { it.url == track.url } -> currentState.queue
                else -> listOf(track)
            }
            val newIndex = newQueue.indexOfFirst { it.url == track.url }.coerceAtLeast(0)
            currentState.copy(
                currentTrack = track,
                currentDetails = null,
                queue = newQueue,
                currentIndex = newIndex,
                isBuffering = true,
                playerError = null
            )
        }
        updatePosition(0L, (track.durationSeconds * 1000L).coerceAtLeast(0L))
    }

    fun hasNext(): Boolean {
        val s = _state.value
        return s.queue.isNotEmpty() || s.relatedTracks.isNotEmpty()
    }

    fun hasPrevious(): Boolean {
        val s = _state.value
        return s.currentTrack != null && (s.currentIndex > 0 || _position.value.positionMs > 0L)
    }

    fun selectNextTrack(): TrackItem? {
        val s = _state.value
        val queue = s.queue
        if (queue.isEmpty()) {
            val firstRelated = s.relatedTracks.firstOrNull() ?: return null
            prepareTrack(firstRelated, s.relatedTracks)
            return firstRelated
        }

        val nextIndex = when {
            s.isShuffleEnabled && queue.size > 1 -> {
                var idx = Random.nextInt(queue.size)
                if (idx == s.currentIndex) idx = (idx + 1) % queue.size
                idx
            }
            s.currentIndex + 1 < queue.size -> s.currentIndex + 1
            else -> {
                val extra = s.relatedTracks.filter { rel -> queue.none { it.url == rel.url } }
                if (extra.isNotEmpty()) {
                    val combined = queue + extra
                    val target = combined[queue.size]
                    prepareTrack(target, combined)
                    return target
                }
                0
            }
        }
        val target = queue[nextIndex]
        prepareTrack(target, queue)
        return target
    }

    fun selectPreviousTrack(): TrackItem? {
        val s = _state.value
        val prevIndex = s.currentIndex - 1
        if (prevIndex >= 0 && prevIndex < s.queue.size) {
            val target = s.queue[prevIndex]
            prepareTrack(target, s.queue)
            return target
        }
        return null
    }
}

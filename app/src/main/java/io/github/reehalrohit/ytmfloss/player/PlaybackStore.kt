package io.github.reehalrohit.ytmfloss.player

import io.github.reehalrohit.ytmfloss.data.TrackDetails
import io.github.reehalrohit.ytmfloss.data.TrackItem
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
data class AudioPipelineStats(
    val sourceType: String = "Idle",
    val codec: String = "—",
    val mimeType: String = "—",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val audioFormatLabel: String = "—",
    val bufferedMs: Long = 0L,
    val qualityProfile: String = "—",
    val crossfadeSeconds: Int = 0
)

enum class RepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

object SleepTimerMath {
    const val FADE_OUT_WINDOW_SEC = 10

    fun volumeForRemainingSeconds(remainingSec: Int): Float = when {
        remainingSec <= 0 -> 0f
        remainingSec >= FADE_OUT_WINDOW_SEC -> 1f
        else -> (remainingSec.toFloat() / FADE_OUT_WINDOW_SEC.toFloat()).coerceIn(0f, 1f)
    }
}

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
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val audioSessionId: Int = 0,
    val pipelineStats: AudioPipelineStats = AudioPipelineStats(),
    val playerError: String? = null,
    val playbackMode: io.github.reehalrohit.ytmfloss.data.PlaybackMode = io.github.reehalrohit.ytmfloss.data.PlaybackMode.AUDIO,
    val isVideoPlaying: Boolean = false
) {
    val isRepeatOne: Boolean get() = repeatMode == RepeatMode.ONE
}

data class PlaybackPosition(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L
)

object PlaybackStore {
    const val CMD_PLAY_CURRENT = "io.github.reehalrohit.ytmfloss.CMD_PLAY_CURRENT"
    const val CMD_PLAY_NEXT = "io.github.reehalrohit.ytmfloss.CMD_PLAY_NEXT"
    const val CMD_PLAY_PREVIOUS = "io.github.reehalrohit.ytmfloss.CMD_PLAY_PREVIOUS"
    const val CMD_SET_SPEED = "io.github.reehalrohit.ytmfloss.CMD_SET_SPEED"
    const val CMD_SET_PITCH = "io.github.reehalrohit.ytmfloss.CMD_SET_PITCH"
    const val CMD_SET_SLEEP_TIMER = "io.github.reehalrohit.ytmfloss.CMD_SET_SLEEP_TIMER"
    const val CMD_SET_SLEEP_END_OF_TRACK = "io.github.reehalrohit.ytmfloss.CMD_SET_SLEEP_END_OF_TRACK"
    const val CMD_SET_SKIP_SILENCE = "io.github.reehalrohit.ytmfloss.CMD_SET_SKIP_SILENCE"
    const val CMD_SET_CROSSFADE = "io.github.reehalrohit.ytmfloss.CMD_SET_CROSSFADE"
    const val CMD_SET_AUDIO_OFFLOAD = "io.github.reehalrohit.ytmfloss.CMD_SET_AUDIO_OFFLOAD"
    const val CMD_APPLY_AUDIO_FX = "io.github.reehalrohit.ytmfloss.CMD_APPLY_AUDIO_FX"
    const val CMD_SET_PLAYBACK_MODE = "io.github.reehalrohit.ytmfloss.CMD_SET_PLAYBACK_MODE"
    const val CMD_TOGGLE_LIKE = "io.github.reehalrohit.ytmfloss.CMD_TOGGLE_LIKE"
    const val CMD_TOGGLE_SHUFFLE = "io.github.reehalrohit.ytmfloss.CMD_TOGGLE_SHUFFLE"
    const val CMD_CYCLE_REPEAT = "io.github.reehalrohit.ytmfloss.CMD_CYCLE_REPEAT"
    const val CMD_SET_AUTOMIX = "io.github.reehalrohit.ytmfloss.CMD_SET_AUTOMIX"
    const val EXTRA_SPEED = "speed"
    const val EXTRA_PITCH = "pitch"
    const val EXTRA_MINUTES = "minutes"
    const val EXTRA_ENABLED = "enabled"
    const val EXTRA_SECONDS = "seconds"
    const val EXTRA_PLAYBACK_MODE = "playback_mode"

    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private val _position = MutableStateFlow(PlaybackPosition())
    val position: StateFlow<PlaybackPosition> = _position.asStateFlow()

    fun update(transform: (PlaybackSnapshot) -> PlaybackSnapshot) {
        _state.update(transform)
    }

    fun updatePosition(positionMs: Long, durationMs: Long, bufferedPositionMs: Long = 0L) {
        val clampedPos = positionMs.coerceAtLeast(0L)
        val clampedDur = durationMs.coerceAtLeast(0L)
        val clampedBuf = bufferedPositionMs.coerceAtLeast(clampedPos)
            .let { if (clampedDur > 0L) it.coerceAtMost(clampedDur) else it }
        _position.update { current ->
            if (current.positionMs == clampedPos &&
                current.durationMs == clampedDur &&
                current.bufferedPositionMs == clampedBuf
            ) {
                current
            } else {
                PlaybackPosition(
                    positionMs = clampedPos,
                    durationMs = clampedDur,
                    bufferedPositionMs = clampedBuf
                )
            }
        }
    }

    @Volatile
    private var pendingResumePositionMs: Long = 0L

    fun restorePersistedQueue(queue: List<TrackItem>, currentIndex: Int, positionMs: Long): Boolean {
        if (queue.isEmpty() || _state.value.currentTrack != null) return false
        val safeIdx = currentIndex.coerceIn(0, queue.lastIndex)
        val track = queue[safeIdx]
        val clampedPos = positionMs.coerceAtLeast(0L)
        pendingResumePositionMs = clampedPos
        _state.update { s ->
            s.copy(
                currentTrack = track,
                currentDetails = null,
                queue = queue,
                currentIndex = safeIdx,
                isPlaying = false,
                isBuffering = false,
                playerError = null
            )
        }
        val fallbackDur = (track.durationSeconds * 1000L).coerceAtLeast(0L)
        updatePosition(if (fallbackDur > 0L) clampedPos.coerceAtMost(fallbackDur) else clampedPos, fallbackDur)
        return true
    }

    fun consumePendingResumePositionMs(trackUrl: String): Long {
        val pos = pendingResumePositionMs
        pendingResumePositionMs = 0L
        return if (_state.value.currentTrack?.url == trackUrl) pos else 0L
    }

    fun prepareTrack(track: TrackItem, sourceList: List<TrackItem>) {
        pendingResumePositionMs = 0L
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

    fun hasNext(autoplayRelated: Boolean = true): Boolean {
        val s = _state.value
        if (s.queue.isEmpty()) return autoplayRelated && s.relatedTracks.isNotEmpty()
        return s.currentIndex + 1 < s.queue.size ||
            (autoplayRelated && s.relatedTracks.isNotEmpty()) ||
            s.queue.size > 1
    }

    fun hasPrevious(): Boolean {
        val s = _state.value
        return s.currentTrack != null && (s.currentIndex > 0 || _position.value.positionMs > 0L)
    }

    fun selectNextTrack(autoplayRelated: Boolean = true): TrackItem? {
        val s = _state.value
        val queue = s.queue
        if (queue.isEmpty()) {
            if (!autoplayRelated) return null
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
            s.repeatMode == RepeatMode.ALL -> 0
            autoplayRelated -> {
                val extra = s.relatedTracks.filter { rel -> queue.none { it.url == rel.url } }
                if (extra.isNotEmpty()) {
                    val combined = queue + extra
                    val target = combined[queue.size]
                    prepareTrack(target, combined)
                    return target
                }
                0
            }
            else -> return null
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

    fun playNextInQueue(track: TrackItem) {
        _state.update { s ->
            if (s.queue.isEmpty() || s.currentTrack == null) {
                return@update s
            }
            val currentUrl = s.currentTrack.url
            if (track.url == currentUrl) return@update s
            val filtered = s.queue.filter { it.url != track.url }.toMutableList()
            val curIdx = filtered.indexOfFirst { it.url == currentUrl }.coerceAtLeast(0)
            val insertAt = (curIdx + 1).coerceAtMost(filtered.size)
            filtered.add(insertAt, track)
            s.copy(queue = filtered, currentIndex = curIdx)
        }
    }

    fun addToQueue(track: TrackItem): Boolean {
        var added = false
        _state.update { s ->
            if (s.queue.any { it.url == track.url }) return@update s
            added = true
            s.copy(queue = s.queue + track)
        }
        return added
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _state.update { s ->
            if (fromIndex !in s.queue.indices || toIndex !in s.queue.indices || fromIndex == toIndex) {
                return@update s
            }
            val mutable = s.queue.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val currentUrl = s.currentTrack?.url
            val newCurrentIdx = if (currentUrl != null) {
                mutable.indexOfFirst { it.url == currentUrl }
            } else s.currentIndex
            s.copy(queue = mutable, currentIndex = newCurrentIdx)
        }
    }

    fun blendQueueDjMode() {
        _state.update { s ->
            if (s.queue.size <= 2) return@update s
            val blended = io.github.reehalrohit.ytmfloss.data.SmartQueueBuilder.blendQueue(
                tracks = s.queue,
                keepFirst = s.currentTrack
            )
            val currentUrl = s.currentTrack?.url
            val newCurrentIdx = if (currentUrl != null) {
                blended.indexOfFirst { it.url == currentUrl }.coerceAtLeast(0)
            } else 0
            s.copy(queue = blended, currentIndex = newCurrentIdx)
        }
    }

    fun removeFromQueue(trackUrl: String): Boolean {
        var removed = false
        _state.update { s ->
            // Prevent removing the actively playing item to keep state coherent
            if (s.currentTrack?.url == trackUrl) return@update s
            val updated = s.queue.filter { it.url != trackUrl }
            if (updated.size == s.queue.size) return@update s
            removed = true
            val newCurrentIdx = s.currentTrack?.url?.let { cur ->
                updated.indexOfFirst { it.url == cur }
            } ?: -1
            s.copy(queue = updated, currentIndex = newCurrentIdx)
        }
        return removed
    }

    fun clearUpcomingQueue(): Int {
        var removedCount = 0
        _state.update { s ->
            val current = s.currentTrack
            if (current == null) {
                if (s.queue.isEmpty()) return@update s
                removedCount = s.queue.size
                s.copy(queue = emptyList(), currentIndex = -1)
            } else {
                val updated = listOf(current)
                removedCount = (s.queue.size - updated.size).coerceAtLeast(0)
                if (removedCount == 0) return@update s
                s.copy(queue = updated, currentIndex = 0)
            }
        }
        return removedCount
    }
}

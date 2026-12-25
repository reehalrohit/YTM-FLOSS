package io.github.reehalrohit.ytmfloss.desktop

import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class DesktopPlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val formatLabel: String = "",
    val bitrateKbps: Int = 0,
    val errorMessage: String? = null
)

/**
 * Embedded JavaFX MediaPlayer engine backed by [DesktopStreamProxy] so YouTube Music M4A streams
 * play natively on Windows, macOS, and Linux with zero external media players required.
 */
class DesktopAudioPlayer(
    var onTrackEnded: () -> Unit = {}
) {
    private val proxy = DesktopStreamProxy()
    private val fxStarted = AtomicBoolean(false)
    private var mediaPlayer: MediaPlayer? = null
    private var currentCandidates: List<String> = emptyList()
    private var currentExt: String = "m4a"
    private var currentMime: String = "audio/mp4"
    private var candidateIndex: Int = 0

    private val _state = MutableStateFlow(DesktopPlaybackState())
    val state: StateFlow<DesktopPlaybackState> = _state.asStateFlow()

    private fun ensureFxToolkit(): Boolean {
        if (fxStarted.get()) return true
        val latch = CountDownLatch(1)
        var ok = false
        try {
            Platform.startup {
                ok = true
                latch.countDown()
            }
            latch.await(5, TimeUnit.SECONDS)
            fxStarted.set(true)
            return ok || fxStarted.get()
        } catch (_: IllegalStateException) {
            // Toolkit already initialized
            fxStarted.set(true)
            return true
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                isBuffering = false,
                errorMessage = "Audio toolkit unavailable: ${t.message}"
            )
            return false
        }
    }

    fun playStream(resolved: DesktopResolvedStream, initialVolume: Float) {
        currentCandidates = listOf(resolved.streamUrl) + resolved.fallbackUrls
        currentExt = resolved.extension
        currentMime = resolved.contentType
        candidateIndex = 0
        _state.value = _state.value.copy(
            isBuffering = true,
            isPlaying = false,
            positionMs = 0L,
            durationMs = (resolved.durationSeconds * 1000L).coerceAtLeast(0L),
            volume = initialVolume.coerceIn(0f, 1f),
            formatLabel = resolved.formatLabel,
            bitrateKbps = resolved.bitrateKbps,
            errorMessage = null
        )
        startCandidate(candidateIndex)
    }

    private fun startCandidate(index: Int) {
        if (index !in currentCandidates.indices) {
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = "Could not play audio stream on this system"
            )
            return
        }
        if (!ensureFxToolkit()) return
        val localUrl = proxy.register(currentCandidates[index], currentExt, currentMime)
        Platform.runLater {
            try {
                disposeCurrentPlayer()
                val media = Media(localUrl)
                val player = MediaPlayer(media)
                player.volume = _state.value.volume.toDouble().coerceIn(0.0, 1.0)
                player.setOnReady {
                    val dur = media.duration.toMillis().toLong().coerceAtLeast(0L)
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        durationMs = if (dur > 0L) dur else _state.value.durationMs,
                        errorMessage = null
                    )
                    player.play()
                }
                player.setOnPlaying {
                    _state.value = _state.value.copy(isPlaying = true, isBuffering = false)
                }
                player.setOnPaused {
                    _state.value = _state.value.copy(isPlaying = false)
                }
                player.setOnStopped {
                    _state.value = _state.value.copy(isPlaying = false)
                }
                player.currentTimeProperty().addListener { _, _, newVal ->
                    val pos = newVal?.toMillis()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    _state.value = _state.value.copy(positionMs = pos)
                }
                player.setOnEndOfMedia {
                    _state.value = _state.value.copy(isPlaying = false)
                    onTrackEnded()
                }
                player.setOnError {
                    val nextIdx = candidateIndex + 1
                    if (nextIdx < currentCandidates.size) {
                        candidateIndex = nextIdx
                        startCandidate(nextIdx)
                    } else {
                        val msg = player.error?.message ?: "Playback error"
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = msg
                        )
                    }
                }
                mediaPlayer = player
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = t.message ?: "Failed to initialize player"
                )
            }
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        if (!ensureFxToolkit()) return
        Platform.runLater {
            if (player.status == MediaPlayer.Status.PLAYING) {
                player.pause()
            } else {
                player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        if (!ensureFxToolkit()) return
        val clamped = positionMs.coerceAtLeast(0L)
        _state.value = _state.value.copy(positionMs = clamped)
        Platform.runLater {
            runCatching { player.seek(Duration.millis(clamped.toDouble())) }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = clamped)
        val player = mediaPlayer ?: return
        if (!fxStarted.get()) return
        Platform.runLater {
            runCatching { player.volume = clamped.toDouble() }
        }
    }

    private fun disposeCurrentPlayer() {
        val old = mediaPlayer ?: return
        mediaPlayer = null
        runCatching {
            old.stop()
            old.dispose()
        }
    }

    fun release() {
        if (fxStarted.get()) {
            Platform.runLater { disposeCurrentPlayer() }
        }
        proxy.stop()
    }
}

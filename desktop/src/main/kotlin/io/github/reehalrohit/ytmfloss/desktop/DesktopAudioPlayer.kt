package io.github.reehalrohit.ytmfloss.desktop

import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class DesktopPlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val speed: Float = 1.0f,
    val formatLabel: String = "",
    val bitrateKbps: Int = 0,
    val sourceLabel: String = "Idle",
    val proxyPort: Int = 0,
    val errorMessage: String? = null,
    val isVideoPlaying: Boolean = false
)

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
    private var eqSettings: DesktopEqSettings = DesktopEqSettings()
    private var volumeMultiplier: Float = 1.0f
    @Volatile
    private var pendingFadeInSec: Int = 0
    @Volatile
    private var lastPositionEmitMs: Long = 0L
    @Volatile
    private var lastPositionValueMs: Long = -1L
    @Volatile
    private var ecoMode: Boolean = false
    @Volatile
    private var windowMinimized: Boolean = false

    private val _state = MutableStateFlow(DesktopPlaybackState())
    val state: StateFlow<DesktopPlaybackState> = _state.asStateFlow()

    fun setPowerHints(ecoActive: Boolean, minimized: Boolean) {
        ecoMode = ecoActive
        windowMinimized = minimized
    }

    private fun ensureFxToolkit(): Boolean {
        if (fxStarted.get()) return true
        val latch = CountDownLatch(1)
        try {
            Platform.startup { latch.countDown() }
            latch.await(5, TimeUnit.SECONDS)
            fxStarted.set(true)
            return true
        } catch (_: IllegalStateException) {
            fxStarted.set(true)
            return true
        } catch (t: Throwable) {
            _state.value = _state.value.copy(isBuffering = false, errorMessage = "Audio toolkit unavailable: ${t.message}")
            return false
        }
    }

    fun playLocalFile(filePath: String, formatLabel: String, bitrateKbps: Int, sourceLabel: String, initialVolume: Float, fadeInSeconds: Int = 0) {
        val file = File(filePath)
        if (!file.exists()) {
            _state.value = _state.value.copy(isBuffering = false, errorMessage = "File not found: $filePath")
            return
        }
        volumeMultiplier = 1f
        pendingFadeInSec = fadeInSeconds.coerceIn(0, 12)
        lastPositionEmitMs = 0L
        lastPositionValueMs = -1L
        currentCandidates = listOf(file.toURI().toString())
        candidateIndex = 0
        _state.value = _state.value.copy(
            isBuffering = true, isPlaying = false, positionMs = 0L, durationMs = 0L,
            volume = initialVolume.coerceIn(0f, 1f), formatLabel = formatLabel, bitrateKbps = bitrateKbps,
            sourceLabel = sourceLabel, errorMessage = null, isVideoPlaying = false
        )
        startUri(file.toURI().toString(), isDirect = true)
    }

    fun playStream(resolved: DesktopResolvedStream, initialVolume: Float, fadeInSeconds: Int = 0) {
        volumeMultiplier = 1f
        pendingFadeInSec = fadeInSeconds.coerceIn(0, 12)
        lastPositionEmitMs = 0L
        lastPositionValueMs = -1L
        currentCandidates = listOf(resolved.streamUrl) + resolved.fallbackUrls
        currentExt = resolved.extension
        currentMime = resolved.contentType
        candidateIndex = 0
        _state.value = _state.value.copy(
            isBuffering = true, isPlaying = false, positionMs = 0L,
            durationMs = (resolved.durationSeconds * 1000L).coerceAtLeast(0L),
            volume = initialVolume.coerceIn(0f, 1f),
            formatLabel = resolved.formatLabel, bitrateKbps = resolved.bitrateKbps,
            sourceLabel = resolved.sourceLabel, errorMessage = null,
            isVideoPlaying = resolved.isVideoStream
        )
        if (resolved.isLocal || DesktopLocalAudio.isLocalUri(resolved.streamUrl)) {
            startUri(resolved.streamUrl, isDirect = true)
        } else {
            val port = proxy.ensureStarted()
            _state.value = _state.value.copy(proxyPort = port)
            startUri(proxy.register(currentCandidates[0], currentExt, currentMime), isDirect = false)
        }
    }

    private fun startUri(uri: String, isDirect: Boolean) {
        if (!ensureFxToolkit()) return
        Platform.runLater {
            try {
                disposeCurrentPlayer()
                val media = Media(uri)
                val player = MediaPlayer(media)
                val fadeInSec = pendingFadeInSec
                pendingFadeInSec = 0
                val targetVol = (_state.value.volume * volumeMultiplier).toDouble().coerceIn(0.0, 1.0)
                player.volume = if (fadeInSec > 0) 0.0 else targetVol
                player.rate = _state.value.speed.toDouble().coerceIn(0.5, 2.0)
                DesktopEqMath.applyTo(player.audioEqualizer, eqSettings)
                player.setOnReady {
                    val dur = media.duration.toMillis().toLong().coerceAtLeast(0L)
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        durationMs = if (dur > 0L) dur else _state.value.durationMs,
                        errorMessage = null
                    )
                    player.play()
                    if (fadeInSec > 0) {
                        val totalMs = (fadeInSec * 1000L).coerceIn(1_000L, 12_000L)
                        Thread {
                            val steps = (totalMs / 50L).toInt().coerceAtLeast(1)
                            for (i in 1..steps) {
                                if (mediaPlayer !== player) break
                                val p = i.toFloat() / steps.toFloat()
                                val vol = (_state.value.volume * volumeMultiplier * DesktopAutomixMath.fadeInGain(p)).toDouble().coerceIn(0.0, 1.0)
                                Platform.runLater { runCatching { player.volume = vol } }
                                runCatching { Thread.sleep(50L) }
                            }
                        }.apply { isDaemon = true; start() }
                    }
                }
                player.setOnPlaying { _state.value = _state.value.copy(isPlaying = true, isBuffering = false) }
                player.setOnPaused { _state.value = _state.value.copy(isPlaying = false) }
                player.setOnStopped { _state.value = _state.value.copy(isPlaying = false) }
                player.currentTimeProperty().addListener { _, _, newVal ->
                    if (windowMinimized) return@addListener
                    val posMs = newVal?.toMillis()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    val now = System.currentTimeMillis()
                    val minInterval = if (ecoMode) 900L else 250L
                    if (now - lastPositionEmitMs >= minInterval || kotlin.math.abs(posMs - lastPositionValueMs) >= 1200L) {
                        lastPositionEmitMs = now
                        lastPositionValueMs = posMs
                        _state.value = _state.value.copy(positionMs = posMs)
                    }
                }
                player.setOnEndOfMedia {
                    _state.value = _state.value.copy(isPlaying = false)
                    onTrackEnded()
                }
                player.setOnError {
                    val nextIdx = candidateIndex + 1
                    if (!isDirect && nextIdx < currentCandidates.size) {
                        candidateIndex = nextIdx
                        startUri(proxy.register(currentCandidates[nextIdx], currentExt, currentMime), isDirect = false)
                    } else {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false, errorMessage = player.error?.message ?: "Playback error")
                    }
                }
                mediaPlayer = player
                DesktopVideoHost.setPlayer(if (_state.value.isVideoPlaying) player else null)
            } catch (t: Throwable) {
                _state.value = _state.value.copy(isPlaying = false, isBuffering = false, errorMessage = t.message ?: "Failed to initialize player")
            }
        }
    }

    fun applyEq(settings: DesktopEqSettings) {
        eqSettings = settings
        val p = mediaPlayer ?: return
        if (!fxStarted.get()) return
        Platform.runLater { DesktopEqMath.applyTo(p.audioEqualizer, settings) }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _state.value = _state.value.copy(speed = clamped)
        val p = mediaPlayer ?: return
        if (!fxStarted.get()) return
        Platform.runLater { runCatching { p.rate = clamped.toDouble() } }
    }

    fun setVolumeMultiplier(factor: Float) {
        volumeMultiplier = factor.coerceIn(0f, 1f)
        val p = mediaPlayer ?: return
        if (!fxStarted.get()) return
        Platform.runLater { runCatching { p.volume = (_state.value.volume * volumeMultiplier).toDouble().coerceIn(0.0, 1.0) } }
    }

    fun pause() {
        val p = mediaPlayer ?: return
        if (!fxStarted.get()) return
        Platform.runLater { runCatching { p.pause() } }
    }

    fun togglePlayPause() {
        val p = mediaPlayer ?: return
        if (!ensureFxToolkit()) return
        Platform.runLater {
            if (p.status == MediaPlayer.Status.PLAYING) p.pause() else p.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val p = mediaPlayer ?: return
        if (!ensureFxToolkit()) return
        val clamped = positionMs.coerceAtLeast(0L)
        _state.value = _state.value.copy(positionMs = clamped)
        Platform.runLater { runCatching { p.seek(Duration.millis(clamped.toDouble())) } }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = clamped)
        val p = mediaPlayer ?: return
        if (!fxStarted.get()) return
        Platform.runLater { runCatching { p.volume = (clamped * volumeMultiplier).toDouble().coerceIn(0.0, 1.0) } }
    }

    private fun disposeCurrentPlayer() {
        DesktopVideoHost.setPlayer(null)
        val old = mediaPlayer ?: return
        mediaPlayer = null
        runCatching { old.stop(); old.dispose() }
    }

    /**
     * Smoothly fades out the currently playing track over [fadeSeconds] using an S-curve
     * DJ blend while the incoming track starts in parallel via [playStream]/[playLocalFile].
     */
    fun beginCrossfadeOut(fadeSeconds: Int) {
        val fading = mediaPlayer ?: return
        if (fadeSeconds <= 0 || !fxStarted.get()) return
        mediaPlayer = null
        DesktopVideoHost.setPlayer(null)
        val totalMs = (fadeSeconds * 1000L).coerceIn(1_000L, 12_000L)
        val startVol = fading.volume
        Thread {
            val steps = (totalMs / 50L).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val p = i.toFloat() / steps.toFloat()
                val nextVol = (startVol * DesktopAutomixMath.fadeOutGain(p)).coerceIn(0.0, 1.0)
                Platform.runLater { runCatching { fading.volume = nextVol } }
                runCatching { Thread.sleep(50L) }
            }
            Platform.runLater { runCatching { fading.stop(); fading.dispose() } }
        }.apply { isDaemon = true; start() }
    }

    fun release() {
        if (fxStarted.get()) Platform.runLater { disposeCurrentPlayer() }
        proxy.stop()
    }
}

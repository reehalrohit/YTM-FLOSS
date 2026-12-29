package io.github.reehalrohit.ytmfloss.desktop

import javafx.scene.media.AudioEqualizer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object DesktopEqMath {
    const val BAND_COUNT = 10
    const val MIN_DB = -12.0
    const val MAX_DB = 12.0
    val BAND_LABELS = listOf("32Hz", "64Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz")

    fun clampGains(raw: List<Double>): List<Double> =
        List(BAND_COUNT) { idx -> raw.getOrElse(idx) { 0.0 }.coerceIn(MIN_DB, MAX_DB) }

    fun applyTo(equalizer: AudioEqualizer, settings: DesktopEqSettings) {
        runCatching {
            equalizer.isEnabled = settings.enabled
            val clamped = clampGains(settings.gainsDb)
            val bands = equalizer.bands
            for (i in 0 until minOf(bands.size, BAND_COUNT)) {
                bands[i].gain = clamped[i]
            }
        }
    }
}

object DesktopAutomixMath {
    private val HIGH_ENERGY_HINTS = listOf(
        "remix", "club", "mix", "edm", "dance", "party", "dj", "phonk", "techno", "house", "bass", "trap", "bhangra"
    )
    private val ACOUSTIC_HINTS = listOf(
        "acoustic", "unplugged", "piano", "lofi", "lo-fi", "ballad", "interlude", "intro", "outro", "skit"
    )

    fun computeCrossfadeSeconds(
        outgoingTitle: String,
        outgoingDurationMs: Long,
        incomingTitle: String,
        incomingDurationMs: Long,
        userCrossfadeSeconds: Int,
        automixEnabled: Boolean
    ): Int {
        if (!automixEnabled) return userCrossfadeSeconds.coerceIn(0, 12)
        val shorterMs = minOf(
            outgoingDurationMs.takeIf { it > 0L } ?: 180_000L,
            incomingDurationMs.takeIf { it > 0L } ?: 180_000L
        )
        val combined = "$outgoingTitle $incomingTitle".lowercase()
        val isHighEnergy = HIGH_ENERGY_HINTS.any { combined.contains(it) }
        val isAcoustic = ACOUSTIC_HINTS.any { combined.contains(it) }
        return when {
            shorterMs < 95_000L -> 3
            isAcoustic -> 5
            isHighEnergy && shorterMs >= 180_000L -> 9
            shorterMs >= 260_000L -> 8
            shorterMs >= 160_000L -> 6
            else -> 4
        }
    }

    fun shouldArm(positionMs: Long, durationMs: Long, fadeSeconds: Int, repeatOne: Boolean): Boolean {
        if (fadeSeconds <= 0 || repeatOne) return false
        val fadeMs = fadeSeconds * 1000L
        if (durationMs < fadeMs * 2L + 2_000L) return false
        return (durationMs - positionMs) in 800L..fadeMs
    }

    fun fadeOutGain(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        return cos(smooth * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }

    fun fadeInGain(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        return sin(smooth * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }
}

object DesktopSleepTimerMath {
    const val FADE_OUT_WINDOW_SEC = 10

    fun volumeFactor(remainingSec: Int): Float = when {
        remainingSec <= 0 -> 0f
        remainingSec >= FADE_OUT_WINDOW_SEC -> 1f
        else -> (remainingSec.toFloat() / FADE_OUT_WINDOW_SEC.toFloat()).coerceIn(0f, 1f)
    }
}

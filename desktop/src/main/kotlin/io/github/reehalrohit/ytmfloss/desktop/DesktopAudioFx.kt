package io.github.reehalrohit.ytmfloss.desktop

import javafx.scene.media.AudioEqualizer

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

object DesktopSleepTimerMath {
    const val FADE_OUT_WINDOW_SEC = 10

    fun volumeFactor(remainingSec: Int): Float = when {
        remainingSec <= 0 -> 0f
        remainingSec >= FADE_OUT_WINDOW_SEC -> 1f
        else -> (remainingSec.toFloat() / FADE_OUT_WINDOW_SEC.toFloat()).coerceIn(0f, 1f)
    }
}

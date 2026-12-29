package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Built-in equalizer presets expressed in millibels (-1500..+1500 mB = -15..+15 dB)
 * across 10 canonical bands matching Desktop (32Hz..16kHz).
 */
enum class EqPreset(val label: String, val bandsMb: List<Int>, val bassBoost: Int, val loudnessMb: Int) {
    FLAT("Flat", List(10) { 0 }, 0, 0),
    BASS_BOOST("Bass", listOf(700, 600, 450, 200, 0, 0, 50, 100, 150, 150), 600, 150),
    VOCAL("Vocal", listOf(-200, -150, 0, 200, 400, 450, 300, 150, 0, -100), 0, 100),
    ROCK("Rock", listOf(500, 400, 250, -100, -200, -50, 250, 400, 500, 500), 250, 100),
    POP("Pop", listOf(-100, 150, 350, 400, 200, 0, 150, 250, 150, -50), 150, 100),
    LATE_NIGHT("Night", listOf(300, 250, 150, 50, 0, -50, -200, -350, -450, -500), 200, 450),
    CUSTOM("Custom", List(10) { 0 }, 0, 0)
}

data class AudioFxSettings(
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.FLAT,
    val bandsMb: List<Int> = EqPreset.FLAT.bandsMb,
    val bassBoostStrength: Int = 0, // 0..1000
    val loudnessGainMb: Int = 0     // 0..1500
)

object AudioFxMath {
    const val BAND_COUNT = 10
    const val LEGACY_BAND_COUNT = 5
    const val MIN_BAND_MB = -1500
    const val MAX_BAND_MB = 1500
    const val MAX_BASS_STRENGTH = 1000
    const val MAX_LOUDNESS_MB = 1500
    val BAND_LABELS = listOf("32Hz", "64Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz")

    fun clampBands(raw: List<Int>): List<Int> =
        List(BAND_COUNT) { idx -> raw.getOrElse(idx) { 0 }.coerceIn(MIN_BAND_MB, MAX_BAND_MB) }

    /** Smoothly expands a legacy 5-band curve into 10 canonical bands. */
    fun migrateLegacyBands(legacy: List<Int>): List<Int> {
        if (legacy.isEmpty()) return EqPreset.FLAT.bandsMb
        val src = List(LEGACY_BAND_COUNT) { idx -> legacy.getOrElse(idx) { 0 }.coerceIn(MIN_BAND_MB, MAX_BAND_MB) }
        return List(BAND_COUNT) { idx ->
            val norm = idx.toFloat() / (BAND_COUNT - 1).toFloat()
            val pos = (norm * (LEGACY_BAND_COUNT - 1)).coerceIn(0f, (LEGACY_BAND_COUNT - 1).toFloat())
            val low = pos.toInt()
            val high = (low + 1).coerceAtMost(LEGACY_BAND_COUNT - 1)
            val frac = pos - low
            (src[low] + ((src[high] - src[low]) * frac).toInt()).coerceIn(MIN_BAND_MB, MAX_BAND_MB)
        }
    }

    fun encodeBands(bands: List<Int>): String = clampBands(bands).joinToString(",")

    fun decodeBands(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return EqPreset.FLAT.bandsMb
        val parsed = raw.split(",").mapNotNull { it.trim().toIntOrNull() }
        return when {
            parsed.isEmpty() -> EqPreset.FLAT.bandsMb
            parsed.size == LEGACY_BAND_COUNT -> migrateLegacyBands(parsed)
            else -> clampBands(parsed)
        }
    }

    fun formatDb(millibels: Int): String {
        val db = millibels / 100.0
        val rounded = kotlin.math.round(db * 2.0) / 2.0
        return when {
            rounded > 0.0 -> "+%.1f dB".format(java.util.Locale.US, rounded)
            else -> "%.1f dB".format(java.util.Locale.US, rounded)
        }
    }

    /**
     * Maps our 10 canonical band levels onto a hardware Equalizer with any number of bands.
     */
    fun mapBandLevel(
        targetBandIndex: Int,
        hardwareBandCount: Int,
        canonicalBandsMb: List<Int>,
        minMb: Short,
        maxMb: Short
    ): Short {
        val clamped = clampBands(canonicalBandsMb)
        val norm = if (hardwareBandCount <= 1) 0f else targetBandIndex.toFloat() / (hardwareBandCount - 1)
        val srcPos = (norm * (BAND_COUNT - 1)).coerceIn(0f, (BAND_COUNT - 1).toFloat())
        val low = srcPos.toInt()
        val high = (low + 1).coerceAtMost(BAND_COUNT - 1)
        val frac = srcPos - low
        val interpolated = clamped[low] + ((clamped[high] - clamped[low]) * frac).toInt()
        return interpolated.coerceIn(minMb.toInt(), maxMb.toInt()).toShort()
    }
}

class AudioFxStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(readFromPrefs())
    val settings: StateFlow<AudioFxSettings> = _settings.asStateFlow()

    private fun readFromPrefs(): AudioFxSettings {
        val presetName = prefs.getString(KEY_PRESET, EqPreset.FLAT.name)
        val preset = EqPreset.entries.firstOrNull { it.name == presetName } ?: EqPreset.FLAT
        return AudioFxSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            preset = preset,
            bandsMb = AudioFxMath.decodeBands(prefs.getString(KEY_BANDS, null)),
            bassBoostStrength = prefs.getInt(KEY_BASS, 0).coerceIn(0, AudioFxMath.MAX_BASS_STRENGTH),
            loudnessGainMb = prefs.getInt(KEY_LOUDNESS, 0).coerceIn(0, AudioFxMath.MAX_LOUDNESS_MB)
        )
    }

    private fun save(next: AudioFxSettings) {
        val normalized = next.copy(
            bandsMb = AudioFxMath.clampBands(next.bandsMb),
            bassBoostStrength = next.bassBoostStrength.coerceIn(0, AudioFxMath.MAX_BASS_STRENGTH),
            loudnessGainMb = next.loudnessGainMb.coerceIn(0, AudioFxMath.MAX_LOUDNESS_MB)
        )
        prefs.edit {
            putBoolean(KEY_ENABLED, normalized.enabled)
            putString(KEY_PRESET, normalized.preset.name)
            putString(KEY_BANDS, AudioFxMath.encodeBands(normalized.bandsMb))
            putInt(KEY_BASS, normalized.bassBoostStrength)
            putInt(KEY_LOUDNESS, normalized.loudnessGainMb)
        }
        _settings.value = normalized
    }

    fun setEnabled(enabled: Boolean) {
        save(_settings.value.copy(enabled = enabled))
    }

    fun selectPreset(preset: EqPreset) {
        save(
            _settings.value.copy(
                enabled = true,
                preset = preset,
                bandsMb = preset.bandsMb,
                bassBoostStrength = preset.bassBoost,
                loudnessGainMb = preset.loudnessMb
            )
        )
    }

    fun setBandLevel(index: Int, millibels: Int) {
        if (index !in 0 until AudioFxMath.BAND_COUNT) return
        val updated = _settings.value.bandsMb.toMutableList()
        updated[index] = millibels.coerceIn(AudioFxMath.MIN_BAND_MB, AudioFxMath.MAX_BAND_MB)
        save(_settings.value.copy(enabled = true, preset = EqPreset.CUSTOM, bandsMb = updated))
    }

    fun setBassBoost(strength: Int) {
        save(_settings.value.copy(enabled = true, bassBoostStrength = strength.coerceIn(0, AudioFxMath.MAX_BASS_STRENGTH)))
    }

    fun setLoudnessGain(millibels: Int) {
        save(_settings.value.copy(enabled = true, loudnessGainMb = millibels.coerceIn(0, AudioFxMath.MAX_LOUDNESS_MB)))
    }

    fun reset() {
        save(AudioFxSettings(enabled = false))
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_audio_fx"
        private const val KEY_ENABLED = "fx_enabled"
        private const val KEY_PRESET = "fx_preset"
        private const val KEY_BANDS = "fx_bands"
        private const val KEY_BASS = "fx_bass"
        private const val KEY_LOUDNESS = "fx_loudness"

        @Volatile
        private var instance: AudioFxStore? = null

        fun getInstance(context: Context): AudioFxStore =
            instance ?: synchronized(this) {
                instance ?: AudioFxStore(context).also { instance = it }
            }
    }
}

/**
 * Safely manages Android platform audio effects bound to an ExoPlayer `audioSessionId`.
 * All platform calls are guarded because OEM audio HAL implementations vary across devices.
 */
class AudioFxController {
    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    fun apply(audioSessionId: Int, settings: AudioFxSettings) {
        if (audioSessionId <= 0) return
        if (attachedSessionId != audioSessionId) {
            release()
            attachedSessionId = audioSessionId
            if (settings.enabled) {
                attach(audioSessionId)
            }
        } else if (settings.enabled && equalizer == null && bassBoost == null && loudnessEnhancer == null) {
            attach(audioSessionId)
        }

        val enabled = settings.enabled
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = enabled
                if (enabled) {
                    val range = eq.bandLevelRange
                    val minMb = range?.getOrNull(0) ?: AudioFxMath.MIN_BAND_MB.toShort()
                    val maxMb = range?.getOrNull(1) ?: AudioFxMath.MAX_BAND_MB.toShort()
                    val count = eq.numberOfBands.toInt()
                    for (band in 0 until count) {
                        val level = AudioFxMath.mapBandLevel(band, count, settings.bandsMb, minMb, maxMb)
                        eq.setBandLevel(band.toShort(), level)
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = enabled && settings.bassBoostStrength > 0
                if (enabled && bb.strengthSupported) {
                    bb.setStrength(settings.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                le.enabled = enabled && settings.loudnessGainMb > 0
                if (enabled) {
                    le.setTargetGain(settings.loudnessGainMb.coerceIn(0, AudioFxMath.MAX_LOUDNESS_MB))
                }
            }
        }
    }

    private fun attach(sessionId: Int) {
        equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, sessionId) }.getOrNull()
        loudnessEnhancer = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }
}

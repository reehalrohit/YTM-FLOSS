package io.github.reehalrohit.ytmfloss.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AutomixCurve {
    EQUAL_POWER,
    S_CURVE
}

data class AutomixPlan(
    val crossfadeSeconds: Int,
    val leadInMs: Long,
    val curve: AutomixCurve,
    val reason: String
)

/**
 * Pure-Kotlin equal-power and S-curve Automix transition math used by [MusicPlaybackService]
 * when blending outgoing and incoming ExoPlayers. Equal-power curves preserve perceived loudness
 * through the midpoint; S-curve DJ blends keep vocals clear while swapping energy smoothly.
 */
object CrossfadeMath {
    private val HIGH_ENERGY_HINTS = listOf(
        "remix", "club", "mix", "edm", "dance", "party", "dj", "phonk", "techno", "house", "bass", "trap", "bhangra"
    )
    private val ACOUSTIC_HINTS = listOf(
        "acoustic", "unplugged", "piano", "lofi", "lo-fi", "ballad", "interlude", "intro", "outro", "skit"
    )

    fun computeAutomixPlan(
        outgoingTitle: String,
        outgoingDurationMs: Long,
        incomingTitle: String,
        incomingDurationMs: Long,
        userCrossfadeSeconds: Int,
        automixEnabled: Boolean
    ): AutomixPlan {
        if (!automixEnabled) {
            val sec = userCrossfadeSeconds.coerceIn(0, 12)
            return AutomixPlan(
                crossfadeSeconds = sec,
                leadInMs = sec * 1000L,
                curve = AutomixCurve.EQUAL_POWER,
                reason = if (sec > 0) "Manual ${sec}s crossfade" else "Off"
            )
        }
        val shorterMs = minOf(
            outgoingDurationMs.takeIf { it > 0L } ?: 180_000L,
            incomingDurationMs.takeIf { it > 0L } ?: 180_000L
        )
        val combinedText = "$outgoingTitle $incomingTitle".lowercase()
        val isHighEnergy = HIGH_ENERGY_HINTS.any { combinedText.contains(it) }
        val isAcoustic = ACOUSTIC_HINTS.any { combinedText.contains(it) }

        val targetSec = when {
            shorterMs < 95_000L -> 3
            isAcoustic -> 5
            isHighEnergy && shorterMs >= 180_000L -> 9
            shorterMs >= 260_000L -> 8
            shorterMs >= 160_000L -> 6
            else -> 4
        }
        val tailLeadMs = when {
            outgoingDurationMs >= 240_000L && !isHighEnergy -> 1_200L
            outgoingDurationMs >= 180_000L -> 600L
            else -> 0L
        }
        val curve = if (isHighEnergy || targetSec >= 6) AutomixCurve.S_CURVE else AutomixCurve.EQUAL_POWER
        val reason = when {
            isHighEnergy -> "DJ S-curve • ${targetSec}s blend"
            isAcoustic -> "Soft fade • ${targetSec}s blend"
            else -> "Smart Automix • ${targetSec}s blend"
        }
        return AutomixPlan(
            crossfadeSeconds = targetSec,
            leadInMs = targetSec * 1000L + tailLeadMs,
            curve = curve,
            reason = reason
        )
    }

    fun shouldArmCrossfade(
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int,
        isRepeatOne: Boolean,
        leadInMs: Long = crossfadeSeconds * 1000L
    ): Boolean {
        if (crossfadeSeconds <= 0 || isRepeatOne) return false
        val fadeWindowMs = maxOf(crossfadeSeconds * 1000L, leadInMs)
        if (durationMs < fadeWindowMs * 2L + 2_000L) return false
        val remainingMs = durationMs - positionMs
        return remainingMs in 800L..fadeWindowMs
    }

    fun fadeOutGain(progress: Float, curve: AutomixCurve = AutomixCurve.EQUAL_POWER): Float {
        val t = progress.coerceIn(0f, 1f)
        return when (curve) {
            AutomixCurve.EQUAL_POWER -> cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
            AutomixCurve.S_CURVE -> {
                val smooth = t * t * (3f - 2f * t)
                cos(smooth * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
            }
        }
    }

    fun fadeInGain(progress: Float, curve: AutomixCurve = AutomixCurve.EQUAL_POWER): Float {
        val t = progress.coerceIn(0f, 1f)
        return when (curve) {
            AutomixCurve.EQUAL_POWER -> sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
            AutomixCurve.S_CURVE -> {
                val smooth = t * t * (3f - 2f * t)
                sin(smooth * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
            }
        }
    }
}

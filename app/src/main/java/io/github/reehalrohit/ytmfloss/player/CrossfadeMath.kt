package io.github.reehalrohit.ytmfloss.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin equal-power crossfade curve math used by [MusicPlaybackService] when blending
 * outgoing and incoming ExoPlayers. Equal-power curves preserve perceived loudness through the
 * midpoint compared to linear fades.
 */
object CrossfadeMath {
    fun shouldArmCrossfade(
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int,
        isRepeatOne: Boolean
    ): Boolean {
        if (crossfadeSeconds <= 0 || isRepeatOne) return false
        val fadeMs = crossfadeSeconds * 1000L
        if (durationMs < fadeMs * 2L + 2_000L) return false
        val remainingMs = durationMs - positionMs
        return remainingMs in 800L..fadeMs
    }

    fun fadeOutGain(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }

    fun fadeInGain(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }
}

package io.github.reehalrohit.ytmfloss.ui

import kotlin.math.abs

/**
 * Pure-Kotlin density-independent gesture threshold, velocity-flick, and elastic rubber-band
 * math shared across MiniPlayerBar, FullScreenPlayer, and FullScreenPlayerSheet.
 */
object GestureMath {
    const val MINI_SKIP_DISTANCE_DP = 56f
    const val MINI_SKIP_FLICK_DISTANCE_DP = 24f
    const val MINI_EXPAND_DISTANCE_DP = 36f

    const val ART_SKIP_DISTANCE_DP = 68f
    const val ART_SKIP_FLICK_DISTANCE_DP = 28f
    const val DISMISS_DISTANCE_DP = 88f
    const val DISMISS_FLICK_DISTANCE_DP = 34f

    const val SHEET_TOGGLE_DISTANCE_DP = 36f
    const val SHEET_TOGGLE_FLICK_DISTANCE_DP = 18f
    const val TAB_SWIPE_DISTANCE_DP = 44f
    const val TAB_SWIPE_FLICK_DISTANCE_DP = 20f

    const val FLICK_VELOCITY_DP_PER_SEC = 420f

    /**
     * Returns +1 for positive swipe (right/down), -1 for negative swipe (left/up), or 0 for cancel.
     * Supports both deliberate drags (distance threshold) and quick flicks (velocity threshold).
     */
    fun resolveSwipeDirection(
        deltaPx: Float,
        velocityPxPerSec: Float,
        density: Float,
        distanceThresholdDp: Float,
        flickDistanceDp: Float,
        flickVelocityDpPerSec: Float = FLICK_VELOCITY_DP_PER_SEC
    ): Int {
        val safeDensity = density.coerceAtLeast(1f)
        val deltaDp = deltaPx / safeDensity
        val velDp = velocityPxPerSec / safeDensity
        return when {
            deltaDp >= distanceThresholdDp -> 1
            deltaDp <= -distanceThresholdDp -> -1
            deltaDp >= flickDistanceDp && velDp >= flickVelocityDpPerSec -> 1
            deltaDp <= -flickDistanceDp && velDp <= -flickVelocityDpPerSec -> -1
            else -> 0
        }
    }

    /**
     * Smooth asymptotic rubber-band damping so dragging past a gesture limit feels elastic.
     */
    fun rubberBandOffset(rawPx: Float, maxPx: Float): Float {
        if (maxPx <= 0f) return 0f
        val absRaw = abs(rawPx)
        val damped = (absRaw * maxPx) / (absRaw + maxPx)
        return if (rawPx < 0f) -damped else damped
    }
}

package io.github.reehalrohit.ytmfloss.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureMathTest {

    @Test
    fun resolvesDeliberateDragsUsingDensityIndependentThresholds() {
        // 3.0x density: 68dp = 204px
        assertEquals(
            0,
            GestureMath.resolveSwipeDirection(
                deltaPx = 150f,
                velocityPxPerSec = 100f,
                density = 3f,
                distanceThresholdDp = GestureMath.ART_SKIP_DISTANCE_DP,
                flickDistanceDp = GestureMath.ART_SKIP_FLICK_DISTANCE_DP
            )
        )
        assertEquals(
            -1,
            GestureMath.resolveSwipeDirection(
                deltaPx = -210f,
                velocityPxPerSec = -80f,
                density = 3f,
                distanceThresholdDp = GestureMath.ART_SKIP_DISTANCE_DP,
                flickDistanceDp = GestureMath.ART_SKIP_FLICK_DISTANCE_DP
            )
        )
        // Same physical dp drag behaves identically on 1.5x density (68dp = 102px)
        assertEquals(
            1,
            GestureMath.resolveSwipeDirection(
                deltaPx = 105f,
                velocityPxPerSec = 50f,
                density = 1.5f,
                distanceThresholdDp = GestureMath.ART_SKIP_DISTANCE_DP,
                flickDistanceDp = GestureMath.ART_SKIP_FLICK_DISTANCE_DP
            )
        )
    }

    @Test
    fun triggersShortQuickFlicksBasedOnVelocity() {
        // 30dp drag (90px @ 3x) with fast 600dp/s flick (1800px/s) -> triggers next (-1)
        assertEquals(
            -1,
            GestureMath.resolveSwipeDirection(
                deltaPx = -90f,
                velocityPxPerSec = -1800f,
                density = 3f,
                distanceThresholdDp = GestureMath.ART_SKIP_DISTANCE_DP,
                flickDistanceDp = GestureMath.ART_SKIP_FLICK_DISTANCE_DP
            )
        )
        // Tiny 10dp jitter even at high velocity should NOT trigger
        assertEquals(
            0,
            GestureMath.resolveSwipeDirection(
                deltaPx = 30f,
                velocityPxPerSec = 2400f,
                density = 3f,
                distanceThresholdDp = GestureMath.ART_SKIP_DISTANCE_DP,
                flickDistanceDp = GestureMath.ART_SKIP_FLICK_DISTANCE_DP
            )
        )
    }

    @Test
    fun rubberBandDampingIsMonotonicSymmetricAndBounded() {
        val max = 120f
        val dSmall = GestureMath.rubberBandOffset(30f, max)
        val dLarge = GestureMath.rubberBandOffset(400f, max)
        val dNeg = GestureMath.rubberBandOffset(-400f, max)
        assertTrue(dSmall in 0f..30f)
        assertTrue(dLarge > dSmall && dLarge < max)
        assertEquals(-dLarge, dNeg, 0.001f)
        assertEquals(0f, GestureMath.rubberBandOffset(50f, 0f), 0.001f)
    }
}

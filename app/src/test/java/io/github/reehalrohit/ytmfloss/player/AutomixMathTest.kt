package io.github.reehalrohit.ytmfloss.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomixMathTest {

    @Test
    fun manualModeHonorsUserCrossfadeSeconds() {
        val plan = CrossfadeMath.computeAutomixPlan(
            outgoingTitle = "Song A",
            outgoingDurationMs = 200_000L,
            incomingTitle = "Song B",
            incomingDurationMs = 210_000L,
            userCrossfadeSeconds = 5,
            automixEnabled = false
        )
        assertEquals(5, plan.crossfadeSeconds)
        assertEquals(5_000L, plan.leadInMs)
        assertEquals(AutomixCurve.EQUAL_POWER, plan.curve)
    }

    @Test
    fun smartAutomixSelectsEnergyAndDurationAwarePlans() {
        val remixPlan = CrossfadeMath.computeAutomixPlan(
            outgoingTitle = "Night Drive (Club Remix)",
            outgoingDurationMs = 240_000L,
            incomingTitle = "Festival Mix",
            incomingDurationMs = 230_000L,
            userCrossfadeSeconds = 0,
            automixEnabled = true
        )
        assertEquals(9, remixPlan.crossfadeSeconds)
        assertEquals(AutomixCurve.S_CURVE, remixPlan.curve)
        assertTrue(remixPlan.leadInMs >= 9_000L)

        val acousticPlan = CrossfadeMath.computeAutomixPlan(
            outgoingTitle = "Piano Ballad",
            outgoingDurationMs = 190_000L,
            incomingTitle = "Acoustic Unplugged",
            incomingDurationMs = 190_000L,
            userCrossfadeSeconds = 0,
            automixEnabled = true
        )
        assertEquals(5, acousticPlan.crossfadeSeconds)
        assertEquals(AutomixCurve.EQUAL_POWER, acousticPlan.curve)

        val shortPlan = CrossfadeMath.computeAutomixPlan(
            outgoingTitle = "Short Track",
            outgoingDurationMs = 80_000L,
            incomingTitle = "Next Track",
            incomingDurationMs = 180_000L,
            userCrossfadeSeconds = 0,
            automixEnabled = true
        )
        assertEquals(3, shortPlan.crossfadeSeconds)
    }

    @Test
    fun sCurvePreservesPowerAndEndpoints() {
        assertEquals(1f, CrossfadeMath.fadeOutGain(0f, AutomixCurve.S_CURVE), 0.001f)
        assertEquals(0f, CrossfadeMath.fadeOutGain(1f, AutomixCurve.S_CURVE), 0.001f)
        assertEquals(0f, CrossfadeMath.fadeInGain(0f, AutomixCurve.S_CURVE), 0.001f)
        assertEquals(1f, CrossfadeMath.fadeInGain(1f, AutomixCurve.S_CURVE), 0.001f)
        val outMid = CrossfadeMath.fadeOutGain(0.5f, AutomixCurve.S_CURVE)
        val inMid = CrossfadeMath.fadeInGain(0.5f, AutomixCurve.S_CURVE)
        assertEquals(1f, outMid * outMid + inMid * inMid, 0.001f)
    }

    @Test
    fun leadInArmsEarlierWhenAutomixExtendsWindow() {
        assertFalse(CrossfadeMath.shouldArmCrossfade(230_000L, 240_000L, crossfadeSeconds = 8, isRepeatOne = false))
        assertTrue(CrossfadeMath.shouldArmCrossfade(230_000L, 240_000L, crossfadeSeconds = 8, isRepeatOne = false, leadInMs = 10_500L))
    }
}

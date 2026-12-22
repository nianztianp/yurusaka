package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.route.walk.GoldenWalkRoutesTest.Companion.profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * タイム挑戦 with height samples: the target pace follows Tobler's function continuously (`docs/BRISK_WALK.md`). The binary
 * NORMAL / SOFT pacing of profiles without samples is the fallback, covered by `BriskWalkTest`.
 */
class TimeAttackToblerTest {

    private fun pace(plan: TimeAttackPlan, from: Double, to: Double) = (plan.countedSecAt(to) - plan.countedSecAt(from)) / (to - from)

    @Test fun flatProfileWithSamplesEqualsTheFlatPlan() {
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(listOf(1000.0 to 0.0)))
        assertTrue(plan.continuous)
        assertEquals(420, plan.targetTotalSec)
        assertEquals(420.0, plan.countedTotalSec, 1e-6)
        assertEquals(210.0, plan.countedSecAt(500.0), 1e-6)
        assertEquals(0.42, plan.normalSecPerM, 1e-9)
    }

    @Test fun anOrangeClimbIsPacedByToblerNotByHalfTheGoal() {
        // 400 m flat, 200 m at +6 % (orange), 400 m flat.
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(listOf(400.0 to 0.0, 200.0 to 0.06, 400.0 to 0.0)))
        assertEquals(PaceClass.SOFT, plan.classAt(500.0))
        val flat = pace(plan, 100.0, 200.0)
        val up = pace(plan, 480.0, 520.0)
        assertEquals(plan.normalSecPerM, flat, 1e-9)
        assertEquals(Tobler.timeFactor(0.06), up / flat, 1e-6) // ×1.23 (the old rule: ×1.15 for any orange metre)
        // No stretch is free, so the whole target is counted.
        assertEquals(420.0, plan.countedTotalSec, 1e-6)
    }

    @Test fun theTargetPaceChangesContinuouslyWithTheGrade() {
        val paces = listOf(0.0, 0.02, 0.04, 0.06).map { g ->
            val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(listOf(400.0 to 0.0, 200.0 to g, 400.0 to 0.0)))
            pace(plan, 480.0, 520.0) / plan.normalSecPerM
        }
        assertEquals(1.0, paces.first(), 1e-9)
        paces.zipWithNext().forEach { (a, b) -> assertTrue("$a < $b", a < b) }
    }

    @Test fun aGentleDescentAsksForAQuickerPace() {
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(listOf(400.0 to 0.0, 300.0 to -0.05, 300.0 to 0.0)))
        val ratio = pace(plan, 520.0, 580.0) / plan.normalSecPerM
        assertEquals(Tobler.timeFactor(-0.05), ratio, 1e-6) // 0.84
        assertEquals(420.0, plan.countedTotalSec, 1e-6)
    }

    @Test fun redStretchesStayFreeAndTheHeadlineTargetHolds() {
        // 300 m flat, 150 m at 12 % (red), 550 m flat.
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(listOf(300.0 to 0.0, 150.0 to 0.12, 550.0 to 0.0)))
        assertEquals(420, plan.targetTotalSec)
        assertEquals(PaceClass.FREE, plan.classAt(375.0))
        assertEquals(plan.countedSecAt(360.0), plan.countedSecAt(390.0), 1e-9)
        // The free stretch takes its Tobler share of the Google time as allowance, so less than the whole target is counted.
        assertTrue(plan.countedTotalSec in 300.0..400.0)
        assertTrue(plan.normalSecPerM > 0.3)
    }

    @Test fun withoutSamplesThePlanIsNotContinuous() {
        assertFalse(TimeAttackPlan(1000.0, 600, 0.3, null).continuous)
    }
}

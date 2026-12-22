package io.github.nianztianp.yurusaka.core.route.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The age / sex table, the heuristic targets, the goal default with its cap, and the history rule (issue #8). */
class WalkingProfileTest {
    private val eps = 1e-9

    @Test fun decadeMidpointsReturnTheTableCells() {
        assertEquals(1.36, WalkingTargets.comfortableMps(25, ProfileSex.MALE), eps)
        assertEquals(1.34, WalkingTargets.comfortableMps(25, ProfileSex.FEMALE), eps)
        assertEquals(1.43, WalkingTargets.comfortableMps(45, ProfileSex.MALE), eps)
        assertEquals(1.24, WalkingTargets.comfortableMps(65, ProfileSex.FEMALE), eps)
        assertEquals(1.13, WalkingTargets.comfortableMps(75, ProfileSex.FEMALE), eps)
        assertEquals(0.97, WalkingTargets.comfortableMps(90, ProfileSex.MALE), eps)
    }

    @Test fun interpolatesLinearlyBetweenMidpointsAndIsFlatOutside() {
        // 70 is halfway between the 60s (1.34) and the 70s (1.26) midpoints' ... 65 → 75: 70 = half way
        assertEquals((1.34 + 1.26) / 2, WalkingTargets.comfortableMps(70, ProfileSex.MALE), eps)
        assertEquals(1.36, WalkingTargets.comfortableMps(10, ProfileSex.MALE), eps) // under 25: flat
        assertEquals(0.97, WalkingTargets.comfortableMps(99, ProfileSex.MALE), eps) // over 90: flat
    }

    @Test fun skippedSexIsTheAverageOfBothColumns() {
        assertEquals((1.43 + 1.39) / 2, WalkingTargets.comfortableMps(45, null), eps)
        assertEquals((2.35 + 2.12) / 2, WalkingTargets.maxMps(45, null), eps)
    }

    @Test fun maxSpeedHoldsTheSeventiesBeyondTheData() {
        assertEquals(1.90, WalkingTargets.maxMps(75, ProfileSex.MALE), eps)
        assertEquals(1.75, WalkingTargets.maxMps(95, ProfileSex.FEMALE), eps)
    }

    @Test fun fastAndSlowTargets() {
        // 30 years: 1.15 x; 45 years: 1.25 x.
        assertEquals(1.15 * (1.36 + (1.43 - 1.36) * 0.5), WalkingTargets.fastMps(30, ProfileSex.MALE), eps)
        assertEquals(1.25 * 1.43, WalkingTargets.fastMps(45, ProfileSex.MALE), eps)
        assertEquals(0.7 * 1.43, WalkingTargets.slowMps(45, ProfileSex.MALE), eps)
    }

    @Test fun fastTargetIsClampedToTheRange() {
        for (age in 10..99) for (sex in listOf(null, ProfileSex.MALE, ProfileSex.FEMALE)) {
            val f = WalkingTargets.fastMps(age, sex)
            assertTrue("age $age $sex: $f", f in WalkingTargets.FAST_MIN_MPS..WalkingTargets.FAST_MAX_MPS)
        }
        // The oldest women's 1.25 x 0.94 = 1.175 is inside; nothing in the table reaches the ceiling, the floor is the safety net.
        assertEquals(1.175, WalkingTargets.fastMps(95, ProfileSex.FEMALE), eps)
    }

    @Test fun goalPercentByAgeAndCap() {
        assertEquals(25, WalkingTargets.defaultGoalPercent(25, null))
        assertEquals(20, WalkingTargets.defaultGoalPercent(45, null))
        // 65-74: the base is 15 %; the cap (1.3 / (0.8 x 1.77) → 8 %) is below the setting's 10 % floor, so 10.
        assertEquals(10, WalkingTargets.defaultGoalPercent(65, ProfileSex.FEMALE))
        assertEquals(10, WalkingTargets.defaultGoalPercent(80, null))
        for (age in 10..99) for (sex in listOf(null, ProfileSex.MALE, ProfileSex.FEMALE)) {
            assertTrue(WalkingTargets.defaultGoalPercent(age, sex) in BriskSettings.MIN_GOAL_PERCENT..BriskSettings.MAX_GOAL_PERCENT)
        }
    }

    @Test fun goalPercentIsNeverAboveTheMaxSpeedCapWhenTheFloorAllows() {
        // 40s man: cap = 1 - 1.3 / (0.8 x 2.35) = 30.9 % → 30; base 20.
        assertEquals(20, WalkingTargets.defaultGoalPercent(45, ProfileSex.MALE))
        // 60s woman: max 1.77 → cap = 1 - 1.3 / 1.416 = 8.2 % → 5 → floor 10.
        assertEquals(10, WalkingTargets.defaultGoalPercent(65, ProfileSex.FEMALE))
    }

    private fun success(startedAt: Long, mPerMin: Int, achieved: Boolean = true, early: Boolean = false, mode: BriskMode = BriskMode.TIME_ATTACK) =
        BriskRecord(startedAt = startedAt, mode = mode, durationSec = 600, distanceM = 1000, avgMPerMin = mPerMin, achieved = achieved, endedEarly = early)

    @Test fun historyNeedsFiveReachedChallenges() {
        val profile = WalkingProfile(age = 45)
        val four = (1..4).map { success(it.toLong(), 100) }
        assertNull(WalkingTargets.adaptedFastMps(profile, four))
        // Missed, ended early and interval records do not count.
        val noise = four + success(5, 100, achieved = false) + success(6, 100, early = true) + success(7, 100, mode = BriskMode.INTERVAL)
        assertNull(WalkingTargets.adaptedFastMps(profile, noise))
        val five = four + success(5, 100)
        assertEquals(100 / 60.0, WalkingTargets.adaptedFastMps(profile, five)!!, eps)
    }

    @Test fun historyUsesTheMedianOfTheNewestTenAndClamps() {
        val profile = WalkingProfile(age = 30)
        // Newest ten: 70, 75, 80 ... 115 (median 92.5 m/min); older ones (startedAt 1..5) are outside the window.
        val newest = listOf(70, 75, 80, 85, 90, 95, 100, 105, 110, 115).mapIndexed { i, v -> success(100L + i, v) }
        val old = (1..5).map { success(it.toLong(), 60) }
        assertEquals(92.5 / 60.0, WalkingTargets.adaptedFastMps(profile, old + newest)!!, eps)
        // A very slow history clamps to the floor, a very fast one to the ceiling.
        assertEquals(WalkingTargets.FAST_MIN_MPS, WalkingTargets.adaptedFastMps(profile, (1..5).map { success(it.toLong(), 30) })!!, eps)
        assertEquals(WalkingTargets.FAST_MAX_MPS, WalkingTargets.adaptedFastMps(profile, (1..5).map { success(it.toLong(), 300) })!!, eps)
    }

    @Test fun historyNeverRaisesTheTargetFromSixtyFive() {
        val fast = (1..5).map { success(it.toLong(), 150) } // 2.5 m/s → clamped 1.9, above the table
        val senior = WalkingProfile(age = 70, sex = ProfileSex.MALE)
        assertEquals(WalkingTargets.fastMps(70, ProfileSex.MALE), WalkingTargets.adaptedFastMps(senior, fast)!!, eps)
        // It may lower it.
        val slow = (1..5).map { success(it.toLong(), 70) }
        assertEquals(70 / 60.0, WalkingTargets.adaptedFastMps(senior, slow)!!, eps)
        // Under 65 it may raise it.
        assertTrue(WalkingTargets.adaptedFastMps(WalkingProfile(age = 40), fast)!! > WalkingTargets.fastMps(40, null))
    }

    @Test fun noAgeMeansNoAdaptation() {
        assertNull(WalkingTargets.adaptedFastMps(WalkingProfile(), (1..9).map { success(it.toLong(), 100) }))
        assertNotNull(WalkingTargets.adaptedFastMps(WalkingProfile(age = 20), (1..9).map { success(it.toLong(), 100) }))
    }

    @Test fun profileEmptinessAndClamps() {
        assertTrue(WalkingProfile().isEmpty)
        assertTrue(!WalkingProfile(sex = ProfileSex.MALE).isEmpty)
        assertTrue(!WalkingProfile(sex = ProfileSex.MALE).hasAge)
        assertEquals(10, WalkingProfile.clampAge(3))
        assertEquals(99, WalkingProfile.clampAge(150))
        assertEquals(100, WalkingProfile.clampHeight(20))
        assertEquals(220, WalkingProfile.clampHeight(500))
        assertNull(WalkingProfile.clampAge(null))
        assertNull(ProfileSex.parse("other"))
    }
}

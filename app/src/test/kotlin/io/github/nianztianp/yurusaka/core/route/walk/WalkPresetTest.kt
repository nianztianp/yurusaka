package io.github.nianztianp.yurusaka.core.route.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 歩き方 presets 車いす / ベビーカー / 高齢者 (`docs/HILLS.md`, "Walking presets", issue #10). */
class WalkPresetTest {

    private fun cand(min: Int, vararg segments: Pair<Double, Double>): WalkCandidate =
        WalkCandidate.of(min, GoldenWalkRoutesTest.profile(segments.toList()))

    // ---- the limits table ------------------------------------------------------------------------------------

    @Test fun multipliersFollowTheTable() {
        val w = SlopeLimits.WHEELCHAIR
        assertEquals(1.0, w.multiplier(0.04), 0.0)
        assertEquals(2.0, w.multiplier(0.05), 0.0)
        assertEquals(2.0, w.multiplier(0.07), 0.0)
        assertEquals(3.0, w.multiplier(0.09), 0.0)
        assertEquals(1.5, w.multiplier(-0.06), 0.0)
        assertEquals(1.0, w.multiplier(-0.03), 0.0)
        val s = SlopeLimits.STROLLER
        assertEquals(1.0, s.multiplier(0.03), 0.0)
        assertEquals(1.2, s.multiplier(0.06), 0.0)
        assertEquals(1.5, s.multiplier(0.10), 0.0)
        assertEquals(1.0, s.multiplier(-0.10), 0.0)
        val e = SlopeLimits.ELDERLY
        assertEquals(1.5, e.multiplier(0.06), 0.0)
        assertEquals(2.0, e.multiplier(0.09), 0.0)
        assertEquals(1.0, e.multiplier(-0.06), 0.0)
        assertEquals(1.5, e.multiplier(-0.09), 0.0)
    }

    @Test fun limitsAreAboveEightAndEighteenPercent() {
        assertTrue(!SlopeLimits.WHEELCHAIR.beyondLimit(0.08))
        assertTrue(SlopeLimits.WHEELCHAIR.beyondLimit(0.081))
        assertTrue(SlopeLimits.WHEELCHAIR.beyondLimit(-0.09))
        assertTrue(!SlopeLimits.STROLLER.beyondLimit(0.15))
        assertTrue(SlopeLimits.STROLLER.beyondLimit(0.19))
        assertTrue(SlopeLimits.ELDERLY.beyondLimit(0.09))
        assertTrue(!SlopeLimits.ELDERLY.beyondLimit(-0.08))
    }

    @Test fun presetsMapToLimitsAndTheClassicChoicesDoNot() {
        assertEquals(SlopeLimits.WHEELCHAIR, WalkAvoid.WHEELCHAIR.limits)
        assertEquals(SlopeLimits.STROLLER, WalkAvoid.STROLLER.limits)
        assertEquals(SlopeLimits.ELDERLY, WalkAvoid.ELDERLY.limits)
        assertNull(WalkAvoid.DEFAULT.limits)
        assertNull(WalkAvoid.STEEP.limits)
        assertNull(WalkAvoid.ALL.limits)
        assertEquals(WalkAvoid.STROLLER, WalkAvoid.parse("STROLLER"))
        assertEquals(WalkAvoid.DEFAULT, WalkAvoid.parse("RUNNER"))
    }

    @Test fun loadCountsMetresBeyondTheLimitAndExtraMinutes() {
        // 400 m flat, 200 m at 10 % up, 400 m flat.
        val c = cand(13, 400.0 to 0.0, 200.0 to 0.10, 400.0 to 0.0)
        val w = c.load(SlopeLimits.WHEELCHAIR)!!
        assertTrue("over ${w.overLimitM}", w.overLimitM in 150..250)
        assertTrue(w.extraMin > 3.0) // ~200 m × 2.0 extra / 80 m/min = 5 min
        val s = c.load(SlopeLimits.STROLLER)!!
        assertEquals(0, s.overLimitM)
        assertTrue(s.extraMin in 1.0..2.0)
        assertNull(WalkCandidate(10, null).load(SlopeLimits.WHEELCHAIR))
    }

    // ---- which candidate wins --------------------------------------------------------------------------------

    private val steepShort = cand(10, 300.0 to 0.0, 150.0 to 0.10, 350.0 to 0.0) // 10 % wall
    private val gentleLong = cand(16, 800.0 to 0.0, 300.0 to 0.04, 180.0 to 0.0) // 4 %, +6 min
    private val middling = cand(12, 300.0 to 0.0, 300.0 to 0.06, 200.0 to 0.0) // 6 %

    @Test fun wheelchairTakesTheRouteWithoutAnythingAboveEightPercent() {
        val c = listOf(steepShort, gentleLong, middling)
        // 10 % wall is beyond 8 %; the 6 % route (12 min + 300 m x1.0 extra = 15.75) beats the 4 % one (16 min).
        assertEquals(2, WalkChoice.best(c, WalkAvoid.WHEELCHAIR))
    }

    @Test fun strollerAcceptsTheEightToEighteenPercentRoute() {
        // 10 % is within 18 %: the quick route wins for a stroller.
        val c = listOf(steepShort, gentleLong)
        assertEquals(0, WalkChoice.best(c, WalkAvoid.STROLLER))
        assertEquals(1, WalkChoice.best(c, WalkAvoid.WHEELCHAIR))
        assertEquals(1, WalkChoice.best(c, WalkAvoid.ELDERLY))
    }

    @Test fun strollerAvoidsAnEighteenPercentWall() {
        val wall = cand(10, 300.0 to 0.0, 100.0 to 0.20, 300.0 to 0.0)
        val c = listOf(wall, gentleLong)
        assertEquals(1, WalkChoice.best(c, WalkAvoid.STROLLER))
    }

    @Test fun overTheTimeLimitIsNotTaken() {
        // The clean route is +13 min: out of reach, so the least-over-limit route is not clearly better than the おまかせ pick.
        val farFlat = cand(23, 1840.0 to 0.0)
        val c = listOf(steepShort, farFlat)
        assertEquals(WalkChoice.best(c), WalkChoice.best(c, WalkAvoid.WHEELCHAIR))
    }

    @Test fun whenEveryRouteIsOverTheLimitTheLeastOverWins() {
        val a = cand(10, 200.0 to 0.0, 300.0 to 0.10, 200.0 to 0.0)
        val b = cand(12, 200.0 to 0.0, 100.0 to 0.10, 400.0 to 0.0)
        assertEquals(1, WalkChoice.best(listOf(a, b), WalkAvoid.WHEELCHAIR))
        // Nearly equal (< 20 m apart): the おまかせ pick stays.
        val b2 = cand(12, 200.0 to 0.0, 290.0 to 0.10, 200.0 to 0.0)
        assertEquals(WalkChoice.best(listOf(a, b2)), WalkChoice.best(listOf(a, b2), WalkAvoid.WHEELCHAIR))
    }

    @Test fun withoutHeightsOrSamplesTheDefaultPickStays() {
        val c = listOf(WalkCandidate(10, null), WalkCandidate(12, null))
        assertEquals(0, WalkChoice.best(c, WalkAvoid.WHEELCHAIR))
        assertEquals(0, WalkChoice.best(listOf(WalkCandidate(10, 5), WalkCandidate(12, 0)), WalkAvoid.ELDERLY))
    }

    @Test fun theChosenRouteComesFirstAndTheOthersStayOffered() {
        val c = listOf(steepShort, gentleLong, middling)
        val order = WalkChoice.order(c, WalkAvoid.WHEELCHAIR)
        assertEquals(WalkChoice.best(c, WalkAvoid.WHEELCHAIR), order.first())
        assertTrue(order.size >= 2)
    }

    @Test fun defaultBehaviourIsUnchanged() {
        val c = listOf(steepShort, gentleLong, middling)
        assertEquals(WalkChoice.best(c), WalkChoice.best(c, WalkAvoid.DEFAULT))
    }
}

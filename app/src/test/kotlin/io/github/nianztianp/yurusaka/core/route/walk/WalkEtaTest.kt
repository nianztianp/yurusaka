package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.route.walk.GoldenWalkRoutesTest.Companion.profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkEtaTest {
    @Test fun usesTheRoutesOwnPace() {
        // 1000 m in 10 min = 0.6 s/m: 604 m left is 362 s
        assertEquals(362, WalkEta.remainingSeconds(604, 1000, 10))
    }

    @Test fun fallsBackTo80mPerMinute() {
        assertEquals(60, WalkEta.remainingSeconds(80, 0, 0))
    }

    @Test fun roundsUpAndShowsUnderOneMinute() {
        assertEquals(0, WalkEta.minutesShown(59))
        assertEquals(1, WalkEta.minutesShown(60))
        assertEquals(7, WalkEta.minutesShown(362))
    }

    @Test fun arrivalClockIsJst() {
        // 2026-10-22 07:30:00 JST = 2026-10-21 22:30:00 UTC
        val now = java.time.Instant.parse("2026-10-21T22:30:00Z").toEpochMilli()
        assertEquals("7:39", WalkEta.arrivalClock(now, 9 * 60))
    }

    @Test fun exactSecondsBeatRoundedUpMinutes() {
        // 1000 m in 601 s (10 min rounded up is 600 s... here 11 min): 500 m left is 300.5 s, not 330 s
        assertEquals(300, WalkEta.remainingSeconds(500, 1000, 11, 601))
        assertEquals(330, WalkEta.remainingSeconds(500, 1000, 11, null))
    }

    // ---- Tobler spread (docs/HILLS.md, "Tobler time model") ----------------------------------------------------------

    @Test fun aFlatProfileGivesTheSameEta() {
        val flat = profile(listOf(1000.0 to 0.0))
        assertEquals(WalkEta.remainingSeconds(604, 1000, 10), WalkEta.remainingSeconds(604, 1000, 10, slope = flat))
        assertEquals(600, WalkEta.remainingSeconds(1000, 1000, 10, slope = flat))
        assertEquals(0, WalkEta.remainingSeconds(0, 1000, 10, slope = flat))
    }

    @Test fun aHillAheadLeavesMoreTimeThanItsMetres() {
        // 1000 m in 600 s: flat 500 m, then 500 m at +8 %. Halfway the whole climb is still ahead.
        val hill = profile(listOf(500.0 to 0.0, 500.0 to 0.08))
        val half = WalkEta.remainingSeconds(500, 1000, 10, slope = hill)
        assertTrue("$half", half > 300)
        // The total is still the route's own time.
        assertEquals(600, WalkEta.remainingSeconds(1000, 1000, 10, slope = hill))
        // The same climb at the start: halfway it is behind, so less than half the time is left.
        val climbFirst = profile(listOf(500.0 to 0.08, 500.0 to 0.0))
        assertTrue(WalkEta.remainingSeconds(500, 1000, 10, slope = climbFirst) < 300)
    }

    @Test fun theSpreadFollowsTobler() {
        // 1000 m at a steady +10 % except the smoothed ends: the share ahead is close to the share of metres.
        val steady = profile(listOf(1000.0 to 0.10))
        assertEquals(300.0, WalkEta.remainingSeconds(500, 1000, 10, slope = steady).toDouble(), 3.0)
        // Flat 500 m then 500 m at +10 %: halfway, ahead / total = 1.419 / 2.419 of the time (ends smoothed).
        val p = profile(listOf(500.0 to 0.0, 500.0 to 0.10))
        val expected = 600 * Tobler.timeFactor(0.10) / (1 + Tobler.timeFactor(0.10))
        assertEquals(expected, WalkEta.remainingSeconds(500, 1000, 10, slope = p).toDouble(), 6.0)
    }

    @Test fun aProfileWithoutSamplesFallsBackToTheRoutePace() {
        val old = SlopeProfile(ascentM = 40, descentM = 0, spans = emptyList(), steepestPercent = 8)
        assertEquals(362, WalkEta.remainingSeconds(604, 1000, 10, slope = old))
    }
}

package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.model.Stop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** 「この坂を迂回」 (`docs/HILLS.md` "0.4.3"): climb minutes, the recommendation rule, span lookup, settings clamps, detour choice. */
class HillDetourTest {

    // ---- climb minutes ----------------------------------------------------------------------------------------

    @Test fun climbMinutesFollowToblerAndRoundUp() {
        // 14 %: 6 * e^(-3.5 * 0.19) = 3.08 km/h = 51 m/min -> 240 m = 4.67 min -> 5.
        assertEquals(5, HillDetour.climbMinutes(240.0, 33.6))
        // 8 %: 3.9 km/h = 65 m/min -> 130 m = 2.0 min -> 3 (2.0 would be exact; the speed is a little lower).
        assertEquals(3, HillDetour.climbMinutes(130.0, 10.4))
    }

    @Test fun climbMinutesAreAtLeastOneAndNeverBelowTheRedGrade() {
        assertEquals(1, HillDetour.climbMinutes(20.0, 2.0))
        assertEquals(1, HillDetour.climbMinutes(0.0, 0.0))
        // A "red" stretch whose recorded rise is too small is still timed at 8 %.
        assertEquals(HillDetour.climbMinutes(200.0, 16.0), HillDetour.climbMinutes(200.0, 1.0))
        // Longer and steeper is slower.
        assertTrue(HillDetour.climbMinutes(400.0, 60.0) > HillDetour.climbMinutes(200.0, 30.0))
        assertTrue(HillDetour.climbMinutes(200.0, 40.0) > HillDetour.climbMinutes(200.0, 16.0))
    }

    @Test fun climbMinutesOfASpan() {
        assertEquals(5, HillDetour.climbMinutes(SlopeSpan(100.0, 340.0, SlopeLevel.STEEP_UP, 33.6)))
    }

    // ---- recommendation ---------------------------------------------------------------------------------------

    @Test fun recommendWithinTheDetourLimit() {
        assertTrue(HillDetour.recommend(extraMin = 6, climbMin = 4))
        assertTrue(HillDetour.recommend(extraMin = 10, climbMin = 1)) // limit is inclusive
        assertFalse(HillDetour.recommend(extraMin = 11, climbMin = 4))
        assertTrue(HillDetour.recommend(extraMin = 0, climbMin = 1))
    }

    @Test fun recommendALongClimbUpToTwiceItsTime() {
        // 14 min extra is over the limit; a 6 min climb (> 5) allows up to 12 min only.
        assertFalse(HillDetour.recommend(extraMin = 14, climbMin = 6))
        assertTrue(HillDetour.recommend(extraMin = 12, climbMin = 6))
        assertTrue(HillDetour.recommend(extraMin = 20, climbMin = 10))
        assertFalse(HillDetour.recommend(extraMin = 21, climbMin = 10))
        // Exactly longClimbMin is not "long".
        assertFalse(HillDetour.recommend(extraMin = 12, climbMin = 5))
    }

    @Test fun recommendUsesTheUsersSettings() {
        val s = HillDetourSettings(detourLimitMin = 3, longClimbMin = 2)
        assertFalse(HillDetour.recommend(4, 1, s))
        assertTrue(HillDetour.recommend(3, 1, s))
        assertTrue(HillDetour.recommend(6, 3, s)) // long (3 > 2), 6 <= 2 * 3
        assertFalse(HillDetour.recommend(7, 3, s))
    }

    // ---- settings -------------------------------------------------------------------------------------------------

    @Test fun settingsDefaultsAndClamping() {
        assertEquals(10, HillDetourSettings().detourLimitMin)
        assertEquals(5, HillDetourSettings().longClimbMin)
        assertEquals(10, HillDetour.clampDetourLimit(null))
        assertEquals(5, HillDetour.clampLongClimb(null))
        assertEquals(2, HillDetour.clampDetourLimit(0))
        assertEquals(2, HillDetour.clampDetourLimit(-5))
        assertEquals(30, HillDetour.clampDetourLimit(99))
        assertEquals(17, HillDetour.clampDetourLimit(17))
        assertEquals(1, HillDetour.clampLongClimb(0))
        assertEquals(15, HillDetour.clampLongClimb(40))
        assertEquals(8, HillDetour.clampLongClimb(8))
    }

    // ---- which red stretch ---------------------------------------------------------------------------------------

    private val orange1 = SlopeSpan(100.0, 300.0, SlopeLevel.UP, 10.0)
    private val red1 = SlopeSpan(150.0, 250.0, SlopeLevel.STEEP_UP, 9.0)
    private val orange2 = SlopeSpan(500.0, 700.0, SlopeLevel.UP, 12.0)
    private val red2 = SlopeSpan(550.0, 650.0, SlopeLevel.STEEP_UP, 10.0)
    private val profile = SlopeProfile(40, 0, listOf(orange1, red1, orange2, red2), 12)

    @Test fun nextRedIsTheOneBeingWalkedOrTheNextAhead() {
        assertSame(red1, HillDetour.nextRed(profile, 0.0))
        assertSame(red1, HillDetour.nextRed(profile, 200.0)) // on it
        assertSame(red2, HillDetour.nextRed(profile, 250.0)) // just past the first
        assertSame(red2, HillDetour.nextRed(profile, 600.0))
        assertNull(HillDetour.nextRed(profile, 650.0))
        assertNull(HillDetour.nextRed(null, 0.0))
    }

    @Test fun orangeIsNeverARedSpan() {
        assertEquals(listOf(red1, red2), HillDetour.redSpans(profile))
        assertNull(HillDetour.redAt(profile, 120.0)) // only orange there
        assertSame(red2, HillDetour.redAt(profile, 600.0))
        assertNull(HillDetour.redAt(profile, 260.0))
        assertSame(red1, HillDetour.redAt(profile, 260.0, slackM = 15.0))
        assertTrue(HillDetour.redSpans(SlopeProfile(0, 0, listOf(orange1), 5)).isEmpty())
    }

    // ---- choosing a detour -----------------------------------------------------------------------------------------

    /** A route along a meridian: [lngOffset] degrees east of 139.0, 1 km long, with [bulgeM] sideways at the middle (a detour). */
    private fun line(bulgeM: Double = 0.0): List<LatLng> {
        val dLng = bulgeM / 111_194.9 / Math.cos(Math.toRadians(35.0))
        return (0..10).map { i ->
            val k = if (bulgeM == 0.0) 0.0 else 1.0 - Math.abs(i - 5) / 5.0 // 0 at the ends, 1 in the middle
            LatLng(35.0 + i * 0.0009, 139.0 + dLng * k)
        }
    }

    private fun route(line: List<LatLng>, minutes: Int, profile: SlopeProfile?) = Route(
        Provider.GOOGLE_WALK, ZonedDateTime.of(2026, 11, 21, 8, 0, 0, 0, ZoneId.of("Asia/Tokyo")), ZonedDateTime.of(2026, 11, 21, 8, minutes, 0, 0, ZoneId.of("Asia/Tokyo")),
        minutes, null, 0,
        listOf(Leg.Walk(Stop("a", coord = line.first()), Stop("b", coord = line.last()), minutes, 1000, line, null, slope = profile)),
    )

    private fun flatProfile(climb: Int = 3) = SlopeProfile(climb, 0, emptyList(), 0)
    private fun redProfile(from: Double, to: Double) = SlopeProfile(
        30, 0, listOf(SlopeSpan(from, to, SlopeLevel.UP, 20.0), SlopeSpan(from, to, SlopeLevel.STEEP_UP, 20.0)), 12,
    )

    private val baseLine = line()
    private val span = SlopeSpan(400.0, 600.0, SlopeLevel.STEEP_UP, 20.0)

    @Test fun chooseTakesAWalkThatLeavesTheHillWithoutRed() {
        val detour = route(line(bulgeM = 300.0), 16, flatProfile(2))
        val choice = HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(detour, LatLng(35.0045, 139.003))))
        assertNotNull(choice)
        assertSame(detour, choice!!.candidate.route)
        assertEquals(6, choice.extraMin)
        assertEquals(2, choice.ascentM)
    }

    @Test fun chooseRejectsAWalkThatStillClimbsTheHill() {
        // Same road, red on the same stretch: near the tapped one.
        val same = route(baseLine, 10, redProfile(400.0, 600.0))
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(same, known = true))))
        // Same road but the DEM of this candidate sees no red (e.g. it starts mid-hill): it does not leave the stretch, so no.
        val sameNoRed = route(baseLine, 10, flatProfile())
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(sameNoRed, known = true))))
        // A detour that only bends 15 m away is the same road.
        val near = route(line(bulgeM = 15.0), 11, flatProfile())
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(near, known = true))))
    }

    @Test fun chooseRejectsRedNearTheStretchEvenOnAnotherRoad() {
        // The detour is 60 m away at the middle, but its own red lies along the original hill region (all of it within 40 m of
        // the stretch only when it is the same place): put red where the detour passes the stretch's neighbourhood.
        val d = line(bulgeM = 25.0)
        val withRed = route(d, 12, redProfile(0.0, 1000.0))
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(withRed, known = true))))
    }

    @Test fun chooseNeedsHeightsAndLimitsTheExtraTime() {
        val noHeights = route(line(bulgeM = 300.0), 14, null)
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(noHeights, known = true))))
        val tooSlow = route(line(bulgeM = 300.0), 10 + HillDetour.MAX_EXTRA_MIN + 1, flatProfile())
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(tooSlow, known = true))))
        val limit = route(line(bulgeM = 300.0), 10 + HillDetour.MAX_EXTRA_MIN, flatProfile())
        assertEquals(HillDetour.MAX_EXTRA_MIN, HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(limit, known = true)))!!.extraMin)
    }

    @Test fun chooseTakesTheQuickestAndPrefersOnesWithoutNewRedElsewhere() {
        val quick = route(line(bulgeM = 250.0), 13, flatProfile(4))
        val slower = route(line(bulgeM = 400.0), 18, flatProfile(1))
        val quickWithNewRed = route(line(bulgeM = 300.0), 11, SlopeProfile(10, 0, listOf(SlopeSpan(0.0, 100.0, SlopeLevel.STEEP_UP, 9.0)), 10))
        // The quickest without new red wins over a quicker one that adds a red stretch the current route did not have.
        val c = HillDetour.choose(10, baseLine, span, 0.0, listOf(slower, quickWithNewRed, quick).map { DetourCandidate(it, known = true) })
        assertSame(quick, c!!.candidate.route)
        // Alone, the one with new red is still better than nothing.
        val only = HillDetour.choose(10, baseLine, span, 0.0, listOf(DetourCandidate(quickWithNewRed, known = true)))
        assertSame(quickWithNewRed, only!!.candidate.route)
        // Red the current route already had elsewhere is not "new".
        val c2 = HillDetour.choose(10, baseLine, span, 100.0, listOf(quickWithNewRed, quick).map { DetourCandidate(it, known = true) })
        assertSame(quickWithNewRed, c2!!.candidate.route)
    }

    @Test fun nothingToChooseFrom() {
        assertNull(HillDetour.choose(10, baseLine, span, 0.0, emptyList()))
    }

    // ---- via points around a given span ----------------------------------------------------------------------------

    @Test fun detourViasAroundASpanSitBothSidesOfIt() {
        val vias = WalkChoice.detourViasAround(baseLine, span, HillDetour.VIA_OFFSETS_M)
        assertEquals(4, vias.size)
        val mid = Slope.slice(baseLine, 500.0, 501.0).first()
        // 250 and 500 m from the middle of the span, east and west of it.
        assertEquals(listOf(250.0, 250.0, 500.0, 500.0), vias.map { Math.round(it.distanceTo(mid) / 10.0) * 10.0 }.sorted())
        assertEquals(2, vias.count { it.lng > mid.lng })
        assertEquals(2, vias.count { it.lng < mid.lng })
    }
}

package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.model.Stop
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** 急坂なし / 坂なし options and the 坂の避け方 setting (`docs/HILLS.md`, 0.3.8). */
class WalkAvoidTest {

    private fun red(min: Int, up: Int, steepM: Int = 0, steepest: Int = 0) =
        WalkCandidate(min, up, hasSteep = true, hasUphill = true, steepM = steepM, steepestPercent = steepest)
    private fun orange(min: Int, up: Int) = WalkCandidate(min, up, hasSteep = false, hasUphill = true)
    private fun flat(min: Int, up: Int = 0) = WalkCandidate(min, up)

    // ---- classification --------------------------------------------------------------------------------------

    @Test fun classification() {
        assertFalse(red(10, 20).noSteep)
        assertFalse(red(10, 20).noSlope)
        assertTrue(orange(10, 8).noSteep)
        assertFalse(orange(10, 8).noSlope)
        assertTrue(flat(10).noSteep)
        assertTrue(flat(10).noSlope)
        // Unknown heights never qualify.
        assertFalse(WalkCandidate(10, null).noSteep)
        assertFalse(WalkCandidate(10, null).noSlope)
    }

    @Test fun routeClassificationFromItsProfile() {
        val steep = SlopeProfile(20, 0, listOf(SlopeSpan(300.0, 500.0, SlopeLevel.UP, 20.0), SlopeSpan(350.0, 450.0, SlopeLevel.STEEP_UP, 12.0)), 10)
        val mild = SlopeProfile(5, 0, listOf(SlopeSpan(300.0, 400.0, SlopeLevel.UP, 5.0)), 5)
        val level = SlopeProfile(1, 0, emptyList(), 0)
        fun route(p: SlopeProfile?) = Route(
            Provider.GOOGLE_WALK, t0, t0.plusMinutes(10), 10, null, 0,
            listOf(Leg.Walk(Stop("a", coord = LatLng(35.6, 139.7)), Stop("b", coord = LatLng(35.61, 139.7)), 10, 1000, emptyList(), null, slope = p)),
        )
        assertEquals(red(10, 20, steepM = 100, steepest = 10), route(steep).walkCandidate())
        assertEquals(orange(10, 5).copy(steepestPercent = 5), route(mild).walkCandidate())
        assertEquals(flat(10, 1), route(level).walkCandidate())
        assertFalse(route(null).walkCandidate().noSteep)
    }

    // ---- the best option of each kind -------------------------------------------------------------------------

    @Test fun bestAvoidingTakesTheQuickestWithinTwelveMinutes() {
        val c = listOf(red(10, 30), orange(16, 12), orange(14, 12), flat(21, 1), flat(23, 0))
        assertEquals(2, WalkChoice.bestAvoiding(c, WalkLabel.NO_STEEP)) // 14 min beats 16 and 21
        assertEquals(3, WalkChoice.bestAvoiding(c, WalkLabel.NO_SLOPE)) // 21 min (+11); 23 is +13: too far anyway
        assertEquals(12, WalkChoice.AVOID_MAX_EXTRA_MIN)
        // +13 min: not offered.
        assertNull(WalkChoice.bestAvoiding(listOf(red(10, 30), flat(23)), WalkLabel.NO_SLOPE))
        assertEquals(1, WalkChoice.bestAvoiding(listOf(red(10, 30), flat(22)), WalkLabel.NO_SLOPE))
        // The same minutes: the flatter one.
        assertEquals(1, WalkChoice.bestAvoiding(listOf(red(10, 30), flat(15, 2), flat(15, 0)).let { listOf(it[0], it[2], it[1]) }, WalkLabel.NO_STEEP))
        assertNull(WalkChoice.bestAvoiding(emptyList(), WalkLabel.NO_STEEP))
        assertNull(WalkChoice.bestAvoiding(listOf(red(10, 30), red(12, 25)), WalkLabel.NO_STEEP))
    }

    @Test fun onlyTheBestOfEachKindIsLabelled() {
        val c = listOf(red(10, 30), orange(18, 31), flat(20, 2), flat(21, 1))
        // 坂なし: the quickest slope-free route (20 min); 急坂なし: the quickest red-free one (18 min).
        assertEquals(null, WalkChoice.avoidLabel(0, c))
        assertEquals(WalkLabel.NO_STEEP, WalkChoice.avoidLabel(1, c))
        assertEquals(WalkLabel.NO_SLOPE, WalkChoice.avoidLabel(2, c))
        assertEquals(null, WalkChoice.avoidLabel(3, c))
        // One route that is both: 坂なし wins.
        assertEquals(WalkLabel.NO_SLOPE, WalkChoice.avoidLabel(1, listOf(red(10, 30), flat(14))))
        // The quickest route itself can carry the label.
        assertEquals(WalkLabel.NO_STEEP, WalkChoice.avoidLabel(0, listOf(orange(10, 12), orange(12, 8))))
    }

    // ---- ordering --------------------------------------------------------------------------------------------

    @Test fun avoidOptionsSkipDominanceAndTheCap() {
        val c = listOf(
            red(10, 30), // 0 the quickest
            red(15, 30), // 1 dominated by 0
            orange(18, 31), // 2 dominated by 0 on time and climb, but the best 急坂なし
            flat(20, 2), // 3 dominated by nothing in effort terms, and the best 坂なし
            red(11, 25), // 4 would fit the cap if the avoid options did not take its place
        )
        assertEquals(listOf(0, 3, 2), WalkChoice.order(c))
    }

    @Test fun theCapStaysThreeWhenNothingIsExempt() {
        // Every route is hilly: no 急坂なし option except the last (orange), which is the best 急坂なし and is kept.
        val e = listOf(red(10, 40), red(11, 30), red(12, 20), orange(13, 10))
        assertEquals(listOf(3, 2, 1), WalkChoice.order(e))
    }

    // ---- preference ------------------------------------------------------------------------------------------

    @Test fun preferenceChoosesTheFirstRoute() {
        val c = listOf(red(10, 30), orange(18, 31), flat(20, 2))
        assertEquals(0, WalkChoice.best(c))
        assertEquals(0, WalkChoice.best(c, WalkAvoid.DEFAULT))
        assertEquals(1, WalkChoice.best(c, WalkAvoid.STEEP)) // quickest without red
        assertEquals(2, WalkChoice.best(c, WalkAvoid.ALL)) // quickest without any slope
        assertEquals(1, WalkChoice.order(c, WalkAvoid.STEEP).first())
        assertEquals(2, WalkChoice.order(c, WalkAvoid.ALL).first())
        // The others stay offered.
        assertEquals(setOf(0, 1, 2), WalkChoice.order(c, WalkAvoid.ALL).toSet())
    }

    @Test fun preferenceFallsBackToTheDefaultPick() {
        val noneInReach = listOf(red(10, 30), flat(23)) // +13 min
        assertEquals(0, WalkChoice.best(noneInReach, WalkAvoid.ALL))
        assertEquals(0, WalkChoice.best(noneInReach, WalkAvoid.STEEP))
        // 坂を避ける without a slope-free route: the default pick (a flatter, slower route when it is worth it).
        val onlyOrange = listOf(red(12, 20), orange(14, 2))
        assertEquals(1, WalkChoice.best(onlyOrange, WalkAvoid.ALL)) // no 坂なし, so the おまかせ pick (also 急坂なし)
        assertEquals(WalkAvoid.DEFAULT, WalkAvoid.parse(null))
        assertEquals(WalkAvoid.ALL, WalkAvoid.parse("ALL"))
        assertEquals(WalkAvoid.DEFAULT, WalkAvoid.parse("bogus"))
    }

    // ---- 0.3.9: red metres in the dominance rule, 急坂が少ない, hidden routes ----------------------------------

    @Test fun sameClimbWithLessRedIsKept() {
        // Real case (station → hilltop shop): every way climbs the same, the slower one zigzags with less red.
        val c = listOf(red(15, 45, steepM = 200, steepest = 13), red(18, 45, steepM = 60, steepest = 9))
        assertEquals(listOf(0, 1), WalkChoice.order(c).sorted())
        assertTrue(WalkChoice.hidden(c).isEmpty())
        // Slower, same climb, same red (within 10 m) and grade (within 1): still dominated.
        val d = listOf(red(15, 45, steepM = 200, steepest = 13), red(18, 45, steepM = 195, steepest = 12))
        assertEquals(listOf(0), WalkChoice.order(d))
        assertEquals(listOf(1), WalkChoice.hidden(d))
        // Slower, same climb, same red but a lower steepest grade by 2: kept.
        assertEquals(2, WalkChoice.order(listOf(red(15, 45, 200, 13), red(18, 45, 200, 11))).size)
    }

    @Test fun lessSteepLabelNeedsClearlyLessRedAndNoRedFreeRoute() {
        val base = red(15, 45, steepM = 200, steepest = 13)
        // 24 vs 15 min is +9: within reach; 140 m less red.
        val c = listOf(base, red(24, 45, steepM = 60, steepest = 12))
        assertEquals(WalkLabel.LESS_STEEP, WalkChoice.avoidLabel(1, c))
        assertEquals(null, WalkChoice.avoidLabel(0, c))
        // Only 15 m less red and 1 point lower: not clear.
        assertNull(WalkChoice.leastSteep(listOf(base, red(20, 45, steepM = 185, steepest = 12))))
        // 19 m less: not enough; 20 m less: enough.
        assertNull(WalkChoice.leastSteep(listOf(base, red(20, 45, steepM = 181, steepest = 13))))
        assertEquals(1, WalkChoice.leastSteep(listOf(base, red(20, 45, steepM = 180, steepest = 13))))
        // Two points lower steepest alone is enough.
        assertEquals(1, WalkChoice.leastSteep(listOf(base, red(20, 45, steepM = 195, steepest = 11))))
        // More than +12 min: out.
        assertNull(WalkChoice.leastSteep(listOf(base, red(28, 45, steepM = 0, steepest = 5))))
        // A red-free route within reach: that one is 急坂なし and there is no 急坂が少ない.
        assertNull(WalkChoice.leastSteep(listOf(base, orange(20, 40), red(18, 45, steepM = 10, steepest = 9))))
        // Ties: fewer red metres, then lower grade, then quicker.
        val t = listOf(base, red(22, 45, 60, 11), red(20, 45, 60, 10), red(19, 45, 60, 10))
        assertEquals(3, WalkChoice.leastSteep(t))
    }

    @Test fun lessSteepRouteIsExemptAndChipsStayThree() {
        val c = listOf(
            red(15, 45, 200, 13), // 0 quickest
            red(16, 46, 190, 13), // 1 dominated
            red(17, 47, 195, 13), // 2 dominated
            red(24, 45, 60, 12), // 3 same climb, much less red: 急坂が少ない
        )
        assertEquals(listOf(0, 3), WalkChoice.order(c))
        assertEquals(listOf(1, 2), WalkChoice.hidden(c))
        // With 坂なし and 急坂なし present there is no third kind; the cap stays at 3.
        val e = listOf(red(10, 40, 300, 14), orange(14, 20), flat(20, 2), red(11, 30, 100, 9), red(12, 25, 50, 8))
        assertEquals(3, WalkChoice.order(e).size)
    }

    @Test fun steepSettingPrefersTheLeastRedRouteWhenNoRedFreeExists() {
        val c = listOf(red(15, 45, 200, 13), red(24, 45, 60, 12))
        assertEquals(1, WalkChoice.best(c, WalkAvoid.STEEP))
        assertEquals(1, WalkChoice.order(c, WalkAvoid.STEEP).first())
        assertEquals(0, WalkChoice.best(c, WalkAvoid.DEFAULT))
        // Not clearly less red: the おまかせ pick stays.
        assertEquals(0, WalkChoice.best(listOf(red(15, 45, 200, 13), red(24, 45, 190, 12)), WalkAvoid.STEEP))
        // A red-free route still wins over the least-red one.
        assertEquals(2, WalkChoice.best(listOf(red(15, 45, 200, 13), red(18, 45, 60, 9), orange(20, 30)), WalkAvoid.STEEP))
    }

    private val hillyWithGentleDetour = ElevationSource { pts ->
        // Direct way (lng 139.700): the 10 % red hill. Detour way (139.705): same climb spread as 5 % (orange only).
        pts.map { p ->
            val along = (p.lat - 35.6) * 111_194.9
            if (p.lng < 139.7025) hill(along) else 10.0 + minOf(along, 1000.0) * 0.02
        }
    }

    @Test fun plannerReportsHiddenRoutes() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        // The detour is slower and climbs as much with the same red: dominated, so hidden (not lost silently).
        val plan = WalkPlanner(twoHills) { walkRoute(north(1000.0, 139.705), 14) }.planWithHidden(listOf(direct), 1000.0)
        assertEquals(listOf(12), plan.routes.map { it.durationMin })
        assertEquals(listOf(14), plan.hidden.map { it.durationMin })
        // plan() still returns just the routes.
        assertEquals(listOf(12), WalkPlanner(twoHills) { walkRoute(north(1000.0, 139.705), 14) }.plan(listOf(direct), 1000.0).map { it.durationMin })
    }

    @Test fun plannerKeepsGentlerZigzagWithSameClimb() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val planned = WalkPlanner(hillyWithGentleDetour) { walkRoute(north(1000.0, 139.705), 15) }.plan(listOf(direct), 1000.0)
        assertEquals(2, planned.size)
        assertTrue(planned.any { it.durationMin == 15 })
    }

    // ---- planner: two rounds ---------------------------------------------------------------------------------

    private val jst = ZoneId.of("Asia/Tokyo")
    private val t0 = ZonedDateTime.of(2026, 10, 25, 8, 0, 0, 0, jst)

    private fun north(meters: Double, lng: Double): List<LatLng> = listOf(LatLng(35.6, lng), LatLng(35.6 + meters / 111_194.9, lng))

    private fun walkRoute(line: List<LatLng>, minutes: Int) = Route(
        Provider.GOOGLE_WALK, t0, t0.plusMinutes(minutes.toLong()), minutes, null, 0,
        listOf(Leg.Walk(Stop("出発地", coord = line.first()), Stop("目的地", coord = line.last()), minutes, 1000, line, null)),
    )

    /** A 10 % climb (red) from 300 m to 500 m along the way. */
    private fun hill(along: Double): Double = when {
        along < 300 -> 10.0
        along < 500 -> 10.0 + (along - 300) * 0.10
        else -> 30.0
    }

    /** Hills on lng 139.700 and 139.705; 139.710 is flat. */
    private val twoHills = ElevationSource { pts ->
        pts.map { p -> if (p.lng < 139.707) hill((p.lat - 35.6) * 111_194.9) else 10.0 }
    }

    @Test fun roundTwoGoesAroundTheRemainingRedAndKeepsTheFirstVia() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val calls = ArrayList<List<LatLng>>()
        val planner = WalkPlanner(twoHills) { vias ->
            calls += vias
            // One via: a detour that still climbs; two vias: the flat way round.
            if (vias.size == 1) walkRoute(north(1000.0, 139.705), 14) else walkRoute(north(1000.0, 139.710), 17)
        }
        val planned = planner.plan(listOf(direct), 1000.0)
        val round1 = calls.filter { it.size == 1 }
        val round2 = calls.filter { it.size == 2 }
        assertEquals(4, round1.size)
        assertTrue(round2.isNotEmpty() && round2.size <= 4)
        // Each round-2 request keeps one of the round-1 via points.
        assertTrue(round2.all { r -> round1.any { it[0] in r } })
        assertTrue(round2.all { it[0] != it[1] })
        // The flat way round (17 min, +5) is offered next to the direct walk; the climbing detour is dominated.
        assertEquals(listOf(12, 17), planned.map { it.durationMin })
        assertEquals(0, planned[1].walkLeg()!!.slope!!.ascentM)
    }

    @Test fun preferenceShowsTheRedFreeRouteFirst() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val planner = WalkPlanner(twoHills) { vias -> if (vias.size == 1) walkRoute(north(1000.0, 139.705), 14) else walkRoute(north(1000.0, 139.710), 17) }
        assertEquals(17, planner.plan(listOf(direct), 1000.0, WalkAvoid.STEEP).first().durationMin)
        assertEquals(17, planner.plan(listOf(direct), 1000.0, WalkAvoid.ALL).first().durationMin)
        assertEquals(12, planner.plan(listOf(direct), 1000.0, WalkAvoid.DEFAULT).first().durationMin)
    }

    @Test fun noSecondRoundWhenRoundOneFoundARedFreeRoute() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val calls = ArrayList<List<LatLng>>()
        val flatOnEast = ElevationSource { pts -> pts.map { p -> if (p.lng < 139.701) hill((p.lat - 35.6) * 111_194.9) else 10.0 } }
        WalkPlanner(flatOnEast) { vias -> calls += vias; walkRoute(north(1000.0, 139.705), 14) }.plan(listOf(direct), 1000.0)
        assertEquals(4, calls.size)
        assertTrue(calls.all { it.size == 1 })
    }

    @Test fun noSecondRoundWhenTheRedFreeDetourIsTooSlow() = runBlocking {
        // The only flat detour is 20 min longer than the fastest: out of reach, so round 2 starts around the climbing one.
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val calls = ArrayList<List<LatLng>>()
        val planned = WalkPlanner(twoHills) { vias -> calls += vias; walkRoute(north(1000.0, 139.705), if (vias.size == 1) 14 else 40) }.plan(listOf(direct), 1000.0)
        assertTrue(calls.any { it.size == 2 })
        assertEquals(listOf(12), planned.map { it.durationMin }) // the 14-min detour climbs as much: dominated; 40 min: dropped
    }

    @Test fun noRoundsForLongTripsOrWhenNothingIsRed() = runBlocking {
        var calls = 0
        WalkPlanner(twoHills) { calls++; null }.plan(listOf(walkRoute(north(1000.0, 139.700), 12)), 5000.0)
        WalkPlanner(ElevationSource { pts -> pts.map { 5.0 } }) { calls++; null }.plan(listOf(walkRoute(north(1000.0, 139.700), 12)), 1000.0)
        assertEquals(0, calls)
    }

    // ---- far list (0.3.10) ----------------------------------------------------------------------------------

    /** Flat routes by the via's side: east vias (> 139.703) take [east] minutes, west ones [west]. */
    private fun farPlanner(east: Int, west: Int, calls: MutableList<List<LatLng>> = ArrayList()) = WalkPlanner(twoHills) { vias ->
        calls += vias
        val v = vias.single()
        if (v.lng > 139.7) walkRoute(north(1000.0, 139.710), east) else walkRoute(north(1000.0, 139.711), west)
    }

    @Test fun farListKeepsRedFreeRoutesBetween13And30MinutesOver() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val plan = farPlanner(east = 25, west = 50).planWithHidden(listOf(direct), 1000.0)
        assertEquals(listOf(12), plan.routes.map { it.durationMin })
        assertEquals(listOf(25), plan.far.map { it.durationMin })
        assertTrue(plan.hidden.none { it.durationMin == 25 })
        // Exactly 30 over the fastest is still kept, 31 is not.
        assertEquals(listOf(42), farPlanner(42, 60).planWithHidden(listOf(direct), 1000.0).far.map { it.durationMin })
        assertTrue(farPlanner(43, 60).planWithHidden(listOf(direct), 1000.0).far.isEmpty())
    }

    @Test fun farListIsQuickestFirstAndPickIsTheQuickest() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val plan = farPlanner(east = 30, west = 26).planWithHidden(listOf(direct), 1000.0)
        assertEquals(listOf(26, 30), plan.far.map { it.durationMin })
        val far = plan.far.map { it.walkCandidate() }
        assertEquals(0, WalkChoice.farPick(far, plan.routes.map { it.walkCandidate() }, WalkAvoid.DEFAULT))
    }

    @Test fun farRouteIsNotAutoSelectedUnderTheSteepSetting() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val plan = farPlanner(east = 30, west = 50).planWithHidden(listOf(direct), 1000.0, WalkAvoid.STEEP)
        assertEquals(12, plan.routes.first().durationMin)
        assertEquals(1, plan.far.size)
        assertEquals(0, WalkChoice.farPick(plan.far.map { it.walkCandidate() }, plan.routes.map { it.walkCandidate() }, WalkAvoid.STEEP))
    }

    @Test fun wideRoundOnlyWhenNothingRedFreeWithinThirty() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        // Rounds 1 and 2 only find climbing detours: the wide round (750 / 1000 m) runs, 4 more calls.
        val calls = ArrayList<List<LatLng>>()
        val planned = WalkPlanner(twoHills) { vias ->
            calls += vias
            val v = vias.single()
            if (vias.size == 1 && kotlin.math.abs(v.lng - 139.700) > 0.007) walkRoute(north(1000.0, 139.710), 33) else walkRoute(north(1000.0, 139.705), 14)
        }.planWithHidden(listOf(direct), 1000.0)
        val wide = calls.filter { it.size == 1 && kotlin.math.abs(it[0].lng - 139.700) > 0.007 }
        assertEquals(4, wide.size)
        assertEquals(listOf(33), planned.far.map { it.durationMin })
        // A red-free route within +30 after round 1: no wide round.
        val calls2 = ArrayList<List<LatLng>>()
        farPlanner(25, 25, calls2).plan(listOf(direct), 1000.0)
        assertEquals(4, calls2.size)
        assertTrue(calls2.none { kotlin.math.abs(it[0].lng - 139.700) > 0.007 })
        // A red-free route within +12: neither round 2 nor the wide round.
        val calls3 = ArrayList<List<LatLng>>()
        farPlanner(14, 14, calls3).plan(listOf(direct), 1000.0)
        assertEquals(4, calls3.size)
    }

    @Test fun wideRoundNotForLongTrips() = runBlocking {
        var calls = 0
        WalkPlanner(twoHills) { calls++; null }.plan(listOf(walkRoute(north(1000.0, 139.700), 12)), 5000.0)
        assertEquals(0, calls)
    }

    @Test fun farPickRules() {
        val far = listOf(orange(25, 30), flat(30, 0))
        val redOnly = listOf(red(10, 30))
        assertEquals(0, WalkChoice.farPick(far, redOnly, WalkAvoid.DEFAULT))
        assertEquals(1, WalkChoice.farPick(far, redOnly, WalkAvoid.ALL)) // 坂なし wanted
        assertNull(WalkChoice.farPick(emptyList(), redOnly, WalkAvoid.STEEP))
        // A red-free route is already on the card: no line (DEFAULT / STEEP).
        assertNull(WalkChoice.farPick(far, listOf(red(10, 30), orange(15, 10)), WalkAvoid.STEEP))
        // A far route added as a chip carries its label.
        val shown = listOf(red(10, 30), orange(25, 30))
        assertEquals(WalkLabel.NO_STEEP, WalkChoice.avoidLabel(1, shown))
    }

    @Test fun failuresInRoundTwoKeepRoundOne() = runBlocking {
        val direct = walkRoute(north(1000.0, 139.700), 12)
        val planned = WalkPlanner(twoHills) { vias -> if (vias.size == 1) walkRoute(north(1000.0, 139.705), 14) else throw java.io.IOException("x") }
            .plan(listOf(direct), 1000.0)
        assertEquals(listOf(12), planned.map { it.durationMin })
    }
}

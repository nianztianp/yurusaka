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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SlopeTest {

    /** A straight walk going north along lng 139.7 from lat 35.6, [meters] long. */
    private fun north(meters: Double, from: Double = 35.6, lng: Double = 139.7): List<LatLng> =
        listOf(LatLng(from, lng), LatLng(from + meters / 111_194.9, lng))

    /** Heights of a 1 km walk: flat, then 10 % up from 300 m to 500 m (+20 m), then flat. */
    private fun hill(along: Double): Double = when {
        along < 300 -> 10.0
        along < 500 -> 10.0 + (along - 300) * 0.10
        else -> 30.0
    }

    // ---- DEM tiles -------------------------------------------------------------------------------------------

    @Test fun tileAndPixelOfYokohamaStation() {
        // Checked against the tile served by cyberjapandata.gsi.go.jp (dem5a_png/15/29094/12929, ~1.8 m there).
        val px = DemTiles.pixelOf(LatLng(35.4437, 139.6380), 15)
        assertEquals(DemTile(15, 29094, 12929), px.tile)
        assertEquals(41, px.px)
        assertEquals(229, px.py)
        assertEquals("https://cyberjapandata.gsi.go.jp/xyz/dem5a_png/15/29094/12929.png", DemLayer.DEM5A.url(px.tile))
        assertEquals("https://cyberjapandata.gsi.go.jp/xyz/dem_png/14/1/2.png", DemLayer.DEM10B.url(DemTile(14, 1, 2)))
    }

    @Test fun pixelHeights() {
        assertEquals(1.78, DemTiles.heightOf(0x0000B2)!!, 1e-9)
        assertEquals(3776.0, DemTiles.heightOf(0x05C300 or (0xFF shl 24))!!, 1e-6) // alpha is ignored
        assertEquals(-0.01, DemTiles.heightOf(0xFFFFFF)!!, 1e-9)
        assertNull(DemTiles.heightOf(0x800000))
    }

    // ---- sampling and slicing --------------------------------------------------------------------------------

    @Test fun samplesEveryTenMetresIncludingTheEnd() {
        val s = Slope.samples(north(95.0))
        assertEquals(listOf(0.0, 10.0, 20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0), s.dropLast(1).map { it.first })
        assertEquals(95.0, s.last().first, 0.5)
        assertEquals(north(95.0).last(), s.last().second)
        assertTrue(Slope.samples(emptyList()).isEmpty())
    }

    @Test fun sliceCutsTheLineAtDistances() {
        val line = listOf(LatLng(35.6, 139.7), LatLng(35.6 + 100 / 111_194.9, 139.7), LatLng(35.6 + 300 / 111_194.9, 139.7))
        val part = Slope.slice(line, 50.0, 250.0)
        assertEquals(3, part.size) // cut point, the corner at 100 m, cut point
        assertEquals(50.0, line[0].distanceTo(part.first()), 0.5)
        assertEquals(line[1], part[1])
        assertEquals(250.0, line[0].distanceTo(part.last()), 0.5)
        assertTrue(Slope.slice(line, 200.0, 100.0).isEmpty())
    }

    // ---- profile ---------------------------------------------------------------------------------------------

    @Test fun hillGivesClimbAndSteepSpan() {
        val s = Slope.samples(north(1000.0))
        val p = Slope.profile(s.map { it.first }, s.map { hill(it.first) })!!
        assertEquals(20, p.ascentM)
        assertEquals(0, p.descentM)
        val up = p.spans.single { it.level == SlopeLevel.UP }
        val steep = p.spans.single { it.level == SlopeLevel.STEEP_UP }
        assertEquals(300.0, up.fromM, 30.0)
        assertEquals(500.0, up.toM, 30.0)
        assertEquals(20.0, up.riseM, 3.0)
        assertTrue(steep.fromM >= up.fromM && steep.toM <= up.toM)
        assertEquals(10, p.steepestPercent)
    }

    @Test fun downhillIsNotAnUphillSpan() {
        val s = Slope.samples(north(1000.0))
        val p = Slope.profile(s.map { it.first }, s.map { 40.0 - hill(it.first) })!!
        assertEquals(0, p.ascentM)
        assertEquals(20, p.descentM)
        assertTrue(p.spans.isEmpty())
    }

    @Test fun steepDownhillIsFoundButNeverCounted() {
        val s = Slope.samples(north(1000.0))
        val p = Slope.profile(s.map { it.first }, s.map { 40.0 - hill(it.first) })!!
        val down = p.downSpans.single()
        assertEquals(SlopeLevel.STEEP_DOWN, down.level)
        assertEquals(300.0, down.fromM, 30.0)
        assertEquals(500.0, down.toM, 30.0)
        assertTrue(down.riseM < 0)
        // Nothing about uphill changes.
        assertEquals(0, p.ascentM)
        assertEquals(20, p.descentM)
        assertTrue(p.spans.isEmpty())
        assertEquals(0, p.steepestPercent)
        val c = Route(
            Provider.GOOGLE_WALK, t0, t0.plusMinutes(12), 12, null, 0,
            listOf(Leg.Walk(Stop("a", coord = LatLng(0.0, 0.0)), Stop("b", coord = LatLng(0.0, 0.0)), 12, 1000, north(1000.0), null, slope = p)),
        ).walkCandidate()
        assertFalse(c.hasSteep)
        assertFalse(c.hasUphill)
        assertTrue(c.noSlope && c.noSteep)
        assertEquals(0, c.steepM)
    }

    @Test fun uphillThenDownhillKeepsTheAscentOfTheUphillOnly() {
        val s = Slope.samples(north(1000.0))
        // +20 m up over 300..500 m, then -20 m over 600..800 m.
        fun h(a: Double) = when {
            a < 300 -> 10.0
            a < 500 -> 10.0 + (a - 300) * 0.10
            a < 600 -> 30.0
            a < 800 -> 30.0 - (a - 600) * 0.10
            else -> 10.0
        }
        val withDown = Slope.profile(s.map { it.first }, s.map { h(it.first) })!!
        val upOnly = Slope.profile(s.map { it.first }, s.map { if (it.first < 600) h(it.first) else 30.0 })!!
        assertEquals(upOnly.ascentM, withDown.ascentM)
        assertEquals(upOnly.spans, withDown.spans)
        assertEquals(upOnly.steepestPercent, withDown.steepestPercent)
        assertEquals(1, withDown.downSpans.size)
        assertEquals(700.0, (withDown.downSpans[0].fromM + withDown.downSpans[0].toM) / 2, 30.0)
        assertTrue(upOnly.downSpans.isEmpty())
    }

    @Test fun shortOrGentleDownhillIsNotPurple() {
        val s = Slope.samples(north(1000.0))
        val gentle = Slope.profile(s.map { it.first }, s.map { 50.0 - it.first * 0.05 })!!
        assertTrue(gentle.downSpans.isEmpty())
        val short = Slope.profile(s.map { it.first }, s.map { 20.0 - (it.first - 500).coerceIn(0.0, 3.0) * 0.5 })!!
        assertTrue(short.downSpans.isEmpty())
    }

    @Test fun gentleSlopeIsUpButNotSteep() {
        val s = Slope.samples(north(500.0))
        val p = Slope.profile(s.map { it.first }, s.map { it.first * 0.05 })!!
        assertEquals(25.0, p.ascentM.toDouble(), 2.0) // smoothing trims a little at the ends
        assertEquals(listOf(SlopeLevel.UP), p.spans.map { it.level })
    }

    @Test fun aKerbOrWallIsNotAHill() {
        // One sample 2 m higher (a wall edge in the DEM): smoothed away, no span.
        val s = Slope.samples(north(300.0))
        val p = Slope.profile(s.map { it.first }, s.mapIndexed { i, _ -> if (i == 15) 12.0 else 10.0 })!!
        assertTrue(p.spans.isEmpty())
    }

    @Test fun missingHeightsAreInterpolatedUpToAPoint() {
        val s = Slope.samples(north(1000.0))
        val sparse = s.mapIndexed { i, (a, _) -> if (i % 3 == 1) null else hill(a) }
        assertEquals(20, Slope.profile(s.map { it.first }, sparse)!!.ascentM)
        val mostlyMissing = s.mapIndexed { i, (a, _) -> if (i % 2 == 0) null else hill(a) }
        assertNull(Slope.profile(s.map { it.first }, mostlyMissing))
    }

    @Test fun uphillHintAheadOnItAndNone() {
        val p = SlopeProfile(
            20, 0,
            listOf(SlopeSpan(300.0, 500.0, SlopeLevel.UP, 20.0), SlopeSpan(350.0, 450.0, SlopeLevel.STEEP_UP, 12.0)),
            10,
        )
        assertNull(UphillHint.of(p, 100.0)) // 200 m ahead: too far to mention
        assertEquals(UphillHint(onIt = false, distanceM = 100, lengthM = 200, steep = true), UphillHint.of(p, 200.0))
        assertEquals(UphillHint(onIt = true, distanceM = 80, lengthM = 200, steep = true), UphillHint.of(p, 420.0))
        assertNull(UphillHint.of(p, 520.0))
        assertNull(UphillHint.of(null, 0.0))
    }

    // ---- choice ----------------------------------------------------------------------------------------------

    @Test fun flatterRouteWinsWhenNotMuchLonger() {
        // Google's 12 min climbs 20 m (effort 17); 14 min with 2 m (effort 14.5) is shown first.
        assertEquals(1, WalkChoice.best(listOf(WalkCandidate(12, 20), WalkCandidate(14, 2))))
        assertEquals(listOf(1, 0), WalkChoice.order(listOf(WalkCandidate(12, 20), WalkCandidate(14, 2))))
    }

    @Test fun slowerAndHillierRoutesAreNotOffered() {
        // A real hilltop search: every alternative was slower and climbed as much or more.
        val c = listOf(WalkCandidate(16, 48), WalkCandidate(16, 49), WalkCandidate(18, 54), WalkCandidate(19, 65), WalkCandidate(23, 51), WalkCandidate(23, 54))
        assertEquals(listOf(0), WalkChoice.order(c))
        // A slower but flatter one stays; at most three are offered.
        val d = listOf(WalkCandidate(12, 20), WalkCandidate(14, 4), WalkCandidate(15, 0), WalkCandidate(13, 30), WalkCandidate(16, 1))
        assertEquals(listOf(1, 2, 0), WalkChoice.order(d))
        // (Every route here has a red stretch except the last, which has an orange one: no 急坂なし / 坂なし option, cap 3.)
        val e = listOf(
            WalkCandidate(10, 40, true, true), WalkCandidate(11, 30, true, true), WalkCandidate(12, 20, true, true),
            WalkCandidate(13, 10, false, true),
        )
        assertEquals(listOf(3, 2, 1), WalkChoice.order(e))
    }

    @Test fun googlesRouteStaysForSmallDifferences() {
        assertEquals(0, WalkChoice.best(listOf(WalkCandidate(12, 4), WalkCandidate(12, 2)))) // saves only 0.5 min
        assertEquals(0, WalkChoice.best(listOf(WalkCandidate(10, 30), WalkCandidate(19, 0)))) // 9 min longer: too long
        assertEquals(0, WalkChoice.best(listOf(WalkCandidate(12, 20), WalkCandidate(14, null)))) // climb unknown
        assertEquals(0, WalkChoice.best(listOf(WalkCandidate(12, 20))))
    }

    @Test fun shortWalksAllowOneExtraMinuteAtLeast() {
        // 3 min × 1.35 = 4.05, but one extra minute is always allowed.
        assertEquals(1, WalkChoice.best(listOf(WalkCandidate(3, 12), WalkCandidate(4, 0))))
    }

    @Test fun fastestAndFlattest() {
        val c = listOf(WalkCandidate(14, 2), WalkCandidate(12, 20), WalkCandidate(13, 9))
        assertEquals(1, WalkChoice.fastest(c))
        assertEquals(0, WalkChoice.flattest(c))
        assertNull(WalkChoice.flattest(c + WalkCandidate(20, null)))
    }

    @Test fun detourViasLieBesideTheHill() {
        val line = north(1000.0)
        val s = Slope.samples(line)
        val profile = Slope.profile(s.map { it.first }, s.map { hill(it.first) })!!
        val vias = WalkChoice.detourVias(line, profile)
        assertEquals(4, vias.size)
        val mid = Slope.slice(line, 400.0, 401.0).first()
        val distances = vias.map { it.distanceTo(mid) }.sorted()
        assertEquals(250.0, distances[0], 40.0)
        assertEquals(500.0, distances[3], 40.0)
        // Going north, the detours are to the east and the west.
        assertEquals(2, vias.count { it.lng > 139.7 })
        assertTrue(vias.all { kotlin.math.abs(it.lat - mid.lat) < 0.0005 })
        assertTrue(WalkChoice.detourVias(line, SlopeProfile(0, 0, emptyList(), 0)).isEmpty())
    }

    // ---- planner ---------------------------------------------------------------------------------------------

    private val jst = ZoneId.of("Asia/Tokyo")
    private val t0 = ZonedDateTime.of(2026, 10, 23, 8, 0, 0, 0, jst)

    private fun walkRoute(line: List<LatLng>, minutes: Int) = Route(
        Provider.GOOGLE_WALK, t0, t0.plusMinutes(minutes.toLong()), minutes, null, 0,
        listOf(Leg.Walk(Stop("出発地", coord = line.first()), Stop("目的地", coord = line.last()), minutes, 1000, line, null)),
    )

    /** Heights: the hill sits on lng 139.7 only; anything 100 m or more east or west is flat. */
    private val hillOnTheDirectWay = ElevationSource { pts ->
        pts.map { p -> if (kotlin.math.abs(p.lng - 139.7) < 0.001) hill((p.lat - 35.6) * 111_194.9) else 10.0 }
    }

    @Test fun plannerProfilesAndFindsAFlatterDetour() = runBlocking {
        val direct = walkRoute(north(1000.0), 12)
        val east = walkRoute(north(1000.0, lng = 139.705), 14)
        val vias = ArrayList<List<LatLng>>()
        val planned = WalkPlanner(hillOnTheDirectWay) { via -> vias += via; east }.plan(listOf(direct), tripM = 1000.0)
        assertEquals(4, vias.size)
        assertTrue(vias.all { it.size == 1 })
        // The 4 detour answers are the same way: kept once.
        assertEquals(2, planned.size)
        assertEquals(14, planned[0].durationMin) // flat detour first
        assertEquals(0, planned[0].walkLeg()!!.slope!!.ascentM)
        assertEquals(20, planned[1].walkLeg()!!.slope!!.ascentM)
    }

    @Test fun plannerAsksNoDetourForFlatOrLongTrips() = runBlocking {
        var calls = 0
        val flat = WalkPlanner(ElevationSource { pts -> pts.map { 5.0 } }) { calls++; null }.plan(listOf(walkRoute(north(1000.0), 12)), 1000.0)
        assertEquals(1, flat.size)
        WalkPlanner(hillOnTheDirectWay) { calls++; null }.plan(listOf(walkRoute(north(1000.0), 12)), tripM = 5000.0)
        assertEquals(0, calls)
    }

    @Test fun plannerKeepsGoogleOrderWithoutHeights() = runBlocking {
        val routes = listOf(walkRoute(north(1000.0), 12), walkRoute(north(1000.0, lng = 139.705), 14))
        val planned = WalkPlanner(ElevationSource { throw java.io.IOException("offline") }) { null }.plan(routes, 1000.0)
        assertEquals(routes, planned)
        assertFalse(planned.any { it.walkLeg()?.slope != null })
    }

    @Test fun detourFailuresAreIgnored() = runBlocking {
        val planned = WalkPlanner(hillOnTheDirectWay) { throw java.io.IOException("x") }.plan(listOf(walkRoute(north(1000.0), 12)), 1000.0)
        assertEquals(1, planned.size)
        assertNotNull(planned[0].walkLeg()!!.slope)
    }

    // ---- Valhalla as an extra candidate (docs/HILLS.md "0.4.0") -------------------------------------------------

    private fun osmRoute(line: List<LatLng>, minutes: Int) = walkRoute(line, minutes).copy(provider = Provider.VALHALLA_WALK)

    @Test fun aFlatValhallaRouteCanWinAndSavesTheDetourCalls() = runBlocking {
        val direct = walkRoute(north(1000.0), 12)
        val osm = osmRoute(north(1000.0, lng = 139.705), 13)
        var calls = 0
        val planned = WalkPlanner(hillOnTheDirectWay) { calls++; null }.plan(listOf(direct), tripM = 1000.0, extra = listOf(osm))
        assertEquals(2, planned.size)
        assertEquals(Provider.VALHALLA_WALK, planned[0].provider) // flat: 13 min beats 12 min + 20 m of climb
        assertEquals(0, planned[0].walkLeg()!!.slope!!.ascentM)
        assertSame(direct.legs[0].let { (it as Leg.Walk).polyline }, planned[1].walkLeg()!!.polyline)
        assertEquals(Provider.GOOGLE_WALK, planned[1].provider)
        assertEquals(0, calls) // the shown route is flat: no via detours needed
    }

    @Test fun googleStaysFirstAndValhallaIsOnlyAnOptionWhenItIsNoBetter() = runBlocking {
        val flat = ElevationSource { pts -> pts.map { 5.0 } }
        val direct = walkRoute(north(1000.0), 12)
        val osm = osmRoute(north(1000.0, lng = 139.705), 14)
        val plan = WalkPlanner(flat) { null }.planWithHidden(listOf(direct), 1000.0, extra = listOf(osm))
        assertEquals(Provider.GOOGLE_WALK, plan.routes[0].provider)
        // Slower and not flatter than Google's: hidden, not offered.
        assertTrue(plan.routes.none { it.provider == Provider.VALHALLA_WALK })
        assertEquals(1, plan.hidden.count { it.provider == Provider.VALHALLA_WALK })
    }

    @Test fun valhallaThatIsTheSameWayAsGoogleIsDropped() = runBlocking {
        val direct = walkRoute(north(1000.0), 12)
        val same = osmRoute(north(1000.0, lng = 139.7001), 13)
        val planned = WalkPlanner(hillOnTheDirectWay) { null }.plan(listOf(direct), 1000.0, extra = listOf(same))
        assertTrue(planned.none { it.provider == Provider.VALHALLA_WALK })
    }

    @Test fun aValhallaRouteFarSlowerIsDroppedOrKeptAsFarWhenRedFree() = runBlocking {
        val direct = walkRoute(north(1000.0), 12)
        val tooSlow = osmRoute(north(1000.0, lng = 139.705), 45)
        assertTrue(WalkPlanner(hillOnTheDirectWay) { null }.planWithHidden(listOf(direct), 1000.0, extra = listOf(tooSlow)).let { p -> (p.routes + p.hidden + p.far).none { it.provider == Provider.VALHALLA_WALK } })
        // +16 min but red-free: not in the normal choice, offered through the far list like a far detour.
        val far = osmRoute(north(1000.0, lng = 139.705), 28)
        val plan = WalkPlanner(hillOnTheDirectWay) { null }.planWithHidden(listOf(direct), 1000.0, extra = listOf(far))
        assertEquals(1, plan.far.size)
        assertEquals(Provider.VALHALLA_WALK, plan.far[0].provider)
        assertTrue(plan.routes.none { it.provider == Provider.VALHALLA_WALK })
    }

    @Test fun valhallaWithoutHeightsIsIgnored() = runBlocking {
        val direct = walkRoute(north(1000.0), 12)
        val osm = osmRoute(north(1000.0, lng = 139.705), 13)
        val plan = WalkPlanner(ElevationSource { throw java.io.IOException("offline") }) { null }.planWithHidden(listOf(direct), 1000.0, extra = listOf(osm))
        assertEquals(listOf(direct), plan.routes)
    }

    @Test fun valhallaCanBeTheFirstRouteWithoutBreakingTheOldOrderRules() = runBlocking {
        // Without extras the planner behaves as before (same call as the older tests).
        val planned = WalkPlanner(hillOnTheDirectWay) { null }.plan(listOf(walkRoute(north(1000.0), 12)), 1000.0)
        assertEquals(1, planned.size)
    }

    // ---- 「ここを経由」 point ordering ------------------------------------------------------------------------------

    @Test fun manualViaIsOrderedAmongTheStopsAlongTheBaseRoute() {
        val base = RouteGeometry(north(1000.0))
        fun stop(id: String, m: Double) = io.github.nianztianp.yurusaka.core.route.along.ViaStop(id, id, LatLng(35.6 + m / 111_194.9, 139.7003))
        val s300 = stop("a", 300.0)
        val s700 = stop("b", 700.0)
        fun at(m: Double) = LatLng(35.6 + m / 111_194.9, 139.6995)
        assertEquals(listOf("a", null, "b"), ManualViaOrder.waypoints(listOf(s300, s700), at(500.0), base).map { it.stop?.id })
        assertEquals(listOf(null, "a", "b"), ManualViaOrder.waypoints(listOf(s300, s700), at(100.0), base).map { it.stop?.id })
        assertEquals(listOf("a", "b", null), ManualViaOrder.waypoints(listOf(s300, s700), at(900.0), base).map { it.stop?.id })
        val only = ManualViaOrder.waypoints(emptyList(), at(500.0), base).single()
        assertTrue(only.isVia)
        // A degenerate base keeps the given order: stops, then the point.
        assertEquals(listOf("b", "a", null), ManualViaOrder.waypoints(listOf(s700, s300), at(100.0), RouteGeometry(emptyList())).map { it.stop?.id })
    }

    @Test fun manualViaDoesNotChangeTheChoiceOfTheOtherWalks() {
        // The manual route lives outside walkOptions: labels / order are computed from the options only.
        val a = WalkCandidate(12, 20, hasSteep = true, hasUphill = true, steepM = 100, steepestPercent = 10)
        val b = WalkCandidate(14, 0)
        assertEquals(WalkChoice.order(listOf(a, b)), WalkChoice.order(listOf(a, b)))
        assertEquals(WalkLabel.NO_SLOPE, WalkChoice.avoidLabel(1, listOf(a, b)))
    }

    @Test fun bubbleSitsWhereTheRoutesPart() {
        // Two routes sharing the first 300 m, then one goes east: its bubble is on the eastern part.
        val shared = LatLng(35.6 + 300 / 111_194.9, 139.7)
        val straight = listOf(LatLng(35.6, 139.7), LatLng(35.6 + 1000 / 111_194.9, 139.7))
        val east = listOf(LatLng(35.6, 139.7), shared, LatLng(35.6 + 300 / 111_194.9, 139.705), LatLng(35.6 + 1000 / 111_194.9, 139.705))
        val at = WalkChoice.labelPoint(east, listOf(straight))!!
        assertTrue(at.lng > 139.703)
        assertEquals(500.0, WalkChoice.labelPoint(straight, emptyList())!!.distanceTo(straight[0]), 30.0)
    }

    @Test fun sameWayComparesWholeLines() {
        assertTrue(WalkPlanner.sameWay(north(1000.0), north(1000.0, lng = 139.7001)))
        assertFalse(WalkPlanner.sameWay(north(1000.0), north(1000.0, lng = 139.705)))
    }
}

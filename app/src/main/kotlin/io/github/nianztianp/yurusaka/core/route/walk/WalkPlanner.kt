package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * Turns Google's walking routes into the list the user picks from, flattest sensible one first (`docs/HILLS.md`):
 *
 *  1. Every route gets its [SlopeProfile] from the DEM heights (one [ElevationSource] call for all of them).
 *  2. Round 1: when the route that would be shown still climbs [WalkChoice.DETOUR_MIN_ASCENT_M] or more (or has a red
 *     stretch) and the trip is short, detours around its biggest hill (a red stretch first) are requested through
 *     [fetchVia] (one Routes call per via point, in parallel) and kept when they are new, at most
 *     [WalkChoice.AVOID_MAX_EXTRA_MIN] slower than the fastest, and profiled.
 *  3. Round 2: when no route without a red stretch is within that limit yet, the round-1 detour with the least red
 *     is taken and detours around its biggest remaining red stretch are requested, passing through its own via
 *     point too (two via points, in order along the route).
 *  4. Round 3: when still no route without red is within [WalkChoice.FAR_MAX_EXTRA_MIN], detours with wider via offsets.
 *  5. The routes are ordered by [WalkChoice.order] (the [avoid] setting decides which is shown first).
 *
 * Height or detour failures never lose a route: without heights the routes stay in Google's order without profiles.
 * All rounds share one time limit ([DETOUR_TIMEOUT_MS]); what arrived before it ran out is kept.
 */
class WalkPlanner(
    private val elevation: ElevationSource,
    /** One walking route through the given via points (in order along the route), or null. */
    private val fetchVia: suspend (List<LatLng>) -> Route?,
) {
    /** A route, the via points that produced it (empty for Google's own routes) and whether it is an [extra] candidate (Valhalla). */
    private class Entry(val route: Route, val vias: List<LatLng> = emptyList(), val extra: Boolean = false)

    /**
     * The routes to offer (chosen one first), the candidates [WalkChoice.order] left out (dominated or over the cap) and
     * the "far" ones: routes without a red stretch that are more than [WalkChoice.AVOID_MAX_EXTRA_MIN] but at most
     * [WalkChoice.FAR_MAX_EXTRA_MIN] slower than the fastest, quickest first (not offered unless the user asks).
     */
    class Plan(val routes: List<Route>, val hidden: List<Route> = emptyList(), val far: List<Route> = emptyList())

    suspend fun plan(routes: List<Route>, tripM: Double, avoid: WalkAvoid = WalkAvoid.DEFAULT, extra: List<Route> = emptyList()): List<Route> =
        planWithHidden(routes, tripM, avoid, extra).routes

    /**
     * [extra] are routes from another source (the Valhalla walk, `docs/HILLS.md` "0.4.0"). They are candidates like any
     * detour: dropped when they are the same way as a known route or too slow, and beyond +12 min kept only when red-free
     * (far list). Google's default stays at index 0 of [routes] for [WalkChoice.best].
     */
    suspend fun planWithHidden(routes: List<Route>, tripM: Double, avoid: WalkAvoid = WalkAvoid.DEFAULT, extra: List<Route> = emptyList()): Plan {
        if (routes.isEmpty()) return Plan(routes)
        val profiled = withProfiles(routes) ?: return Plan(routes)
        var all = profiled.map { Entry(it) }
        if (extra.isNotEmpty()) all = addDetours(all, extra.map { emptyList<LatLng>() to it }, extra = true)
        val shown = all[WalkChoice.best(all.map { it.route.walkCandidate() }, avoid)].route
        val shownLeg = shown.walkLeg()
        val needsLook = shownLeg != null && ((shownLeg.slope?.ascentM ?: 0) >= WalkChoice.DETOUR_MIN_ASCENT_M || shownLeg.hasSteep())
        if (needsLook && tripM <= WalkChoice.DETOUR_MAX_TRIP_M) {
            withTimeoutOrNull(DETOUR_TIMEOUT_MS) {
                val hilly = shownLeg!!
                val round1 = WalkChoice.detourVias(hilly.polyline, hilly.slope ?: return@withTimeoutOrNull)
                all = addDetours(all, fetch(round1.map { listOf(it) }))
                if (!all.hasRouteWithoutRed()) {
                    val round2 = secondRound(all)
                    if (round2.isNotEmpty()) all = addDetours(all, fetch(round2))
                }
                if (!all.hasRedFreeWithinFar()) {
                    val round3 = WalkChoice.detourVias(hilly.polyline, hilly.slope ?: return@withTimeoutOrNull, WIDE_OFFSETS_M)
                    if (round3.isNotEmpty()) all = addDetours(all, fetch(round3.map { listOf(it) }))
                }
            }
        }
        // Red-free routes beyond the avoid limit: detours among them are only for the far list, not for the normal choice.
        val fastest = all.minOf { it.route.durationMin }
        val farAll = all.filter { it.route.durationMin > fastest + WalkChoice.AVOID_MAX_EXTRA_MIN && it.route.walkCandidate().noSteep }
        val routesOut = all.filter { e -> (e.vias.isEmpty() && !e.extra) || farAll.none { it === e } }.map { it.route }
        val candidates = routesOut.map { it.walkCandidate() }
        val order = WalkChoice.order(candidates, avoid)
        val shownRoutes = order.map { routesOut[it] }
        val far = farAll.map { it.route }.filter { r -> shownRoutes.none { it === r } }
            .sortedWith(compareBy({ it.durationMin }, { it.walkLeg()?.slope?.ascentM ?: Int.MAX_VALUE }))
        val hidden = WalkChoice.hidden(candidates, avoid).map { routesOut[it] }.filter { r -> far.none { it === r } }
        return Plan(shownRoutes, hidden, far)
    }

    /** True when some route has no red stretch and is within the far limit of the fastest. */
    private fun List<Entry>.hasRedFreeWithinFar(): Boolean {
        val limit = minOf { it.route.durationMin } + WalkChoice.FAR_MAX_EXTRA_MIN
        return any { it.route.durationMin <= limit && it.route.walkCandidate().noSteep }
    }

    /** True when some route has no red stretch and is within the avoid limit of the fastest. */
    private fun List<Entry>.hasRouteWithoutRed(): Boolean =
        WalkChoice.bestAvoiding(map { it.route.walkCandidate() }, WalkLabel.NO_STEEP) != null

    /**
     * Via lists for round 2: around the biggest remaining red stretch of the round-1 detour with the least red
     * (then the quickest), each combined with that detour's own via point, in order along the detour. Empty when no
     * round-1 detour has a red stretch to go around.
     */
    private fun secondRound(all: List<Entry>): List<List<LatLng>> {
        val base = all.filter { it.vias.size == 1 && it.route.walkLeg()?.hasSteep() == true }
            .minWithOrNull(compareBy({ it.route.walkLeg()!!.steepMeters() }, { it.route.durationMin })) ?: return emptyList()
        val leg = base.route.walkLeg() ?: return emptyList()
        val own = base.vias.single()
        val geometry = RouteGeometry(leg.polyline)
        fun along(p: LatLng) = geometry.snap(p)?.alongM ?: 0.0
        return WalkChoice.detourVias(leg.polyline, leg.slope ?: return emptyList())
            .filter { it.distanceTo(own) >= MIN_VIA_GAP_M }
            .map { v -> listOf(own, v).sortedBy(::along) }
    }

    /** Requests [viaLists] in parallel; failures give fewer results. */
    private suspend fun fetch(viaLists: List<List<LatLng>>): List<Pair<List<LatLng>, Route>> = coroutineScope {
        viaLists.map { vias ->
            async {
                try {
                    fetchVia(vias)?.let { vias to it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()
    }

    /** [found] without the ones that are the same way as a known route or too slow, profiled, added to [known]. */
    private suspend fun addDetours(known: List<Entry>, found: List<Pair<List<LatLng>, Route>>, extra: Boolean = false): List<Entry> {
        val fastest = known.minOf { it.route.durationMin }
        val kept = ArrayList<Pair<List<LatLng>, Route>>()
        for ((vias, r) in found) {
            val line = r.walkLeg()?.polyline ?: continue
            if (r.durationMin > fastest + WalkChoice.FAR_MAX_EXTRA_MIN) continue
            if ((known.map { it.route } + kept.map { it.second }).any { other -> other.walkLeg()?.polyline?.let { sameWay(line, it) } == true }) continue
            kept += vias to r
        }
        if (kept.isEmpty()) return known
        val profiled = withProfiles(kept.map { it.second }) ?: return known
        // Beyond the avoid limit only red-free detours are worth keeping (the far list).
        val limit = fastest + WalkChoice.AVOID_MAX_EXTRA_MIN
        return known + profiled.mapIndexed { i, r -> Entry(r, kept[i].first, extra) }
            .filter { it.route.durationMin <= limit || it.route.walkCandidate().noSteep }
    }

    /** [route] with its slope profile, or [route] itself when the heights cannot be read (for a route built outside [plan]). */
    suspend fun withSlope(route: Route): Route = withProfiles(listOf(route))?.single() ?: route

    /** The routes with their profiles, or null when the heights could not be read. */
    private suspend fun withProfiles(routes: List<Route>): List<Route>? {
        val samples = routes.map { r -> Slope.samples(r.walkLeg()?.polyline.orEmpty()) }
        val heights = try {
            elevation.heights(samples.flatten().map { it.second })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        var offset = 0
        return routes.mapIndexed { i, r ->
            val s = samples[i]
            val profile = Slope.profile(s.map { it.first }, heights.subList(offset, offset + s.size))
            offset += s.size
            r.copy(legs = r.legs.map { leg -> if (leg is Leg.Walk) leg.copy(slope = profile) else leg })
        }
    }

    companion object {
        /** Both detour rounds together. */
        const val DETOUR_TIMEOUT_MS = 10_000L
        /** Round 3 via offsets (m) to both sides of the biggest red stretch: 4 calls. */
        val WIDE_OFFSETS_M = listOf(750.0, 1000.0)
        /** Round-2 via points closer than this to the detour's own via point are skipped (the same place twice). */
        const val MIN_VIA_GAP_M = 100.0
        /** A route whose points all lie within this of another route is the same way. */
        const val SAME_WAY_M = 30.0

        /** True when every point of [a] (sampled every 25 m) lies within [SAME_WAY_M] of [b]. */
        fun sameWay(a: List<LatLng>, b: List<LatLng>): Boolean {
            if (b.size < 2) return false
            val geometry = RouteGeometry(b)
            return Slope.samples(a, 25.0).all { (_, p) -> (geometry.snap(p)?.offsetM ?: Double.MAX_VALUE) <= SAME_WAY_M }
        }
    }
}

/** The walking leg of a Google walking route. */
fun Route.walkLeg(): Leg.Walk? = legs.filterIsInstance<Leg.Walk>().firstOrNull()

/** The walk's time and climb for [WalkChoice]; the red / any-slope flags are false without a profile. */
fun Route.walkCandidate(): WalkCandidate {
    val leg = walkLeg()
    return WalkCandidate(
        durationMin, leg?.slope?.ascentM,
        hasSteep = leg?.hasSteep() == true,
        hasUphill = leg?.slope?.spans?.isNotEmpty() == true,
        steepM = leg?.steepMeters()?.roundToInt() ?: 0,
        steepestPercent = if (leg?.slope?.spans?.isNotEmpty() == true) leg.slope.steepestPercent else 0,
    )
}

/** The walk has a red ([io.github.nianztianp.yurusaka.core.model.SlopeLevel.STEEP_UP]) stretch. */
fun Leg.Walk.hasSteep(): Boolean = slope?.spans?.any { it.level == SlopeLevel.STEEP_UP } == true

/** Metres of red stretches. */
fun Leg.Walk.steepMeters(): Double = slope?.spans?.filter { it.level == SlopeLevel.STEEP_UP }?.sumOf { it.lengthM } ?: 0.0

package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry

/** Orders walking stops by where they sit along the base route (docs/ROUTE_SEARCH.md §5). */
object StopOrdering {
    /**
     * [stops] sorted by the distance along [base] (the route without stops) at which each is nearest to it. Equal
     * positions keep their given order, so adding a stop is deterministic. A [base] with fewer than two points cannot
     * order anything: the stops stay as given.
     */
    fun byAlong(stops: List<ViaStop>, base: RouteGeometry): List<ViaStop> {
        if (stops.size < 2 || base.points.size < 2) return stops
        return stops.sortedBy { base.snap(it.coord)?.alongM ?: 0.0 } // sortedBy is stable
    }

    /**
     * Follow mode: the stops still ahead plus the newly [chosen] one, without duplicates (a stop already on the walk
     * is the same place when it is within [SAME_STOP_M]). Order is left to [byAlong].
     */
    fun withStop(pending: List<ViaStop>, chosen: ViaStop): List<ViaStop> =
        pending.filterNot { it.id == chosen.id || it.coord.distanceTo(chosen.coord) < SAME_STOP_M } + chosen

    private const val SAME_STOP_M = 5.0
}

package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.along.ViaStop

/** A point the Routes request passes: a real stop of 「経由する」 ([stop] set) or the pass-through 「ここを経由」 point ([stop] null). */
data class WalkWaypoint(val coord: LatLng, val stop: ViaStop? = null) {
    val isVia: Boolean get() = stop == null
}

/**
 * 「ここを経由」 (long-press pin card): the walk the user picked, re-routed through one extra pass-through point. In memory
 * only. [stops] are the 「経由する」 stops this route also goes through (they are kept, `docs/HILLS.md` "0.4.0").
 */
data class ManualVia(val point: LatLng, val route: Route, val stops: List<ViaStop> = emptyList())

object ManualViaOrder {
    /**
     * The request points: [stops] plus the manual [via] point, in order along the walk [base] (the route they are measured
     * against). Equal positions keep the given order, stops before the via point.
     */
    fun waypoints(stops: List<ViaStop>, via: LatLng, base: RouteGeometry): List<WalkWaypoint> {
        val all = stops.map { WalkWaypoint(it.coord, it) } + WalkWaypoint(via)
        if (base.points.size < 2) return all
        return all.sortedBy { base.snap(it.coord)?.alongM ?: 0.0 } // sortedBy is stable
    }
}

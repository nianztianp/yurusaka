package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng

/** The part of a walking route still ahead of the user (follow mode, docs/ROUTE_SEARCH.md §3.2). */
object RouteSlicer {
    /** Points closer than this to the snapped point count as the same point. */
    private const val SAME_POINT_M = 0.5

    /**
     * The snapped position followed by the rest of [points]: [snapped] lies on the segment `points[segment] -> points[segment + 1]`
     * (see `FollowState.snapped` / `segment`). Never empty and never a single point: at the very end it is
     * `[snapped, last]`, so it can still be sent as a line. An empty route gives an empty list.
     */
    fun remaining(points: List<LatLng>, snapped: LatLng, segment: Int): List<LatLng> {
        if (points.isEmpty()) return emptyList()
        val tail = points.drop((segment + 1).coerceIn(0, points.size))
        val ahead = if (tail.firstOrNull()?.let { it.distanceTo(snapped) < SAME_POINT_M } == true) tail.drop(1) else tail
        val line = listOf(snapped) + ahead
        return if (line.size >= 2) line else listOf(snapped, points.last())
    }
}

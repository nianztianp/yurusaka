package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlin.math.cos
import kotlin.math.hypot

/** A position projected onto a polyline. */
data class Snap(
    /** Index of the segment `points[index] → points[index + 1]`. */
    val segment: Int,
    /** The projected point on the line. */
    val point: LatLng,
    /** Distance from the route start along the line, metres. */
    val alongM: Double,
    /** Distance between the real position and [point], metres. */
    val offsetM: Double,
)

/** A polyline with cumulative distances, for snapping a live position onto it (follow mode, design §5 R1). */
class RouteGeometry(val points: List<LatLng>) {
    /** `cumulative[i]` = metres from the start to `points[i]`. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { c ->
        for (i in 1 until points.size) c[i] = c[i - 1] + points[i - 1].distanceTo(points[i])
    }

    val totalM: Double get() = cumulative.lastOrNull() ?: 0.0

    /**
     * Nearest point of the line to [pos]. With a [hintSegment] (the previous result) the search first looks only a
     * little behind and well ahead of it, so a route that doubles back near itself doesn't make the marker jump;
     * if nothing there is within [WINDOW_ACCEPT_M] the whole line is searched.
     */
    fun snap(pos: LatLng, hintSegment: Int? = null): Snap? {
        if (points.size < 2) return points.firstOrNull()?.let { Snap(0, it, 0.0, it.distanceTo(pos)) }
        if (hintSegment != null) {
            val from = (hintSegment - BACK_SEGMENTS).coerceAtLeast(0)
            val to = (hintSegment + AHEAD_SEGMENTS).coerceAtMost(points.size - 2)
            val local = best(pos, from, to)
            if (local != null && local.offsetM <= WINDOW_ACCEPT_M) return local
        }
        return best(pos, 0, points.size - 2)
    }

    private fun best(pos: LatLng, from: Int, to: Int): Snap? {
        var bestSnap: Snap? = null
        for (i in from..to) {
            val s = project(pos, i)
            if (bestSnap == null || s.offsetM < bestSnap.offsetM) bestSnap = s
        }
        return bestSnap
    }

    /** Projects onto one segment using a local flat-earth approximation (fine for segments of a few hundred metres). */
    private fun project(pos: LatLng, i: Int): Snap {
        val a = points[i]
        val b = points[i + 1]
        val kx = cos(Math.toRadians(a.lat)) * METERS_PER_DEGREE
        val ax = 0.0
        val ay = 0.0
        val bx = (b.lng - a.lng) * kx
        val by = (b.lat - a.lat) * METERS_PER_DEGREE
        val px = (pos.lng - a.lng) * kx
        val py = (pos.lat - a.lat) * METERS_PER_DEGREE
        val len2 = bx * bx + by * by
        val t = if (len2 == 0.0) 0.0 else (((px - ax) * bx + (py - ay) * by) / len2).coerceIn(0.0, 1.0)
        val sx = ax + t * bx
        val sy = ay + t * by
        val point = LatLng(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)
        val segLen = cumulative[i + 1] - cumulative[i]
        return Snap(i, point, cumulative[i] + segLen * t, hypot(px - sx, py - sy))
    }

    companion object {
        private const val METERS_PER_DEGREE = 111_194.9
        private const val BACK_SEGMENTS = 3
        private const val AHEAD_SEGMENTS = 10
        private const val WINDOW_ACCEPT_M = 40.0
    }
}

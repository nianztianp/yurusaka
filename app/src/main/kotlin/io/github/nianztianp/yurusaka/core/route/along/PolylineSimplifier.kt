package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlin.math.cos
import kotlin.math.hypot

/** Douglas-Peucker on a flat-earth projection, to keep the encoded polyline of a Places request small. */
object PolylineSimplifier {
    private const val METERS_PER_DEGREE = 111_194.9

    /**
     * Keeps the first and last point. Starts at [toleranceM] and raises it until at most [maxPoints] remain, so the
     * result never exceeds [maxPoints] (and never deviates from the line by less than needed).
     */
    fun simplify(points: List<LatLng>, toleranceM: Double = 10.0, maxPoints: Int = 150): List<LatLng> {
        val limit = maxPoints.coerceAtLeast(2)
        if (points.size <= 2) return points
        var tolerance = toleranceM
        while (true) {
            val kept = douglasPeucker(points, tolerance)
            if (kept.size <= limit) return kept
            tolerance = if (tolerance < 1.0) 1.0 else tolerance * 1.5
        }
    }

    private fun douglasPeucker(points: List<LatLng>, toleranceM: Double): List<LatLng> {
        val lat0 = points.sumOf { it.lat } / points.size
        val kx = cos(Math.toRadians(lat0)) * METERS_PER_DEGREE
        val xs = DoubleArray(points.size) { points[it].lng * kx }
        val ys = DoubleArray(points.size) { points[it].lat * METERS_PER_DEGREE }
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.size - 1] = true
        val stack = ArrayDeque<IntArray>()
        stack.addLast(intArrayOf(0, points.size - 1))
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            var far = -1
            var farD = toleranceM
            for (i in a + 1 until b) {
                val d = distanceToSegment(xs[i], ys[i], xs[a], ys[a], xs[b], ys[b])
                if (d > farD) {
                    farD = d
                    far = i
                }
            }
            if (far >= 0) {
                keep[far] = true
                stack.addLast(intArrayOf(a, far))
                stack.addLast(intArrayOf(far, b))
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    private fun distanceToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }
}

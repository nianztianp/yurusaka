package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import kotlin.math.roundToInt

/**
 * The uphill stretch to mention in the follow banner: the one being walked ([onIt], [distanceM] = metres left on it)
 * or the next one within [Slope.ANNOUNCE_AHEAD_M] ([distanceM] = metres until it starts). [steep]: part of it is
 * [SlopeLevel.STEEP_UP].
 */
data class UphillHint(val onIt: Boolean, val distanceM: Int, val lengthM: Int, val steep: Boolean) {
    companion object {
        fun of(profile: SlopeProfile?, alongM: Double): UphillHint? {
            val span = profile?.nextUphill(alongM) ?: return null
            val steep = profile.spans.any { it.level == SlopeLevel.STEEP_UP && it.fromM < span.toM && it.toM > span.fromM }
            return when {
                span.fromM <= alongM -> UphillHint(true, (span.toM - alongM).roundToInt(), span.lengthM.roundToInt(), steep)
                span.fromM - alongM <= Slope.ANNOUNCE_AHEAD_M ->
                    UphillHint(false, (span.fromM - alongM).roundToInt(), span.lengthM.roundToInt(), steep)
                else -> null
            }
        }
    }
}

/**
 * Pure slope logic for walking routes. The route line is sampled every [SAMPLE_M] metres, the heights (国土地理院 DEM)
 * of the samples are smoothed, and grades are taken over [GRADE_WINDOW_M] so a single DEM pixel (a wall, a bridge
 * edge) does not make a slope.
 */
object Slope {
    const val SAMPLE_M = 10.0
    const val GRADE_WINDOW_M = 30.0
    /** 4 %: a slope you notice when walking. */
    const val UP_GRADE = 0.04
    /** 8 %: a real hill (the barrier-free guideline for wheelchairs is 5–8 %). */
    const val STEEP_GRADE = 0.08
    /** Shorter uphill stretches are not shown. */
    const val MIN_SPAN_M = 20.0
    /** Uphill stretches separated by less than this are drawn as one. */
    const val MERGE_GAP_M = 15.0
    /** The follow banner mentions an uphill stretch this far ahead. */
    const val ANNOUNCE_AHEAD_M = 150.0
    /** A profile needs heights for at least this share of the samples. */
    const val MIN_COVERAGE = 0.6

    /** Points every [stepM] metres along [line] (always including both ends), with their distance from the start. */
    fun samples(line: List<LatLng>, stepM: Double = SAMPLE_M): List<Pair<Double, LatLng>> {
        if (line.isEmpty()) return emptyList()
        val geometry = RouteGeometry(line)
        val total = geometry.totalM
        if (total <= 0.0) return listOf(0.0 to line.first())
        val out = ArrayList<Pair<Double, LatLng>>()
        var seg = 0
        var d = 0.0
        while (d < total) {
            while (seg < line.size - 2 && geometry.cumulative[seg + 1] < d) seg++
            out += d to pointOn(geometry, seg, d)
            d += stepM
        }
        out += total to line.last()
        return out
    }

    /** The part of [line] between [fromM] and [toM] from the start, for drawing a span. */
    fun slice(line: List<LatLng>, fromM: Double, toM: Double): List<LatLng> {
        if (line.size < 2 || toM <= fromM) return emptyList()
        val geometry = RouteGeometry(line)
        val c = geometry.cumulative
        val start = fromM.coerceIn(0.0, geometry.totalM)
        val end = toM.coerceIn(0.0, geometry.totalM)
        var i = 0
        while (i < line.size - 2 && c[i + 1] < start) i++
        val out = arrayListOf(pointOn(geometry, i, start))
        var j = i + 1
        while (j < line.size && c[j] < end) {
            out += line[j]
            j++
        }
        out += pointOn(geometry, (j - 1).coerceIn(0, line.size - 2), end)
        return out
    }

    /**
     * Profile from heights at distances [alongM] (from [samples]). Missing heights (null: no DEM data there) are
     * interpolated; with fewer than [MIN_COVERAGE] of them known, or fewer than 2 samples, there is no profile.
     */
    fun profile(alongM: List<Double>, heights: List<Double?>): SlopeProfile? {
        require(alongM.size == heights.size)
        val n = heights.size
        if (n < 2 || heights.count { it != null } < n * MIN_COVERAGE) return null
        val filled = fill(heights) ?: return null
        val h = smooth(filled)

        var up = 0.0
        var down = 0.0
        for (i in 1 until n) {
            val dh = h[i] - h[i - 1]
            if (dh > 0) up += dh else down -= dh
        }

        // Grade of interval i (alongM[i] → alongM[i + 1]), centred over about GRADE_WINDOW_M.
        val half = (GRADE_WINDOW_M / SAMPLE_M / 2).roundToInt().coerceAtLeast(1)
        val grades = DoubleArray(n - 1) { i ->
            val a = (i + 1 - half).coerceAtLeast(0)
            val b = (i + half).coerceAtMost(n - 1)
            val run = alongM[b] - alongM[a]
            if (run <= 0) 0.0 else (h[b] - h[a]) / run
        }
        val upSpans = spans(alongM, h, grades, UP_GRADE, SlopeLevel.UP)
        val steepSpans = spans(alongM, h, grades, STEEP_GRADE, SlopeLevel.STEEP_UP)
        val downSpans = spans(alongM, h, grades, STEEP_GRADE, SlopeLevel.STEEP_DOWN)
        val steepest = upSpans.maxOfOrNull { span ->
            grades.indices.filter { alongM[it] >= span.fromM && alongM[it + 1] <= span.toM }.maxOfOrNull { grades[it] } ?: 0.0
        } ?: 0.0
        return SlopeProfile(
            ascentM = up.roundToInt(),
            descentM = down.roundToInt(),
            spans = (upSpans + steepSpans).sortedWith(compareBy({ it.fromM }, { it.level })),
            steepestPercent = (steepest * 100).roundToInt(),
            downSpans = downSpans,
            sampleAlongM = alongM.toList(),
            sampleGrades = grades.toList(),
        )
    }

    private fun spans(alongM: List<Double>, h: DoubleArray, grades: DoubleArray, threshold: Double, level: SlopeLevel): List<SlopeSpan> {
        val runs = ArrayList<IntRange>()
        var start = -1
        val down = level == SlopeLevel.STEEP_DOWN
        for (i in grades.indices) {
            val on = if (down) grades[i] <= -threshold else grades[i] >= threshold
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                runs += start until i
                start = -1
            }
        }
        if (start >= 0) runs += start until grades.size
        // Merge runs separated by a short flat bit (a crossing, a landing).
        val merged = ArrayList<IntRange>()
        for (r in runs) {
            val last = merged.lastOrNull()
            if (last != null && alongM[r.first] - alongM[last.last + 1] < MERGE_GAP_M) merged[merged.size - 1] = last.first..r.last
            else merged += r
        }
        return merged.mapNotNull { r ->
            val from = alongM[r.first]
            val to = alongM[r.last + 1]
            val rise = h[r.last + 1] - h[r.first]
            val peak = r.maxOf { i -> if (down) -grades[i] else grades[i] }
            if (to - from < MIN_SPAN_M || (if (down) rise >= 0 else rise <= 0)) null
            else SlopeSpan(from, to, level, rise, (peak * 100).roundToInt())
        }
    }

    private fun fill(heights: List<Double?>): DoubleArray? {
        val known = heights.indices.filter { heights[it] != null }
        if (known.isEmpty()) return null
        return DoubleArray(heights.size) { i ->
            heights[i] ?: run {
                val prev = known.lastOrNull { it < i }
                val next = known.firstOrNull { it > i }
                when {
                    prev == null -> heights[next!!]!!
                    next == null -> heights[prev]!!
                    else -> heights[prev]!! + (heights[next]!! - heights[prev]!!) * (i - prev).toDouble() / (next - prev)
                }
            }
        }
    }

    /** Moving average over ±2 samples (±20 m): DEM noise and single-pixel steps (kerbs, walls) disappear. */
    private fun smooth(h: DoubleArray): DoubleArray = DoubleArray(h.size) { i ->
        val a = (i - SMOOTH_RADIUS).coerceAtLeast(0)
        val b = (i + SMOOTH_RADIUS).coerceAtMost(h.size - 1)
        var sum = 0.0
        for (k in a..b) sum += h[k]
        sum / (b - a + 1)
    }

    private fun pointOn(geometry: RouteGeometry, segment: Int, alongM: Double): LatLng {
        val pts = geometry.points
        if (pts.size < 2) return pts.first()
        val a = pts[segment]
        val b = pts[segment + 1]
        val len = geometry.cumulative[segment + 1] - geometry.cumulative[segment]
        val t = if (len <= 0) 0.0 else ((alongM - geometry.cumulative[segment]) / len).coerceIn(0.0, 1.0)
        return LatLng(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)
    }

    private const val SMOOTH_RADIUS = 2
}

package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Remaining walking time and arrival clock for follow mode, at the pace of the Google walking route itself. With a slope profile the
 * route's time is spread along it by Tobler's function ([SlopeTime]): a hill still ahead leaves more time than its metres, a hill
 * already climbed less. The total stays the route's own time.
 */
object WalkEta {
    /** Used when the route has no usable duration or length: 80 m per minute. */
    const val FALLBACK_M_PER_MIN = 80.0
    private val JST = ZoneId.of("Asia/Tokyo")
    private val CLOCK = DateTimeFormatter.ofPattern("H:mm")

    /**
     * Seconds still to walk. [routeSeconds] (Google's exact duration) is used when given, else [routeMinutes] (rounded up).
     * With [slope] samples (`SlopeProfile.sampleGrades`, measured on the same line as [remainingM]): the route's seconds times the
     * Tobler-weighted share of the profile still ahead. Without them (the fallback): remaining metres times the route's seconds
     * per metre.
     */
    fun remainingSeconds(remainingM: Int, routeMeters: Int, routeMinutes: Int, routeSeconds: Int? = null, slope: SlopeProfile? = null): Int {
        val routeSec = routeSeconds?.takeIf { it > 0 } ?: (routeMinutes * 60)
        val remaining = remainingM.coerceAtLeast(0)
        if (slope != null && routeSec > 0) tobler(slope, remaining)?.let { share -> return (routeSec * share).toInt() }
        val secPerM = if (routeMeters > 0 && routeSec > 0) routeSec.toDouble() / routeMeters else 60.0 / FALLBACK_M_PER_MIN
        return (remaining * secPerM).toInt()
    }

    /** The Tobler-weighted share (0..1) of [slope] in its last [remainingM] metres; null without samples. */
    private fun tobler(slope: SlopeProfile, remainingM: Int): Double? {
        val end = slope.sampleAlongM.lastOrNull() ?: return null
        val total = SlopeTime.weightedM(slope, 0.0, end)?.takeIf { it > 0.0 } ?: return null
        val along = (end - remainingM).coerceIn(0.0, end)
        val ahead = SlopeTime.weightedM(slope, along, end) ?: return null
        return (ahead / total).coerceIn(0.0, 1.0)
    }

    /** Whole minutes, rounded up; 0 means under a minute (below 60 s). */
    fun minutesShown(seconds: Int): Int = if (seconds < 60) 0 else (seconds + 59) / 60

    /** Arrival clock in JST, e.g. 「7:39」. */
    fun arrivalClock(nowMs: Long, seconds: Int): String =
        CLOCK.format(Instant.ofEpochMilli(nowMs + seconds * 1000L).atZone(JST))
}

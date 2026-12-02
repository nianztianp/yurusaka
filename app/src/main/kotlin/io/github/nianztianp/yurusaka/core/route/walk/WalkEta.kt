package io.github.nianztianp.yurusaka.core.route.walk

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Remaining walking time and arrival clock for follow mode, at the pace of the Google walking route itself. */
object WalkEta {
    /** Used when the route has no usable duration or length: 80 m per minute. */
    const val FALLBACK_M_PER_MIN = 80.0
    private val JST = ZoneId.of("Asia/Tokyo")
    private val CLOCK = DateTimeFormatter.ofPattern("H:mm")

    /**
     * Seconds still to walk: remaining metres times the route's seconds per metre. [routeSeconds] (Google's exact
     * duration) is used when given, else [routeMinutes] (rounded up).
     */
    fun remainingSeconds(remainingM: Int, routeMeters: Int, routeMinutes: Int, routeSeconds: Int? = null): Int {
        val routeSec = routeSeconds?.takeIf { it > 0 } ?: (routeMinutes * 60)
        val secPerM = if (routeMeters > 0 && routeSec > 0) routeSec.toDouble() / routeMeters else 60.0 / FALLBACK_M_PER_MIN
        return (remainingM.coerceAtLeast(0) * secPerM).toInt()
    }

    /** Whole minutes, rounded up; 0 means under a minute (below 60 s). */
    fun minutesShown(seconds: Int): Int = if (seconds < 60) 0 else (seconds + 59) / 60

    /** Arrival clock in JST, e.g. 「7:39」. */
    fun arrivalClock(nowMs: Long, seconds: Int): String =
        CLOCK.format(Instant.ofEpochMilli(nowMs + seconds * 1000L).atZone(JST))
}

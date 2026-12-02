package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.search.Walking

object DetourMath {
    /** Extra walking seconds for a stop: (route to the place + place back to the route) minus the direct walk. Never negative. */
    fun detourSec(legsSec: List<Long>, directSec: Long): Long = (legsSec.sum() - directSec).coerceAtLeast(0)

    /** Whole minutes, rounded up: 2:00 is 2 minutes (寄り道なし), 2:01 is 3 (少し). */
    fun minutes(sec: Long): Int = ((sec + 59) / 60).toInt()

    /** The narrowest level that holds [sec]; null when it is more than the widest level allows. */
    fun levelOf(sec: Long): DetourLevel? = DetourLevel.entries.firstOrNull { minutes(sec) <= it.limitMin }
}

/** Geometric stand-in when Google gives no routing legs for a place (shown as 約): a round trip on foot from the line. */
object DetourEstimate {
    /** Places further than this from the line are not worth estimating (beyond しっかり anyway). */
    const val MAX_OFFSET_M = 600.0

    /** Round trip to a point [offsetM] from the route, at the app's usual walking pace. */
    fun roundTripSec(offsetM: Double): Long = Math.ceil(2 * offsetM / Walking.METERS_PER_MINUTE * 60).toLong()

    fun withinReach(offsetM: Double): Boolean = offsetM <= MAX_OFFSET_M
}

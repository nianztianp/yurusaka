package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.WalkStop

/** A 快走 ends at the goal; its time is counted up to [atMs] (the caller's monotonic clock). */
data class BriskArrival(val atMs: Long, val reason: Reason) {
    enum class Reason {
        /** Follow's own arrival (15 m, on the line) or within [ArrivalTracker.AT_GOAL_M] in a straight line. */
        AT_GOAL,

        /** Stayed near the goal for [ArrivalTracker.LINGER_MS] without getting closer (indoors, the entrance is off the road). */
        LINGERED,

        /** 終了 pressed with the last fix within [ArrivalTracker.STOP_NEAR_M] of the goal. */
        STOPPED_NEAR,
    }
}

/**
 * When a 快走 has really reached the goal (`docs/BRISK_WALK.md`, "Arrival"). Follow's own `arrived` (15 m, on the line, no stop ahead)
 * misses many real arrivals: GPS error in a city, a route that ends on the road and not at the entrance, a user who walks indoors, a 経由
 * stop next to the goal never "reached". Pure: fed with every fix ([onFix]) and with 終了 ([onStop]).
 *
 * * "Near" = within [NEAR_M] in a straight line of the route's end; the first near fix is remembered (`firstNear`), and forgotten
 *   only when the user is more than [LEFT_M] away again. While the user is on the line with more than [ROUTE_LEFT_M] still to walk
 *   (a route that passes the goal across a river or a railway first), nothing counts as near.
 * * Arrival times are counted up to `firstNear`: the last metres (finding the door, GPS settling) are not part of the workout. Reaching
 *   the goal within [LINGER_MS] of `firstNear` counts up to that moment instead (simple: one walk-in, no trimming).
 */
class ArrivalTracker {
    private var end: LatLng? = null
    private var firstNearMs: Long? = null
    private var lingerFromMs: Long? = null
    private var lastDistanceM: Double? = null
    private var lastCounts = true

    /** The first near fix of the current approach, if any. */
    val firstNearAtMs: Long? get() = firstNearMs

    /** One location fix. [end] is the followed route's last point (a different end, after a re-route, starts afresh). */
    fun onFix(position: LatLng, end: LatLng, state: FollowState?, nowMs: Long): BriskArrival? {
        val known = this.end
        if (known == null || known.distanceTo(end) > END_MOVED_M) {
            firstNearMs = null
            lingerFromMs = null
            this.end = end
        }
        val d = position.distanceTo(end)
        val counts = state == null || state.offsetM > FollowProgress.OFF_ROUTE_M || state.remainingM <= ROUTE_LEFT_M
        lastDistanceM = d
        lastCounts = counts
        if (!counts || d > LEFT_M) {
            firstNearMs = null
            lingerFromMs = null
        } else if (d <= NEAR_M) {
            if (firstNearMs == null) firstNearMs = nowMs
            if (lingerFromMs == null) lingerFromMs = nowMs
        } else if (d > NEAR_KEEP_M) {
            lingerFromMs = null
        }
        val blocked = state?.pendingStops.orEmpty().any { blocks(it, position, end, d) }
        if (state?.arrived == true || (counts && !blocked && d <= AT_GOAL_M)) {
            val first = firstNearMs
            return BriskArrival(if (first == null || nowMs - first <= LINGER_MS) nowMs else first, BriskArrival.Reason.AT_GOAL)
        }
        val linger = lingerFromMs
        if (linger != null && !blocked && nowMs - linger >= LINGER_MS) {
            return BriskArrival(firstNearMs ?: linger, BriskArrival.Reason.LINGERED)
        }
        return null
    }

    /** 終了 pressed: an arrival when the last fix was within [STOP_NEAR_M] of the goal, counted up to `firstNear` (else [nowMs]). */
    fun onStop(nowMs: Long): BriskArrival? {
        val d = lastDistanceM ?: return null
        if (d > STOP_NEAR_M || !lastCounts) return null
        return BriskArrival(firstNearMs ?: nowMs, BriskArrival.Reason.STOPPED_NEAR)
    }

    /** A 経由 stop still pending blocks the arrival unless it is next to the goal (or next to a user who is at the goal). */
    private fun blocks(stop: WalkStop, position: LatLng, end: LatLng, distanceM: Double): Boolean =
        stop.coord.distanceTo(end) > STOP_AT_GOAL_M && !(distanceM <= AT_GOAL_M && stop.coord.distanceTo(position) <= STOP_AT_GOAL_M)

    companion object {
        /** Straight-line distance to the route's end that is arrival, whatever the offset from the line. */
        const val AT_GOAL_M = 30.0

        /** First fix this close starts the approach (`firstNear`) and the linger clock. */
        const val NEAR_M = 50.0

        /** The linger clock keeps running up to here (GPS jitter around a user standing at about [NEAR_M]). */
        const val NEAR_KEEP_M = 70.0

        /** Further than this: the user left, `firstNear` is forgotten. Also the reach of [onStop]. */
        const val LEFT_M = 100.0
        const val STOP_NEAR_M = 100.0

        /** Near this long without reaching [AT_GOAL_M] is arrival. */
        const val LINGER_MS = 30_000L

        /** On the line with more than this left to walk: never near (the route passes the goal before reaching it). */
        const val ROUTE_LEFT_M = 150

        /** A pending 経由 stop this close to the goal (or to a user at the goal) does not block arrival. */
        const val STOP_AT_GOAL_M = 40.0

        /** A re-route whose end moved more than this is a new goal. */
        private const val END_MOVED_M = 30.0
    }
}

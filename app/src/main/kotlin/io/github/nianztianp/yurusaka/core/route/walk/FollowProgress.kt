package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.WalkStep
import io.github.nianztianp.yurusaka.core.model.WalkStop

/** Where the user is on a walking route (follow mode). */
data class FollowState(
    val snapped: LatLng,
    val segment: Int,
    val alongM: Int,
    val totalM: Int,
    val remainingM: Int,
    /** Further than [FollowProgress.OFF_ROUTE_M] from the line. */
    val offRoute: Boolean,
    val offsetM: Int,
    /** The step being walked (its instruction was announced at its start). */
    val currentStep: WalkStep?,
    /** The next manoeuvre ahead; null on the last stretch. */
    val nextStep: WalkStep?,
    /** Metres until [nextStep] starts (or until the end when there is none). */
    val distanceToNextM: Int,
    val arrived: Boolean,
    /** 経由 stops not reached yet, in route order. A reached stop is dropped from here. */
    val pendingStops: List<WalkStop> = emptyList(),
    /** The stop reported by this update only: the user came within [FollowProgress.STOP_REACHED_M] of it. */
    val reachedStop: WalkStop? = null,
) {
    val nextStop: WalkStop? get() = pendingStops.firstOrNull()

    /** Metres along the route to [nextStop] (0 when already beside it). */
    fun distanceToStopM(): Int = nextStop?.let { (it.alongM - alongM).coerceAtLeast(0) } ?: 0
}

/**
 * Pure follow-mode logic: snap the live position to the walking route, then derive the next instruction and the
 * remaining distance. In a Google walking route the `navigationInstruction` of a step is the manoeuvre at its
 * *start*, so "next" is the first step that starts ahead of the user.
 */
class FollowProgress(points: List<LatLng>, private val steps: List<WalkStep>, private val stops: List<WalkStop> = emptyList()) {
    private val geometry = RouteGeometry(points)
    private var hint: Int? = null
    private val handled = BooleanArray(stops.size)

    val totalM: Int get() = geometry.totalM.toInt()

    fun update(position: LatLng): FollowState? {
        val snap = geometry.snap(position, hint) ?: return null
        hint = snap.segment
        val along = snap.alongM
        val total = geometry.totalM
        val remaining = (total - along).coerceAtLeast(0.0)
        val ahead = steps.firstOrNull { it.startAlongM > along + STEP_LOOKAHEAD_TOLERANCE_M }
        val current = steps.lastOrNull { it.startAlongM <= along + STEP_LOOKAHEAD_TOLERANCE_M }
        // A stop is reached within STOP_REACHED_M of it; one the user walked past without that is dropped quietly.
        var reachedNow: WalkStop? = null
        stops.forEachIndexed { i, stop ->
            if (handled[i]) return@forEachIndexed
            val close = position.distanceTo(stop.coord) <= STOP_REACHED_M
            if (close || along > stop.alongM + STOP_PASSED_M) {
                handled[i] = true
                if (close && reachedNow == null) reachedNow = stop
            }
        }
        val pending = stops.filterIndexed { i, _ -> !handled[i] }
        // Near a stop (a shop entrance, indoor GPS drift) the user may be far from the line: not off route.
        val nearStop = stops.any { position.distanceTo(it.coord) <= STOP_QUIET_M }
        val offRoute = snap.offsetM > OFF_ROUTE_M && !nearStop
        val toNext = ahead?.let { (it.startAlongM - along).coerceAtLeast(0.0) } ?: remaining
        return FollowState(
            snapped = snap.point,
            segment = snap.segment,
            alongM = along.toInt(),
            totalM = total.toInt(),
            remainingM = remaining.toInt(),
            offRoute = offRoute,
            offsetM = snap.offsetM.toInt(),
            currentStep = current,
            nextStep = ahead,
            distanceToNextM = toNext.toInt(),
            // A stop is not the goal: a stop still ahead on the line (even one next to the goal) keeps this false.
            arrived = remaining <= ARRIVED_M && snap.offsetM <= OFF_ROUTE_M && pending.none { it.alongM > along },
            pendingStops = pending,
            reachedStop = reachedNow,
        )
    }

    companion object {
        const val OFF_ROUTE_M = 40.0
        const val ARRIVED_M = 15.0
        const val STOP_REACHED_M = 30.0
        const val STOP_QUIET_M = 60.0
        private const val STOP_PASSED_M = 40.0
        private const val STEP_LOOKAHEAD_TOLERANCE_M = 5.0
    }
}

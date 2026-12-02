package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Direction of travel from successive GPS fixes (the location stream carries positions only). */
object Heading {
    /** Fixes closer than this are GPS jitter, not movement: the heading is kept. */
    const val MIN_MOVE_M = 4.0

    /** Initial bearing in degrees clockwise from north, 0 until 360. */
    fun bearing(from: LatLng, to: LatLng): Float {
        val p1 = Math.toRadians(from.lat)
        val p2 = Math.toRadians(to.lat)
        val dl = Math.toRadians(to.lng - from.lng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    /**
     * Next heading after a new fix: the bearing from [anchor] (the last fix that set the heading) when the user moved at
     * least [MIN_MOVE_M], otherwise [previous].
     */
    fun next(anchor: LatLng?, fix: LatLng, previous: Float?): Float? =
        if (anchor != null && anchor.distanceTo(fix) >= MIN_MOVE_M) bearing(anchor, fix) else previous
}

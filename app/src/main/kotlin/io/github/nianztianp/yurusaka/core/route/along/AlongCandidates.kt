package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry

/** A place returned by an along-route search with Google's walking legs (origin to place, place to route end). */
data class AlongHit(
    val place: Place,
    /** Leg durations in seconds; anything but two entries means Google gave no usable summary. */
    val legSec: List<Long> = emptyList(),
)

/** Turns the raw hits of one keyword into ranked-ready candidates. */
object AlongCandidates {
    fun build(keyword: String, hits: List<AlongHit>, route: List<LatLng>, directSec: Long): List<AlongCandidate> {
        val geometry = RouteGeometry(route)
        return hits.mapNotNull { hit ->
            val snap = geometry.snap(hit.place.location)
            val offset = snap?.offsetM ?: 0.0
            val alongM = snap?.alongM ?: 0.0
            if (hit.legSec.size == 2) {
                AlongCandidate(hit.place, setOf(keyword), DetourMath.detourSec(hit.legSec, directSec), hit.legSec[0], alongM, offset, estimated = false)
            } else if (DetourEstimate.withinReach(offset)) {
                AlongCandidate(hit.place, setOf(keyword), DetourEstimate.roundTripSec(offset), null, alongM, offset, estimated = true)
            } else {
                null
            }
        }
    }
}

package io.github.nianztianp.yurusaka.platform.gmaps

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import java.time.Instant
import java.time.ZoneId

/**
 * Google Maps link for a stored [RouteRequest] (the 「Google マップで開く」 fallback, design §7.7).
 * Null while the request is incomplete or an end can't be expressed. [myLocation] is only needed to carry a
 * fixed time with a "my location" end (the time form needs coordinates).
 */
fun RouteRequest.toGoogleMapsUrl(
    travelMode: TravelMode = TravelMode.TRANSIT,
    myLocation: LatLng? = null,
): String? {
    val dest = (to as? RouteEndpoint.AtPlace)?.ref ?: return null
    val origin = when (val f = from) {
        is RouteEndpoint.AtPlace -> f.ref
        RouteEndpoint.MyLocation, null -> null
    }
    if (from == null) return null

    val timeMode = when (time.mode) {
        RouteTimeMode.DEPART_AT -> TimeMode.DEPART_AT
        RouteTimeMode.ARRIVE_BY -> TimeMode.ARRIVE_BY
        RouteTimeMode.LAST_TRAIN -> TimeMode.LAST_TRAIN
        RouteTimeMode.NOW -> null
    }
    val epoch = time.epochMs
    val originCoord = origin?.coord ?: myLocation
    if (timeMode != null && epoch != null && originCoord != null && travelMode == TravelMode.TRANSIT) {
        val at = Instant.ofEpochMilli(epoch).atZone(ZoneId.of("Asia/Tokyo"))
        return GoogleMapsUrls.transitWithTime(originCoord, dest.coord, timeMode, at)
    }
    return GoogleMapsUrls.directions(
        origin = origin?.toWaypoint(),
        destination = dest.toWaypoint(),
        mode = travelMode,
    )
}

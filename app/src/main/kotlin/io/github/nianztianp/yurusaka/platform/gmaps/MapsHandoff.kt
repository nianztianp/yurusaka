package io.github.nianztianp.yurusaka.platform.gmaps

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** The time a handoff carries; its button label always shows it (design §7.7: 「到着 9:00 で開く」). */
data class HandoffTime(val mode: TimeMode, val time: ZonedDateTime) {
    /** `9:00`, or `10/21 9:00` when the day is not [today] (so a button never hides which day it carries). */
    fun display(today: java.time.LocalDate): String {
        val t = time.withZoneSameInstant(ZoneId.of("Asia/Tokyo"))
        val clock = "${t.hour}:${t.minute.toString().padStart(2, '0')}"
        return if (t.toLocalDate() == today) clock else "${t.monthValue}/${t.dayOfMonth} $clock"
    }
}

/**
 * The decision of design §7.7 for one 「Google マップで開く」 button:
 *  - no time (今すぐ) → the Maps **app** (intent) with names + place ids, [web] = false;
 *  - a time is set → the **web** version with the undocumented `data=` link and `hl=ja`, [web] = true
 *    (opened in a Custom Tab, or an in-app WebView when Android would hand the link to the app).
 */
data class MapsHandoff(val url: String, val web: Boolean, val time: HandoffTime?)

object MapsHandoffs {
    private val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    fun timeOf(time: RouteTime): HandoffTime? {
        val epoch = time.epochMs ?: return null
        val mode = when (time.mode) {
            RouteTimeMode.DEPART_AT -> TimeMode.DEPART_AT
            RouteTimeMode.ARRIVE_BY -> TimeMode.ARRIVE_BY
            RouteTimeMode.LAST_TRAIN -> TimeMode.LAST_TRAIN
            RouteTimeMode.NOW -> return null
        }
        return HandoffTime(mode, Instant.ofEpochMilli(epoch).atZone(JST))
    }

    /** A named, id-carrying waypoint for an endpoint; null for "my location" (the app then starts from the device). */
    fun waypoint(endpoint: RouteEndpoint?): Waypoint? = when (endpoint) {
        is RouteEndpoint.AtPlace -> endpoint.ref.toWaypoint()
        RouteEndpoint.MyLocation, null -> null
    }

    /** Transit handoff for a whole request (the time comes from the request). Null while it is incomplete. */
    fun transit(request: RouteRequest, myLocation: LatLng?): MapsHandoff? {
        val dest = waypoint(request.to) ?: return null
        if (request.from == null) return null
        return transit(waypoint(request.from), dest, request.time, myLocation)
    }

    /** Walking handoff for a whole request. Null while it is incomplete. */
    fun walking(request: RouteRequest): MapsHandoff? {
        val dest = waypoint(request.to) ?: return null
        if (request.from == null) return null
        return walking(waypoint(request.from), dest)
    }

    /**
     * @param origin null means "my location" ([myLocation] is then needed to carry a time)
     * @return null when the time form is required but an end has no coordinate
     */
    fun transit(origin: Waypoint?, destination: Waypoint, time: RouteTime, myLocation: LatLng?): MapsHandoff? =
        build(origin, destination, time, myLocation, TravelMode.TRANSIT)

    fun walking(origin: Waypoint?, destination: Waypoint): MapsHandoff =
        MapsHandoff(GoogleMapsUrls.directions(origin, destination, TravelMode.WALKING, hl = null), web = false, time = null)

    /**
     * 駅から歩く: Google Maps walking directions from a station of a train route to a place found near it. The station is
     * a coordinate (its name is not a reliable search text), the place is sent with its id so Maps opens that exact place.
     * No time: the Maps app opens it.
     */
    fun walkFromStation(station: LatLng, place: Place): MapsHandoff =
        walking(Waypoint(coord = station), Waypoint(name = place.name, placeId = place.id, coord = place.location))

    private fun build(origin: Waypoint?, destination: Waypoint, time: RouteTime, myLocation: LatLng?, mode: TravelMode): MapsHandoff? {
        val handoffTime = timeOf(time)
        if (handoffTime != null) {
            val o = origin?.coord ?: myLocation ?: return null
            val d = destination.coord ?: return null
            return MapsHandoff(GoogleMapsUrls.transitWithTime(o, d, handoffTime.mode, handoffTime.time), web = true, time = handoffTime)
        }
        return MapsHandoff(GoogleMapsUrls.directions(origin, destination, mode), web = false, time = null)
    }
}

package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.WalkStop

/** A place the owner chose to walk through (「経由する」). Memory only: never part of `RouteRequest` or route history. */
data class ViaStop(val id: String, val name: String, val coord: LatLng) {
    companion object {
        fun of(place: Place) = ViaStop(place.id, place.name, place.location)

        /** A stop of a walk being followed (no place id: the coordinate identifies it). */
        fun of(stop: WalkStop) = ViaStop("${stop.coord.lat},${stop.coord.lng}", stop.name, stop.coord)
    }
}

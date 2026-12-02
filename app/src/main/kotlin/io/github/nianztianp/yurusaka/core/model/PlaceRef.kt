package io.github.nianztianp.yurusaka.core.model

import kotlinx.serialization.Serializable

/**
 * A lightweight, serializable reference to a place: enough to show it, move the map to it and route to it
 * without calling Google again. [placeId] is null for free points such as a dropped pin.
 *
 * Used by tab state, route requests, favorites, lists and my places, so it is deliberately small.
 */
@Serializable
data class PlaceRef(
    val placeId: String?,
    val name: String,
    val coord: LatLng,
    val address: String? = null,
    val typeLabel: String? = null,
)

fun Place.toRef() = PlaceRef(id, name, location, address, primaryTypeLabel)

/** A summary [Place] (no detail fields) for showing a saved reference; null when it has no Google place id. */
fun PlaceRef.toPlaceSummary(): Place? = placeId?.let {
    Place(id = it, name = name, address = address, location = coord, primaryTypeLabel = typeLabel)
}

/**
 * A dropped pin as a saveable reference (no Google place id). The name is the pin's title plus its coordinates,
 * so two pins saved under the same title stay distinguishable.
 */
fun pinPlaceRef(title: String, coord: LatLng): PlaceRef = PlaceRef(null, "$title (${coord.toQueryString()})", coord)

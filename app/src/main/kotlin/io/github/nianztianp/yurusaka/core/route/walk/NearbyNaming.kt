package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng

/** A named point the user already has (my place, favourite, earlier route end). */
class NamedPoint(val name: String, val coord: LatLng)

/**
 * Display name for a route end that has none (現在地 or a pin), from data the app already holds: no API call.
 * Used for the 快走 history so that 自己ベスト also works for walks that start at 現在地.
 */
object NearbyNaming {
    const val MY_PLACE_RADIUS_M = 200.0
    const val OTHER_RADIUS_M = 150.0

    /** Name of the closest of [candidates] within [radiusM] of [point], else null. Blank names are ignored. */
    fun nearest(point: LatLng, candidates: List<NamedPoint>, radiusM: Double): String? =
        candidates.filter { it.name.isNotBlank() }
            .map { it to it.coord.distanceTo(point) }
            .filter { it.second <= radiusM }
            .minByOrNull { it.second }?.first?.name?.trim()

    /** My places first (200 m), then [others] (favourites, route-history ends; 150 m), else null. */
    fun resolve(point: LatLng, myPlaces: List<NamedPoint>, others: List<NamedPoint>): String? =
        nearest(point, myPlaces, MY_PLACE_RADIUS_M) ?: nearest(point, others, OTHER_RADIUS_M)
}

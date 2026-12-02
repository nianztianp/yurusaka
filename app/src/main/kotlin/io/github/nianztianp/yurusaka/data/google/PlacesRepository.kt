package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.GeoBounds
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.route.along.AlongHit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the UI talks to. Adds the policies the raw [PlacesApi] doesn't decide:
 *  - session-token lifecycle for autocomplete → details,
 *  - privacy rounding of the biasing location (design §8: ~100 m unless it's an explicit nearby search),
 *  - blank-input short-circuits so no request (and no cost) is made for empty queries.
 */
@Singleton
class PlacesRepository @Inject constructor(private val api: PlacesApi) {

    private val session = PlacesSession()

    /**
     * Autocomplete biased around [near] (the map centre). [origin] is where the user is, for the distance shown with
     * each suggestion; without a fix the bias centre stands in for it. Both are rounded like every biasing location.
     */
    suspend fun suggest(input: String, near: LatLng?, origin: LatLng? = null): List<PlaceSuggestion> {
        val text = input.trim()
        if (text.isEmpty()) return emptyList()
        return api.autocomplete(text, session.current(), near?.let { biasFor(it) }, (origin ?: near)?.rounded())
    }

    /** Free-text search near [near] (rounded). */
    suspend fun search(query: String, near: LatLng?): List<Place> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        return api.searchText(text, bias = near?.let { biasFor(it) })
    }

    /**
     * Nearby keyword search (design §7.4): [keyword] restricted to a box of [radiusMeters] around the
     * exact [anchor], then re-ranked by straight-line distance to it.
     */
    suspend fun searchNear(keyword: String, anchor: LatLng, radiusMeters: Double): List<Place> {
        val text = keyword.trim()
        if (text.isEmpty()) return emptyList()
        return api.searchText(text, restrictTo = GeoBounds.around(anchor, radiusMeters), rankByDistance = true)
            .sortedBy { it.location.distanceTo(anchor) }
    }

    /** ルート沿いで探す: one request for [keyword] along [route], with the walking legs from [origin]. */
    suspend fun alongRoute(keyword: String, route: List<LatLng>, origin: LatLng): List<AlongHit> {
        val text = keyword.trim()
        if (text.isEmpty() || route.size < 2) return emptyList()
        return api.searchAlongRoute(text, route, origin)
    }

    /** Fetches the details for the place sheet and closes the autocomplete session. */
    suspend fun details(placeId: String): Place {
        val token = session.current()
        return try {
            api.details(placeId, token)
        } finally {
            session.rotate()
        }
    }

    /** The user abandoned the search box: start a new billing session next time. */
    fun cancelSession() = session.rotate()

    fun photoUrl(photoName: String, maxWidthPx: Int = 800): String = api.photoUrl(photoName, maxWidthPx)

    private fun biasFor(center: LatLng) =
        LocationBias(center.rounded(), BIAS_RADIUS_M)

    private companion object {
        const val BIAS_RADIUS_M = 5_000.0
    }
}

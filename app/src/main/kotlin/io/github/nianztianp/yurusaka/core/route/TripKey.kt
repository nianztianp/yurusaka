package io.github.nianztianp.yurusaka.core.route

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import java.util.Locale

/**
 * Identity of a trip (start → goal), independent of time, mode and chosen pattern. [RouteActions.decide] compares it
 * with the trip searched last to choose between a new API request and a local recalculation
 * (design §7.10).
 */
object TripKey {
    fun of(endpoint: RouteEndpoint): String = when (endpoint) {
        RouteEndpoint.MyLocation -> "me"
        is RouteEndpoint.AtPlace -> endpoint.ref.placeId?.let { "p:$it" } ?: "c:${coord(endpoint.ref.coord)}"
    }

    /** Null while the request is incomplete. */
    fun of(request: RouteRequest): String? {
        val f = request.from ?: return null
        val t = request.to ?: return null
        return of(f) + ">" + of(t)
    }

    private fun coord(c: LatLng) = String.format(Locale.ROOT, "%.5f,%.5f", c.lat, c.lng)
}

/** What to do when a request is created or changed. */
enum class RouteAction {
    /** Incomplete request: nothing to compute yet. */
    WAIT,

    /** Start/goal changed, 「再検索」 or nothing loaded yet: one API call. */
    SEARCH,

    /** Only the time / mode / criterion changed: recompute locally. */
    RECALCULATE,
}

object RouteActions {
    /**
     * @param loadedTripKey trip of the results currently held in memory (null if none)
     * @param force the user tapped 「再検索」
     */
    fun decide(request: RouteRequest, loadedTripKey: String?, force: Boolean): RouteAction {
        val key = TripKey.of(request) ?: return RouteAction.WAIT
        return if (force || loadedTripKey != key) RouteAction.SEARCH else RouteAction.RECALCULATE
    }
}

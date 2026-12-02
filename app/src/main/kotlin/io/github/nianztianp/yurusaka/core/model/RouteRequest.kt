package io.github.nianztianp.yurusaka.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One end of a [RouteRequest]. */
@Serializable
sealed interface RouteEndpoint {
    /** Wherever the device is when the route is searched. */
    @Serializable
    @SerialName("my_location")
    data object MyLocation : RouteEndpoint

    @Serializable
    @SerialName("place")
    data class AtPlace(val ref: PlaceRef) : RouteEndpoint
}

@Serializable
enum class RouteTimeMode { NOW, DEPART_AT, ARRIVE_BY, LAST_TRAIN }

/** The time the user fixed for the search (design §7.7: handoffs must never drop it). */
@Serializable
data class RouteTime(val mode: RouteTimeMode = RouteTimeMode.NOW, val epochMs: Long? = null)

/**
 * What a tab remembers about a route (design §7.5): the *request* only. Route results are never stored
 * (Google Maps Platform terms forbid caching); the route phase re-queries when the tab is opened.
 *
 * [from] / [to] may be null while the user is still choosing (「ここから」 sets only [from]).
 * [chosenPatternKey] is the result row the user picked ([io.github.nianztianp.yurusaka.core.route.PatternKeys.WALK]), if any.
 */
@Serializable
data class RouteRequest(
    val from: RouteEndpoint? = null,
    val to: RouteEndpoint? = null,
    val time: RouteTime = RouteTime(),
    val chosenPatternKey: String? = null,
    val createdAtMs: Long = 0,
) {
    val isComplete: Boolean get() = from != null && to != null

    fun swapped() = copy(from = to, to = from, chosenPatternKey = null)
}

/** Pure rules for building requests from the 「ここへ行く」 / 「ここから」 actions. */
object RouteRequests {
    /** 「ここからここへ」: an empty request whose start and goal are both still to be chosen. */
    fun empty(nowMs: Long): RouteRequest = RouteRequest(createdAtMs = nowMs)

    /**
     * 「ここへ行く」: completes a pending 「ここから」 request when there is one, otherwise starts a new route
     * from the current location.
     */
    fun goTo(current: RouteRequest?, destination: PlaceRef, nowMs: Long): RouteRequest {
        if (current != null && current.from != null && current.to == null) {
            return current.copy(to = RouteEndpoint.AtPlace(destination), chosenPatternKey = null)
        }
        return RouteRequest(
            from = RouteEndpoint.MyLocation,
            to = RouteEndpoint.AtPlace(destination),
            createdAtMs = nowMs,
        )
    }

    /**
     * 「ここから」: sets the start of a request that already has a destination. The start is replaced when it is
     * still open or is the default 現在地 ([RouteEndpoint.MyLocation]): an explicit user choice overrides the
     * default. A start that is an explicit place is never overridden; that case, and a request without a
     * destination, start a new request with only the origin set.
     */
    fun goFrom(current: RouteRequest?, origin: PlaceRef, nowMs: Long): RouteRequest {
        if (current != null && current.to != null &&
            (current.from == null || current.from == RouteEndpoint.MyLocation)
        ) {
            return current.copy(from = RouteEndpoint.AtPlace(origin), chosenPatternKey = null)
        }
        return RouteRequest(from = RouteEndpoint.AtPlace(origin), to = null, createdAtMs = nowMs)
    }
}

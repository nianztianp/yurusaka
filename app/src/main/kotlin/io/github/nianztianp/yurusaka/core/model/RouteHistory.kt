package io.github.nianztianp.yurusaka.core.model

import kotlinx.serialization.Serializable

/**
 * One past route search: the [request] only (start, goal, time, chosen pattern key) plus whether it is bookmarked.
 *
 * ## Requests only, never results
 * The Google Maps Platform terms forbid caching Routes results, so this entity must never hold routes, times, legs or
 * anything else from a response. Only the user's own request is saved: the two ends (stored like every saved place:
 * the Google place id only, or the coordinates of the user's own pin, see `PlaceStorage`), the time they chose and the
 * row they picked. Re-opening an entry runs a new search. Do not add response fields here.
 */
@Serializable
data class RouteHistoryEntry(
    val id: String,
    val request: RouteRequest,
    val bookmarked: Boolean = false,
    val updatedAt: Long,
    val deleted: Boolean = false,
) {
    companion object {
        /**
         * Same trip and same time → same entry, so searching again moves it to the top instead of adding a copy.
         * The chosen pattern is not part of the identity: picking a row must not create a new entry.
         */
        fun idFor(request: RouteRequest): String = listOf(
            endpointKey(request.from),
            endpointKey(request.to),
            request.time.mode.name,
            request.time.epochMs?.toString().orEmpty(),
        ).joinToString("|")

        private fun endpointKey(endpoint: RouteEndpoint?): String = when (endpoint) {
            null -> "-"
            RouteEndpoint.MyLocation -> "me"
            is RouteEndpoint.AtPlace -> endpoint.ref.placeId?.let { "p:$it" }
                ?: "c:${endpoint.ref.name}@${endpoint.ref.coord.lat},${endpoint.ref.coord.lng}"
        }

        /** How many unbookmarked entries are kept; bookmarks are never dropped by the cap. */
        const val KEEP_UNBOOKMARKED = 50
    }
}

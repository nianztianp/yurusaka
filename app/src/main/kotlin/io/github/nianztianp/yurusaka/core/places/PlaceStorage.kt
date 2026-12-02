package io.github.nianztianp.yurusaka.core.places

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.tabs.TabState

/**
 * What may be written to disk about a place (Google Maps Platform terms, Places API policies): **only the Google place
 * id**. Names, addresses, coordinates and types that came from Google are kept in memory only and fetched again when
 * needed ([PlaceHydrator]). Everything the user made themselves stays as it is: a dropped pin (no place id) with its
 * coordinates, a my-place label such as 自宅, list names, typed search text.
 *
 * A stored Google place is a *stub*: the place id with an empty name and [UNKNOWN] coordinates ([isStub]).
 */
object PlaceStorage {
    /** Coordinates of a stub. Never used for routing: a stub is hydrated first. */
    val UNKNOWN = LatLng(0.0, 0.0)

    /** Prefix of a 快走 route-end key that stands for a Google place (`gp:<place id>`), resolved for display only. */
    const val PLACE_KEY_PREFIX = "gp:"

    fun isStub(ref: PlaceRef): Boolean = ref.placeId != null && ref.name.isEmpty()

    /** The storable form of [ref]: the place id only for a Google place, the pin itself otherwise. */
    fun strip(ref: PlaceRef): PlaceRef = if (ref.placeId == null) ref else PlaceRef(ref.placeId, "", UNKNOWN)

    fun strip(endpoint: RouteEndpoint?): RouteEndpoint? = when (endpoint) {
        is RouteEndpoint.AtPlace -> RouteEndpoint.AtPlace(strip(endpoint.ref))
        else -> endpoint
    }

    fun strip(request: RouteRequest): RouteRequest = request.copy(from = strip(request.from), to = strip(request.to))

    /** A my place keeps the user's label; name, address and coordinates of a Google place are dropped. */
    fun strip(place: LabeledPlace): LabeledPlace =
        if (place.placeId == null) place else place.copy(name = "", coord = UNKNOWN, address = null)

    fun strip(place: FavoritePlace): FavoritePlace =
        if (place.placeId == null) place else place.copy(name = "", coord = UNKNOWN, address = null)

    fun strip(list: PlaceList): PlaceList = list.copy(items = list.items.map(::strip))

    /**
     * A tab as stored: the camera, typed text, pin and scroll stay; Google places become stubs, the results snapshot is
     * not stored at all (the tab searches again when it is opened) and a search anchor that is a Google place is
     * dropped (its label and position came from Google).
     */
    fun strip(tab: TabState): TabState = tab.copy(
        selectedPlace = tab.selectedPlace?.let(::strip),
        route = tab.route?.let(::strip),
        snapshot = null,
        search = tab.search.copy(anchor = tab.search.anchor?.takeIf { it.placeId == null }),
    )

    /** The place ids that still need a name and coordinates. */
    fun stubIds(refs: Iterable<PlaceRef?>): Set<String> = refs.mapNotNullTo(LinkedHashSet()) { r -> r?.takeIf(::isStub)?.placeId }

    /** [ref] with the fetched data when it is a stub and [known] has it. */
    fun hydrate(ref: PlaceRef, known: Map<String, PlaceRef>): PlaceRef =
        if (isStub(ref)) known[ref.placeId]?.let { ref.copy(name = it.name, coord = it.coord, address = it.address, typeLabel = it.typeLabel) } ?: ref
        else ref

    fun hydrate(endpoint: RouteEndpoint?, known: Map<String, PlaceRef>): RouteEndpoint? = when (endpoint) {
        is RouteEndpoint.AtPlace -> RouteEndpoint.AtPlace(hydrate(endpoint.ref, known))
        else -> endpoint
    }

    fun hydrate(request: RouteRequest, known: Map<String, PlaceRef>): RouteRequest =
        request.copy(from = hydrate(request.from, known), to = hydrate(request.to, known))

    fun hydrate(place: LabeledPlace, known: Map<String, PlaceRef>): LabeledPlace {
        val id = place.placeId ?: return place
        if (place.name.isNotEmpty()) return place
        val k = known[id] ?: return place
        return place.copy(name = k.name, coord = k.coord, address = k.address)
    }

    fun hydrate(place: FavoritePlace, known: Map<String, PlaceRef>): FavoritePlace {
        val id = place.placeId ?: return place
        if (place.name.isNotEmpty()) return place
        val k = known[id] ?: return place
        return place.copy(name = k.name, coord = k.coord, address = k.address)
    }

    fun hydrate(list: PlaceList, known: Map<String, PlaceRef>): PlaceList = list.copy(items = list.items.map { hydrate(it, known) })

    fun hydrate(tab: TabState, known: Map<String, PlaceRef>): TabState = tab.copy(
        selectedPlace = tab.selectedPlace?.let { hydrate(it, known) },
        route = tab.route?.let { hydrate(it, known) },
    )

    /** The stored key for a 快走 route end: `gp:<id>` for a Google place, the user's own name otherwise. */
    fun placeKey(ref: PlaceRef?): String? = ref?.let { r -> r.placeId?.let { PLACE_KEY_PREFIX + it } ?: r.name.takeIf { it.isNotBlank() } }

    /** The place id inside a `gp:` key, or null for a user name. */
    fun placeIdOfKey(key: String?): String? = key?.takeIf { it.startsWith(PLACE_KEY_PREFIX) }?.removePrefix(PLACE_KEY_PREFIX)
}

/** Fetches name and coordinates of stored Google places (memory only, see [PlaceStorage]). */
interface PlaceHydrator {
    /** What is already in memory for [placeIds] (no request). */
    fun cached(placeIds: Set<String>): Map<String, PlaceRef> = emptyMap()

    /** The places it could fetch, by place id; missing ids (offline, no key, deleted place) are simply absent. */
    suspend fun fetch(placeIds: Set<String>): Map<String, PlaceRef>

    companion object {
        /** Fetches nothing (tests). */
        val NONE: PlaceHydrator = object : PlaceHydrator {
            override suspend fun fetch(placeIds: Set<String>): Map<String, PlaceRef> = emptyMap()
        }
    }
}

package io.github.nianztianp.yurusaka.core.tabs

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.search.Anchor
import io.github.nianztianp.yurusaka.core.search.NearbyRadius
import kotlinx.serialization.Serializable

@Serializable
data class CameraSpec(val target: LatLng = LatLng.TOKYO_STATION, val zoom: Float = DEFAULT_ZOOM) {
    companion object {
        const val DEFAULT_ZOOM = 15f
    }
}

@Serializable
enum class SearchMode { TEXT, NEARBY }

/**
 * What the user typed into the search area. In [SearchMode.NEARBY] [query] is the 「何を」 field,
 * [whereText] the 「どこの近く」 field and [anchor] its resolved centre.
 */
@Serializable
data class SearchSpec(
    val mode: SearchMode = SearchMode.TEXT,
    val query: String = "",
    val whereText: String = "",
    val anchor: Anchor? = null,
    val radiusM: Int = NearbyRadius.DEFAULT_M,
) {
    val isBlank: Boolean get() = query.isBlank()
}

/** Scroll positions to restore (design §7.5). */
@Serializable
data class ScrollPositions(
    val resultsIndex: Int = 0,
    val resultsOffsetPx: Int = 0,
    val sheetScrollPx: Int = 0,
)

@Serializable
data class SnapshotItem(val ref: PlaceRef, val distanceM: Double? = null)

/** Last results of a tab, shown marked 「保存時点」 until the tab re-queries (design §7.5). */
@Serializable
data class ResultsSnapshot(val items: List<SnapshotItem>, val savedAtMs: Long)

/**
 * Everything one tab remembers (design §7.5): map camera, search, selected place, route request and scroll
 * positions. This class is what gets persisted in Room (as JSON); live results, suggestions and loading flags
 * are memory-only and live in the view model.
 */
@Serializable
data class TabState(
    val id: String,
    val camera: CameraSpec = CameraSpec(),
    val search: SearchSpec = SearchSpec(),
    /** A dropped pin (long-press on the map), usable as an anchor or a route end. */
    val pin: LatLng? = null,
    val selectedPlace: PlaceRef? = null,
    val route: RouteRequest? = null,
    val scroll: ScrollPositions = ScrollPositions(),
    val snapshot: ResultsSnapshot? = null,
    val createdAtMs: Long = 0,
    /** A name the user gave the tab by long-pressing its chip; null means the automatic title (see [TabTitle]). */
    val customTitle: String? = null,
) {
    companion object {
        fun blank(id: String, nowMs: Long, camera: CameraSpec = CameraSpec()) =
            TabState(id = id, camera = camera, createdAtMs = nowMs)
    }
}

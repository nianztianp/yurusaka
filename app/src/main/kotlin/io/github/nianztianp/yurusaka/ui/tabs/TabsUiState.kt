package io.github.nianztianp.yurusaka.ui.tabs

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.GeoBounds
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.core.search.ResultItem
import io.github.nianztianp.yurusaka.core.tabs.TabState
import io.github.nianztianp.yurusaka.ui.search.SearchError

/**
 * Per-tab state that is deliberately **not** persisted (design §7.5: "results are cached in memory only"):
 * suggestions, live results, the opened place's details and loading / error flags.
 */
data class TabRuntime(
    /** The search box has focus, so suggestions / history / pinned chips show. */
    val searchFocused: Boolean = false,
    /** The two-field nearby panel (「何を」「どこの近く」) is open. */
    val nearbyPanelOpen: Boolean = false,
    val suggestions: List<PlaceSuggestion> = emptyList(),
    val results: List<ResultItem> = emptyList(),
    /** Results come from the stored snapshot (shown as 「保存時点」) and a re-query is pending or failed. */
    val fromSnapshot: Boolean = false,
    val snapshotSavedAtMs: Long? = null,
    /** Other places the 「どこの近く」 text could mean, to change the anchor. */
    val anchorCandidates: List<Place> = emptyList(),
    val searching: Boolean = false,
    /** The place shown in the sheet (summary first, details when they arrive). */
    val selected: Place? = null,
    val detailsLoading: Boolean = false,
    val error: SearchError? = null,
    /** True after a search that returned nothing, so the UI can say 「見つかりませんでした」. */
    val noResults: Boolean = false,
    /**
     * A user search just showed results, so the map screen should close the route view (unless follow mode is on).
     * Consumed by [TabsViewModel.onResultsShown].
     */
    val closeRouteRequested: Boolean = false,
    /** Bumped by every 「ここへ行く」 / 「ここから」: the map screen re-opens (unfolds) the route view even for the same trip. */
    val routeRevealNonce: Int = 0,
) {
    val sheetVisible: Boolean get() = selected != null || detailsLoading
}

data class TabChip(val id: String, val title: String?, val customTitle: String? = null)

/** Everything the map screen renders: the tab strip plus the active tab's persisted and runtime state. */
data class TabsUiState(
    /** False until the stored tabs have been read; nothing is written back before then. */
    val ready: Boolean,
    val tabs: List<TabChip>,
    val activeId: String,
    val tab: TabState,
    val runtime: TabRuntime,
    val myPlaces: List<LabeledPlace>,
    val favoriteIds: Set<String>,
    val history: List<SearchHistoryEntry>,
    val lists: List<PlaceList> = emptyList(),
    /** Past route searches, newest first (requests only). */
    val routeHistory: List<RouteHistoryEntry> = emptyList(),
    /** Bookmarked route requests, newest first. */
    val bookmarkedRoutes: List<RouteHistoryEntry> = emptyList(),
    /** Favorite places (the 場所 tab of the ブックマーク sheet), newest first. */
    val favorites: List<FavoritePlace> = emptyList(),
    /** Every live search-history entry (the 場所 tab of the 履歴 sheet); [history] is the short list for the search bar. */
    val searchHistory: List<SearchHistoryEntry> = emptyList(),
) {
    val pinnedPlaces: List<LabeledPlace> get() = myPlaces.filter { it.pinned }
}

/** One-shot instructions for the map camera after a fresh search or selection (never on restore). */
sealed interface CameraCommand {
    data class MoveTo(val target: LatLng, val zoom: Float) : CameraCommand
    data class Fit(val points: List<LatLng>) : CameraCommand

    companion object {
        fun around(center: LatLng, radiusMeters: Double): Fit {
            val b = GeoBounds.around(center, radiusMeters * 1.15)
            return Fit(listOf(b.southWest, b.northEast))
        }
    }
}

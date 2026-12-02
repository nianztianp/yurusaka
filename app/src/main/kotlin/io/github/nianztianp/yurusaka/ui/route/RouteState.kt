package io.github.nianztianp.yurusaka.ui.route

import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.route.PatternKeys
import io.github.nianztianp.yurusaka.core.route.along.ViaStop
import io.github.nianztianp.yurusaka.core.route.walk.ManualVia

/** Why a route search failed; every one of them offers the Google マップ handoff. */
sealed interface RouteError {
    /** The user's own Google key is not set (first-run setup or 設定 → APIキー). */
    data object GoogleKeyMissing : RouteError
    data object NoLocation : RouteError
    data object Network : RouteError
    data class Api(val httpCode: Int, val detail: String?) : RouteError
}

enum class RouteStatus { IDLE, LOADING, LOADED, FAILED }

/** In-memory route state of one tab. Never persisted: Google Maps Platform terms forbid caching route results. */
data class TabRouteState(
    val request: RouteRequest,
    /** Trip whose results are held; a request for another trip triggers a search. */
    val loadedTripKey: String? = null,
    /** Trip of the latest search *attempt*, so a failed search isn't retried (and billed) by every time edit. */
    val attemptedTripKey: String? = null,
    val status: RouteStatus = RouteStatus.IDLE,
    val error: RouteError? = null,
    /** Google walking routes, the one to show first at index 0 (flattest sensible one, `WalkPlanner`). */
    val walkOptions: List<Route> = emptyList(),
    /** Candidates [WalkChoice.order] left out (slower and no better); 「ほかに N ルート」 moves them into [walkOptions]. */
    val walkHidden: List<Route> = emptyList(),
    /** Red-free walks more than +12 (up to +30) min slower than the quickest, quickest first; 「急坂なしなら +N分」 adds one. */
    val walkFar: List<Route> = emptyList(),
    /** The walking route the user picked among [walkOptions]. */
    val walkIndex: Int = 0,
    /** The 坂の避け方 setting the walks were ordered with (the card says so when no route satisfies it). */
    val walkAvoid: WalkAvoid = WalkAvoid.DEFAULT,
    /** Coordinates the search used (my location resolved at search time). */
    val origin: LatLng? = null,
    val destination: LatLng? = null,
    val searchedAtMs: Long = 0,
    /** The walk through [viaStops] (「経由する」); null without stops. Replaces [baseWalk] as the 徒歩 option. */
    val viaWalk: Route? = null,
    /** 「経由する」 stops, ordered along [baseWalk]. In memory only: not in the request, history or bookmarks. */
    val viaStops: List<ViaStop> = emptyList(),
    /** A walk through the stops is being computed. */
    val viaLoading: Boolean = false,
    /** The last add / remove failed; [walk] is the route before it. */
    val viaFailed: Boolean = false,
    /** 「ここを経由」 (long-press pin card): the walk through one manual point, shown as its own chip. Memory only. */
    val manualVia: ManualVia? = null,
    /** The [manualVia] chip is the selected one (the walk shown is its route). */
    val manualSelected: Boolean = false,
    /** A manual via route is being computed (the chip, if any, still shows the previous one). */
    val manualLoading: Boolean = false,
    /** The last 「ここを経由」 failed; the previous manual chip (if any) is kept. */
    val manualFailed: Boolean = false,
) {
    /** The walking route the user picked, without stops: the stops are ordered along it. */
    val baseWalk: Route? get() = walkOptions.getOrNull(walkIndex) ?: walkOptions.firstOrNull()

    /** The walking route shown as the 徒歩 option: the manual via route when its chip is selected, else through the stops when there are any. */
    val walk: Route? get() = if (manualSelected) manualVia?.route ?: viaWalk ?: baseWalk else viaWalk ?: baseWalk

    /** The 経由する stops of the walk shown (the manual via route keeps its own copy). */
    val shownStops: List<ViaStop> get() = if (manualSelected && manualVia != null) manualVia.stops else viaStops

    /** The walks to draw: the options plus the manual via route (last), and which one is shown. */
    val mapWalks: List<Route> get() = walkOptions + listOfNotNull(manualVia?.route)
    val mapWalkIndex: Int get() = if (manualSelected && manualVia != null) walkOptions.size else walkIndex

    val selectedKey: String? get() = request.chosenPatternKey
    val loading: Boolean get() = status == RouteStatus.LOADING

    /** The route of the chosen row (the walk), if it is in the results. */
    fun selectedRoute(): Route? = if (selectedKey == PatternKeys.WALK) walk else null
}

/** User-visible route settings (DataStore) as one value. */
data class RouteSettings(
    val hillDetour: io.github.nianztianp.yurusaka.core.route.walk.HillDetourSettings = io.github.nianztianp.yurusaka.core.route.walk.HillDetourSettings(),
    val brisk: io.github.nianztianp.yurusaka.core.route.walk.BriskSettings = io.github.nianztianp.yurusaka.core.route.walk.BriskSettings(),
    /** Walks longer than this many minutes get the 「電車・バスで行く」 card. */
    val transitSuggestMin: Int = io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest.DEFAULT_MIN,
)

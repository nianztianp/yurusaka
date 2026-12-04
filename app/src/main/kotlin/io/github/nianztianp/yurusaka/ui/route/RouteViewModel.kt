package io.github.nianztianp.yurusaka.ui.route

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.model.toRef
import io.github.nianztianp.yurusaka.core.model.isWalk
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.model.WalkStop
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.core.route.along.RouteSlicer
import io.github.nianztianp.yurusaka.core.route.along.StopOrdering
import io.github.nianztianp.yurusaka.core.route.along.ViaStop
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskResult
import io.github.nianztianp.yurusaka.core.route.walk.BriskUi
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.core.route.walk.steepMeters
import io.github.nianztianp.yurusaka.core.route.walk.WalkEta
import io.github.nianztianp.yurusaka.core.route.walk.FollowProgress
import io.github.nianztianp.yurusaka.core.route.walk.Heading
import io.github.nianztianp.yurusaka.core.route.walk.FollowState
import io.github.nianztianp.yurusaka.data.google.PlacesRepository
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import io.github.nianztianp.yurusaka.service.BriskNotice
import io.github.nianztianp.yurusaka.service.BriskRunner
import javax.inject.Inject

/** Follow mode (design §5 R1, §7.2): the walking route being followed and the live progress on it. */
data class FollowUi(
    val tabId: String,
    val route: Route,
    /** Null until the first location fix arrives. */
    val progress: FollowState? = null,
    val noPermission: Boolean = false,
    /** The raw GPS fix (the progress position is snapped onto the route line). */
    val position: LatLng? = null,
    /** Direction of travel in degrees clockwise from north; null until the user has moved. */
    val bearing: Float? = null,
    /** Identifies this follow (and each [RouteViewModel.restartFollow]); the 「ルート沿いで探す」 results belong to it. Negative. */
    val session: Long = 0,
    /** The 経由 stop the user reached last: the banner says 「…に着きました」 for a moment. */
    val reachedStop: WalkStop? = null,
    /** 経由する is re-routing from here, or the last try failed. */
    val rerouting: Boolean = false,
    val rerouteFailed: Boolean = false,
)

/**
 * UI-facing side of routing: the per-tab states from [RouteController], the settings, place search for the
 * start/goal picker and follow mode.
 *
 * Follow mode is offered for walking routes (Google, or the optional OpenStreetMap candidate).
 */
@HiltViewModel
class RouteViewModel @Inject constructor(
    private val controller: RouteController,
    private val along: AlongRouteController,
    private val places: PlacesRepository,
    private val location: LocationProvider,
    private val runner: BriskRunner,
) : ViewModel() {

    val states: StateFlow<Map<String, TabRouteState>> = controller.states
    val settings: StateFlow<RouteSettings> = controller.settings

    val alongStates: StateFlow<Map<String, AlongRouteState>> = along.states
    val alongLastKeywords: StateFlow<List<String>> = along.lastKeywords

    private val _follow = MutableStateFlow<FollowUi?>(null)
    val follow: StateFlow<FollowUi?> = _follow
    private var followJob: Job? = null
    private var followSessions = 0L

    fun research(tabId: String) = controller.research(tabId)

    fun alongSearch(tabId: String, routeKey: Long, route: Route, keywords: List<String>, level: DetourLevel) =
        along.search(tabId, routeKey, route, keywords, level)

    fun alongSetLevel(tabId: String, level: DetourLevel) = along.setLevel(tabId, level)

    fun alongClear(tabId: String) = along.clear(tabId)

    fun alongRetain(activeTabId: String, routeKey: Long?) = along.retain(activeTabId, routeKey)

    /** 「経由する」 / ✕: Google walking only, memory only (see [RouteController.addStop]). */
    fun addViaStop(tabId: String, place: Place) = controller.addStop(tabId, ViaStop.of(place))

    /** 経由地を指定: a place the owner picked (自宅, マイプレイス, an address), by coordinates; same path as [addViaStop]. */
    fun addViaStopAt(tabId: String, stop: ViaStop) = controller.addStop(tabId, stop)

    fun removeViaStop(tabId: String, stopId: String) = controller.removeStop(tabId, stopId)

    fun selectWalk(tabId: String, index: Int) = controller.selectWalk(tabId, index)

    /** 「ここを経由」 / ✕ / the chip: the shown walk through a long-pressed point (memory only, see [RouteController.addManualVia]). */
    fun addManualVia(tabId: String, point: LatLng) = controller.addManualVia(tabId, point)
    fun removeManualVia(tabId: String) = controller.removeManualVia(tabId)
    fun selectManualVia(tabId: String) = controller.selectManual(tabId)
    fun showHiddenWalks(tabId: String) = controller.showHiddenWalks(tabId)
    fun showFarWalk(tabId: String) = controller.showFarWalk(tabId)

    fun setTransitSuggestMin(minutes: Int) = controller.setTransitSuggestMin(minutes)

    /** Autocomplete for the start/goal picker; empty on failure (the picker shows nothing rather than an error). */
    suspend fun suggestPlaces(query: String, near: LatLng?): List<PlaceSuggestion> = try {
        places.suggest(query, near, location.lastKnownLocation())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** A picked suggestion as a route end: one details lookup gives its coordinates. Null when the lookup fails. */
    suspend fun resolvePlace(placeId: String): PlaceRef? = try {
        places.details(placeId).toRef()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun currentLocation(): LatLng? = location.currentLocation()

    // ---- 「この坂を迂回」 (docs/HILLS.md "0.4.3") ------------------------------------------------------------------

    private val _detour = MutableStateFlow<DetourUi?>(null)

    /** The open 「この坂を迂回」 card, or null. */
    val detour: StateFlow<DetourUi?> = _detour
    private var detourJob: Job? = null

    /**
     * A tap on a red stretch ([span]) of the shown walking line: opens the card and searches for a way around it. In follow
     * mode the stretch belongs to the followed route and the search starts from the live position; a stretch already
     * walked is ignored. Never applies anything by itself ([applyDetour]).
     */
    fun openDetour(tabId: String, span: SlopeSpan) {
        val f = _follow.value
        val spec: DetourSpec
        val route: Route
        val searchedAt: Long
        if (f != null) {
            val p = f.progress ?: return
            val walk = f.route.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
            if (span.toM <= p.alongM) return
            route = f.route
            searchedAt = 0
            val seconds = WalkEta.remainingSeconds(p.remainingM, p.totalM, f.route.durationMin, f.route.durationSec, walk.slope)
            val otherRed = HillDetour.redSpans(walk.slope).filter { it !== span && it.toM > p.alongM }.sumOf { it.lengthM }
            spec = DetourSpec(
                from = f.position ?: p.snapped, to = walk.to.coord,
                departAt = java.time.ZonedDateTime.now(io.github.nianztianp.yurusaka.core.route.RouteClock.JST),
                baseLine = walk.polyline, span = span, baseMin = (seconds + 59) / 60, baseOtherRedM = otherRed,
                known = emptyList(), stops = p.pendingStops.map { ViaStop.of(it) },
                orderLine = RouteSlicer.remaining(walk.polyline, p.snapped, p.segment),
            )
        } else {
            val s = controller.states.value[tabId] ?: return
            val walk = s.walk ?: return
            val leg = walk.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
            val from = s.origin ?: return
            val to = s.destination ?: return
            route = walk
            searchedAt = s.searchedAtMs
            val others = (s.walkOptions + s.walkHidden + s.walkFar + listOfNotNull(s.manualVia?.route)).filter { it !== walk }
            spec = DetourSpec(
                from = from, to = to, departAt = walk.departAt,
                baseLine = leg.polyline, span = span, baseMin = walk.durationMin,
                baseOtherRedM = (leg.steepMeters() - span.lengthM).coerceAtLeast(0.0),
                // Known walks do not pass the stops: only usable without any.
                known = if (s.shownStops.isEmpty()) others else emptyList(),
                stops = s.shownStops, orderLine = leg.polyline,
            )
        }
        detourJob?.cancel()
        val climbMin = HillDetour.climbMinutes(span)
        _detour.value = DetourUi(tabId, f != null, route, span, climbMin, DetourPhase.Searching, searchedAt)
        detourJob = viewModelScope.launch {
            val choice = controller.findDetour(spec)
            val limits = controller.settings.value.hillDetour
            val phase = if (choice == null) DetourPhase.None
            else DetourPhase.Found(choice, HillDetour.recommend(choice.extraMin, climbMin, limits))
            _detour.value = _detour.value?.takeIf { it.route === route && it.span === span }?.copy(phase = phase)
        }
    }

    /** A tap on the red 「▲ …先から急な上り坂」 line of the follow banner: the red stretch being walked or next ahead. */
    fun openDetourFromBanner() {
        val f = _follow.value ?: return
        val p = f.progress ?: return
        val span = HillDetour.nextRed(f.route.legs.filterIsInstance<Leg.Walk>().firstOrNull()?.slope, p.alongM.toDouble()) ?: return
        openDetour(f.tabId, span)
    }

    fun dismissDetour() {
        detourJob?.cancel()
        detourJob = null
        _detour.value = null
    }

    /** 迂回する: shows the found walk as the selected one (preview) or follows it from here (follow mode, the camera stays). */
    fun applyDetour() {
        val d = _detour.value ?: return
        val found = d.phase as? DetourPhase.Found ?: return
        if (d.follow) {
            if (_follow.value != null) restartFollow(found.choice.candidate.route)
        } else {
            controller.applyDetour(d.tabId, found.choice, d.searchedAtMs)
        }
        dismissDetour()
    }

    // ---- follow mode ----------------------------------------------------------------------------------------

    fun startFollow(tabId: String, route: Route) {
        discardBrisk()
        beginFollow(tabId, route, null, null)
    }

    /**
     * Follows [route] (a new walk from here, see [followVia]) without leaving follow mode: the banner keeps its position
     * and bearing and shows the first progress at once. The camera is not touched (it never moves on its own).
     */
    fun restartFollow(route: Route) {
        val f = _follow.value ?: return
        beginFollow(f.tabId, route, f.position, f.bearing, restart = true)
    }

    private fun beginFollow(tabId: String, route: Route, position: LatLng?, startBearing: Float?, restart: Boolean = false) {
        if (!route.provider.isWalk) return
        val walk = route.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
        followJob?.cancel()
        val progress = FollowProgress(walk.polyline, walk.steps, walk.stops)
        // 経由する / 迂回 keep the 快走 timer; タイム挑戦 continues on the new route (BriskSession.reroute).
        if (restart) runner.reroute(route)
        val granted = location.hasPermission()
        _follow.value = FollowUi(
            tabId, route, progress = position?.let(progress::update), noPermission = !granted,
            position = position, bearing = startBearing, session = -(++followSessions),
        )
        if (!granted) return
        followJob = viewModelScope.launch {
            var anchor: LatLng? = position
            var bearing: Float? = startBearing
            location.updates().collect { pos ->
                val next = Heading.next(anchor, pos, bearing)
                val a = anchor
                if (a == null || a.distanceTo(pos) >= Heading.MIN_MOVE_M) anchor = pos
                bearing = next
                // A running 快走 gets its fixes in BriskRunner (also with the screen off); this is the banner only.
                val s = progress.update(pos)
                _follow.value = _follow.value?.copy(
                    progress = s ?: _follow.value?.progress, position = pos, bearing = bearing,
                    reachedStop = s?.reachedStop ?: _follow.value?.reachedStop,
                )
            }
        }
    }

    // ---- 「ルート沿いで探す」 and 経由する in follow mode (docs/ROUTE_SEARCH.md §3.2) ------------------------------

    /**
     * Searches along the part of the route still ahead (snapped position to the end), starting from the live fix; the
     * detour is measured against the remaining direct walk. Needs a fix. Results belong to the current follow session.
     */
    fun alongSearchFollow(keywords: List<String>, level: DetourLevel) {
        val f = _follow.value ?: return
        val p = f.progress ?: return
        val walk = f.route.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
        val remaining = RouteSlicer.remaining(walk.polyline, p.snapped, p.segment)
        val seconds = WalkEta.remainingSeconds(p.remainingM, p.totalM, f.route.durationMin, f.route.durationSec, walk.slope)
        along.searchRemaining(f.tabId, f.session, remaining, f.position ?: p.snapped, seconds.toLong(), keywords, level)
    }

    /**
     * 経由する while following: walks from the current location through [place] (and the stops still ahead) to the
     * destination, then [restartFollow]s on that route. On failure the old route keeps being followed and
     * [FollowUi.rerouteFailed] is set.
     */
    fun followVia(place: Place) = followViaStop(ViaStop.of(place))

    /** [followVia] for a stop that is not a [Place] (picked in 経由地を指定). */
    fun followViaStop(stop: ViaStop) {
        val f = _follow.value ?: return
        if (f.rerouting) return
        val p = f.progress ?: return
        val walk = f.route.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
        _follow.value = f.copy(rerouting = true, rerouteFailed = false)
        viewModelScope.launch {
            val remaining = RouteSlicer.remaining(walk.polyline, p.snapped, p.segment)
            val stops = StopOrdering.withStop(p.pendingStops.map { ViaStop.of(it) }, stop)
            val route = controller.walkFrom(f.position ?: p.snapped, stops, walk.to.coord, remaining)
            val now = _follow.value
            if (now == null || now.session != f.session) return@launch // follow ended or restarted meanwhile
            if (route != null) restartFollow(route) else _follow.value = now.copy(rerouting = false, rerouteFailed = true)
        }
    }

    // ---- 快走 (docs/BRISK_WALK.md) ----------------------------------------------------------------------------
    // The walk itself lives in the app-scoped BriskRunner (pocket mode, issue #7); this delegates and keeps follow mode in step.

    /** The running 快走 as the banner shows it (one snapshot per second), or null. Memory only. */
    val brisk: StateFlow<BriskUi?> = runner.brisk

    /** The result card after arrival or 終了, until dismissed. */
    val briskResult: StateFlow<BriskResult?> = runner.result

    /** A hint to show once (the walk could not go to the background). */
    val briskNotice: StateFlow<BriskNotice?> = runner.notice

    init {
        // The activity was recreated while a walk went on in the background: show it again.
        runner.running.value?.let { run -> if (_follow.value == null) beginFollow(run.tabId, run.route, null, null) }
        // 終了 in the notification ended the walk: follow mode ends with it.
        viewModelScope.launch { runner.stopRequests.collect { if (_follow.value != null) stopFollow() } }
    }

    /**
     * 「🏃 快走」: starts follow mode on [route] and the exercise timer together. [mode] becomes the preselected one next time.
     * The timer uses the elapsed-realtime clock; the settings are read once, so changing them mid-walk changes nothing.
     */
    fun startBrisk(tabId: String, route: Route, mode: BriskMode) {
        if (!route.provider.isWalk) return
        if (route.legs.none { it is Leg.Walk }) return
        controller.setBriskMode(mode)
        val settings = controller.settings.value.brisk.copy(mode = mode)
        startFollow(tabId, route)
        // For the history: the names of the route ends. 現在地 and pins have no name here; their coordinates (the route line's ends)
        // are named from my places / favourites / history when the record is saved. A Google place is kept as `gp:<place id>`.
        val request = controller.states.value[tabId]?.request
        fun named(e: RouteEndpoint?) = (e as? RouteEndpoint.AtPlace)?.ref?.takeIf { it.placeId != null }?.let { io.github.nianztianp.yurusaka.core.places.PlaceStorage.placeKey(it) }
        runner.start(tabId, route, settings, named(request?.from), named(request?.to))
    }

    /** 一時停止 / 再開 from the banner (the notification has the same actions). */
    fun toggleBriskPause() = runner.togglePause()

    fun dismissBriskResult() = runner.dismissResult()

    fun dismissBriskNotice() = runner.dismissNotice()

    private fun discardBrisk() = runner.discard()

    fun stopFollow() {
        // 終了 within 100 m of the goal counts as arrival (ArrivalTracker.onStop, in BriskRunner).
        runner.stop()
        if (_detour.value?.follow == true) dismissDetour()
        followJob?.cancel()
        followJob = null
        _follow.value = null
    }

    override fun onCleared() {
        followJob?.cancel()
        // Without the foreground service the walk cannot go on without its screen: end it (saved, like 終了).
        if (!runner.isForeground) runner.stop()
    }

}

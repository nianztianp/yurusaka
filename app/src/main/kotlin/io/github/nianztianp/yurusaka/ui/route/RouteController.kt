package io.github.nianztianp.yurusaka.ui.route

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.route.RouteAction
import io.github.nianztianp.yurusaka.core.route.RouteActions
import io.github.nianztianp.yurusaka.core.route.RouteRequestHandler
import io.github.nianztianp.yurusaka.core.route.TripKey
import io.github.nianztianp.yurusaka.core.route.along.StopOrdering
import io.github.nianztianp.yurusaka.core.route.along.ViaStop
import io.github.nianztianp.yurusaka.core.route.walk.DetourCandidate
import io.github.nianztianp.yurusaka.core.route.walk.DetourChoice
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.core.route.walk.HillDetourSettings
import io.github.nianztianp.yurusaka.core.route.walk.ManualVia
import io.github.nianztianp.yurusaka.core.route.walk.ManualViaOrder
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry
import io.github.nianztianp.yurusaka.core.route.walk.ElevationSource
import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid
import io.github.nianztianp.yurusaka.core.route.walk.WalkChoice
import io.github.nianztianp.yurusaka.core.route.walk.WalkPlanner
import io.github.nianztianp.yurusaka.core.route.walk.walkCandidate
import io.github.nianztianp.yurusaka.data.google.GoogleApiException
import io.github.nianztianp.yurusaka.data.google.RoutesApi
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import io.github.nianztianp.yurusaka.data.valhalla.ValhallaApi
import io.github.nianztianp.yurusaka.data.valhalla.ValhallaCosting
import io.github.nianztianp.yurusaka.data.valhalla.ValhallaPedestrianOptions
import io.github.nianztianp.yurusaka.di.ApplicationScope
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the route state of every tab and decides when the APIs are called (design §7.1, §7.5, §7.10, §7.2).
 *
 *  - A search happens only when the trip (start/goal) is new, on 「再検索」, or when a restored tab is opened without
 *    results ([onRouteTabOpened]).
 *  - One search = one Google Routes walking request (+ up to four more for flatter detours when that walk climbs a
 *    hill, and the optional Valhalla candidate; `docs/HILLS.md`). Trains and buses are handed off to other apps.
 *  - Results live in memory only (Google Maps Platform terms: no caching of route results).
 */
@Singleton
class RouteController @Inject constructor(
    private val routesApi: RoutesApi,
    private val valhalla: ValhallaApi,
    private val elevation: ElevationSource,
    private val location: LocationProvider,
    private val keys: ApiKeyProvider,
    private val prefs: RouteSettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
    /** Fills in a stored Google place (only its id is saved) before it is routed to. */
    private val places: io.github.nianztianp.yurusaka.core.places.PlaceHydrator = io.github.nianztianp.yurusaka.core.places.PlaceHydrator.NONE,
) : RouteRequestHandler {

    private val _states = MutableStateFlow<Map<String, TabRouteState>>(emptyMap())
    val states: StateFlow<Map<String, TabRouteState>> = _states

    private val jobs = HashMap<String, Job>()
    private val viaJobs = HashMap<String, Job>()
    private val manualJobs = HashMap<String, Job>()

    val settings: StateFlow<RouteSettings> = combine(
        prefs.detourLimitMin, prefs.longClimbMin, prefs.brisk, prefs.transitSuggestMin,
    ) { limit, long, brisk, transit -> RouteSettings(HillDetourSettings(limit, long), brisk, transit) }
        .stateIn(scope, SharingStarted.Eagerly, RouteSettings())

    // ---- RouteRequestHandler ----------------------------------------------------------------------------

    override fun onRouteRequested(tabId: String, request: RouteRequest) {
        val previous = _states.value[tabId]
        _states.update { it + (tabId to (previous?.copy(request = request) ?: TabRouteState(request))) }
        when (RouteActions.decide(request, previous?.attemptedTripKey, force = false)) {
            RouteAction.SEARCH -> search(tabId)
            RouteAction.RECALCULATE, RouteAction.WAIT -> Unit
        }
    }

    /** A restored (or switched-to) tab: query only if nothing is held for it yet (saves billed requests). */
    override fun onRouteTabOpened(tabId: String, request: RouteRequest) {
        val state = _states.value[tabId]
        if (state == null) {
            _states.update { it + (tabId to TabRouteState(request)) }
            search(tabId)
        } else if (state.request != request) {
            onRouteRequested(tabId, request)
        }
    }

    override fun onRouteCleared(tabId: String) {
        jobs.remove(tabId)?.cancel()
        viaJobs.remove(tabId)?.cancel()
        manualJobs.remove(tabId)?.cancel()
        _states.update { it - tabId }
    }

    override fun onTabClosed(tabId: String) = onRouteCleared(tabId)

    // ---- actions ------------------------------------------------------------------------------------------------

    /** 「再検索」: the same trip again. */
    fun research(tabId: String) = search(tabId)

    /**
     * 「経由する」: walks tab [tabId]'s route through [stop] too. One Google Routes request with all
     * stops ordered along the base route; the walking row stays as it is until the new route arrives, and on failure
     * the old route is kept and [TabRouteState.viaFailed] is set. Ignored while another change is computing.
     */
    fun addStop(tabId: String, stop: ViaStop) {
        val state = _states.value[tabId] ?: return
        if (state.shownStops.any { it.id == stop.id }) return
        reroute(tabId, state.shownStops + stop)
    }

    /** ✕ on a stop row: walks the route again through the remaining stops (the base route again when none are left). */
    fun removeStop(tabId: String, stopId: String) {
        val state = _states.value[tabId] ?: return
        if (state.shownStops.none { it.id == stopId }) return
        reroute(tabId, state.shownStops.filterNot { it.id == stopId })
    }

    private fun reroute(tabId: String, wanted: List<ViaStop>) {
        val state = _states.value[tabId] ?: return
        val base = state.baseWalk ?: return
        val from = state.origin ?: return
        val to = state.destination ?: return
        if (state.viaLoading) return
        // The manual via chip is the shown walk: the stops change on it (it keeps its via point), the other walks stay as they are.
        if (state.manualSelected && state.manualVia != null) {
            computeManual(tabId, state.manualVia.point, wanted, viaBusy = true)
            return
        }
        val stops = StopOrdering.byAlong(wanted, RouteGeometry(base.allPoints()))
        if (stops.isEmpty()) { // nothing to route through: the base route is the answer, no request
            _states.update { m -> m[tabId]?.let { m + (tabId to it.copy(viaWalk = null, viaStops = emptyList(), viaFailed = false)) } ?: m }
            return
        }
        val searchedAt = state.searchedAtMs
        _states.update { m -> m[tabId]?.let { m + (tabId to it.copy(viaLoading = true, viaFailed = false)) } ?: m }
        viaJobs[tabId] = scope.launch {
            try {
                val departAt = base.departAt
                val route = routesApi.walkVia(from, stops.map { Stop(it.name, coord = it.coord) }, to, departAt)
                _states.update { m ->
                    m[tabId]?.takeIf { it.searchedAtMs == searchedAt && it.baseWalk === base }?.let { cur ->
                        m + (tabId to if (route != null) cur.copy(viaWalk = route, viaStops = stops, viaLoading = false, viaFailed = false)
                        else cur.copy(viaLoading = false, viaFailed = true))
                    } ?: m
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _states.update { m -> m[tabId]?.takeIf { it.searchedAtMs == searchedAt }?.let { m + (tabId to it.copy(viaLoading = false, viaFailed = true)) } ?: m }
            }
        }
    }

    /**
     * 経由する during follow: the walking route from the live position [from] through [stops] to [to]. [remaining] is
     * the part of the followed route still ahead; the stops are ordered along it. One Google Routes request, no tab
     * state is touched (the tab keeps its own preview walk). Null when Google finds no route or the call fails.
     */
    suspend fun walkFrom(from: LatLng, stops: List<ViaStop>, to: LatLng, remaining: List<LatLng>): Route? {
        val ordered = StopOrdering.byAlong(stops, RouteGeometry(remaining))
        return try {
            routesApi.walkVia(from, ordered.map { Stop(it.name, coord = it.coord) }, to, java.time.ZonedDateTime.now(JST))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // ---- 「この坂を迂回」 (docs/HILLS.md "0.4.3") ---------------------------------------------------------------

    /**
     * The quickest walk that goes around [DetourSpec.span], or null (nothing found, or [DETOUR_TIMEOUT_MS] ran out before
     * anything fitted). Already known walks are checked first (no request); otherwise up to four Routes requests with a
     * via point 250 / 500 m to either side of the stretch (like round 2 of `WalkPlanner`), through the stops, each profiled
     * with the DEM. What arrived before the timeout is used. Never applies anything.
     */
    suspend fun findDetour(spec: DetourSpec): DetourChoice? {
        val planner = WalkPlanner(elevation) { null }
        val known = spec.known.map { DetourCandidate(it, known = true) }
        HillDetour.choose(spec.baseMin, spec.baseLine, spec.span, spec.baseOtherRedM, known)?.let { return it }
        val vias = WalkChoice.detourViasAround(spec.baseLine, spec.span, HillDetour.VIA_OFFSETS_M)
        if (vias.isEmpty() || keys.current.googleMaps.isBlank()) return null
        val arrived = java.util.concurrent.CopyOnWriteArrayList<DetourCandidate>()
        withTimeoutOrNull(DETOUR_TIMEOUT_MS) {
            coroutineScope {
                vias.forEach { via ->
                    launch {
                        try {
                            val points = ManualViaOrder.waypoints(spec.stops, via, RouteGeometry(spec.orderLine))
                            val found = routesApi.walkThrough(spec.from, spec.to, spec.departAt, points) ?: return@launch
                            arrived += DetourCandidate(planner.withSlope(found), via)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // one failed request just leaves that via out
                        }
                    }
                }
            }
        }
        return HillDetour.choose(spec.baseMin, spec.baseLine, spec.span, spec.baseOtherRedM, arrived.toList())
    }

    /**
     * 迂回する in the route preview: the chosen walk becomes the selected walk of tab [tabId]. A known walk is selected
     * like its chip (added from the hidden / far lists when needed); a new one is the 「経由」 chip (it keeps the stops).
     * Ignored when the tab's search changed meanwhile. Memory only.
     */
    fun applyDetour(tabId: String, choice: DetourChoice, searchedAtMs: Long) {
        _states.update { m ->
            val s = m[tabId]?.takeIf { it.searchedAtMs == searchedAtMs } ?: return@update m
            val route = choice.candidate.route
            val via = choice.candidate.via
            if (!choice.candidate.known && via != null) {
                m + (tabId to s.copy(
                    manualVia = ManualVia(via, route, s.shownStops), manualSelected = true,
                    manualLoading = false, manualFailed = false, viaLoading = false,
                ))
            } else {
                val at = s.walkOptions.indexOfFirst { it === route }
                when {
                    at >= 0 -> m + (tabId to s.copy(walkIndex = at, manualSelected = false, viaWalk = null, viaStops = emptyList(), viaLoading = false, viaFailed = false))
                    s.manualVia?.route === route -> m + (tabId to s.copy(manualSelected = true))
                    else -> m + (tabId to s.copy(
                        walkOptions = s.walkOptions + route, walkHidden = s.walkHidden - route, walkFar = s.walkFar - route,
                        walkIndex = s.walkOptions.size, manualSelected = false,
                        viaWalk = null, viaStops = emptyList(), viaLoading = false, viaFailed = false,
                    ))
                }
            }
        }
    }

    /** Shows walking route [index] of tab [tabId] (from the 徒歩 row's choices or a tap on its line on the map). */
    fun selectWalk(tabId: String, index: Int) {
        _states.update { m ->
            val s = m[tabId] ?: return@update m
            // Another route drops the stops (they were ordered along the old one).
            if (index !in s.walkOptions.indices) m
            else if (index == s.walkIndex) { // the same chip: only leaves the manual via chip, if that was selected
                if (s.manualSelected) m + (tabId to s.copy(manualSelected = false)) else m
            } else m + (tabId to s.copy(walkIndex = index, manualSelected = false, viaWalk = null, viaStops = emptyList(), viaLoading = false, viaFailed = false))
        }
    }

    /** 「ほかに N ルート」: adds the hidden walks to the options (in memory; the shown walk stays). */
    fun showHiddenWalks(tabId: String) {
        _states.update { m ->
            val s = m[tabId] ?: return@update m
            if (s.walkHidden.isEmpty()) m
            else m + (tabId to s.copy(walkOptions = s.walkOptions + s.walkHidden, walkHidden = emptyList()))
        }
    }

    /** 「急坂なしなら +N分」: adds the quickest far walk ([WalkChoice.farPick]) as a chip and shows it (memory only). */
    fun showFarWalk(tabId: String) {
        _states.update { m ->
            val s = m[tabId] ?: return@update m
            val pick = WalkChoice.farPick(s.walkFar.map { it.walkCandidate() }, s.walkOptions.map { it.walkCandidate() }, s.walkAvoid)
                ?: return@update m
            val route = s.walkFar[pick]
            m + (tabId to s.copy(
                walkOptions = s.walkOptions + route, walkFar = s.walkFar - route, walkIndex = s.walkOptions.size, manualSelected = false,
                viaWalk = null, viaStops = emptyList(), viaLoading = false, viaFailed = false,
            ))
        }
    }

    /**
     * 「ここを経由」 on the long-press pin card: the shown walk of tab [tabId] again, passing [point] (a pass-through via,
     * `RoutesApi.walkThrough`), as one extra chip that gets selected. Taps replace the point; the 「経由する」 stops of the
     * shown walk are kept and the point is put among them in order along the base walk. One Routes request, memory only.
     */
    fun addManualVia(tabId: String, point: LatLng) {
        val state = _states.value[tabId] ?: return
        if (state.baseWalk == null) return
        computeManual(tabId, point, state.shownStops, viaBusy = false)
    }

    /** ✕ on the manual via chip: drops it (and its route); the walk shown becomes the chosen base walk again. */
    fun removeManualVia(tabId: String) {
        manualJobs.remove(tabId)?.cancel()
        _states.update { m ->
            m[tabId]?.let { m + (tabId to it.copy(manualVia = null, manualSelected = false, manualLoading = false, manualFailed = false, viaLoading = false)) } ?: m
        }
    }

    /** Taps the manual via chip: its route is shown again. */
    fun selectManual(tabId: String) {
        _states.update { m ->
            val s = m[tabId] ?: return@update m
            if (s.manualVia == null || s.manualSelected) m else m + (tabId to s.copy(manualSelected = true))
        }
    }

    /** The walk through [point] and [stops], ordered along the base walk; replaces the manual chip's route when it arrives. */
    private fun computeManual(tabId: String, point: LatLng, stops: List<ViaStop>, viaBusy: Boolean) {
        val state = _states.value[tabId] ?: return
        val base = state.baseWalk ?: return
        val from = state.origin ?: return
        val to = state.destination ?: return
        manualJobs.remove(tabId)?.cancel()
        val searchedAt = state.searchedAtMs
        _states.update { m ->
            m[tabId]?.let { m + (tabId to it.copy(manualLoading = true, manualFailed = false, viaLoading = viaBusy, viaFailed = false)) } ?: m
        }
        manualJobs[tabId] = scope.launch {
            try {
                val ordered = ManualViaOrder.waypoints(stops, point, RouteGeometry(base.allPoints()))
                val found = routesApi.walkThrough(from, to, base.departAt, ordered)
                val route = found?.let { WalkPlanner(elevation) { null }.withSlope(it) }
                _states.update { m ->
                    m[tabId]?.takeIf { it.searchedAtMs == searchedAt }?.let { cur ->
                        m + (tabId to if (route != null) cur.copy(
                            manualVia = ManualVia(point, route, ordered.mapNotNull { it.stop }), manualSelected = true,
                            manualLoading = false, manualFailed = false, viaLoading = false,
                        ) else cur.copy(manualLoading = false, manualFailed = true, viaLoading = false, viaFailed = viaBusy))
                    } ?: m
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _states.update { m ->
                    m[tabId]?.takeIf { it.searchedAtMs == searchedAt }?.let { m + (tabId to it.copy(manualLoading = false, manualFailed = true, viaLoading = false, viaFailed = viaBusy)) } ?: m
                }
            }
        }
    }

    /** The mode chosen when starting 快走: remembered as the preselected one next time. */
    fun setBriskMode(mode: io.github.nianztianp.yurusaka.core.route.walk.BriskMode) {
        scope.launch { prefs.setBriskMode(mode) }
    }

    /** 設定 → 電車・バスの提案: walks longer than this many minutes get the 「電車・バスで行く」 card. */
    fun setTransitSuggestMin(minutes: Int) {
        scope.launch { prefs.setTransitSuggestMin(minutes) }
    }

    // ---- search -------------------------------------------------------------------------------------------------

    private fun search(tabId: String) {
        jobs.remove(tabId)?.cancel()
        viaJobs.remove(tabId)?.cancel() // a new search drops the stops with the old walking route
        manualJobs.remove(tabId)?.cancel() // and the manual via
        val request = _states.value[tabId]?.request ?: return
        if (!request.isComplete) return
        _states.update { m -> m[tabId]?.let { m + (tabId to it.copy(status = RouteStatus.LOADING, error = null, viaLoading = false, viaFailed = false, manualLoading = false, attemptedTripKey = TripKey.of(request))) } ?: m }
        jobs[tabId] = scope.launch {
            try {
                val result = runSearch(request)
                _states.update { m -> if (m[tabId]?.request?.let { TripKey.of(it) } == TripKey.of(request)) m + (tabId to result(m.getValue(tabId))) else m }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val error = errorOf(e)
                _states.update { m -> m[tabId]?.let { m + (tabId to it.copy(status = RouteStatus.FAILED, error = error)) } ?: m }
            }
        }
    }

    /** Maps a failed search to the message shown to the user. */
    private fun errorOf(e: Throwable): RouteError = when (e) {
        is GoogleApiException -> RouteError.Api(e.code, e.message)
        is IOException -> RouteError.Network
        is SearchFailure -> e.error
        else -> RouteError.Api(0, e.message)
    }

    private class SearchFailure(val error: RouteError) : Exception()

    /** Does the I/O and returns a function applying the outcome to the (possibly changed) current state. */
    private suspend fun runSearch(request: RouteRequest): (TabRouteState) -> TabRouteState = coroutineScope {
        val tripKey = checkNotNull(TripKey.of(request))
        val now = System.currentTimeMillis()

        if (!keys.current.hasGoogle) throw SearchFailure(RouteError.GoogleKeyMissing)

        val from = resolve(request.from) ?: throw SearchFailure(RouteError.NoLocation)
        val to = resolve(request.to) ?: throw SearchFailure(RouteError.NoLocation)

        val avoid = prefs.walkAvoid.first()
        val walkPlan = walkRoutes(from, to, now, avoid, prefs.avoidStairs.first())
        val walks = walkPlan.routes

        return@coroutineScope { current ->
            current.copy(
                loadedTripKey = tripKey,
                status = RouteStatus.LOADED,
                error = null,
                walkOptions = walks,
                walkHidden = walkPlan.hidden,
                walkFar = walkPlan.far,
                walkIndex = 0,
                walkAvoid = avoid,
                viaWalk = null,
                viaStops = emptyList(),
                viaLoading = false,
                viaFailed = false,
                manualVia = null,
                manualSelected = false,
                manualLoading = false,
                manualFailed = false,
                origin = from,
                destination = to,
                searchedAtMs = now,
            )
        }
    }

    private suspend fun resolve(endpoint: RouteEndpoint?): LatLng? = when (endpoint) {
        null -> null
        RouteEndpoint.MyLocation -> location.currentLocation()
        is RouteEndpoint.AtPlace -> {
            val ref = endpoint.ref
            if (!io.github.nianztianp.yurusaka.core.places.PlaceStorage.isStub(ref)) ref.coord
            else places.fetch(setOf(ref.placeId!!))[ref.placeId]?.coord ?: throw SearchFailure(RouteError.Network)
        }
    }

    /**
     * Google walking routes for trips up to [MAX_WALK_SEARCH_M] (cost control: the Routes API is billed per request), with
     * their slope profiles and, around a hill, flatter detours; the one to show first comes first. No route (too far, or
     * a failure) is not fatal: the card then offers the train / bus handoff.
     */
    private suspend fun walkRoutes(from: LatLng, to: LatLng, nowMs: Long, avoid: WalkAvoid, avoidStairs: Boolean): WalkPlanner.Plan {
        if (!keys.current.hasGoogle || from.distanceTo(to) > MAX_WALK_SEARCH_M) return WalkPlanner.Plan(emptyList())
        val departAt = Instant.ofEpochMilli(nowMs).atZone(JST)
        return try {
            coroutineScope {
                // Valhalla (OpenStreetMap) runs alongside Google's request, only on short trips; any failure is just "no extra route".
                val extra = async { if (from.distanceTo(to) <= WalkChoice.DETOUR_MAX_TRIP_M) valhallaWalk(from, to, departAt, ValhallaCosting.pedestrian(avoid, avoidStairs)) else null }
                val routes = routesApi.walks(from, to, departAt)
                WalkPlanner(elevation) { vias -> routesApi.walks(from, to, departAt, vias).firstOrNull() }
                    .planWithHidden(routes, from.distanceTo(to), avoid, listOfNotNull(extra.await()))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WalkPlanner.Plan(emptyList()) // the walking row is optional: any failure (network, API, unexpected body) just leaves it out
        }
    }

    /** The Valhalla pedestrian route (`use_hills = 0`), or null on any failure or after [VALHALLA_TIMEOUT_MS]. */
    private suspend fun valhallaWalk(from: LatLng, to: LatLng, departAt: java.time.ZonedDateTime, pedestrian: ValhallaPedestrianOptions): Route? = try {
        withTimeoutOrNull(VALHALLA_TIMEOUT_MS) { valhalla.walk(from, to, departAt, pedestrian) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private val JST: ZoneId = ZoneId.of("Asia/Tokyo")

        /** Straight-line distance above which no walking option is requested. */
        const val MAX_WALK_SEARCH_M = 8_000.0

        /** The optional Valhalla candidate is given up after this long. */
        const val VALHALLA_TIMEOUT_MS = 4_000L
        /** 「この坂を迂回」 gives up after this long (what arrived before is still used). */
        const val DETOUR_TIMEOUT_MS = 6_000L
    }
}

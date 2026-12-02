package io.github.nianztianp.yurusaka.ui.route

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.along.AlongCandidate
import io.github.nianztianp.yurusaka.core.route.along.AlongCandidates
import io.github.nianztianp.yurusaka.core.route.along.AlongOffer
import io.github.nianztianp.yurusaka.core.route.along.AlongRanking
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.core.route.along.KeywordSet
import io.github.nianztianp.yurusaka.data.google.GoogleApiException
import io.github.nianztianp.yurusaka.data.google.PlacesRepository
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import io.github.nianztianp.yurusaka.di.ApplicationScope
import io.github.nianztianp.yurusaka.ui.search.SearchError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class AlongStatus { LOADING, LOADED, FAILED }


/**
 * 「ルート沿いで探す」 of one tab: the places found along its Google walking route. In memory only (Google Places
 * content is never stored). [candidates] hold every detour up to しっかり; [level] is a local filter over them.
 */
data class AlongRouteState(
    /** `TabRouteState.searchedAtMs` of the walking route searched along: the results belong to that route only. */
    val routeKey: Long,
    val keywords: List<String>,
    val level: DetourLevel,
    val status: AlongStatus,
    val candidates: List<AlongCandidate> = emptyList(),
    val error: SearchError? = null,
    val searchedAtMs: Long = 0,
    /** Follow mode: where the search started (the live fix); null for the preview. Drives the staleness chip. */
    val origin: LatLng? = null,
) {
    val loading: Boolean get() = status == AlongStatus.LOADING

    /** What the chosen level shows. */
    fun ranked(): List<AlongCandidate> = AlongRanking.rank(candidates, level)

    /** 「少し寄り道で探す？」 when the chosen level is empty but a wider one is not. */
    fun offer(): AlongOffer? = AlongRanking.offer(candidates, level)
}

/**
 * Runs 「ルート沿いで探す」 (docs/ROUTE_SEARCH.md): one Places request per keyword along the walking route.
 * Only the visible tab searches ([retain] cancels the others). The detour levels are local filters, so
 * changing the level or opening 「少し寄り道で探す？」 makes no request, and a keyword already fetched for the same route is
 * not requested again.
 */
@Singleton
class AlongRouteController @Inject constructor(
    private val places: PlacesRepository,
    private val keys: ApiKeyProvider,
    private val prefs: RouteSettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _states = MutableStateFlow<Map<String, AlongRouteState>>(emptyMap())
    val states: StateFlow<Map<String, AlongRouteState>> = _states

    /** The keywords of the last search, preselected in the panel. */
    val lastKeywords: StateFlow<List<String>> = prefs.alongLastKeywords.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val jobs = HashMap<String, Job>()

    /** Per tab: the candidates of each keyword fetched for one route, so re-adding a keyword costs no request. */
    private class KeywordCache(val routeKey: Long, val durationSec: Int?) {
        val byKeyword = ConcurrentHashMap<String, List<AlongCandidate>>()
    }

    private val caches = HashMap<String, KeywordCache>()

    /** One request per keyword in [keywords] that is not cached, along [route] (the tab's Google walking route). */
    fun search(tabId: String, routeKey: Long, route: Route, keywords: List<String>, level: DetourLevel) {
        val line = route.allPoints()
        val origin = route.legs.filterIsInstance<Leg.Walk>().firstOrNull()?.from?.coord
        val directSec = (route.durationSec ?: (route.durationMin * 60)).toLong()
        run(tabId, routeKey, line, origin, directSec, route.durationSec, keywords, level, followOrigin = null)
    }

    /**
     * Follow mode: along [remaining] (the route from the snapped position to the end, `RouteSlicer`), with the live fix
     * [here] as the origin and [directSec] the remaining direct walk. Always fresh: nothing is cached or reused, and
     * [sessionKey] (the follow session) takes the place of the route key.
     */
    fun searchRemaining(tabId: String, sessionKey: Long, remaining: List<LatLng>, here: LatLng, directSec: Long, keywords: List<String>, level: DetourLevel) =
        run(tabId, sessionKey, remaining, here, directSec, null, keywords, level, followOrigin = here)

    private fun run(
        tabId: String, routeKey: Long, line: List<LatLng>, origin: LatLng?, directSec: Long, durationSec: Int?,
        keywords: List<String>, level: DetourLevel, followOrigin: LatLng?,
    ) {
        val words = KeywordSet.normalize(keywords)
        jobs.remove(tabId)?.cancel()
        if (line.size < 2 || origin == null) return
        // Detours depend on the route's own time, which changes when a stop is added (経由する): fetch again then.
        val cache = if (followOrigin != null) KeywordCache(routeKey, null)
        else caches[tabId]?.takeIf { it.routeKey == routeKey && it.durationSec == durationSec } ?: KeywordCache(routeKey, durationSec).also { caches[tabId] = it }
        launch(tabId, AlongRouteState(routeKey, words, level, AlongStatus.LOADING, origin = followOrigin)) {
            coroutineScope {
                words.map { word ->
                    async {
                        cache.byKeyword[word] ?: AlongCandidates.build(word, places.alongRoute(word, line, origin), line, directSec)
                            .also { cache.byKeyword[word] = it }
                    }
                }.awaitAll()
            }.flatten()
        }
    }

    /** Starts [initial] as the tab's search: [fetch] fills it in (or fails it). The state with the same token is the only one it may change. */
    private fun launch(tabId: String, initial: AlongRouteState, fetch: suspend () -> List<AlongCandidate>) {
        jobs.remove(tabId)?.cancel()
        if (initial.keywords.isEmpty()) return
        val token = System.currentTimeMillis()
        val start = initial.copy(searchedAtMs = token)
        if (keys.current.googleMaps.isBlank()) {
            _states.update { it + (tabId to start.copy(status = AlongStatus.FAILED, error = SearchError.KeyMissing)) }
            return
        }
        _states.update { it + (tabId to start) }
        jobs[tabId] = scope.launch {
            try {
                val found = fetch()
                apply(tabId, token) { it.copy(status = AlongStatus.LOADED, candidates = found, error = null) }
                prefs.setAlongLastKeywords(initial.keywords)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                apply(tabId, token) { it.copy(status = AlongStatus.FAILED, candidates = emptyList(), error = errorOf(e)) }
            }
        }
    }

    private fun apply(tabId: String, token: Long, transform: (AlongRouteState) -> AlongRouteState) {
        _states.update { m -> m[tabId]?.takeIf { it.searchedAtMs == token }?.let { m + (tabId to transform(it)) } ?: m }
    }

    private fun errorOf(e: Throwable): SearchError = when (e) {
        is GoogleApiException -> SearchError.Api(e.code, e.status)
        is IOException -> SearchError.Network
        else -> SearchError.Api(0)
    }

    /** Switching level (or taking 「少し寄り道で探す？」) only changes the filter: no request. */
    fun setLevel(tabId: String, level: DetourLevel) {
        _states.update { m -> m[tabId]?.let { m + (tabId to it.copy(level = level)) } ?: m }
    }

    /** Drops the tab's results and any running search; the fetched keywords stay cached for the same route. */
    fun clear(tabId: String) {
        jobs.remove(tabId)?.cancel()
        _states.update { it - tabId }
    }

    /**
     * Keeps the results in step with what is on screen: the other tabs' running searches stop, and the visible tab's
     * results go when its walking route is not [routeKey] (a new search, or no route).
     */
    fun retain(activeTabId: String, routeKey: Long?) {
        _states.value.forEach { (id, s) -> if (id != activeTabId && s.loading) clear(id) }
        _states.value[activeTabId]?.let { if (routeKey == null || it.routeKey != routeKey) clear(activeTabId) }
        caches.keys.filter { id -> id == activeTabId && caches[id]?.routeKey != routeKey }.forEach { caches.remove(it) }
    }
}

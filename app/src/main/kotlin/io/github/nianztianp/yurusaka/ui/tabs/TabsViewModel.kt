package io.github.nianztianp.yurusaka.ui.tabs

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.MyPlaceLabels
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteRequests
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.core.model.toPlaceSummary
import io.github.nianztianp.yurusaka.core.model.toRef
import io.github.nianztianp.yurusaka.core.model.pinPlaceRef
import io.github.nianztianp.yurusaka.core.places.HomePicker
import io.github.nianztianp.yurusaka.core.route.RouteRequestHandler
import io.github.nianztianp.yurusaka.core.search.Anchor
import io.github.nianztianp.yurusaka.core.search.AnchorKind
import io.github.nianztianp.yurusaka.core.search.Anchors
import io.github.nianztianp.yurusaka.core.search.NearbyQueryParser
import io.github.nianztianp.yurusaka.core.search.NearbyRadius
import io.github.nianztianp.yurusaka.core.search.NearbyRanking
import io.github.nianztianp.yurusaka.core.search.ParsedQuery
import io.github.nianztianp.yurusaka.core.search.ResultItem
import io.github.nianztianp.yurusaka.core.tabs.CameraSpec
import io.github.nianztianp.yurusaka.core.tabs.ScrollPositions
import io.github.nianztianp.yurusaka.core.tabs.SearchMode
import io.github.nianztianp.yurusaka.core.tabs.SearchSpec
import io.github.nianztianp.yurusaka.core.tabs.Snapshots
import io.github.nianztianp.yurusaka.core.tabs.TabState
import io.github.nianztianp.yurusaka.core.tabs.TabTitle
import io.github.nianztianp.yurusaka.core.tabs.TabsModel
import io.github.nianztianp.yurusaka.data.google.GoogleApiException
import io.github.nianztianp.yurusaka.data.google.PlacesRepository
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.TabRepository
import io.github.nianztianp.yurusaka.data.local.UserDataRepository
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import io.github.nianztianp.yurusaka.ui.map.MapRequest
import io.github.nianztianp.yurusaka.ui.map.MapRequests
import io.github.nianztianp.yurusaka.ui.search.SearchError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

/**
 * All map / search state, per tab (design §7.5).
 *
 * The persisted part of a tab is a [TabState] kept in a [TabsModel]; it is written to Room (debounced) and
 * read back on start, so tabs survive process death. Everything that must not be persisted (live results,
 * suggestions, loading flags, place details) is a [TabRuntime] in memory, one per tab id.
 *
 * Re-querying on restore happens only for a tab when it becomes the visible one ([ensureLoaded]); background
 * tabs keep their saved snapshot. Routes are stored as a [RouteRequest] only and handed to the
 * [RouteRequestHandler] when the tab is opened.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class TabsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val places: PlacesRepository,
    private val keys: ApiKeyProvider,
    private val location: LocationProvider,
    private val tabRepository: TabRepository,
    private val userData: UserDataRepository,
    private val routeHandler: RouteRequestHandler,
    private val mapRequests: MapRequests,
) : ViewModel() {

    // ---- state -----------------------------------------------------------------------------------------

    private val model = MutableStateFlow(TabsModel.initial(PENDING_ID, 0))
    private val runtimes = MutableStateFlow<Map<String, TabRuntime>>(emptyMap())
    private val ready = MutableStateFlow(false)

    /** The user's Google key is set: search, place details and routes are available (else the map shows a setup card). */
    val hasGoogleKey: StateFlow<Boolean> = keys.flow.map { it.hasGoogle }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, keys.current.hasGoogle)

    /** True once the stored tabs were restored and the visible one re-queried (see [searchSharedText]). */
    private val restored = MutableStateFlow(false)

    private val loadedTabs = mutableSetOf<String>()
    private val jobs = mutableMapOf<String, TabJobs>()

    private class TabJobs {
        var search: Job? = null
        var details: Job? = null
        var searchGeneration = 0
    }

    private fun jobsFor(tabId: String) = jobs.getOrPut(tabId) { TabJobs() }

    val state: StateFlow<TabsUiState> = combine(
        combine(model, runtimes, ready) { m, r, rd -> Triple(m, r, rd) },
        userData.myPlaces,
        userData.favoriteList,
        userData.allHistory,
        combine(userData.placeLists, userData.routeHistory, userData.bookmarkedRoutes) { lists, routes, marks ->
            Triple(lists, routes, marks)
        },
    ) { (m, r, rd), mine, favs, allHist, (lists, routes, marks) ->
        TabsUiState(
            ready = rd,
            tabs = m.tabs.map { TabChip(it.id, TabTitle.of(it), it.customTitle) },
            activeId = m.activeId,
            tab = m.active,
            runtime = r[m.activeId] ?: TabRuntime(),
            myPlaces = mine,
            favoriteIds = favs.map { it.id }.toSet(),
            history = allHist.take(HISTORY_SHOWN),
            lists = lists,
            routeHistory = routes,
            bookmarkedRoutes = marks,
            favorites = favs,
            searchHistory = allHist,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        TabsModel.initial(PENDING_ID, 0).let {
            TabsUiState(false, emptyList(), PENDING_ID, it.active, TabRuntime(), emptyList(), emptySet(), emptyList())
        },
    )

    private val _camera = MutableSharedFlow<CameraCommand>(extraBufferCapacity = 8)

    /** Camera instructions for the map screen (fresh search results, opened places). */
    val cameraCommands: SharedFlow<CameraCommand> = _camera.asSharedFlow()

    private val suggestRequests = MutableStateFlow("" to "")

    private val activeId: String get() = model.value.activeId

    init {
        viewModelScope.launch {
            val loaded = runCatching { tabRepository.load() }.getOrNull()
            model.value = loaded ?: TabsModel.initial(newTabId(), now())
            ready.value = true
            // Keys entered in Settings are read asynchronously; the restored search below needs them.
            withTimeoutOrNull(KEYS_WAIT_MS) { keys.awaitLoaded() }
            ensureLoaded(activeId)
            notifyRouteOpened(activeId)
            restored.value = true
            // Only start saving once the stored tabs were read, so the placeholder never overwrites them.
            model.debounce(SAVE_DEBOUNCE_MS).distinctUntilChanged().collect {
                // A failed write (disk full ...) loses only this snapshot of the tabs; the next change tries again.
                try {
                    tabRepository.save(it)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
        // Favorites / history / lists screens ask the map to show something (waits until the tabs are loaded).
        viewModelScope.launch {
            mapRequests.requests.collect { request ->
                ready.first { it }
                when (request) {
                    is MapRequest.ShowPlace -> onShowPlaceRef(request.ref)
                    is MapRequest.RunHistory -> onHistoryClick(request.entry)
                    is MapRequest.SearchText -> searchSharedText(request.text)
                }
            }
        }
        viewModelScope.launch {
            suggestRequests.debounce(SUGGEST_DEBOUNCE_MS).distinctUntilChanged().collectLatest { (tabId, text) ->
                if (text.isBlank()) {
                    updateRuntime(tabId) { it.copy(suggestions = emptyList()) }
                    return@collectLatest
                }
                if (!keyAvailable(tabId)) return@collectLatest
                val near = tabOf(tabId)?.camera?.target
                runCatchingApi(tabId) { places.suggest(text, near, location.lastKnownLocation()) }
                    ?.let { list -> updateRuntime(tabId) { it.copy(suggestions = list, error = null) } }
            }
        }
    }

    /**
     * A place name shared from another app: searches it right away. An untouched tab is reused, otherwise the
     * search opens in a new tab so that what the user was looking at stays where it was. Waits for the restore in
     * [init], whose re-query of the visible tab would otherwise replace this search.
     */
    private suspend fun searchSharedText(text: String) {
        restored.first { it }
        val tab = model.value.active
        val untouched = tab.search.isBlank && tab.route == null && tab.selectedPlace == null && tab.pin == null
        if (!untouched) onNewTab()
        onQueryChange(text)
        onSubmit()
    }

    // ---- helpers ---------------------------------------------------------------------------------------

    private fun now() = System.currentTimeMillis()

    private fun newTabId() = UUID.randomUUID().toString()

    private fun str(id: Int) = appContext.getString(id)

    private fun tabOf(id: String): TabState? = model.value[id]

    private fun updateTab(id: String, f: (TabState) -> TabState) = model.update { it.update(id, f) }

    private fun updateRuntime(id: String, f: (TabRuntime) -> TabRuntime) =
        runtimes.update { m -> m + (id to f(m[id] ?: TabRuntime())) }

    private fun updateActive(f: (TabState) -> TabState) = updateTab(activeId, f)

    private fun emitCamera(tabId: String, command: CameraCommand) {
        if (tabId == activeId) _camera.tryEmit(command)
    }

    private fun keyAvailable(tabId: String): Boolean {
        val ok = keys.current.googleMaps.isNotBlank()
        if (!ok) updateRuntime(tabId) { it.copy(error = SearchError.KeyMissing, searching = false, detailsLoading = false) }
        return ok
    }

    private fun fail(tabId: String, error: SearchError) = updateRuntime(tabId) { it.copy(error = error, searching = false) }

    /** Runs [block]; on failure publishes a [SearchError] on [tabId] and returns null. */
    private suspend fun <T> runCatchingApi(tabId: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: GoogleApiException) {
        fail(tabId, SearchError.Api(e.code, e.status))
        null
    } catch (e: IOException) {
        fail(tabId, SearchError.Network)
        null
    } catch (e: Exception) {
        // Anything unexpected (a mapping bug, bad data) is shown as an error banner; it must never end the app.
        fail(tabId, SearchError.Api(0))
        null
    }

    /** History is a convenience: a failing database write must not break the search or place that was just shown. */
    private suspend fun recordHistory(text: String, placeId: String? = null) {
        try {
            userData.recordSearch(text, placeId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    // ---- tabs ------------------------------------------------------------------------------------------

    fun onNewTab() {
        val tab = TabState.blank(newTabId(), now(), camera = model.value.active.camera)
        model.update { it.add(tab) }
        loadedTabs += tab.id
    }

    fun onSelectTab(id: String) {
        if (id == activeId || tabOf(id) == null) return
        model.update { it.select(id) }
        updateRuntime(id) { it.copy(searchFocused = false) }
        ensureLoaded(id)
        notifyRouteOpened(id)
    }

    /** Gives a tab its own name (long press on the chip). A blank name removes it, so the automatic title shows again. */
    fun renameTab(tabId: String, name: String) {
        val custom = TabTitle.customName(name)
        updateTab(tabId) { it.copy(customTitle = custom) }
    }

    fun onCloseTab(id: String) {
        if (tabOf(id) == null) return
        val before = activeId
        jobsFor(id).run { search?.cancel(); details?.cancel() }
        jobs.remove(id)
        loadedTabs.remove(id)
        routeHandler.onTabClosed(id)
        val camera = model.value.active.camera
        model.update { m -> m.close(id) { TabState.blank(newTabId(), now(), camera) } }
        runtimes.update { it - id }
        val after = activeId
        if (after != before) {
            ensureLoaded(after)
            notifyRouteOpened(after)
        }
    }

    /** 「新しいタブで開く」 on a long-pressed result. */
    fun onOpenInNewTab(place: Place) {
        val tab = TabState.blank(newTabId(), now(), CameraSpec(place.location, PLACE_ZOOM))
            .copy(selectedPlace = place.toRef())
        model.update { it.add(tab) }
        loadedTabs += tab.id
        openPlace(tab.id, place.id, place, moveCamera = false)
    }

    /**
     * Prepares a tab that has just become visible: reopens its selected place, shows the saved results marked
     * 「保存時点」 and re-queries them. Runs once per tab per process.
     */
    private fun ensureLoaded(tabId: String) {
        if (!loadedTabs.add(tabId)) return
        val tab = tabOf(tabId) ?: return

        tab.snapshot?.let { snap ->
            val items = Snapshots.toItems(snap)
            if (items.isNotEmpty()) {
                updateRuntime(tabId) { it.copy(results = items, fromSnapshot = true, snapshotSavedAtMs = snap.savedAtMs) }
            }
        }
        tab.selectedPlace?.let { ref ->
            ref.placeId?.let { id -> openPlace(tabId, id, ref.toPlaceSummary(), moveCamera = false, record = false) }
        }
        if (!tab.search.isBlank) requery(tabId)
    }

    private fun notifyRouteOpened(tabId: String) {
        val route = tabOf(tabId)?.route ?: return
        if (route.isComplete) routeHandler.onRouteTabOpened(tabId, route)
    }

    fun onCameraIdle(tabId: String, camera: CameraSpec) {
        if (!ready.value) return
        updateTab(tabId) { it.copy(camera = camera) }
    }

    fun onResultsScrolled(tabId: String, index: Int, offsetPx: Int) =
        updateTab(tabId) { it.copy(scroll = it.scroll.copy(resultsIndex = index, resultsOffsetPx = offsetPx)) }

    fun onSheetScrolled(tabId: String, px: Int) =
        updateTab(tabId) { it.copy(scroll = it.scroll.copy(sheetScrollPx = px)) }

    // ---- search box ------------------------------------------------------------------------------------

    fun onQueryChange(text: String) {
        val id = activeId
        updateTab(id) { it.copy(search = it.search.copy(query = text)) }
        updateRuntime(id) { it.copy(noResults = false) }
        suggestRequests.value = id to text
    }

    fun onSearchFocusChange(focused: Boolean) = updateRuntime(activeId) { it.copy(searchFocused = focused) }

    /** Keyboard "search": a plain text search, or a nearby search when the text uses `X @ Y` / 「Yの近く」. */
    fun onSubmit() {
        val id = activeId
        val text = tabOf(id)?.search?.query?.trim().orEmpty()
        if (text.isEmpty()) return
        when (val parsed = NearbyQueryParser.parse(text)) {
            is ParsedQuery.Plain -> {
                updateTab(id) { it.copy(search = it.search.copy(mode = SearchMode.TEXT, query = parsed.text.ifBlank { text })) }
                runTextSearch(id, SearchOrigin.USER)
            }
            is ParsedQuery.Nearby -> {
                updateTab(id) { tab ->
                    tab.copy(
                        search = tab.search.copy(
                            mode = SearchMode.NEARBY,
                            query = parsed.what,
                            whereText = parsed.where ?: "",
                            anchor = if (parsed.where == null) null else tab.search.anchor,
                        ),
                    )
                }
                runNearbySearch(id, SearchOrigin.USER)
            }
        }
    }

    fun onSuggestionClick(suggestion: PlaceSuggestion) {
        val id = activeId
        updateTab(id) { it.copy(search = it.search.copy(mode = SearchMode.TEXT, query = suggestion.mainText), snapshot = null) }
        updateRuntime(id) {
            it.copy(searchFocused = false, suggestions = emptyList(), results = emptyList(), fromSnapshot = false, noResults = false)
        }
        suggestRequests.value = id to ""
        openPlace(id, suggestion.placeId, summary = null)
    }

    fun onHistoryClick(entry: SearchHistoryEntry) {
        if (entry.placeId != null) {
            val id = activeId
            updateTab(id) { it.copy(search = it.search.copy(mode = SearchMode.TEXT, query = entry.text), snapshot = null) }
            updateRuntime(id) { it.copy(searchFocused = false, results = emptyList(), fromSnapshot = false) }
            openPlace(id, entry.placeId, summary = null)
        } else {
            onQueryChange(entry.text)
            onSubmit()
        }
    }

    fun onClearHistory() {
        viewModelScope.launch { userData.clearHistory() }
    }

    /** Deletes one search-history entry from the 場所 tab (soft delete, like the other history removals). */
    fun onDeleteSearchHistory(id: String) {
        viewModelScope.launch { userData.deleteHistoryEntry(id) }
    }

    /** Removes a favorite from the 場所 tab of the ブックマーク sheet (soft delete, synced like the favorites screen). */
    fun onDeleteFavorite(id: String) {
        viewModelScope.launch { userData.removeFavorite(id) }
    }

    /** The × in the search box: forgets this tab's search. */
    fun onClear() {
        val id = activeId
        jobsFor(id).run { search?.cancel(); details?.cancel() }
        places.cancelSession()
        suggestRequests.value = id to ""
        updateTab(id) {
            it.copy(search = SearchSpec(radiusM = it.search.radiusM), selectedPlace = null, snapshot = null, scroll = ScrollPositions())
        }
        updateRuntime(id) { TabRuntime(nearbyPanelOpen = it.nearbyPanelOpen) }
    }

    fun onErrorShown() = updateRuntime(activeId) { it.copy(error = null) }

    fun photoUrl(photoName: String): String = places.photoUrl(photoName)

    // ---- text search -----------------------------------------------------------------------------------

    private enum class SearchOrigin { USER, RESTORE }

    private fun runTextSearch(tabId: String, origin: SearchOrigin) {
        val jobs = jobsFor(tabId)
        jobs.search?.cancel()
        val generation = ++jobs.searchGeneration
        val query = tabOf(tabId)?.search?.query?.trim().orEmpty()
        if (query.isEmpty() || !keyAvailable(tabId)) return
        places.cancelSession()
        updateRuntime(tabId) {
            it.copy(searching = true, searchFocused = false, suggestions = emptyList(), error = null, noResults = false)
        }
        jobs.search = viewModelScope.launch {
            try {
                val found = runCatchingApi(tabId) { places.search(query, tabOf(tabId)?.camera?.target) } ?: return@launch
                val items = found.map { ResultItem(it) }
                publishResults(tabId, items, origin)
                if (origin == SearchOrigin.USER) {
                    emitCamera(tabId, cameraFor(items.map { it.place.location }))
                    recordHistory(query)
                }
            } finally {
                if (jobs.searchGeneration == generation) updateRuntime(tabId) { it.copy(searching = false) }
            }
        }
    }

    // ---- nearby keyword search (design §7.4) -------------------------------------------------------------

    private fun runNearbySearch(tabId: String, origin: SearchOrigin) {
        val jobs = jobsFor(tabId)
        jobs.search?.cancel()
        val generation = ++jobs.searchGeneration
        if (tabOf(tabId)?.search?.query?.isBlank() != false || !keyAvailable(tabId)) return
        places.cancelSession()
        updateRuntime(tabId) {
            it.copy(searching = true, searchFocused = false, suggestions = emptyList(), error = null, noResults = false)
        }
        jobs.search = viewModelScope.launch {
            try {
                val anchor = obtainAnchor(tabId) ?: return@launch
                val spec = tabOf(tabId)?.search ?: return@launch
                val what = spec.query.trim()
                val radius = spec.radiusM.toDouble()
                val found = runCatchingApi(tabId) { places.searchNear(what, anchor.coord, radius) } ?: return@launch
                val items = NearbyRanking.rank(found, anchor.coord, radius)
                publishResults(tabId, items, origin)
                if (origin == SearchOrigin.USER) {
                    emitCamera(tabId, CameraCommand.around(anchor.coord, radius))
                    // Only the user's own words are stored: the 「どこの近く」 text of a Google place is Google's name (PlaceStorage).
                    val where = spec.whereText.trim().takeIf { it.isNotEmpty() && anchor.placeId == null }
                    recordHistory(where?.let { "$what @ $it" } ?: what)
                }
            } finally {
                if (jobs.searchGeneration == generation) updateRuntime(tabId) { it.copy(searching = false) }
            }
        }
    }

    /**
     * The anchor to search around: the one already resolved for the current 「どこの近く」 text, a text-search
     * top hit for new text, or (no text at all) the selected place, the pin, or my location.
     */
    private suspend fun obtainAnchor(tabId: String): Anchor? {
        val tab = tabOf(tabId) ?: return null
        val spec = tab.search
        val where = spec.whereText.trim()
        val existing = spec.anchor
        if (existing != null && (where.isEmpty() || existing.sourceText == where)) return existing

        if (where.isNotEmpty()) {
            val found = runCatchingApi(tabId) { places.search(where, tab.camera.target) } ?: return null
            val top = found.firstOrNull()
            if (top == null) {
                fail(tabId, SearchError.AnchorNotFound)
                return null
            }
            val anchor = Anchors.fromSearchResult(top.toRef(), where)
            updateTab(tabId) { it.copy(search = it.search.copy(anchor = anchor)) }
            updateRuntime(tabId) { it.copy(anchorCandidates = found.take(MAX_ANCHOR_CANDIDATES)) }
            return anchor
        }

        val implicit = Anchors.implicit(tab.selectedPlace, tab.pin, str(R.string.nearby_anchor_pin))
            ?: location.currentLocation()?.let { Anchors.fromMyLocation(it, str(R.string.nearby_anchor_my_location)) }
        if (implicit == null) {
            fail(tabId, if (location.hasPermission()) SearchError.NoAnchor else SearchError.NoLocation)
            return null
        }
        setAnchorInSpec(tabId, implicit)
        return implicit
    }

    private fun setAnchorInSpec(tabId: String, anchor: Anchor) {
        updateTab(tabId) { it.copy(search = it.search.copy(mode = SearchMode.NEARBY, anchor = anchor, whereText = anchor.label)) }
    }

    fun onOpenNearbyPanel() {
        val id = activeId
        val tab = tabOf(id) ?: return
        updateRuntime(id) { it.copy(nearbyPanelOpen = true, searchFocused = false) }
        if (tab.search.anchor == null && tab.search.whereText.isBlank()) {
            Anchors.implicit(tab.selectedPlace, tab.pin, str(R.string.nearby_anchor_pin))?.let { setAnchorInSpec(id, it) }
        }
    }

    fun onCloseNearbyPanel() = updateRuntime(activeId) { it.copy(nearbyPanelOpen = false) }

    /**
     * The map screen saw [TabRuntime.closeRouteRequested]. [closeRoute] is false while follow mode runs. A complete
     * route stays in the route history, so it can be opened again from there.
     */
    fun onResultsShown(closeRoute: Boolean) {
        updateRuntime(activeId) { it.copy(closeRouteRequested = false) }
        if (closeRoute && tabOf(activeId)?.route != null) onClearRoute()
    }

    fun onWhatChange(text: String) {
        updateActive { it.copy(search = it.search.copy(query = text)) }
        updateRuntime(activeId) { it.copy(noResults = false) }
    }

    fun onWhereChange(text: String) = updateActive { it.copy(search = it.search.copy(whereText = text)) }

    /** 「探す」 in the nearby panel. */
    fun onNearbySubmit() {
        val id = activeId
        updateTab(id) { it.copy(search = it.search.copy(mode = SearchMode.NEARBY)) }
        runNearbySearch(id, SearchOrigin.USER)
    }

    fun onRadiusSelected(meters: Int) {
        val id = activeId
        updateTab(id) { it.copy(search = it.search.copy(radiusM = meters)) }
        val spec = tabOf(id)?.search ?: return
        if (spec.mode == SearchMode.NEARBY && spec.query.isNotBlank() && spec.anchor != null) {
            runNearbySearch(id, SearchOrigin.USER)
        }
    }

    /** Uses [anchor] as the centre; searches right away when 「何を」 is already filled in. */
    private fun useAnchor(anchor: Anchor) {
        val id = activeId
        setAnchorInSpec(id, anchor)
        if (tabOf(id)?.search?.query?.isNotBlank() == true) runNearbySearch(id, SearchOrigin.USER)
    }

    fun onUseSelectedAsAnchor() {
        val selected = tabOf(activeId)?.selectedPlace ?: return
        useAnchor(Anchors.fromSelected(selected))
    }

    fun onUsePinAsAnchor() {
        val pin = tabOf(activeId)?.pin ?: return
        useAnchor(Anchors.fromPin(pin, str(R.string.nearby_anchor_pin)))
    }

    fun onUseMyLocationAsAnchor() {
        val id = activeId
        viewModelScope.launch {
            val here = location.currentLocation()
            if (here == null) {
                fail(id, if (location.hasPermission()) SearchError.NoAnchor else SearchError.NoLocation)
                return@launch
            }
            if (id == activeId) useAnchor(Anchors.fromMyLocation(here, str(R.string.nearby_anchor_my_location)))
        }
    }

    fun onUseMyPlaceAsAnchor(place: LabeledPlace) = useAnchor(Anchors.fromMyPlace(place.toRef()))

    /** The user picked another reading of the 「どこの近く」 text. */
    fun onAnchorCandidateSelected(place: Place) {
        val text = tabOf(activeId)?.search?.whereText?.trim().orEmpty()
        useAnchor(Anchors.fromSearchResult(place.toRef(), text))
    }

    /** 「この近くで探す」 on a place sheet: that place becomes the anchor and the panel asks 「何を」. */
    fun onSearchNearPlace(place: Place) {
        val id = activeId
        jobsFor(id).run { search?.cancel(); details?.cancel() }
        val anchor = Anchors.fromSelected(place.toRef())
        updateTab(id) {
            it.copy(
                selectedPlace = null,
                snapshot = null,
                search = it.search.copy(mode = SearchMode.NEARBY, query = "", whereText = anchor.label, anchor = anchor),
            )
        }
        updateRuntime(id) {
            it.copy(
                nearbyPanelOpen = true, selected = null, detailsLoading = false, results = emptyList(),
                fromSnapshot = false, noResults = false, searchFocused = false,
            )
        }
    }

    // ---- results ---------------------------------------------------------------------------------------

    private fun publishResults(tabId: String, items: List<ResultItem>, origin: SearchOrigin) {
        updateRuntime(tabId) {
            it.copy(
                results = items,
                fromSnapshot = false,
                snapshotSavedAtMs = null,
                noResults = items.isEmpty(),
                selected = if (origin == SearchOrigin.USER) null else it.selected,
                detailsLoading = if (origin == SearchOrigin.USER) false else it.detailsLoading,
                // Results found: the nearby panel folds back into the search box and the route view gives way,
                // so the map and the result tiles show. With nothing found the panel stays open to adjust.
                nearbyPanelOpen = if (origin == SearchOrigin.USER && items.isNotEmpty()) false else it.nearbyPanelOpen,
                closeRouteRequested = it.closeRouteRequested || (origin == SearchOrigin.USER && items.isNotEmpty()),
            )
        }
        updateTab(tabId) { tab ->
            tab.copy(
                snapshot = Snapshots.of(items, now()),
                selectedPlace = if (origin == SearchOrigin.USER) null else tab.selectedPlace,
                scroll = if (origin == SearchOrigin.USER) ScrollPositions() else tab.scroll,
            )
        }
    }

    private fun cameraFor(points: List<LatLng>): CameraCommand = when (points.size) {
        0 -> CameraCommand.MoveTo(model.value.active.camera.target, model.value.active.camera.zoom)
        1 -> CameraCommand.MoveTo(points.first(), PLACE_ZOOM)
        else -> CameraCommand.Fit(points)
    }

    /** Re-runs the tab's saved search after a restore, without moving the camera or touching the history. */
    private fun requery(tabId: String) {
        val spec = tabOf(tabId)?.search ?: return
        when (spec.mode) {
            SearchMode.TEXT -> runTextSearch(tabId, SearchOrigin.RESTORE)
            SearchMode.NEARBY -> if (spec.anchor != null) runNearbySearch(tabId, SearchOrigin.RESTORE)
        }
    }

    // ---- places ----------------------------------------------------------------------------------------

    fun onResultClick(place: Place) = openPlace(activeId, place.id, place)

    /** A POI on the map was tapped. */
    fun onPoiClick(placeId: String) = openPlace(activeId, placeId, summary = null)

    /**
     * The 「◀ 〇〇 N件」 chip: closes the place sheet and the route view so the result tiles show again. The results
     * themselves are never dropped while a place or a route is open (they live in [TabRuntime.results]); a route
     * request stays in the route history.
     */
    fun onBackToResults() {
        if (tabOf(activeId)?.route != null) onClearRoute()
        onDismissSheet()
    }

    /**
     * The route view was closed by hand (× or Back). When the tab still has search results the place sheet that was
     * behind the route goes too, so the result tiles come back instead of a sheet the user already left.
     */
    fun onCloseRoute() {
        onClearRoute()
        if (state.value.runtime.results.isNotEmpty()) onDismissSheet()
    }

    fun onDismissSheet() {
        val id = activeId
        jobsFor(id).details?.cancel()
        updateTab(id) { it.copy(selectedPlace = null) }
        updateRuntime(id) { it.copy(selected = null, detailsLoading = false) }
    }

    private fun openPlace(
        tabId: String,
        placeId: String,
        summary: Place?,
        moveCamera: Boolean = true,
        record: Boolean = true,
    ) {
        if (!keyAvailable(tabId)) return
        jobsFor(tabId).details?.cancel()
        updateTab(tabId) {
            it.copy(
                selectedPlace = summary?.toRef(),
                scroll = if (record) it.scroll.copy(sheetScrollPx = 0) else it.scroll,
            )
        }
        updateRuntime(tabId) { it.copy(selected = summary, detailsLoading = true, error = null) }
        if (moveCamera && summary != null) emitCamera(tabId, CameraCommand.MoveTo(summary.location, PLACE_ZOOM))
        jobsFor(tabId).details = viewModelScope.launch {
            val detailed = runCatchingApi(tabId) { places.details(placeId) }
            if (detailed != null) {
                updateTab(tabId) { it.copy(selectedPlace = detailed.toRef()) }
                if (moveCamera && summary == null) emitCamera(tabId, CameraCommand.MoveTo(detailed.location, PLACE_ZOOM))
                if (record) recordHistory(detailed.name, detailed.id)
            }
            updateRuntime(tabId) { it.copy(selected = detailed ?: it.selected, detailsLoading = false) }
        }
    }

    /** Opens a stored place: through its Google id when it has one, otherwise as a pin. */
    /**
     * The ⓘ in the route end picker: opens the normal place sheet (☆, ここから / ここへ行く) for [placeId]. The search text,
     * the results and the route are left alone.
     */
    fun onShowPlaceDetails(placeId: String) = openPlace(activeId, placeId, summary = null)

    fun onShowMyPlace(place: LabeledPlace) = onShowPlaceRef(place.toRef())

    /** Opens a stored place reference: through its Google id when it has one, otherwise as a pin. */
    fun onShowPlaceRef(ref: PlaceRef) {
        val id = activeId
        val placeId = ref.placeId
        if (placeId != null) {
            openPlace(id, placeId, ref.toPlaceSummary(), moveCamera = true)
        } else {
            updateTab(id) { it.copy(pin = ref.coord) }
            emitCamera(id, CameraCommand.MoveTo(ref.coord, PLACE_ZOOM))
        }
    }

    // ---- pin -------------------------------------------------------------------------------------------

    fun onMapLongClick(point: LatLng) = updateActive { it.copy(pin = point) }

    fun onClearPin() = updateActive { it.copy(pin = null) }

    private fun pinRef(pin: LatLng) = PlaceRef(null, str(R.string.pin_title), pin)

    fun onPinSearchNear() {
        onUsePinAsAnchor()
        openPanelAfterAnchor()
    }

    private fun openPanelAfterAnchor() = updateRuntime(activeId) { it.copy(nearbyPanelOpen = true) }

    fun onPinGoTo() = tabOf(activeId)?.pin?.let {
        setRoute { cur -> RouteRequests.goTo(cur, pinRef(it), now()) }
        revealRoute()
    }

    fun onPinGoFrom() = tabOf(activeId)?.pin?.let {
        setRoute { cur -> RouteRequests.goFrom(cur, pinRef(it), now()) }
        revealRoute()
    }

    // ---- my places, favorites ----------------------------------------------------------------------------

    fun onAddToMyPlaces(place: Place, label: String, pinned: Boolean) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { userData.addMyPlace(clean, MyPlaceLabels.iconFor(clean), place.toRef(), pinned) }
    }

    /** 「マイプレイスに追加」 for the dropped pin: saved by its coordinates, since a pin has no Google place id. */
    fun onAddPinToMyPlaces(label: String, pinned: Boolean) {
        val clean = label.trim()
        val pin = tabOf(activeId)?.pin ?: return
        if (clean.isEmpty()) return
        val ref = pinPlaceRef(str(R.string.pin_title), pin)
        viewModelScope.launch { userData.addMyPlace(clean, MyPlaceLabels.iconFor(clean), ref, pinned) }
    }

    /** 「リストに追加」 from the place sheet. */
    fun onAddToList(place: Place, listId: String) {
        viewModelScope.launch { userData.addToList(listId, place.toRef()) }
    }

    /** Creates a list and puts [place] in it. */
    fun onCreateListWith(place: Place, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val list = userData.createList(clean)
            userData.addToList(list.id, place.toRef())
        }
    }

    fun onToggleFavorite(place: Place) {
        viewModelScope.launch { userData.toggleFavorite(place.toRef()) }
    }

    // ---- routes (the request is stored in the tab; RouteController does the searching) -----------------------------------------------

    private fun setRoute(build: (RouteRequest?) -> RouteRequest) {
        val id = activeId
        val request = build(tabOf(id)?.route)
        updateTab(id) { it.copy(route = request) }
        // A route panel and the tall nearby panel never need to be open together: fold the nearby panel away.
        updateRuntime(id) { it.copy(nearbyPanelOpen = false, searchFocused = false) }
        remember(request)
        routeHandler.onRouteRequested(id, request)
    }

    /**
     * Keeps a complete request in the route history (requests only, never a route result). Failures are ignored:
     * the history is a convenience and must not break the route search.
     */
    private fun remember(request: RouteRequest) {
        if (!request.isComplete) return
        viewModelScope.launch {
            try {
                userData.recordRoute(request)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /**
     * A row of the route history or bookmarks was tapped: the saved request (mode, date and time, chosen pattern) goes
     * through the normal request path, so it is searched at once and the results show. Route results are not
     * stored (Google Maps Platform terms), so a restored route can only come back by searching again.
     */
    fun onRunRouteHistory(entry: RouteHistoryEntry) = setRoute { entry.request.copy(createdAtMs = now()) }

    /** The bookmark (star) of a route request: on the route panel, or on a history row. */
    fun onSetRouteBookmarked(request: RouteRequest, bookmarked: Boolean) {
        viewModelScope.launch { userData.setRouteBookmarked(request, bookmarked) }
    }

    fun onDeleteRouteHistory(id: String) {
        viewModelScope.launch { userData.deleteRoute(id) }
    }

    /** 「ここからここへ」 on the map: opens the route panel with start and goal both still empty. */
    fun onOpenEmptyRoute() = setRoute { RouteRequests.empty(now()) }

    /**
     * 「ここへ行く」 in the place sheet: the sheet closes and the route view shows expanded. For the same trip as the
     * one on screen nothing is searched again (the request is unchanged), but the view is revealed all the same.
     */
    fun onGoTo(place: Place) {
        setRoute { RouteRequests.goTo(it, place.toRef(), now()) }
        onDismissSheet()
        revealRoute()
    }

    fun onGoFrom(place: Place) {
        setRoute { RouteRequests.goFrom(it, place.toRef(), now()) }
        revealRoute()
    }

    private fun revealRoute() = updateRuntime(activeId) { it.copy(routeRevealNonce = it.routeRevealNonce + 1) }

    fun onGoToMyPlace(place: LabeledPlace) {
        viewModelScope.launch { userData.markMyPlaceUsed(place.id) }
        setRoute { RouteRequests.goTo(it, place.toRef(), now()) }
    }

    fun onGoFromMyPlace(place: LabeledPlace) {
        viewModelScope.launch { userData.markMyPlaceUsed(place.id) }
        setRoute { RouteRequests.goFrom(it, place.toRef(), now()) }
    }

    /** 「自宅へ」: the nearest home (or the most recently used one when there is no position). */
    fun onGoHome() {
        viewModelScope.launch {
            val homes = HomePicker.homes(state.value.myPlaces)
            if (homes.isEmpty()) return@launch
            val here = if (homes.size > 1) location.currentLocation() else null
            HomePicker.pick(homes, here)?.let { onGoToMyPlace(it) }
        }
    }

    fun onClearRoute() {
        val id = activeId
        updateTab(id) { it.copy(route = null) }
        routeHandler.onRouteCleared(id)
    }

    /** The route search panel edited the request (endpoints, time, mode, chosen pattern). Time-only edits never re-query. */
    fun onUpdateRoute(request: RouteRequest) {
        val id = activeId
        updateTab(id) { it.copy(route = request) }
        remember(request)
        routeHandler.onRouteRequested(id, request)
    }

    /** Remembers which route pattern row the user opened (design §7.10); null closes it. */
    fun onChooseRoutePattern(key: String?) {
        val request = tabOf(activeId)?.route ?: return
        onUpdateRoute(request.copy(chosenPatternKey = key))
    }

    fun onSwapRoute() {
        val id = activeId
        val swapped = tabOf(id)?.route?.swapped() ?: return
        updateTab(id) { it.copy(route = swapped) }
        remember(swapped)
        routeHandler.onRouteRequested(id, swapped)
    }

    private companion object {
        const val PENDING_ID = "pending"
        const val PLACE_ZOOM = 16.5f
        const val SUGGEST_DEBOUNCE_MS = 300L
        const val SAVE_DEBOUNCE_MS = 300L
        const val KEYS_WAIT_MS = 2_000L
        const val HISTORY_SHOWN = 8
        const val MAX_ANCHOR_CANDIDATES = 5
    }
}

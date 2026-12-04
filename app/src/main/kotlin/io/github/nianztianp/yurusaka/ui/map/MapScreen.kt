package io.github.nianztianp.yurusaka.ui.map

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.platform.gmaps.MapsHandoffs
import io.github.nianztianp.yurusaka.core.route.walk.HeadingTapAction
import io.github.nianztianp.yurusaka.core.route.walk.HeadingUp
import io.github.nianztianp.yurusaka.core.route.walk.HeadingUpState
import io.github.nianztianp.yurusaka.core.tabs.CameraSpec
import io.github.nianztianp.yurusaka.core.tabs.SearchMode
import io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsLauncher
import io.github.nianztianp.yurusaka.ui.myplaces.AddToMyPlacesDialog
import io.github.nianztianp.yurusaka.ui.saved.AddToListDialog
import io.github.nianztianp.yurusaka.ui.myplaces.PinnedChips
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.route.along.ViaStop
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.route.PatternKeys
import io.github.nianztianp.yurusaka.core.route.RouteTimes
import io.github.nianztianp.yurusaka.core.route.TripKey
import io.github.nianztianp.yurusaka.core.search.PickerHistoryItem
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.ui.route.AlongStatus
import io.github.nianztianp.yurusaka.ui.route.along.AlongBar
import io.github.nianztianp.yurusaka.ui.route.along.AlongMarkers
import io.github.nianztianp.yurusaka.ui.route.along.AlongResultStrip
import io.github.nianztianp.yurusaka.core.route.along.AlongStaleness
import io.github.nianztianp.yurusaka.ui.route.along.AlongResultsSheet
import io.github.nianztianp.yurusaka.ui.route.along.ViaMarkers
import io.github.nianztianp.yurusaka.ui.route.along.AlongRoutePanel
import io.github.nianztianp.yurusaka.ui.route.EndpointPickerPanel
import io.github.nianztianp.yurusaka.ui.route.EndpointSlot
import io.github.nianztianp.yurusaka.ui.route.BriskResultCard
import io.github.nianztianp.yurusaka.ui.route.FollowBanner
import io.github.nianztianp.yurusaka.ui.route.HillDetourCard
import io.github.nianztianp.yurusaka.ui.route.RouteTimeDialog
import io.github.nianztianp.yurusaka.ui.route.RoutePanel
import io.github.nianztianp.yurusaka.ui.route.FollowLocationMarker
import io.github.nianztianp.yurusaka.ui.route.RoutePolylines
import io.github.nianztianp.yurusaka.ui.route.WalkTimeBubbles
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import io.github.nianztianp.yurusaka.ui.route.WalkAlternativeLines
import io.github.nianztianp.yurusaka.ui.route.RouteSheet
import io.github.nianztianp.yurusaka.ui.route.RouteSheetActions
import io.github.nianztianp.yurusaka.ui.route.RouteListSheet
import io.github.nianztianp.yurusaka.ui.route.SheetPlace
import io.github.nianztianp.yurusaka.ui.route.RouteViewModel
import io.github.nianztianp.yurusaka.ui.route.allPoints
import io.github.nianztianp.yurusaka.ui.search.ErrorBanner
import io.github.nianztianp.yurusaka.ui.search.NearbyPanel
import io.github.nianztianp.yurusaka.ui.search.PlaceSheet
import io.github.nianztianp.yurusaka.ui.search.ResultCards
import io.github.nianztianp.yurusaka.ui.search.SearchBox
import io.github.nianztianp.yurusaka.ui.search.SearchError
import io.github.nianztianp.yurusaka.ui.common.KeyboardAwareBackHandler
import io.github.nianztianp.yurusaka.ui.tabs.CameraCommand
import io.github.nianztianp.yurusaka.ui.tabs.MenuEntry
import io.github.nianztianp.yurusaka.ui.tabs.TabBar
import io.github.nianztianp.yurusaka.ui.tabs.TabsViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.google.android.gms.maps.model.LatLng as GmsLatLng

private enum class RouteListMode { HISTORY, BOOKMARKS }

private const val DEFAULT_ZOOM = 15f
private const val FIT_PADDING_PX = 160
private const val FIT_SETTLE_MS = 300L
private const val FOLLOW_ZOOM = 18f

/** False in UI tests, where the Google map (Play services) can't run and a placeholder is drawn instead. */
val LocalMapEnabled = staticCompositionLocalOf { true }

/** Where the map screen's menu and handoffs lead; wired in [io.github.nianztianp.yurusaka.ui.YurusakaNavHost]. */
class MapNavigation(
    val onOpenMyPlaces: () -> Unit,
    val onOpenSaved: () -> Unit,
    val onOpenDataSync: () -> Unit,
    val onOpenRequestLog: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenMapsWeb: (String) -> Unit,
    /** 「快走の記録」 (from the 快走 result card). */
    val onOpenBriskHistory: () -> Unit = {},
    /** 「はじめに」 (API key setup), from the card shown while the user's Google key is missing. */
    val onOpenSetup: () -> Unit = {},
)

/**
 * The map screen: tab strip, search (single field or the two-field nearby panel), pinned my-places chips,
 * route request banner, Google map with results / anchor / pin, and the place sheet. All per-tab state comes
 * from [TabsViewModel]; switching tabs restores the tab's camera, search, results and selected place.
 */
@Composable
fun MapScreen(
    navigation: MapNavigation,
    modifier: Modifier = Modifier,
    mapViewModel: MapViewModel = hiltViewModel(),
    tabsViewModel: TabsViewModel = hiltViewModel(),
    routeViewModel: RouteViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val traffic by mapViewModel.trafficEnabled.collectAsStateWithLifecycle()
    val ui by tabsViewModel.state.collectAsStateWithLifecycle()
    val tab = ui.tab
    val runtime = ui.runtime
    val latestUi by rememberUpdatedState(ui)

    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng.TOKYO_STATION.toGms(), DEFAULT_ZOOM)
    }

    // ---- route state (design §7.1, §7.10) -------------------------------------------------------------
    val hasGoogleKey by tabsViewModel.hasGoogleKey.collectAsStateWithLifecycle()
    val routeStates by routeViewModel.states.collectAsStateWithLifecycle()
    val routeSettings by routeViewModel.settings.collectAsStateWithLifecycle()
    val follow by routeViewModel.follow.collectAsStateWithLifecycle()
    val detour by routeViewModel.detour.collectAsStateWithLifecycle()
    val brisk by routeViewModel.brisk.collectAsStateWithLifecycle()
    val briskResult by routeViewModel.briskResult.collectAsStateWithLifecycle()
    val request = tab.route
    val routeState = request?.let { routeStates[ui.activeId] }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val shownRoute = remember(routeState?.selectedKey, routeState?.walk) {
        val key = routeState?.selectedKey
        when {
            key == null -> null
            key == PatternKeys.WALK -> routeState?.walk
            else -> null
        }
    }
    // 「この坂を迂回」 belongs to the route line that was tapped: any other shown route, tab or closed route closes it.
    val detourRoute = follow?.route ?: shownRoute
    LaunchedEffect(detour, detourRoute, ui.activeId, request == null) {
        val d = detour
        if (d != null && (d.route !== detourRoute || d.tabId != ui.activeId || request == null && follow == null)) routeViewModel.dismissDetour()
    }
    var pickerSlot by remember { mutableStateOf<EndpointSlot?>(null) }
    var alongPanelOpen by remember { mutableStateOf(false) } // 「ルート沿いで探す」 panel
    var routeList by remember { mutableStateOf<RouteListMode?>(null) }
    val routeHistory = ui.routeHistory
    val routeBookmarked = request?.let { r -> ui.bookmarkedRoutes.any { it.id == RouteHistoryEntry.idFor(r) } } ?: false
    /** The mode the time dialog was opened for (出発/到着/終電 chips or the time button); null when closed. */
    var timeDialogMode by remember { mutableStateOf<RouteTimeMode?>(null) }
    // Panels that belong to one tab's route must not outlive a tab switch or the route being closed.
    LaunchedEffect(ui.activeId) {
        pickerSlot = null
        routeList = null
        timeDialogMode = null
        alongPanelOpen = false
    }
    LaunchedEffect(request == null) {
        if (request == null) {
            pickerSlot = null
            timeDialogMode = null
            alongPanelOpen = false
        }
    }
    val tripKey = request?.let { TripKey.of(it) }
    var routeSheetHidden by remember(ui.activeId, tripKey) { mutableStateOf(false) }
    // The results sheet can be shrunk to a bar. A new search result opens it again.
    var routeSheetCollapsed by rememberSaveable(ui.activeId, routeState?.searchedAtMs) { mutableStateOf(false) }
    val resultsVisible = request != null && routeState != null && !routeSheetHidden &&
        routeState.status != io.github.nianztianp.yurusaka.ui.route.RouteStatus.IDLE
    LaunchedEffect(runtime.selected?.id) { if (runtime.selected != null) routeSheetHidden = true }
    // A place sheet opened from the picker's ⓘ sits over the route: closing it (Back or ×) shows the route sheet again.
    var detailsFromPicker by remember(ui.activeId) { mutableStateOf(false) }
    var detailsSeen by remember(ui.activeId) { mutableStateOf(false) } // the sheet has appeared (state may lag a frame)
    LaunchedEffect(runtime.sheetVisible, detailsFromPicker) {
        if (!detailsFromPicker) {
            detailsSeen = false
        } else if (runtime.sheetVisible) {
            detailsSeen = true
        } else if (detailsSeen) {
            detailsFromPicker = false
            routeSheetHidden = false
        }
    }
    // ここへ行く / ここから always reveal the route view, also for the trip already on screen (same trip key, so the
    // states above are not reset by their keys). The first composition (e.g. a tab switch) is not a reveal.
    var seenRevealNonce by remember(ui.activeId) { mutableIntStateOf(runtime.routeRevealNonce) }
    LaunchedEffect(ui.activeId, runtime.routeRevealNonce) {
        if (runtime.routeRevealNonce != seenRevealNonce) {
            seenRevealNonce = runtime.routeRevealNonce
            routeSheetHidden = false
            routeSheetCollapsed = false
        }
    }

    // ---- 「ルート沿いで探す」 (docs/ROUTE_SEARCH.md): walking routes only, Google only ----------------------------
    val alongStates by routeViewModel.alongStates.collectAsStateWithLifecycle()
    val alongLastKeywords by routeViewModel.alongLastKeywords.collectAsStateWithLifecycle()
    val walkRoute = routeState?.walk
    val walkSelected = walkRoute != null && routeState?.selectedKey == PatternKeys.WALK
    // The results belong to the walking route they were searched along; they are hidden for any other row and in follow mode.
    val along = alongStates[ui.activeId]?.takeIf { walkSelected && routeState != null && it.routeKey == routeState.searchedAtMs && follow == null }
    val listAlong = along
    // Follow mode has its own results (keyed by the follow session, not by the route): a strip instead of the sheet.
    val followNow = follow
    val followAlong = alongStates[ui.activeId]?.takeIf { followNow != null && it.routeKey == followNow.session }
    val activeAlong = if (followNow != null) followAlong else listAlong
    val alongPanelShown = alongPanelOpen && request != null && (followNow != null || walkSelected)
    val followStripVisible = followAlong?.status == AlongStatus.LOADED
    var followSelectedId by remember { mutableStateOf<String?>(null) } // tile highlighted in the strip (a marker tap selects it)
    val routeSheetShown = request != null && routeState != null && !routeSheetHidden && follow == null && routeList == null &&
        routeState.status != io.github.nianztianp.yurusaka.ui.route.RouteStatus.IDLE
    val alongSheetVisible = listAlong?.status == AlongStatus.LOADED && routeSheetShown && routeSheetCollapsed
    val viaIds = remember(routeState?.shownStops) { routeState?.shownStops?.map { it.id }?.toSet().orEmpty() }
    val alongRanked = remember(activeAlong?.candidates, activeAlong?.level) { activeAlong?.ranked().orEmpty() }
    LaunchedEffect(ui.activeId, request == null, routeState?.searchedAtMs, followNow?.session) {
        routeViewModel.alongRetain(ui.activeId, if (request == null) null else followNow?.session ?: routeState?.searchedAtMs)
    }
    // A new follow (start, or 経由する restarting it) and the end of follow start without panel or highlighted tile.
    LaunchedEffect(followNow?.session) {
        alongPanelOpen = false
        followSelectedId = null
    }
    LaunchedEffect(followAlong?.status, followAlong?.searchedAtMs) {
        if (followAlong?.status == AlongStatus.LOADED) alongPanelOpen = false
    }
    // Results arrived: the panel folds into its bar and the route sheet shrinks so the map and the tiles show.
    LaunchedEffect(listAlong?.status, listAlong?.searchedAtMs) {
        if (listAlong?.status == AlongStatus.LOADED) {
            alongPanelOpen = false
            routeSheetCollapsed = true
        }
    }
    fun closeAlongPanel() {
        alongPanelOpen = false
        // A search still running (or failed) is dropped with the panel; finished results stay behind the bar.
        if (activeAlong != null && activeAlong.status != AlongStatus.LOADED) routeViewModel.alongClear(ui.activeId)
    }
    fun editRoute(transform: (RouteRequest) -> RouteRequest) {
        request?.let { tabsViewModel.onUpdateRoute(transform(it)) }
    }
    // Follow mode belongs to one tab's walking route.
    LaunchedEffect(ui.activeId, request) {
        val f = routeViewModel.follow.value
        if (f != null && (f.tabId != ui.activeId || request == null)) routeViewModel.stopFollow()
    }
    // A search that found something closes the route view (it stays in the route history), but never follow mode.
    LaunchedEffect(ui.activeId, runtime.closeRouteRequested) {
        if (runtime.closeRouteRequested) tabsViewModel.onResultsShown(closeRoute = follow == null)
    }
    val view = LocalView.current
    DisposableEffect(follow != null) {
        view.keepScreenOn = follow != null // screen stays on while following (design §5 R1)
        onDispose { view.keepScreenOn = false }
    }
    // The map never moves on its own during follow mode: one move to the first fix when follow starts, then only the
    // 現在地へ移動 button moves the camera (the blue dot and the banner keep updating).
    LaunchedEffect(follow != null) {
        if (follow == null) return@LaunchedEffect
        val first = snapshotFlow { follow?.progress?.snapped }.filterNotNull().first()
        cameraState.animate(CameraUpdateFactory.newLatLngZoom(first.toGms(), FOLLOW_ZOOM))
    }

    // 進行方向モード (◎ in follow mode, opt-in; `references/ui-and-navigation.md`): the camera follows the location with the
    // walking direction up. Updates are sequential animations (a new fix waits for the running one), so they never fight.
    var headingUp by remember { mutableStateOf(HeadingUpState()) }
    LaunchedEffect(cameraState) {
        // A finger on the map, or the compass button, leaves heading-up at once and the camera is not moved back.
        snapshotFlow { cameraState.cameraMoveStartedReason }.collect { reason ->
            if (reason == CameraMoveStartedReason.GESTURE || reason == CameraMoveStartedReason.API_ANIMATION) headingUp = headingUp.onUserMove()
        }
    }
    LaunchedEffect(headingUp.active) {
        if (!headingUp.active) return@LaunchedEffect
        snapshotFlow { follow?.position to follow?.bearing }.collect { (position, raw) ->
            if (position == null) return@collect
            headingUp = headingUp.withHeading(raw)
            if (!headingUp.active) return@collect
            val cam = CameraPosition.Builder().target(position.toGms()).zoom(cameraState.position.zoom)
                .bearing(headingUp.bearing).tilt(HeadingUp.TILT_DEG).build()
            cameraState.animate(CameraUpdateFactory.newCameraPosition(cam), HeadingUp.ANIMATION_MS)
        }
    }
    // Follow ended while heading-up: leave it and turn the map back to north smoothly.
    LaunchedEffect(follow != null) {
        if (follow == null && headingUp.active) {
            headingUp = HeadingUpState()
            val p = cameraState.position
            cameraState.animate(
                CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(p.target).zoom(p.zoom).bearing(0f).tilt(0f).build()),
                HeadingUp.ANIMATION_MS,
            )
        }
    }

    var mapLoaded by remember { mutableStateOf(false) }
    var addToMyPlaces by remember { mutableStateOf<Place?>(null) }
    var addPinToMyPlaces by remember { mutableStateOf(false) }
    var addToListFor by remember { mutableStateOf<Place?>(null) }

    // Back closes the innermost thing first: follow mode, the nearby panel, the place sheet; then the app.
    // Innermost first: IME (KeyboardAwareBackHandler), place picker, route list, route view (the route request
    // stays in the route history), follow mode, nearby panel, place sheet. Only when none is open does Back leave the app.
    // Full order: IME, 「ルート沿いで探す」 panel, its results (sheet, or the strip in follow mode), follow mode, place picker, route list, 「ここから再検索」 sheet, results sheet (expanded → collapsed), route view
    // (keeps history), follow mode, nearby panel, place sheet, the pin card (ピンを消す). Only then does Back leave the app.
    val resultsExpanded = resultsVisible && follow == null && routeList == null && pickerSlot == null && !routeSheetCollapsed
    val pinShown = tab.pin != null
    KeyboardAwareBackHandler(
        enabled = briskResult != null || detour != null || alongPanelShown || alongSheetVisible || followStripVisible || follow != null || pickerSlot != null || routeList != null || resultsExpanded ||
            request != null || runtime.nearbyPanelOpen || runtime.sheetVisible || pinShown,
    ) {
        when {
            briskResult != null -> routeViewModel.dismissBriskResult() // 快走 result card: closes first (after the keyboard)
            detour != null -> routeViewModel.dismissDetour() // 「この坂を迂回」 card: closes next
            pickerSlot == EndpointSlot.VIA -> pickerSlot = null // 経由地を選ぶ: back to the panel
            alongPanelShown -> closeAlongPanel()
            alongSheetVisible || followStripVisible -> routeViewModel.alongClear(ui.activeId)
            follow != null -> routeViewModel.stopFollow()
            pickerSlot != null -> pickerSlot = null
            detailsFromPicker && runtime.sheetVisible -> tabsViewModel.onDismissSheet()
            routeList != null -> routeList = null
            resultsExpanded -> routeSheetCollapsed = true
            request != null -> tabsViewModel.onCloseRoute()
            runtime.nearbyPanelOpen -> tabsViewModel.onCloseNearbyPanel()
            runtime.sheetVisible -> tabsViewModel.onDismissSheet()
            pinShown -> tabsViewModel.onClearPin()
        }
    }

    // ---- location permission -------------------------------------------------------------------------
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

    var hasLocation by remember { mutableStateOf(granted()) }

    suspend fun moveToMyLocation() {
        mapViewModel.currentLocation()?.let {
            // Keep the zoom the owner chose while navigating; only recenter.
            val zoom = if (follow != null) cameraState.position.zoom else DEFAULT_ZOOM
            cameraState.animate(CameraUpdateFactory.newLatLngZoom(it.toGms(), zoom))
        }
    }

    // 快走 pocket mode (docs/BRISK_WALK.md): the notification permission is asked when a workout starts; the walk never waits for it.
    var notificationHintShown by remember { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok && !notificationHintShown) {
            notificationHintShown = true
            android.widget.Toast.makeText(context, R.string.brisk_notice_no_notification, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    fun askNotificationsForBrisk() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted && hasLocation) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val briskNotice by routeViewModel.briskNotice.collectAsStateWithLifecycle()
    LaunchedEffect(briskNotice) {
        if (briskNotice == io.github.nianztianp.yurusaka.service.BriskNotice.NO_BACKGROUND) {
            android.widget.Toast.makeText(context, R.string.brisk_notice_no_background, android.widget.Toast.LENGTH_LONG).show()
        }
        if (briskNotice != null) routeViewModel.dismissBriskNotice()
    }

    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasLocation = granted()
        permissionDenied = !hasLocation
        if (hasLocation && latestUi.tab.camera == CameraSpec()) scope.launch { moveToMyLocation() }
    }

    // ---- tab camera ------------------------------------------------------------------------------------
    // Restore the tab's own camera whenever the active tab changes (and once the stored tabs were read).
    LaunchedEffect(ui.activeId, ui.ready) {
        if (!ui.ready) return@LaunchedEffect
        val camera = latestUi.tab.camera
        cameraState.position = CameraPosition.fromLatLngZoom(camera.target.toGms(), camera.zoom)
    }
    // First start: ask for location, and centre on it only if this tab has never been moved.
    LaunchedEffect(ui.ready) {
        if (!ui.ready) return@LaunchedEffect
        if (!hasLocation) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (latestUi.tab.camera == CameraSpec()) {
            moveToMyLocation()
        }
    }
    // Remember where the user left the camera (biases searches and is restored with the tab).
    LaunchedEffect(cameraState.isMoving) {
        if (!cameraState.isMoving && latestUi.ready) {
            val p = cameraState.position
            tabsViewModel.onCameraIdle(latestUi.activeId, CameraSpec(p.target.toModel(), p.zoom))
        }
    }
    // Fresh results / opened places move the camera; restoring a tab never does.
    LaunchedEffect(Unit) {
        tabsViewModel.cameraCommands.collect { command ->
            snapshotFlow { mapLoaded }.first { it }
            when (command) {
                is CameraCommand.MoveTo ->
                    cameraState.animate(CameraUpdateFactory.newLatLngZoom(command.target.toGms(), command.zoom))
                is CameraCommand.Fit -> {
                    val update = if (command.points.size == 1) {
                        CameraUpdateFactory.newLatLngZoom(command.points.first().toGms(), 16.5f)
                    } else {
                        val bounds = LatLngBounds.builder().apply { command.points.forEach { include(it.toGms()) } }.build()
                        CameraUpdateFactory.newLatLngBounds(bounds, FIT_PADDING_PX)
                    }
                    cameraState.animate(update)
                }
            }
        }
    }

    // Space the route panel (top) and the results sheet (bottom) cover, so a fitted route lands in the visible gap.
    var rootHeightPx by remember { mutableIntStateOf(0) }
    var topCoverPx by remember { mutableIntStateOf(0) }
    var bottomCoverPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val routeView = request != null && follow == null
    val mapPadding = if (routeView) with(density) {
        androidx.compose.foundation.layout.PaddingValues(
            top = topCoverPx.toDp(),
            bottom = (if (resultsVisible) bottomCoverPx else 0).toDp(),
        )
    } else androidx.compose.foundation.layout.PaddingValues()

    // Fit the camera to the chosen route (or to start/goal while only the list is shown).
    LaunchedEffect(routeState?.selectedKey, routeState?.loadedTripKey, routeState?.searchedAtMs, routeState?.walkIndex, ui.activeId) {
        val points = shownRoute?.allPoints().orEmpty().ifEmpty {
            listOfNotNull(routeState?.origin, routeState?.destination)
        }
        if (points.size >= 2 && follow == null) {
            snapshotFlow { mapLoaded }.first { it }
            kotlinx.coroutines.delay(FIT_SETTLE_MS) // the panel folds and the sheet sizes itself first (map padding)
            val bounds = LatLngBounds.builder().apply { points.forEach { include(it.toGms()) } }.build()
            cameraState.animate(CameraUpdateFactory.newLatLngBounds(bounds, FIT_PADDING_PX))
        }
    }

    val anchorStroke = MaterialTheme.colorScheme.primary
    val anchorFill = anchorStroke.copy(alpha = 0.12f)

    Box(modifier.fillMaxSize().onSizeChanged { rootHeightPx = it.height }) {
        val mapContent: @Composable @GoogleMapComposable () -> Unit = {
            val markerPlaces = remember(runtime.results, runtime.selected) {
                (runtime.results.map { it.place } + listOfNotNull(runtime.selected)).distinctBy { it.id }
            }
            markerPlaces.forEach { place ->
                Marker(
                    state = rememberMarkerState(key = place.id, position = place.location.toGms()),
                    title = place.name,
                    onClick = {
                        tabsViewModel.onResultClick(place)
                        true
                    },
                )
            }

            // Nearby search: the anchor as a distinct marker plus the radius circle (design §7.4).
            val anchor = tab.search.anchor
            if (tab.search.mode == SearchMode.NEARBY && anchor != null) {
                Circle(
                    center = anchor.coord.toGms(),
                    radius = tab.search.radiusM.toDouble(),
                    strokeColor = anchorStroke,
                    strokeWidth = 4f,
                    fillColor = anchorFill,
                )
                Marker(
                    state = rememberMarkerState(key = "anchor-${anchor.coord.lat},${anchor.coord.lng}", position = anchor.coord.toGms()),
                    title = stringResource(R.string.nearby_anchor_marker) + ": " + anchor.label,
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
                    zIndex = 2f,
                )
            }
            // The other walking routes, grey and tappable, while the 徒歩 row is chosen (not during follow mode).
            routeState?.takeIf { follow == null && it.selectedKey == PatternKeys.WALK }?.let { rs ->
                WalkAlternativeLines(rs.mapWalks, rs.mapWalkIndex) { i ->
                    if (i >= rs.walkOptions.size) routeViewModel.selectManualVia(ui.activeId) else routeViewModel.selectWalk(ui.activeId, i)
                }
            }
            routeState?.takeIf { follow == null && it.selectedKey == PatternKeys.WALK }?.let { rs ->
                WalkTimeBubbles(rs.mapWalks, rs.mapWalkIndex) { i ->
                    if (i >= rs.walkOptions.size) routeViewModel.selectManualVia(ui.activeId) else routeViewModel.selectWalk(ui.activeId, i)
                }
                // 「ここを経由」 point of the shown manual route.
                rs.manualVia?.takeIf { rs.manualSelected }?.let { manual ->
                    Marker(
                        state = rememberMarkerState(key = "manual-via-${manual.point.lat},${manual.point.lng}", position = manual.point.toGms()),
                        title = stringResource(R.string.walk_option_manual_via),
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET),
                        zIndex = 2f,
                    )
                }
            }
            // While following, the followed route (it may differ from the tab's after 経由する) is the one drawn.
            RoutePolylines(followNow?.route ?: shownRoute, onSteepClick = { span -> routeViewModel.openDetour(ui.activeId, span) })
            ViaMarkers(followNow?.route ?: shownRoute)
            if (activeAlong != null && activeAlong.status == AlongStatus.LOADED) {
                AlongMarkers(
                    alongRanked, activeAlong.keywords,
                    onClick = if (followNow != null) ({ followSelectedId = it.id }) else tabsViewModel::onResultClick,
                )
            }
            // Follow mode draws its own, bigger location dot (the built-in one is off then).
            if (follow != null) FollowLocationMarker(follow)
            tab.pin?.let { pin ->
                Marker(
                    state = rememberMarkerState(key = "pin-${pin.lat},${pin.lng}", position = pin.toGms()),
                    title = stringResource(R.string.pin_title),
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE),
                    zIndex = 1f,
                )
            }
        }
        if (LocalMapEnabled.current) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraState,
                contentPadding = mapPadding,
                properties = MapProperties(isMyLocationEnabled = hasLocation && follow == null, isTrafficEnabled = traffic),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false,
                    myLocationButtonEnabled = false,
                    mapToolbarEnabled = false,
                    compassEnabled = true,
                ),
                onMapLoaded = { mapLoaded = true },
                onPOIClick = { poi -> tabsViewModel.onPoiClick(poi.placeId) },
                onMapClick = { if (runtime.sheetVisible) tabsViewModel.onDismissSheet() },
                onMapLongClick = { tabsViewModel.onMapLongClick(it.toModel()) },
            content = mapContent,
            )
        } else {
            // UI tests run without Play services: the map is replaced by an empty placeholder.
            Box(Modifier.fillMaxSize().testTag("map_placeholder"))
        }

        // Top: tabs, search, chips, messages
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabBar(
                tabs = ui.tabs,
                activeId = ui.activeId,
                onSelect = tabsViewModel::onSelectTab,
                onClose = tabsViewModel::onCloseTab,
                onRename = tabsViewModel::renameTab,
                onAdd = tabsViewModel::onNewTab,
                menu = listOf(
                    MenuEntry(R.string.menu_my_places, "menu_my_places", navigation.onOpenMyPlaces),
                    MenuEntry(R.string.menu_saved, "menu_saved", navigation.onOpenSaved),
                    MenuEntry(R.string.menu_data_sync, "menu_data_sync", navigation.onOpenDataSync),
                    MenuEntry(R.string.menu_request_log, "menu_request_log", navigation.onOpenRequestLog),
                    MenuEntry(R.string.menu_settings, "menu_settings", navigation.onOpenSettings),
                ),
            )
            if (runtime.nearbyPanelOpen) {
                NearbyPanel(
                    tab = tab,
                    anchorCandidates = runtime.anchorCandidates,
                    searching = runtime.searching,
                    myPlaces = ui.myPlaces,
                    onWhatChange = tabsViewModel::onWhatChange,
                    onWhereChange = tabsViewModel::onWhereChange,
                    onSubmit = tabsViewModel::onNearbySubmit,
                    onRadius = tabsViewModel::onRadiusSelected,
                    onUseSelected = tabsViewModel::onUseSelectedAsAnchor,
                    onUsePin = tabsViewModel::onUsePinAsAnchor,
                    onUseMyLocation = tabsViewModel::onUseMyLocationAsAnchor,
                    onUseMyPlace = tabsViewModel::onUseMyPlaceAsAnchor,
                    onPickCandidate = tabsViewModel::onAnchorCandidateSelected,
                    onClose = tabsViewModel::onCloseNearbyPanel,
                )
            } else if (request == null && !hasGoogleKey) {
                // No key: search and routes are not offered at all; one card leads to the setup instead.
                NoKeyCard(onSetup = navigation.onOpenSetup)
            } else if (request == null) {
                // While a route is open its panel takes this place (like Google Maps' directions view).
                SearchBox(
                    query = tab.search.query,
                    focused = runtime.searchFocused,
                    suggestions = runtime.suggestions,
                    history = ui.history,
                    onQueryChange = tabsViewModel::onQueryChange,
                    onFocusChange = tabsViewModel::onSearchFocusChange,
                    onSubmit = tabsViewModel::onSubmit,
                    onClear = tabsViewModel::onClear,
                    onSuggestionClick = tabsViewModel::onSuggestionClick,
                    onHistoryClick = tabsViewModel::onHistoryClick,
                    onClearHistory = tabsViewModel::onClearHistory,
                    onOpenNearby = tabsViewModel::onOpenNearbyPanel,
                )
                val showChips = runtime.searchFocused || (runtime.results.isEmpty() && !runtime.sheetVisible)
                if (showChips) {
                    PinnedChips(
                        pinned = ui.pinnedPlaces,
                        allPlaces = ui.myPlaces,
                        onGoTo = tabsViewModel::onGoToMyPlace,
                        onGoFrom = tabsViewModel::onGoFromMyPlace,
                        onShow = tabsViewModel::onShowMyPlace,
                        onGoHome = tabsViewModel::onGoHome,
                    )
                }
            }
            if (permissionDenied && !hasLocation) {
                LocationPermissionHint(
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    onDismiss = { permissionDenied = false },
                )
            }
            // The result tiles are hidden by a place sheet, a route view or a route list while results exist:
            // one chip gets the user back to them (the results are kept in memory meanwhile).
            if (runtime.results.isNotEmpty() && follow == null &&
                (runtime.sheetVisible || request != null || routeList != null)
            ) {
                ResultsBackChip(
                    label = tab.search.query.trim().ifEmpty { stringResource(R.string.results_back_default) },
                    count = runtime.results.size,
                    onClick = {
                        routeList = null
                        pickerSlot = null
                        tabsViewModel.onBackToResults()
                    },
                )
            }
            runtime.error?.let { ErrorBanner(errorText(it)) }
            if (runtime.noResults) {
                Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 4.dp) {
                    Text(stringResource(R.string.search_no_results), Modifier.padding(12.dp))
                }
            }
            val activeFollow = follow
            val activeSlot = pickerSlot
            // Picker history: past searches, then the places used as route ends (requests only). One entry per place.
            val pickerHistory = remember(ui.history, routeHistory) {
                val searches = ui.history.map { PickerHistoryItem("s-${it.id}", it.text, it.placeId) }
                val ends = routeHistory.flatMap { listOfNotNull(it.request.from, it.request.to) }
                    .filterIsInstance<RouteEndpoint.AtPlace>()
                    .map { PickerHistoryItem("r-" + (it.ref.placeId ?: it.ref.name), it.ref.name, it.ref.placeId, it.ref) }
                (searches + ends).distinctBy { it.placeId ?: it.text }
            }
            @Composable fun PickerPanel(slot: EndpointSlot) {
                    EndpointPickerPanel(
                        slot = slot,
                        myPlaces = ui.myPlaces,
                        favorites = ui.favorites,
                        selectedPlace = runtime.selected,
                        pin = tab.pin,
                        history = pickerHistory,
                        near = tab.camera.target,
                        suggest = routeViewModel::suggestPlaces,
                        resolve = routeViewModel::resolvePlace,
                        onShowDetails = { placeId ->
                            pickerSlot = null
                            detailsFromPicker = true
                            tabsViewModel.onShowPlaceDetails(placeId)
                        },
                        onPick = { endpoint ->
                            pickerSlot = null
                            if (slot == EndpointSlot.VIA) {
                                // 経由地を指定: the same path as 「経由する」 on a result (memory only, ✕ removes it).
                                (endpoint as? RouteEndpoint.AtPlace)?.ref?.let { ref ->
                                    val stop = ViaStop(ref.placeId ?: "${ref.coord.lat},${ref.coord.lng}", ref.name, ref.coord)
                                    if (follow != null) routeViewModel.followViaStop(stop) else routeViewModel.addViaStopAt(ui.activeId, stop)
                                    routeSheetHidden = false
                                }
                                return@EndpointPickerPanel
                            }
                            editRoute { r ->
                                // A goal picked first gets 現在地 as the start, so the route can run at once.
                                (if (slot == EndpointSlot.FROM) r.copy(from = endpoint) else r.copy(to = endpoint, from = r.from ?: RouteEndpoint.MyLocation))
                                    .copy(chosenPatternKey = null)
                            }
                        },
                        onDismiss = { pickerSlot = null },
                    )
            }
            if (activeFollow != null) {
                FollowBanner(
                    activeFollow, onStop = routeViewModel::stopFollow, onAlongSearch = { alongPanelOpen = true },
                    onSteepTap = routeViewModel::openDetourFromBanner, brisk = brisk, onBriskPause = routeViewModel::toggleBriskPause,
                )
                if (activeSlot == EndpointSlot.VIA) {
                    PickerPanel(activeSlot)
                } else if (alongPanelShown) {
                    AlongRoutePanel(
                        keywords = followAlong?.keywords ?: alongLastKeywords,
                        level = followAlong?.level ?: DetourLevel.NONE,
                        loading = followAlong?.loading == true,
                        errorText = followAlong?.error?.let { errorText(it) },
                        onLevelChange = { routeViewModel.alongSetLevel(ui.activeId, it) },
                        onSearch = { keywords, level -> routeViewModel.alongSearchFollow(keywords, level) },
                        onPickVia = { pickerSlot = EndpointSlot.VIA },
                        onClose = ::closeAlongPanel,
                        // The banner stays visible above it.
                        modifier = Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.4f).dp),
                    )
                }
            } else if (activeSlot != null && request != null) {
                PickerPanel(activeSlot)
            } else if (alongPanelShown && walkSelected && walkRoute != null && routeState != null) {
                AlongRoutePanel(
                    keywords = along?.keywords ?: alongLastKeywords,
                    level = along?.level ?: DetourLevel.NONE,
                    loading = along?.loading == true,
                    errorText = along?.error?.let { errorText(it) },
                    onLevelChange = { routeViewModel.alongSetLevel(ui.activeId, it) },
                    onSearch = { keywords, level ->
                        routeViewModel.alongSearch(ui.activeId, routeState.searchedAtMs, walkRoute, keywords, level)
                    },
                    onPickVia = { pickerSlot = EndpointSlot.VIA },
                    onClose = ::closeAlongPanel,
                )
            } else if (request != null) {
                RoutePanel(
                    modifier = Modifier.onGloballyPositioned { topCoverPx = it.boundsInRoot().bottom.toInt() },
                    resultsKey = routeState?.searchedAtMs ?: 0L,
                    tabId = ui.activeId,
                    request = request,
                    loading = routeState?.loading == true,
                    onEditEndpoint = { pickerSlot = it },
                    onSwap = tabsViewModel::onSwapRoute,
                    onClear = tabsViewModel::onCloseRoute,
                    onMode = { mode -> editRoute { it.copy(time = RouteTimes.withMode(it.time, mode, System.currentTimeMillis())) } },
                    onPickTime = { timeDialogMode = it },
                    onResearch = { routeViewModel.research(ui.activeId) },
                    bookmarked = routeBookmarked,
                    onToggleBookmark = { tabsViewModel.onSetRouteBookmarked(request, !routeBookmarked) },
                    history = routeHistory,
                    onRunHistory = tabsViewModel::onRunRouteHistory,
                    onToggleHistoryBookmark = { tabsViewModel.onSetRouteBookmarked(it.request, !it.bookmarked) },
                    onDeleteHistory = { tabsViewModel.onDeleteRouteHistory(it.id) },
                )
                if (listAlong != null && listAlong.status == AlongStatus.LOADED) {
                    AlongBar(listAlong.keywords, listAlong.level, onClick = { alongPanelOpen = true })
                }
                if (routeSheetHidden && request.isComplete) {
                    androidx.compose.material3.AssistChip(
                        onClick = { routeSheetHidden = false },
                        label = { Text(stringResource(R.string.route_show_list)) },
                    )
                }
            }
        }

        // Bottom: map buttons, then the place sheet / result strip / pin actions
        Column(
            Modifier.fillMaxSize().navigationBarsPadding(),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // While a route view is open the route buttons are hidden: they would sit on the panel and the results.
                if (request == null) Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.Start) {
                    // Icon-only floating buttons (no text), surface-coloured so they read as secondary to the route button.
                    SmallFloatingActionButton(
                        onClick = { routeList = RouteListMode.HISTORY },
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Icon(Icons.Default.History, contentDescription = stringResource(R.string.map_route_history))
                    }
                    SmallFloatingActionButton(
                        onClick = { routeList = RouteListMode.BOOKMARKS },
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Icon(Icons.Default.Bookmarks, contentDescription = stringResource(R.string.map_route_bookmarks))
                    }
                }
                else Spacer(Modifier.width(0.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    FilledIconToggleButton(
                        checked = traffic,
                        onCheckedChange = { mapViewModel.toggleTraffic() },
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(Icons.Default.Traffic, contentDescription = stringResource(R.string.map_traffic))
                    }
                    MyLocationButton(
                        headingUp = headingUp.active,
                        onClick = {
                            if (!hasLocation) {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                )
                                return@MyLocationButton
                            }
                            val fix = follow?.position
                            val outcome = headingUp.tap(follow != null && fix != null, follow?.bearing, cameraState.position.bearing)
                            headingUp = outcome.state
                            when (outcome.action) {
                                HeadingTapAction.CENTER -> scope.launch { moveToMyLocation() }
                                // The heading-up effect below centres the map and turns it.
                                HeadingTapAction.ENTER -> Unit
                                HeadingTapAction.EXIT_NORTH_UP -> scope.launch {
                                    val target = fix?.toGms() ?: cameraState.position.target
                                    val cam = CameraPosition.Builder().target(target).zoom(cameraState.position.zoom).bearing(0f).tilt(0f).build()
                                    cameraState.animate(CameraUpdateFactory.newCameraPosition(cam), HeadingUp.ANIMATION_MS)
                                }
                            }
                        },
                    )
                    // ここからここへ: the standard (56dp) primary floating button, icon only.
                    if (request == null) FloatingActionButton(
                        onClick = tabsViewModel::onOpenEmptyRoute,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(Icons.Default.Directions, contentDescription = stringResource(R.string.map_route_empty))
                    }
                }
            }
            val selected = runtime.selected
            val sheetRequest = request
            when {
                // 快走 result (arrival or 終了): a small card, × / Back close it.
                briskResult != null -> BriskResultCard(
                    briskResult!!, onDismiss = routeViewModel::dismissBriskResult, modifier = Modifier.padding(bottom = 16.dp),
                    onOpenHistory = navigation.onOpenBriskHistory,
                )
                // 「この坂を迂回」: a small card in the bottom slot (in follow mode instead of the along strip, in the preview instead of the route sheet).
                detour != null -> HillDetourCard(
                    detour!!, onApply = routeViewModel::applyDetour, onDismiss = routeViewModel::dismissDetour,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                follow != null -> if (followNow != null && followAlong?.status == AlongStatus.LOADED) {
                    val followPos = followNow.position
                    val pendingStops = followNow.progress?.pendingStops.orEmpty()
                    AlongResultStrip(
                        state = followAlong,
                        stale = AlongStaleness.isStale(followAlong.origin, followPos, followAlong.searchedAtMs, nowMs),
                        selectedId = followSelectedId,
                        onSelect = { followSelectedId = it.id },
                        onVia = routeViewModel::followVia,
                        onLevel = { routeViewModel.alongSetLevel(ui.activeId, it) },
                        // Opens the panel with the same keywords and searches again from here (its spinner and errors show there).
                        onRefresh = {
                            alongPanelOpen = true
                            routeViewModel.alongSearchFollow(followAlong.keywords, followAlong.level)
                        },
                        onClose = { routeViewModel.alongClear(ui.activeId) },
                        onChangeKeywords = { alongPanelOpen = true },
                        viaIds = followAlong.candidates.map { it.place }.filter { pl -> pendingStops.any { it.coord.distanceTo(pl.location) < 5.0 } }.map { it.id }.toSet(),
                        viaBusy = followNow.rerouting,
                        viaFailed = followNow.rerouteFailed,
                    )
                }
                routeList != null -> key(routeList) { RouteListSheet(
                    title = stringResource(
                        if (routeList == RouteListMode.HISTORY) R.string.route_history_title else R.string.route_bookmarks_title,
                    ),
                    entries = if (routeList == RouteListMode.HISTORY) routeHistory else ui.bookmarkedRoutes,
                    emptyText = stringResource(
                        if (routeList == RouteListMode.HISTORY) R.string.route_history_empty else R.string.route_bookmarks_empty,
                    ),
                    onRun = { entry ->
                        routeList = null
                        tabsViewModel.onRunRouteHistory(entry)
                    },
                    onToggleBookmark = { tabsViewModel.onSetRouteBookmarked(it.request, !it.bookmarked) },
                    onDelete = { tabsViewModel.onDeleteRouteHistory(it.id) },
                    places = if (routeList == RouteListMode.HISTORY) {
                        // 履歴: recent searches. Tapping runs the search again, the same as the search bar's history.
                        ui.searchHistory.map { entry ->
                            SheetPlace(
                                key = entry.id,
                                name = entry.text,
                                address = null,
                                onOpen = {
                                    routeList = null
                                    tabsViewModel.onHistoryClick(entry)
                                },
                                onDelete = { tabsViewModel.onDeleteSearchHistory(entry.id) },
                            )
                        }
                    } else {
                        // ブックマーク: favorite places. Tapping shows the place on the map, as favorites do elsewhere.
                        ui.favorites.map { fav ->
                            SheetPlace(
                                key = fav.id,
                                name = fav.name,
                                address = fav.address,
                                onOpen = {
                                    routeList = null
                                    tabsViewModel.onShowPlaceRef(fav.toRef())
                                },
                                onDelete = { tabsViewModel.onDeleteFavorite(fav.id) },
                            )
                        }
                    },
                    placesEmptyText = stringResource(
                        if (routeList == RouteListMode.HISTORY) R.string.route_list_places_history_empty
                        else R.string.route_list_places_bookmark_empty,
                    ),
                    onClose = { routeList = null },
                ) }
                // A long press while a walking route is open: the pin card with 「ここを経由」 takes the route sheet's place
                // until the pin is cleared (the pin card is never reachable behind the sheet otherwise).
                sheetRequest != null && routeState != null && !routeSheetHidden && tab.pin != null && walkSelected &&
                    routeState.status == io.github.nianztianp.yurusaka.ui.route.RouteStatus.LOADED -> key(tab.pin) {
                    val pin = tab.pin
                    PinCard(
                        onSearchNear = tabsViewModel::onPinSearchNear,
                        onGoTo = tabsViewModel::onPinGoTo,
                        onGoFrom = tabsViewModel::onPinGoFrom,
                        onAddToMyPlaces = { addPinToMyPlaces = true },
                        onClear = tabsViewModel::onClearPin,
                        onViaHere = {
                            tabsViewModel.onClearPin()
                            routeViewModel.addManualVia(ui.activeId, pin)
                        },
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
                sheetRequest != null && routeState != null && !routeSheetHidden &&
                    (routeState.status != io.github.nianztianp.yurusaka.ui.route.RouteStatus.IDLE) -> Column(
                    // The whole bottom stack (ルート沿い results + route sheet) covers the map.
                    Modifier.onGloballyPositioned { bottomCoverPx = (rootHeightPx - it.boundsInRoot().top).toInt().coerceAtLeast(0) },
                ) {
                    if (alongSheetVisible && listAlong != null) {
                        AlongResultsSheet(
                            state = listAlong,
                            onLevel = { routeViewModel.alongSetLevel(ui.activeId, it) },
                            onOpen = tabsViewModel::onResultClick,
                            onClose = { routeViewModel.alongClear(ui.activeId) },
                            onChangeKeywords = { alongPanelOpen = true },
                            viaIds = viaIds,
                            viaBusy = routeState.viaLoading,
                            viaFailed = routeState.viaFailed,
                            onVia = { routeViewModel.addViaStop(ui.activeId, it) },
                        )
                    }
                    RouteSheet(
                    request = sheetRequest,
                    state = routeState,
                    transitSuggestMin = routeSettings.transitSuggestMin,
                    collapsed = routeSheetCollapsed,
                    onCollapsedChange = { routeSheetCollapsed = it },
                    brisk = routeSettings.brisk,
                    nowMs = nowMs,
                    actions = RouteSheetActions(
                        onSelect = tabsViewModel::onChooseRoutePattern,
                        onResearch = { routeViewModel.research(ui.activeId) },
                        onFollow = {
                            alongPanelOpen = false
                            routeViewModel.alongClear(ui.activeId)
                            routeViewModel.startFollow(ui.activeId, it)
                        },
                        onBrisk = { route, mode ->
                            alongPanelOpen = false
                            routeViewModel.alongClear(ui.activeId)
                            routeViewModel.startBrisk(ui.activeId, route, mode)
                            askNotificationsForBrisk()
                        },
                        onAlongSearch = {
                            // The panel opens at the top; the sheet shrinks so the two do not overlap.
                            routeSheetCollapsed = true
                            alongPanelOpen = true
                        },
                        onSelectWalk = { routeViewModel.selectWalk(ui.activeId, it) },
                        onShowHiddenWalks = { routeViewModel.showHiddenWalks(ui.activeId) },
                        onShowFarWalk = { routeViewModel.showFarWalk(ui.activeId) },
                        onOpenMaps = { GoogleMapsLauncher.openHandoff(context, it) },
                        onOpenWebView = navigation.onOpenMapsWeb,
                        onOpenYahoo = { GoogleMapsLauncher.openPreferNativeApp(context, it) },
                        onRemoveStop = { routeViewModel.removeViaStop(ui.activeId, it) },
                        onSelectManualVia = { routeViewModel.selectManualVia(ui.activeId) },
                        onRemoveManualVia = { routeViewModel.removeManualVia(ui.activeId) },
                    ),
                    )
                }
                runtime.sheetVisible -> key(ui.activeId) {
                    PlaceSheet(
                        place = selected,
                        loading = runtime.detailsLoading,
                        isFavorite = selected != null && selected.id in ui.favoriteIds,
                        initialScrollPx = tab.scroll.sheetScrollPx,
                        photoUrl = { tabsViewModel.photoUrl(it.name) },
                        onClose = tabsViewModel::onDismissSheet,
                        onToggleFavorite = { selected?.let(tabsViewModel::onToggleFavorite) },
                        onSearchNear = { selected?.let(tabsViewModel::onSearchNearPlace) },
                        onAddToMyPlaces = { addToMyPlaces = selected },
                        onAddToList = { addToListFor = selected },
                        onGoTo = { selected?.let(tabsViewModel::onGoTo) },
                        onGoFrom = { selected?.let(tabsViewModel::onGoFrom) },
                        onScrolled = { tabsViewModel.onSheetScrolled(ui.activeId, it) },
                        // 経由する only for a place from the ルート沿い results of the walking route on screen.
                        onVia = selected?.takeIf { s -> along?.candidates?.any { it.place.id == s.id } == true }?.let { place ->
                            {
                                routeViewModel.addViaStop(ui.activeId, place)
                                tabsViewModel.onDismissSheet()
                                routeSheetHidden = false
                            }
                        },
                        viaAdded = selected != null && selected.id in viaIds,
                        viaBusy = routeState?.viaLoading == true,
                    )
                }
                runtime.results.isNotEmpty() -> key(ui.activeId) {
                    ResultCards(
                        results = runtime.results,
                        snapshotSavedAtMs = if (runtime.fromSnapshot) runtime.snapshotSavedAtMs else null,
                        refreshing = runtime.searching,
                        initialIndex = tab.scroll.resultsIndex,
                        initialOffsetPx = tab.scroll.resultsOffsetPx,
                        onClick = tabsViewModel::onResultClick,
                        onOpenInNewTab = tabsViewModel::onOpenInNewTab,
                        onScrolled = { index, offset -> tabsViewModel.onResultsScrolled(ui.activeId, index, offset) },
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
                tab.pin != null -> PinCard(
                    onSearchNear = tabsViewModel::onPinSearchNear,
                    onGoTo = tabsViewModel::onPinGoTo,
                    onGoFrom = tabsViewModel::onPinGoFrom,
                    onAddToMyPlaces = { addPinToMyPlaces = true },
                    onClear = tabsViewModel::onClearPin,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
        }
    }

    timeDialogMode?.let { mode ->
        if (request != null) {
            RouteTimeDialog(
                initial = request.time,
                initialMode = mode,
                nowMs = System.currentTimeMillis(),
                onConfirm = { time ->
                    timeDialogMode = null
                    editRoute { it.copy(time = time) }
                },
                onDismiss = { timeDialogMode = null },
            )
        }
    }

    addToListFor?.let { place ->
        // Read the place's lists live so 「追加済み」 appears as soon as an add lands.
        AddToListDialog(
            place = place,
            lists = ui.lists,
            onPick = { list -> tabsViewModel.onAddToList(place, list.id) },
            onCreate = { name -> tabsViewModel.onCreateListWith(place, name) },
            onDismiss = { addToListFor = null },
        )
    }
    addToMyPlaces?.let { place ->
        AddToMyPlacesDialog(
            placeName = place.name,
            onDismiss = { addToMyPlaces = null },
            onConfirm = { label, pinned ->
                tabsViewModel.onAddToMyPlaces(place, label, pinned)
                addToMyPlaces = null
            },
        )
    }
    if (addPinToMyPlaces) {
        AddToMyPlacesDialog(
            placeName = stringResource(R.string.pin_title),
            onDismiss = { addPinToMyPlaces = false },
            onConfirm = { label, pinned ->
                tabsViewModel.onAddPinToMyPlaces(label, pinned)
                addPinToMyPlaces = false
            },
        )
    }
}

/** 「◀ まいばすけっと 12件」: back to the search result tiles while a place or a route is open. */
@Composable
internal fun ResultsBackChip(label: String, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.AssistChip(
        onClick = onClick,
        modifier = modifier.testTag("results_back_chip"),
        label = {
            Text(
                stringResource(R.string.results_back, label, count),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        },
        colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

/** Shown after the location permission was refused: the system dialog may not appear again, so point to the app settings. */
@Composable
internal fun LocationPermissionHint(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 4.dp, color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.location_permission_denied), style = MaterialTheme.typography.bodyMedium)
            Row {
                TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.location_permission_open_settings)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_ok)) }
            }
        }
    }
}

@Composable
private fun errorText(error: SearchError): String = when (error) {
    SearchError.KeyMissing -> stringResource(R.string.error_key_missing)
    SearchError.Network -> stringResource(R.string.error_network)
    is SearchError.Api ->
        if (error.status.isNullOrBlank()) stringResource(R.string.error_api, error.httpCode)
        else stringResource(R.string.error_api_status, error.httpCode, error.status)
    SearchError.AnchorNotFound -> stringResource(R.string.error_anchor_not_found)
    SearchError.NoLocation -> stringResource(R.string.error_no_location)
    SearchError.NoAnchor -> stringResource(R.string.error_no_anchor)
}

/** Shown instead of the search box while the user's Google key is missing (the map itself still works). */
@Composable
private fun NoKeyCard(onSetup: () -> Unit) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().testTag("no_key_card"),
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.no_key_banner), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = onSetup) { Text(stringResource(R.string.no_key_banner_action)) }
        }
    }
}

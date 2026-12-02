package io.github.nianztianp.yurusaka.ui

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.ui.map.LocalMapEnabled
import io.github.nianztianp.yurusaka.ui.map.MapNavigation
import io.github.nianztianp.yurusaka.ui.map.MapScreen
import io.github.nianztianp.yurusaka.ui.route.RouteStatus
import io.github.nianztianp.yurusaka.ui.tabs.TabsViewModel
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The route view and its history, driven through the real Back dispatcher. Back in the route view leaves it (the
 * plain map again) and the request stays in the route history; the history and bookmark buttons list it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class RouteBackTest {
    // Order matters: the temp folder outermost, then the graph (closed last), then the Compose rule, so the screen is disposed before the DB closes.
    @get:Rule(order = 0) val tmp = TemporaryFolder()
    @get:Rule(order = 1) val graphCloser: org.junit.rules.ExternalResource = object : org.junit.rules.ExternalResource() {
        override fun after() { if (::graph.isInitialized) graph.close() }
    }
    @get:Rule(order = 2) val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var graph: TestGraph
    private lateinit var tabs: TabsViewModel

    private val shinjuku = RouteRequest(
        RouteEndpoint.AtPlace(PlaceRef("p-shinjuku", "新宿駅", LatLng(35.690, 139.700))),
        RouteEndpoint.AtPlace(PlaceRef("p-takadanobaba", "高田馬場駅", LatLng(35.713, 139.704))),
    )

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        graph = TestGraph(app, tmp.root)
        // Saved Google places come back by place id (PlaceStorage): the stand-in for Place Details knows these.
        listOf(
            PlaceRef("p-shinjuku", "新宿駅", LatLng(35.690, 139.700)),
            PlaceRef("p-takadanobaba", "高田馬場駅", LatLng(35.713, 139.704)),
            PlaceRef("p-x", "渋谷駅", LatLng(35.66, 139.70)),
        ).forEach { graph.knownPlaces[it.placeId!!] = it }
        tabs = graph.tabsViewModel()
        rule.setContent {
            CompositionLocalProvider(LocalMapEnabled provides false) {
                YurusakaTheme {
                    MapScreen(
                        navigation = MapNavigation({}, {}, {}, {}, {}, {}),
                        mapViewModel = graph.mapViewModel(),
                        tabsViewModel = tabs,
                        routeViewModel = graph.routeViewModel(),
                    )
                }
            }
        }
        rule.waitUntil(5_000) { count("新しいタブ") > 0 }
    }


    private fun historyNow(): List<RouteHistoryEntry> = runBlocking { graph.userData.routeHistory.first() }

    @Test
    fun backInTheRouteViewLeavesItAndKeepsTheRequestInHistory() {
        rule.runOnUiThread { tabs.onUpdateRoute(shinjuku) }
        rule.waitUntil(5_000) { count("出発地") > 0 && historyNow().isNotEmpty() }
        assertNotNull(tabs.state.value.tab.route)

        // The results sheet (here: the no-key error) collapses first, then the route view is left.
        rule.runOnUiThread { (rule.activity).onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertNotNull(tabs.state.value.tab.route)
        rule.runOnUiThread { (rule.activity).onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertNull(tabs.state.value.tab.route)
        assertEquals(0, count("出発地")) // the route panel is gone
        assertEquals(listOf(RouteHistoryEntry.idFor(shinjuku)), historyNow().map { it.id })
    }

    /**
     * Tapping a history row restores the saved request into the panel (mode, saved time, chosen pattern) and starts the
     * search through the normal request path, the same as ここへ行く. No NAVITIME response is stored, so the results come
     * from a new search. Without a NAVITIME key the search fails at once, which shows that it was requested.
     */
    @Test
    fun theHistoryButtonRestoresTheRequestAndStartsASearch() {
        val saved = shinjuku.copy(time = RouteTime(RouteTimeMode.DEPART_AT, 4_000_000_000_000L), chosenPatternKey = "pattern-1")
        runBlocking { graph.userData.recordRoute(saved) }
        rule.onNodeWithContentDescription("ルートの履歴").performClick()
        rule.onNodeWithText("新宿駅 → 高田馬場駅").assertExists()
        rule.onNodeWithText("新宿駅 → 高田馬場駅").performClick()
        rule.waitUntil(5_000) { tabs.state.value.tab.route != null }
        val id = tabs.state.value.activeId
        rule.waitUntil(5_000) { graph.controller.states.value[id]?.status != RouteStatus.IDLE }
        val state = graph.controller.states.value[id]
        assertEquals(saved.from, state?.request?.from)
        assertEquals(saved.time, state?.request?.time)
        assertEquals("pattern-1", state?.request?.chosenPatternKey)
    }

    /** Regression: the 出発/到着 chip opens the time dialog (it did nothing before). */
    @Test
    fun tappingTheArriveChipOpensTheTimeDialog() {
        rule.runOnUiThread { tabs.onUpdateRoute(shinjuku) }
        rule.waitUntil(5_000) { count("到着") > 0 }
        rule.onNodeWithText("到着").performClick()
        rule.waitUntil(5_000) { count("設定") > 0 }
        rule.onNodeWithText("設定").assertExists()
    }

    @Test
    fun theBookmarkButtonListsOnlyBookmarkedRoutes() {
        runBlocking {
            graph.userData.recordRoute(shinjuku)
            graph.userData.recordRoute(RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(PlaceRef("p-x", "渋谷駅", LatLng(35.66, 139.70)))))
            graph.userData.setRouteBookmarked(shinjuku, true)
        }
        rule.onNodeWithContentDescription("ブックマークしたルート").performClick()
        rule.waitUntil(5_000) { count("新宿駅 → 高田馬場駅") > 0 }
        assertEquals(0, count("現在地 → 渋谷駅"))
    }

    /** Back order: the results sheet collapses first; only the next Back leaves the route view. */
    @Test
    fun backCollapsesTheResultsSheetBeforeLeavingTheRouteView() {
        rule.runOnUiThread { tabs.onUpdateRoute(shinjuku) }
        rule.waitUntil(5_000) { count("経路を検索") > 0 }
        rule.waitUntil(5_000) { descCount("ルート一覧を小さくする") > 0 }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("ルート一覧を開く").assertExists()
        assertNotNull(tabs.state.value.tab.route) // the route view is still open
        rule.onNodeWithText("出発地").assertExists()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertNull(tabs.state.value.tab.route)
    }

    /** The bottom-left history/bookmark buttons and the ここからここへ button are hidden while a route view is open. */
    @Test
    fun routeButtonsAreHiddenWhileTheRouteViewIsOpen() {
        rule.onNodeWithContentDescription("ルートの履歴").assertExists()
        rule.runOnUiThread { tabs.onUpdateRoute(shinjuku) }
        rule.waitUntil(5_000) { count("経路を検索") > 0 }
        rule.onAllNodesWithContentDescription("ルートの履歴").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("ここからここへ").assertCountEquals(0)
    }

    /** Back with only the pin card showing clears the pin (the same as ピンを消す), before the app would exit. */
    @Test
    fun backClearsAMapPinWhenNothingElseIsOpen() {
        rule.runOnUiThread { tabs.onMapLongClick(LatLng(35.70, 139.70)) }
        rule.waitUntil(5_000) { count("ピンを消す") > 0 }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertNull(tabs.state.value.tab.pin)
        rule.onAllNodesWithText("ピンを消す").assertCountEquals(0)
    }

    /**
     * Regression (0.3.8): with a route to X on screen, opening X's place sheet hides the route view; 「ここへ行く」 for
     * the same X changed nothing (same trip key) and the sheet stayed. It must close the place sheet and show the route
     * view again (no new route search is needed for an unchanged trip).
     */
    @Test
    fun goToTheSameDestinationClosesThePlaceSheetAndShowsTheRoute() {
        val place = UiFixtures.place()
        val toPlace = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(PlaceRef(place.id, place.name, place.location)))
        rule.runOnUiThread { tabs.onUpdateRoute(toPlace) }
        rule.waitUntil(5_000) { count("経路を検索") > 0 }
        rule.runOnUiThread { tabs.onResultClick(place) }
        rule.waitUntil(5_000) { count("ルート一覧を表示") > 0 }
        assertNotNull(tabs.state.value.runtime.selected)

        rule.runOnUiThread { tabs.onGoTo(place) }
        rule.waitUntil(5_000) { count("ルート一覧を表示") == 0 }
        assertNull(tabs.state.value.runtime.selected)
        assertNotNull(tabs.state.value.tab.route)
        rule.onNodeWithContentDescription("ルート一覧を小さくする").assertExists()
    }

    private fun descCount(description: String) = rule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().size

    private fun count(text: String, substringMatch: Boolean = false) =
        rule.onAllNodesWithText(text, substring = substringMatch).fetchSemanticsNodes().size
}

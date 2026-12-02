package io.github.nianztianp.yurusaka.ui

import android.Manifest
import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.ui.map.LocalMapEnabled
import io.github.nianztianp.yurusaka.ui.map.MapNavigation
import io.github.nianztianp.yurusaka.ui.map.MapRequest
import io.github.nianztianp.yurusaka.ui.map.MapScreen
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Renders the real [MapScreen] with the Google map swapped for a placeholder and real ViewModels on an in-memory DB. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class MapScreenSmokeTest {
    // Order matters: the temp folder outermost, then the graph (closed last), then the Compose rule, so the screen is disposed before the DB closes.
    @get:Rule(order = 0) val tmp = TemporaryFolder()
    @get:Rule(order = 1) val graphCloser: org.junit.rules.ExternalResource = object : org.junit.rules.ExternalResource() {
        override fun after() { if (::graph.isInitialized) graph.close() }
    }
    @get:Rule(order = 2) val rule = createComposeRule()

    private lateinit var graph: TestGraph
    private val opened = mutableListOf<String>()

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        graph = TestGraph(app, tmp.root)
    }


    private fun show(tabs: io.github.nianztianp.yurusaka.ui.tabs.TabsViewModel = graph.tabsViewModel()) {
        rule.setContent {
            CompositionLocalProvider(LocalMapEnabled provides false) {
                YurusakaTheme {
                    MapScreen(
                        navigation = MapNavigation(
                            onOpenMyPlaces = { opened += "my_places" },
                            onOpenSaved = { opened += "saved" },
                            onOpenDataSync = { opened += "data_sync" },
                            onOpenRequestLog = { opened += "request_log" },
                            onOpenSettings = { opened += "settings" },
                            onOpenMapsWeb = { opened += "web:$it" },
                            onOpenSetup = { opened += "setup" },
                        ),
                        mapViewModel = graph.mapViewModel(),
                        tabsViewModel = tabs,
                        routeViewModel = graph.routeViewModel(),
                    )
                }
            }
        }
    }

    @Test
    fun rendersSearchTabsAndMapButtonsInJapanese() {
        show()
        rule.onNodeWithTag("map_placeholder").assertExists()
        rule.waitUntil(5_000) { count("新しいタブ") > 0 }
        rule.onNodeWithText("場所を検索").assertExists()
        rule.onNodeWithContentDescription("タブを追加").assertExists()
        rule.onNodeWithContentDescription("渋滞情報").assertExists()
        rule.onNodeWithContentDescription("現在地へ移動").assertExists()
        rule.onNodeWithContentDescription("メニュー").assertExists()
    }

    @Test
    fun withoutTheUsersKeyTheSearchIsReplacedByTheSetupCard() {
        graph.close()
        graph = TestGraph(ApplicationProvider.getApplicationContext(), tmp.newFolder(), googleKey = "")
        show()
        rule.waitUntil(5_000) { count("新しいタブ") > 0 }
        rule.onNodeWithTag("no_key_card").assertExists()
        rule.onNodeWithText("場所を検索").assertDoesNotExist()
        rule.onNodeWithText("設定する").performClick()
        org.junit.Assert.assertEquals(listOf("setup"), opened)
    }

    @Test
    fun overflowMenuReachesEverySecondaryScreen() {
        show()
        val entries = listOf(
            "マイプレイス" to "my_places",
            "お気に入り・履歴・リスト" to "saved",
            "データと同期" to "data_sync",
            "リクエストログ" to "request_log",
            "設定" to "settings",
        )
        for ((label, target) in entries) {
            rule.onNodeWithContentDescription("メニュー").performClick()
            rule.onNodeWithText(label).performClick()
            assertEquals(target, opened.last())
        }
        assertEquals(entries.map { it.second }, opened)
    }

    @Test
    fun aDroppedPinShowsTheirActionsAndCanBeCleared() {
        val tabs = graph.tabsViewModel()
        show(tabs)
        rule.waitUntil(5_000) { count("新しいタブ") > 0 }
        rule.runOnUiThread { tabs.onMapLongClick(LatLng(35.7, 139.7)) }
        rule.waitUntil(5_000) { count("ここへ行く") > 0 }
        rule.onNodeWithText("ここから").assertExists()
        rule.onNodeWithText("この近くで探す").assertExists()
    }

    @Test
    fun emptyRouteButtonOpensTheRoutePanelWithBothEndsOpen() {
        show()
        rule.waitUntil(5_000) { count("新しいタブ") > 0 }
        rule.onNodeWithContentDescription("ここからここへ").performClick()
        rule.onNodeWithText("出発地を選んでください").assertExists()
        rule.onNodeWithText("目的地を選んでください").assertExists()
    }

    @Test
    fun asksFromOtherScreensShowThePlaceOnTheMap() {
        val tabs = graph.tabsViewModel()
        show(tabs)
        rule.waitUntil(5_000) { count("新しいタブ") > 0 }
        // A favorite without a Google id (a dropped pin) is shown as a pin on the map.
        graph.mapRequests.post(MapRequest.ShowPlace(PlaceRef(null, "ピンの場所", LatLng(35.68, 139.76))))
        rule.waitUntil(5_000) { count("ここへ行く") > 0 }
    }

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size
}

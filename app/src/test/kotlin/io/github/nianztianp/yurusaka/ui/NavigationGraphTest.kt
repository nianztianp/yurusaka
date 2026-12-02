package io.github.nianztianp.yurusaka.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.compose.ui.platform.LocalContext
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The real navigation graph with stub screens: every destination is reachable from the map and Back returns to it. */
@RunWith(RobolectricTestRunner::class)
class NavigationGraphTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var nav: TestNavHostController

    private fun show() {
        val stubs = Screens(
            map = { n ->
                Column {
                    Text("MAP")
                    Button(onClick = n.onOpenMyPlaces) { Text("go-my-places") }
                    Button(onClick = n.onOpenSaved) { Text("go-saved") }
                    Button(onClick = n.onOpenDataSync) { Text("go-data-sync") }
                    Button(onClick = n.onOpenRequestLog) { Text("go-request-log") }
                    Button(onClick = n.onOpenSettings) { Text("go-settings") }
                    Button(onClick = { n.onOpenMapsWeb("https://www.google.com/maps/dir/?a=1&b=2") }) { Text("go-web") }
                    Button(onClick = { n.onOpenMapsWeb(REAL_TIMED_URL) }) { Text("go-web-real") }
                    Button(onClick = { n.onOpenMapsWeb(REAL_PERCENT_URL) }) { Text("go-web-percent") }
                }
            },
            mapsWeb = { url, back -> Column { Text("WEB $url"); Button(onClick = back) { Text("back-web") } } },
            myPlaces = { back -> Column { Text("MY_PLACES"); Button(onClick = back) { Text("back-my-places") } } },
            saved = { back, showOnMap -> Column { Text("SAVED"); Button(onClick = back) { Text("back-saved") }; Button(onClick = showOnMap) { Text("show-on-map") } } },
            dataSync = { back -> Column { Text("DATA_SYNC"); Button(onClick = back) { Text("back-data-sync") } } },
            requestLog = { back -> Column { Text("REQUEST_LOG"); Button(onClick = back) { Text("back-request-log") } } },
            settings = { back, sync, log, _, _, _ ->
                Column {
                    Text("SETTINGS"); Button(onClick = back) { Text("back-settings") }
                    Button(onClick = sync) { Text("settings-sync") }; Button(onClick = log) { Text("settings-log") }
                }
            },
        )
        rule.setContent {
            nav = TestNavHostController(LocalContext.current).apply { navigatorProvider.addNavigator(ComposeNavigator()) }
            YurusakaNavHost(nav, stubs)
        }
    }

    @Test
    fun everyMenuDestinationOpensAndBackReturnsToTheMap() {
        show()
        val cases = listOf(
            Triple("go-my-places", "MY_PLACES", Destinations.MY_PLACES),
            Triple("go-saved", "SAVED", Destinations.SAVED),
            Triple("go-data-sync", "DATA_SYNC", Destinations.DATA_SYNC),
            Triple("go-request-log", "REQUEST_LOG", Destinations.REQUEST_LOG),
            Triple("go-settings", "SETTINGS", Destinations.SETTINGS),
        )
        assertEquals(Destinations.MENU_TARGETS.toSet(), cases.map { it.third }.toSet())
        for ((button, marker, route) in cases) {
            rule.onNodeWithText(button).performClick()
            rule.onNodeWithText(marker).assertExists()
            assertEquals(route, nav.currentDestination?.route)
            rule.runOnUiThread { nav.popBackStack() } // system Back
            rule.onNodeWithText("MAP").assertExists()
            assertEquals(Destinations.MAP, nav.currentDestination?.route)
        }
    }

    @Test
    fun settingsLinksToDataSyncAndRequestLogAndBackGoesStepByStep() {
        show()
        rule.onNodeWithText("go-settings").performClick()
        rule.onNodeWithText("settings-log").performClick()
        rule.onNodeWithText("REQUEST_LOG").assertExists()
        rule.onNodeWithText("back-request-log").performClick()
        rule.onNodeWithText("SETTINGS").assertExists()
        rule.onNodeWithText("settings-sync").performClick()
        rule.onNodeWithText("DATA_SYNC").assertExists()
        rule.onNodeWithText("back-data-sync").performClick()
        rule.onNodeWithText("back-settings").performClick()
        rule.onNodeWithText("MAP").assertExists()
    }

    @Test
    fun openingAPlaceFromSavedPopsBackToTheMapInOneStep() {
        show()
        rule.onNodeWithText("go-saved").performClick()
        rule.onNodeWithText("show-on-map").performClick()
        rule.onNodeWithText("MAP").assertExists()
        assertEquals(Destinations.MAP, nav.currentDestination?.route)
        assertEquals(1, nav.currentBackStack.value.count { it.destination.route != null })
    }

    @Test
    fun webHandoffUrlSurvivesRouteEncoding() {
        show()
        rule.onNodeWithText("go-web").performClick()
        rule.onNodeWithText("WEB https://www.google.com/maps/dir/?a=1&b=2").assertExists()
        rule.onNodeWithText("back-web").performClick()
        rule.onNodeWithText("MAP").assertExists()
    }

    @Test
    fun realHandoffUrlsReachTheWebScreenUnchanged() {
        show()
        for ((button, url) in listOf("go-web-real" to REAL_TIMED_URL, "go-web-percent" to REAL_PERCENT_URL)) {
            rule.onNodeWithText(button).performClick()
            rule.onNodeWithText("WEB $url").assertExists()
            rule.onNodeWithText("back-web").performClick()
        }
    }

    private companion object {
        /** The time form of design §7.7: `!`, `=` and a query after the path. */
        val REAL_TIMED_URL = io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsUrls.transitWithTime(
            io.github.nianztianp.yurusaka.core.model.LatLng(35.6553, 139.6985),
            io.github.nianztianp.yurusaka.core.model.LatLng(35.7131, 139.7035),
            io.github.nianztianp.yurusaka.platform.gmaps.TimeMode.ARRIVE_BY,
            java.time.ZonedDateTime.of(2026, 10, 21, 9, 0, 0, 0, java.time.ZoneId.of("Asia/Tokyo")),
        )

        /** Already percent-encoded Japanese text and `&`: must not be decoded twice on the way. */
        val REAL_PERCENT_URL = io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsUrls.directions(
            io.github.nianztianp.yurusaka.platform.gmaps.Waypoint(name = "渋谷駅 A&B 100%", placeId = "ChIJxyz"),
            io.github.nianztianp.yurusaka.platform.gmaps.Waypoint(name = "高田馬場駅"),
            io.github.nianztianp.yurusaka.platform.gmaps.TravelMode.TRANSIT,
        )
    }
}

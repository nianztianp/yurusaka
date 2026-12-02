package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.route.PatternKeys
import io.github.nianztianp.yurusaka.platform.gmaps.MapsHandoff
import io.github.nianztianp.yurusaka.ui.route.RouteSheet
import io.github.nianztianp.yurusaka.ui.route.RouteSheetActions
import io.github.nianztianp.yurusaka.ui.route.RouteStatus
import io.github.nianztianp.yurusaka.ui.route.TabRouteState
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class RouteSheetTest {
    @get:Rule val rule = createComposeRule()

    private val goal = PlaceRef("ChIJabc", "坂の上のケーキ店", LatLng(35.7127, 139.7038))
    private val request = RouteRequest(from = RouteEndpoint.MyLocation, to = RouteEndpoint.AtPlace(goal))

    private fun walk(minutes: Int) =
        Route(Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, minutes), minutes, null, 0, listOf(TestFixtures.walk(minutes)))

    private fun show(state: TabRouteState, threshold: Int = 20, onMaps: (MapsHandoff) -> Unit = {}, onYahoo: (String) -> Unit = {}, req: RouteRequest = request) {
        val actions = RouteSheetActions({}, {}, {}, onMaps, {}, onYahoo)
        rule.setContent { YurusakaTheme { RouteSheet(req, state, 0L, actions, transitSuggestMin = threshold) } }
    }

    @Test
    fun shortWalkHasNoTransitCard() {
        show(TabRouteState(request, status = RouteStatus.LOADED, walkOptions = listOf(walk(10)), origin = LatLng(35.0, 139.0)))
        rule.onNodeWithText("徒歩").assertExists()
        rule.onNodeWithTag("transit_card").assertDoesNotExist()
    }

    @Test
    fun walkLongerThanTheSettingOffersTrainsAndBusesInGoogleMaps() {
        var opened: MapsHandoff? = null
        show(
            TabRouteState(request, status = RouteStatus.LOADED, walkOptions = listOf(walk(34)), origin = LatLng(35.0, 139.0)),
            threshold = 20, onMaps = { opened = it },
        )
        rule.onNodeWithText("電車・バスで行く").assertExists()
        rule.onNodeWithText("徒歩だと約34分", substring = true).assertExists()
        rule.onNodeWithTag("transit_maps").performScrollTo().performClick()
        assertTrue(opened!!.url.contains("transit"))
        // 現在地 has no name Yahoo understands: only Google マップ.
        rule.onNodeWithTag("transit_yahoo").assertDoesNotExist()
    }

    @Test
    fun theThresholdIsTheSetting() {
        show(TabRouteState(request, status = RouteStatus.LOADED, walkOptions = listOf(walk(34))), threshold = 40)
        rule.onNodeWithTag("transit_card").assertDoesNotExist()
    }

    @Test
    fun noWalkAtAllStillOffersTheHandoffAndYahooForTwoPlaces() {
        val from = PlaceRef("ChIJfrom", "渋谷駅", LatLng(35.658, 139.7016))
        val req = request.copy(from = RouteEndpoint.AtPlace(from))
        var yahoo: String? = null
        show(TabRouteState(req, status = RouteStatus.LOADED), onYahoo = { yahoo = it }, req = req)
        rule.onNodeWithText("徒歩ルートはありません", substring = true).assertExists()
        rule.onNodeWithTag("transit_yahoo").performScrollTo().performClick()
        assertTrue(yahoo!!.contains("transit.yahoo.co.jp"))
    }

    @Test
    fun flatterWalkIsShownFirstWithItsClimbAndTheOtherRoutesAsChips() {
        val line = listOf(LatLng(35.6, 139.7), LatLng(35.609, 139.7))
        fun walk(minutes: Int, climb: Int) = Route(
            Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, minutes), minutes, null, 0,
            listOf(TestFixtures.walk(minutes).copy(polyline = line, slope = SlopeProfile(climb, 0, listOf(SlopeSpan(100.0, 300.0, SlopeLevel.STEEP_UP, climb.toDouble())), 9))),
        )
        val req = request.copy(chosenPatternKey = PatternKeys.WALK)
        val state = TabRouteState(req, status = RouteStatus.LOADED, walkOptions = listOf(walk(14, 2), walk(12, 20)))
        var picked: Int? = null
        val actions = RouteSheetActions({}, {}, {}, {}, {}, {}, onSelectWalk = { picked = it })
        rule.setContent { YurusakaTheme { RouteSheet(req, state, 0L, actions) } }

        rule.onNodeWithText("坂の少ないルート").assertExists()
        rule.onNodeWithText("14分 · 1.1 km · ほぼ平坦").assertExists()
        rule.onNodeWithText("標高: 国土地理院", substring = true).assertExists()
        rule.onNodeWithText("最短 · 12分 · 上り 20 m").performClick()
        assertEquals(1, picked)
        rule.onNodeWithText("坂が少ない · 14分 · ほぼ平坦").assertExists()
    }
}

package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.ui.route.EndpointSlot
import io.github.nianztianp.yurusaka.ui.route.RoutePanel
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class RoutePanelTest {
    @get:Rule val rule = createComposeRule()

    private fun show(
        request: RouteRequest,
        onEdit: (EndpointSlot) -> Unit = {},
        onPick: (RouteTimeMode) -> Unit = {},
        onRun: () -> Unit = {},
    ) {
        rule.setContent {
            YurusakaTheme {
                RoutePanel(
                    tabId = "t",
                    request = request,
                    loading = false,
                    onEditEndpoint = onEdit,
                    onSwap = {},
                    onClear = {},
                    onMode = {},
                    onPickTime = onPick,
                    onResearch = onRun,
                )
            }
        }
    }

    /** New results fold the panel to one line 「出発 → 目的」 so the route shows; a tap opens it again. */
    @Test
    fun resultsFoldThePanelToOneLine() {
        val home = PlaceRef("h", "自宅", LatLng(35.0, 139.0))
        val request = RouteRequest(from = RouteEndpoint.MyLocation, to = RouteEndpoint.AtPlace(home))
        rule.setContent {
            YurusakaTheme {
                RoutePanel(
                    tabId = "t", request = request, loading = false,
                    onEditEndpoint = {}, onSwap = {}, onClear = {}, onMode = {}, onPickTime = {},
                    onResearch = {}, resultsKey = 1L,
                )
            }
        }
        rule.onNodeWithText("現在地 → 自宅").assertExists()
        rule.onNodeWithText("経路を検索").assertDoesNotExist()
        rule.onNodeWithText("現在地 → 自宅").performClick()
        rule.onNodeWithText("経路を検索").assertExists()
    }

    /** The run control is enabled only when start and goal are both set. */
    @Test
    fun theSearchButtonIsEnabledOnlyForACompleteRequest() {
        show(RouteRequest())
        rule.onNodeWithText("経路を検索").assertIsNotEnabled()
    }

    @Test
    fun theSearchButtonRunsTheSearchForACompleteRequest() {
        val runs = mutableListOf<Unit>()
        val home = PlaceRef("h", "自宅", LatLng(35.0, 139.0))
        show(RouteRequest(from = RouteEndpoint.MyLocation, to = RouteEndpoint.AtPlace(home)), onRun = { runs += Unit })
        rule.onNodeWithText("経路を検索").assertIsEnabled().performClick()
        assertEquals(1, runs.size)
    }

    @Test
    fun tappingAnEmptyEndpointOpensItsSlot() {
        val edited = mutableListOf<EndpointSlot>()
        show(RouteRequest(), onEdit = { edited += it })
        rule.onNodeWithText("目的地を選んでください").performClick()
        assertEquals(listOf(EndpointSlot.TO), edited)
    }

    @Test
    fun filledEndpointsShowTheirNames() {
        val home = PlaceRef("h", "自宅", LatLng(35.0, 139.0))
        show(RouteRequest(from = RouteEndpoint.MyLocation, to = RouteEndpoint.AtPlace(home)))
        rule.onNodeWithText("自宅").assertExists()
        rule.onNodeWithText("現在地").assertExists()
    }

    /**
     * Regression (bug): tapping 出発/到着/終電 must open the time dialog. Before, the chips only switched the mode,
     * so the dialog never appeared; this includes tapping a chip that is already selected, to edit its time.
     */
    @Test
    fun tappingATimeChipOpensTheTimeDialogEvenWhenAlreadySelected() {
        val picked = mutableListOf<RouteTimeMode>()
        show(RouteRequest(time = RouteTime(RouteTimeMode.DEPART_AT, 1_000L)), onPick = { picked += it })
        rule.onNodeWithText("到着").performClick()
        rule.onNodeWithText("出発").performClick()
        rule.onNodeWithText("終電").performClick()
        assertEquals(listOf(RouteTimeMode.ARRIVE_BY, RouteTimeMode.DEPART_AT, RouteTimeMode.LAST_TRAIN), picked)
    }
}

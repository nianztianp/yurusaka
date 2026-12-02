package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.route.along.AlongCandidate
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.ui.route.AlongRouteState
import io.github.nianztianp.yurusaka.ui.route.AlongStatus
import io.github.nianztianp.yurusaka.ui.route.along.AlongResultStrip
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class AlongResultStripTest {
    @get:Rule val rule = createComposeRule()

    private val shop = Place("p1", "まいばすけっと", null, LatLng(35.0, 139.0))
    private val state = AlongRouteState(
        routeKey = -1, keywords = listOf("まいばすけっと"), level = DetourLevel.NONE, status = AlongStatus.LOADED,
        candidates = listOf(AlongCandidate(shop, setOf("まいばすけっと"), 60L, 200L, 150.0, 20.0, estimated = false)),
    )

    private fun show(
        stale: Boolean = false,
        viaIds: Set<String> = emptySet(),
        onVia: (Place) -> Unit = {},
        onRefresh: () -> Unit = {},
        onClose: () -> Unit = {},
    ) = rule.setContent {
        YurusakaTheme {
            AlongResultStrip(
                state = state, stale = stale, selectedId = null, onSelect = {}, onVia = onVia, onLevel = {},
                onRefresh = onRefresh, onClose = onClose, onChangeKeywords = {}, viaIds = viaIds,
            )
        }
    }

    @Test fun aTileShowsTheDetourAndOffersViaDirectly() {
        var picked: Place? = null
        show(onVia = { picked = it })
        rule.onNodeWithText("1. まいばすけっと").assertExists()
        rule.onNodeWithText("+1分").assertExists()
        rule.onNodeWithTag("along_refresh").assertDoesNotExist()
        rule.onNodeWithTag("along_via").performClick()
        assertEquals(shop, picked)
    }

    @Test fun staleResultsOfferASearchAgainInsteadOfTheBadge() {
        var refreshed = 0
        show(stale = true, onRefresh = { refreshed++ })
        rule.onNodeWithText("+1分").assertDoesNotExist()
        rule.onNodeWithTag("along_refresh").performClick()
        assertEquals(1, refreshed)
    }

    @Test fun aStopAlreadyOnTheWalkCannotBeAddedAgain() {
        show(viaIds = setOf("p1"))
        rule.onNodeWithText("経由中").assertExists()
        rule.onNodeWithTag("along_via").assertIsNotEnabled()
        rule.onAllNodesWithText("経由する").assertCountEquals(0)
    }

    @Test fun theCloseButtonLeavesTheResults() {
        var closed = 0
        show(onClose = { closed++ })
        rule.onNodeWithTag("along_close").performClick()
        assertEquals(1, closed)
    }
}

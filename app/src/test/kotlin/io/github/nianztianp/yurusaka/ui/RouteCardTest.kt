package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.ui.route.RouteCard
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RouteCardTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun showsTheWalkWithTimesAndWhoseRouteItIs() {
        rule.setContent { YurusakaTheme { RouteCard(UiFixtures.route(), showTimes = true) } }
        rule.onNodeWithText("渋谷駅").assertExists()
        rule.onNodeWithText("入口: ハチ公口").assertExists()
        rule.onNodeWithText("徒歩 21分 (1680 m)").assertExists()
        rule.onNodeWithText("インドカリー店").assertExists()
        rule.onNodeWithText("8:00").assertExists()
        rule.onNodeWithText("8:21").assertExists()
        rule.onNodeWithText("所要 21分").assertExists()
        rule.onNodeWithText("Google マップの徒歩ルート").assertExists()
    }

    @Test
    fun openStreetMapRoutesCarryTheOsmCredit() {
        rule.setContent { YurusakaTheme { RouteCard(UiFixtures.route().copy(provider = Provider.VALHALLA_WALK), showTimes = false) } }
        rule.onNodeWithText("© OpenStreetMap contributors", substring = true).assertExists()
        rule.onNodeWithText("8:00").assertDoesNotExist()
    }
}

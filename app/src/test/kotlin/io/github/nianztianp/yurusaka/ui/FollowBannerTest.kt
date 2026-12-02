package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.WalkStep
import io.github.nianztianp.yurusaka.core.model.WalkStop
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import io.github.nianztianp.yurusaka.core.route.walk.FollowState
import io.github.nianztianp.yurusaka.ui.route.FollowBanner
import io.github.nianztianp.yurusaka.ui.route.FollowUi
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class FollowBannerTest {
    @get:Rule val rule = createComposeRule()

    private val route = Route(Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, 10), 10, null, 0, listOf(TestFixtures.walk(10)))
    private val long = "浜松町（交差点） を左折して 東海道/国道1号 に入る (小田原/戸塚/東名高速道路 の表示) 目的地は前方左側です"

    private val shop = WalkStop("まいばすけっと 横浜店", LatLng(35.0, 139.001), 250)

    private fun follow(toNext: Int, stops: List<WalkStop> = emptyList(), reached: WalkStop? = null) = FollowUi(
        "t", route,
        FollowState(
            snapped = LatLng(35.0, 139.0), segment = 0, alongM = 0, totalM = 400, remainingM = 362, offRoute = false, offsetM = 0,
            currentStep = null, nextStep = WalkStep(long, 100, 0, "TURN_LEFT"), distanceToNextM = toNext, arrived = false,
            pendingStops = stops,
        ),
        reachedStop = reached,
    )

    @Test
    fun showsShortInstructionAndDestinationNoteOnlyWhenNear() {
        rule.setContent { YurusakaTheme { FollowBanner(follow(345), onStop = {}, onAlongSearch = {}) } }
        rule.onNodeWithText("浜松町を左折して 東海道/国道1号に入る").assertExists()
        rule.onNodeWithText("目的地は前方左側です").assertDoesNotExist()
        rule.onNodeWithText("345 m先 · 残り 362 m", substring = true).assertExists()
        rule.onNodeWithText("終了").assertExists()
    }

    @Test
    fun showsDestinationNoteWhenNear() {
        rule.setContent { YurusakaTheme { FollowBanner(follow(60), onStop = {}, onAlongSearch = {}) } }
        rule.onNodeWithText("目的地は前方左側です").assertExists()
    }

    @Test
    fun theAlongSearchButtonIsOnTheBannerAndTheNextStopIsOneSmallLine() {
        var taps = 0
        rule.setContent { YurusakaTheme { FollowBanner(follow(345, stops = listOf(shop)), onStop = {}, onAlongSearch = { taps++ }) } }
        rule.onNodeWithContentDescription("ルート沿いで探す").assertIsEnabled().performClick()
        assertEquals(1, taps)
        // 経由: name · metres along the route to it (250 - 0)
        rule.onNodeWithText("経由: まいばすけっと 横浜店 · 250 m先").assertExists()
        rule.onNodeWithText("終了").assertExists()
    }

    @Test
    fun noStopRowWithoutAStop() {
        rule.setContent { YurusakaTheme { FollowBanner(follow(345), onStop = {}, onAlongSearch = {}) } }
        rule.onNodeWithText("経由:", substring = true).assertDoesNotExist()
    }

    @Test
    fun reachingAStopSaysSoInPlaceOfTheInstruction() {
        rule.setContent { YurusakaTheme { FollowBanner(follow(345, reached = shop), onStop = {}, onAlongSearch = {}) } }
        rule.onNodeWithText("まいばすけっと 横浜店に着きました").assertExists()
        rule.onNodeWithText("浜松町を左折して 東海道/国道1号に入る").assertDoesNotExist()
        rule.onNodeWithText("345 m先 · 残り 362 m", substring = true).assertExists() // the readout stays
    }

    @Test
    fun noAlongButtonBeforeTheFirstFix() {
        rule.setContent { YurusakaTheme { FollowBanner(FollowUi("t", route), onStop = {}, onAlongSearch = {}) } }
        rule.onNodeWithContentDescription("ルート沿いで探す").assertDoesNotExist()
    }

    private fun withHill(level: io.github.nianztianp.yurusaka.core.model.SlopeLevel): FollowUi {
        val spans = listOfNotNull(
            io.github.nianztianp.yurusaka.core.model.SlopeSpan(100.0, 250.0, io.github.nianztianp.yurusaka.core.model.SlopeLevel.UP, 8.0),
            io.github.nianztianp.yurusaka.core.model.SlopeSpan(100.0, 250.0, level, 12.0).takeIf { level == io.github.nianztianp.yurusaka.core.model.SlopeLevel.STEEP_UP },
        )
        val leg = TestFixtures.walk(10).copy(slope = io.github.nianztianp.yurusaka.core.model.SlopeProfile(12, 0, spans, 9))
        return follow(345).copy(route = route.copy(legs = listOf(leg)))
    }

    @Test
    fun tappingTheRedWarningOpensTheDetourCard() {
        var taps = 0
        rule.setContent { YurusakaTheme { FollowBanner(withHill(io.github.nianztianp.yurusaka.core.model.SlopeLevel.STEEP_UP), onStop = {}, onAlongSearch = {}, onSteepTap = { taps++ }) } }
        rule.onNodeWithText("急な上り坂", substring = true).performClick()
        assertEquals(1, taps)
    }

    @Test
    fun theOrangeWarningIsNotTappable() {
        var taps = 0
        rule.setContent { YurusakaTheme { FollowBanner(withHill(io.github.nianztianp.yurusaka.core.model.SlopeLevel.UP), onStop = {}, onAlongSearch = {}, onSteepTap = { taps++ }) } }
        rule.onNodeWithText("上り坂", substring = true).performClick()
        assertEquals(0, taps)
    }
}

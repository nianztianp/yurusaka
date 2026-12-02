package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.route.walk.DetourCandidate
import io.github.nianztianp.yurusaka.core.route.walk.DetourChoice
import io.github.nianztianp.yurusaka.ui.route.DetourPhase
import io.github.nianztianp.yurusaka.ui.route.DetourUi
import io.github.nianztianp.yurusaka.ui.route.HillDetourCard
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The 「この坂を迂回」 card in each state (`docs/HILLS.md` "0.4.3"). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class HillDetourCardTest {
    @get:Rule val rule = createComposeRule()

    private val route = Route(Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, 10), 10, null, 0, listOf(TestFixtures.walk(10)))
    private val span = SlopeSpan(100.0, 340.0, SlopeLevel.STEEP_UP, 33.6, peakPercent = 14)
    private val choice = DetourChoice(DetourCandidate(route, LatLng(35.0, 139.0)), extraMin = 6, ascentM = 12)

    private fun ui(phase: DetourPhase) = DetourUi("t", false, route, span, climbMin = 4, phase = phase)

    private var applied = 0
    private var dismissed = 0

    private fun show(phase: DetourPhase) {
        rule.setContent { YurusakaTheme { HillDetourCard(ui(phase), onApply = { applied++ }, onDismiss = { dismissed++ }) } }
    }

    @Test fun headerShowsLengthPeakGradeAndClimbTime() {
        show(DetourPhase.Searching)
        rule.onNodeWithText("急な上り坂 · 240 m · 最大 14% · 登ると約4分").assertIsDisplayed()
    }

    @Test fun searchingShowsAProgressIndicatorAndNoButtons() {
        show(DetourPhase.Searching)
        rule.onNodeWithText("迂回ルートを探しています…").assertIsDisplayed()
        rule.onNodeWithTag("detour_progress").assertExists()
        rule.onNodeWithTag("detour_apply").assertDoesNotExist()
    }

    @Test fun recommendedResultOffersToDetourOrStay() {
        show(DetourPhase.Found(choice, recommended = true))
        rule.onNodeWithText("迂回 +6分（上り 12 m）· おすすめ").assertIsDisplayed()
        rule.onNodeWithText("迂回する").performClick()
        assertEquals(1, applied)
        rule.onNodeWithText("このまま").performClick()
        assertEquals(1, dismissed)
        assertEquals(1, applied)
    }

    @Test fun notRecommendedResultSaysWalkingUpIsFasterAndAsksAgain() {
        show(DetourPhase.Found(DetourChoice(choice.candidate, 14, 12), recommended = false))
        rule.onNodeWithText("迂回すると +14分 · 登った方が早いです").assertIsDisplayed()
        rule.onNodeWithText("迂回する").assertDoesNotExist()
        rule.onNodeWithText("それでも迂回").performClick()
        assertEquals(1, applied)
        rule.onNodeWithText("このまま").assertIsDisplayed()
    }

    @Test fun noDetourFoundJustClosesAndNeverApplies() {
        show(DetourPhase.None)
        rule.onNodeWithText("この坂を避ける道は見つかりませんでした").assertIsDisplayed()
        rule.onNodeWithTag("detour_apply").assertDoesNotExist()
        rule.onNodeWithText("閉じる", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("detour_close").performClick()
        assertEquals(1, dismissed)
        assertEquals(0, applied)
    }

    @Test fun theCrossClosesTheCard() {
        show(DetourPhase.Found(choice, recommended = true))
        rule.onNodeWithTag("detour_dismiss").performClick()
        assertEquals(1, dismissed)
        assertEquals(0, applied)
    }

    @Test fun peakFallsBackToTheMeanGradeWhenUnknown() {
        rule.setContent {
            YurusakaTheme {
                HillDetourCard(ui(DetourPhase.Searching).copy(span = span.copy(peakPercent = 0)), onApply = {}, onDismiss = {})
            }
        }
        rule.onNodeWithText("急な上り坂 · 240 m · 最大 14% · 登ると約4分").assertIsDisplayed() // 33.6 / 240 = 14 %
    }
}

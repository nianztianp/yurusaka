package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.WalkStep
import io.github.nianztianp.yurusaka.core.route.PatternKeys
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskResult
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
import io.github.nianztianp.yurusaka.core.route.walk.BriskUi
import io.github.nianztianp.yurusaka.core.route.walk.FollowState
import io.github.nianztianp.yurusaka.ui.route.BriskResultCard
import io.github.nianztianp.yurusaka.ui.route.FollowBanner
import io.github.nianztianp.yurusaka.ui.route.FollowUi
import io.github.nianztianp.yurusaka.ui.route.RouteSheet
import io.github.nianztianp.yurusaka.ui.route.RouteSheetActions
import io.github.nianztianp.yurusaka.ui.route.RouteStatus
import io.github.nianztianp.yurusaka.ui.route.TabRouteState
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 快走 UI (`docs/BRISK_WALK.md`): the banner line in each state, the result card, the 🏃 button with its mode choice. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class BriskWalkUiTest {
    @get:Rule val rule = createComposeRule()

    private val route = Route(Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, 10), 10, null, 0, listOf(TestFixtures.walk(10)))

    private fun follow() = FollowUi(
        "t", route,
        FollowState(
            snapped = LatLng(35.0, 139.0), segment = 0, alongM = 0, totalM = 400, remainingM = 362, offRoute = false, offsetM = 0,
            currentStep = null, nextStep = WalkStep("左折", 100, 0, "TURN_LEFT"), distanceToNextM = 345, arrived = false,
        ),
    )

    private fun banner(brisk: BriskUi?) {
        rule.setContent { YurusakaTheme { FollowBanner(follow(), onStop = {}, onAlongSearch = {}, brisk = brisk) } }
    }

    @Test fun noExtraLineWithoutAWorkout() {
        banner(null)
        rule.onNodeWithTag("brisk_line").assertDoesNotExist()
    }

    @Test fun intervalFastPhaseShowsCountdownElapsedAndSets() {
        banner(BriskUi(BriskMode.INTERVAL, elapsedSec = 492, fast = true, phaseRemainingSec = 130, sets = 2))
        rule.onNodeWithTag("brisk_line").assertTextEquals("速く 2:10 · ⏱ 8:12 · 2セット")
    }

    @Test fun intervalSlowPhaseAndNoSetsYet() {
        banner(BriskUi(BriskMode.INTERVAL, elapsedSec = 225, fast = false, phaseRemainingSec = 45, sets = 0))
        rule.onNodeWithTag("brisk_line").assertTextEquals("ゆっくり 0:45 · ⏱ 3:45")
    }

    @Test fun timeAttackAhead() {
        banner(BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 192, targetSec = 420, aheadSec = 15))
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 3:12 · 目標 7:00 · +15秒 先行")
    }

    @Test fun timeAttackBehindIsInSecondsThenMinutes() {
        banner(BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 192, targetSec = 420, aheadSec = -20))
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 3:12 · 目標 7:00 · −20秒 遅れ")
    }

    @Test fun timeAttackLongDeltaUsesMinutes() {
        banner(BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 192, targetSec = 420, aheadSec = -95))
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 3:12 · 目標 7:00 · −1分35秒 遅れ")
    }

    @Test fun timeAttackOnASlopeSaysSoInsteadOfAheadOrBehind() {
        banner(BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 192, targetSec = 420, aheadSec = null, onSlope = true))
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 3:12 · 目標 7:00 · 坂なので自分のペースで")
    }

    @Test fun timeAttackBeforeTheFirstFixShowsOnlyTimeAndTarget() {
        banner(BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 4, targetSec = 420))
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 0:04 · 目標 7:00")
    }

    // ---- result card --------------------------------------------------------------------------------------------

    private fun card(r: BriskResult, onDismiss: () -> Unit = {}) {
        rule.setContent { YurusakaTheme { BriskResultCard(r, onDismiss) } }
    }

    @Test fun timeAttackAchievedCard() {
        card(BriskResult(BriskMode.TIME_ATTACK, true, 408, 800, 118, targetSec = 420, achieved = true))
        rule.onNodeWithText("6:48 で到着 · 目標 7:00 · 平均 118 m/分 · 🎉 達成").assertIsDisplayed()
    }

    @Test fun timeAttackMissedCardSaysBySecondsAndNoCheer() {
        card(BriskResult(BriskMode.TIME_ATTACK, true, 432, 800, 111, targetSec = 420, achieved = false, missSec = 12))
        rule.onNodeWithText("7:12 で到着 · 目標 7:00 · 平均 111 m/分 · あと 12秒").assertIsDisplayed()
    }

    @Test fun timeAttackEndedEarlyHasNoVerdict() {
        card(BriskResult(BriskMode.TIME_ATTACK, false, 200, 300, 90, targetSec = 420))
        rule.onNodeWithText("3:20 で終了 · 目標 7:00 · 平均 90 m/分").assertIsDisplayed()
    }

    @Test fun intervalCard() {
        card(BriskResult(BriskMode.INTERVAL, true, 1470, 2300, 95, sets = 4))
        rule.onNodeWithText("速歩 4セット · 合計 24:30 · 平均 95 m/分").assertIsDisplayed()
    }

    @Test fun theCrossDismisses() {
        var dismissed = 0
        card(BriskResult(BriskMode.INTERVAL, true, 60, 100, 100, sets = 0)) { dismissed++ }
        rule.onNodeWithTag("brisk_result_dismiss").performClick()
        assertEquals(1, dismissed)
    }

    // ---- the button on the walking card and the mode choice -----------------------------------------------------

    private val request = RouteRequest(
        from = RouteEndpoint.MyLocation,
        to = RouteEndpoint.AtPlace(PlaceRef("ChIJabc", "坂の上のケーキ店", LatLng(35.7127, 139.7038))),
        chosenPatternKey = PatternKeys.WALK,
    )
    private val walk = Route(Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, 10), 10, null, 0, listOf(TestFixtures.walk(10)), durationSec = 600)

    private fun sheet(settings: BriskSettings, onBrisk: (Route, BriskMode) -> Unit) {
        val state = TabRouteState(request, status = RouteStatus.LOADED, walkOptions = listOf(walk))
        val actions = RouteSheetActions({}, {}, {}, {}, {}, {}, onBrisk = onBrisk)
        rule.setContent { YurusakaTheme { RouteSheet(request, state, 0L, actions, brisk = settings) } }
    }

    @Test fun theButtonOpensTheModeChoiceWithTheLastModePreselectedAndStartsIt() {
        var started: Pair<Route, BriskMode>? = null
        sheet(BriskSettings(mode = BriskMode.TIME_ATTACK, goalPercent = 30)) { r, m -> started = r to m }
        rule.onNodeWithText("道案内を開始").assertExists() // the card itself stays as it was
        rule.onNodeWithTag("brisk_open").performClick()
        rule.onNodeWithText("Google の時間より 30% 短く・目標 7:00（速さ）").assertIsDisplayed()
        rule.onNodeWithText("3分 速く / 3分 ゆっくり（健康）").assertIsDisplayed()
        rule.onNodeWithTag("brisk_start").performClick()
        assertEquals(walk to BriskMode.TIME_ATTACK, started)
        rule.onNodeWithTag("brisk_start").assertDoesNotExist() // dialog closed
    }

    @Test fun defaultModeIsIntervalAndTheChoiceCanBeChanged() {
        var mode: BriskMode? = null
        sheet(BriskSettings()) { _, m -> mode = m }
        rule.onNodeWithTag("brisk_open").performClick()
        rule.onNodeWithTag("brisk_start").performClick()
        assertEquals(BriskMode.INTERVAL, mode)
        rule.onNodeWithTag("brisk_open").performClick()
        rule.onNodeWithTag("brisk_mode_time").performClick()
        rule.onNodeWithTag("brisk_start").performClick()
        assertEquals(BriskMode.TIME_ATTACK, mode)
    }

    @Test fun cancelStartsNothing() {
        var started = 0
        sheet(BriskSettings()) { _, _ -> started++ }
        rule.onNodeWithTag("brisk_open").performClick()
        rule.onNodeWithText("キャンセル").performClick()
        assertEquals(0, started)
        rule.onNodeWithTag("brisk_start").assertDoesNotExist()
    }

    @Test fun pausedWithoutAFixSaysSoInsteadOfThePhaseOrLead() {
        banner(BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 492, targetSec = 420, aheadSec = -20, paused = true))
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 8:12 · 位置が取れていません（一時停止中）")
    }

    @Test fun thePauseButtonTogglesAndAPausedWalkSaysSo() {
        var taps = 0
        var ui by androidx.compose.runtime.mutableStateOf(BriskUi(BriskMode.INTERVAL, elapsedSec = 492, fast = true, phaseRemainingSec = 130))
        rule.setContent { YurusakaTheme { FollowBanner(follow(), onStop = {}, onAlongSearch = {}, brisk = ui, onBriskPause = { taps++ }) } }
        rule.onNodeWithContentDescription("一時停止").performClick()
        assertEquals(1, taps)
        ui = ui.copy(userPaused = true)
        rule.onNodeWithTag("brisk_line").assertTextEquals("⏱ 8:12 · 一時停止中")
        rule.onNodeWithContentDescription("再開").performClick()
        assertEquals(2, taps)
    }

    @Test fun noPauseButtonWithoutAHandler() {
        banner(BriskUi(BriskMode.INTERVAL, elapsedSec = 492, fast = true, phaseRemainingSec = 130))
        rule.onNodeWithTag("brisk_pause").assertDoesNotExist()
    }
}

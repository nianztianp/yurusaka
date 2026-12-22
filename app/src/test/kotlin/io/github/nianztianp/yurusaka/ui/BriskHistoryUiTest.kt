package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import io.github.nianztianp.yurusaka.core.route.walk.BriskHistory
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskRecord
import io.github.nianztianp.yurusaka.core.route.walk.BriskResult
import io.github.nianztianp.yurusaka.ui.map.MyLocationButton
import io.github.nianztianp.yurusaka.ui.route.BriskHistoryContent
import io.github.nianztianp.yurusaka.ui.route.BriskResultCard
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class BriskHistoryUiTest {
    @get:Rule val rule = createComposeRule()

    private fun ms(d: Int, h: Int, min: Int) = ZonedDateTime.of(2026, 11, d, h, min, 0, 0, BriskHistory.JST).toInstant().toEpochMilli()
    private val now = ms(21, 18, 0)

    private val records = listOf(
        BriskRecord(id = 2, startedAt = ms(21, 16, 30), mode = BriskMode.INTERVAL, durationSec = 1470, distanceM = 1900, avgMPerMin = 77, fastSets = 4),
        BriskRecord(
            id = 1, startedAt = ms(20, 8, 5), mode = BriskMode.TIME_ATTACK, durationSec = 408, distanceM = 560, avgMPerMin = 82,
            targetSec = 420, achieved = true, fromName = "自宅", toName = "まいばすけっと",
        ),
    )

    @Test fun showsSummaryRowsBestBadgeAndRoute() {
        rule.setContent { YurusakaTheme { BriskHistoryContent(records, now, {}, {}, {}) } }
        rule.onNodeWithTag("brisk_summary_week").assertIsDisplayed()
        rule.onNodeWithTag("brisk_summary_month").assertIsDisplayed()
        rule.onNodeWithText("11/21(土)").assertIsDisplayed()
        rule.onNodeWithText("インターバル · 24:30").assertIsDisplayed()
        rule.onNodeWithText("16:30 · 1.9 km · 速歩 4セット").assertIsDisplayed()
        rule.onNodeWithText("タイム挑戦 · 6:48 / 目標 7:00").assertIsDisplayed()
        rule.onNodeWithText("自宅 → まいばすけっと").assertIsDisplayed()
        rule.onAllNodesWithTag("brisk_best_badge", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun longPressAsksBeforeDeleting() {
        var deleted: Long? = null
        rule.setContent { YurusakaTheme { BriskHistoryContent(records, now, {}, { deleted = it }, {}) } }
        rule.onNodeWithText("インターバル · 24:30").performTouchInput { longClick() }
        rule.onNodeWithTag("brisk_history_confirm").assertIsDisplayed()
        assertEquals(null, deleted)
        rule.onNodeWithTag("brisk_history_confirm").performClick()
        assertEquals(2L, deleted)
    }

    @Test fun deleteAllIsInTheOverflowWithConfirm() {
        var all = false
        rule.setContent { YurusakaTheme { BriskHistoryContent(records, now, {}, {}, { all = true }) } }
        rule.onNodeWithTag("brisk_history_menu").performClick()
        rule.onNodeWithTag("brisk_history_delete_all").performClick()
        assertEquals(false, all)
        rule.onNodeWithTag("brisk_history_confirm").performClick()
        assertEquals(true, all)
    }

    @Test fun coachCardShowsAdviceAndSafetyLine() {
        rule.setContent { YurusakaTheme { BriskHistoryContent(records, now, {}, {}, {}, zone = BriskHistory.JST) } }
        rule.onNodeWithTag("brisk_coach_card").assertIsDisplayed()
        rule.onNodeWithTag("brisk_coach_item_0").assertIsDisplayed()
        rule.onNodeWithText("痛みや胸の症状があれば中止して受診してください。", substring = true).assertIsDisplayed()
    }

    @Test fun coachCardWelcomesTheFirstWalk() {
        rule.setContent { YurusakaTheme { BriskHistoryContent(emptyList(), now, {}, {}, {}, zone = BriskHistory.JST) } }
        rule.onNodeWithText("まずは 1 回", substring = true).assertIsDisplayed()
    }

    @Test fun emptyHistoryShowsAHint() {
        rule.setContent { YurusakaTheme { BriskHistoryContent(emptyList(), now, {}, {}, {}) } }
        rule.onNodeWithTag("brisk_history_empty").assertIsDisplayed()
        rule.onNodeWithText("今週の速歩 0/60分").assertIsDisplayed()
    }

    @Test fun weeklyGoalCardShowsThisWeekEarlierWeeksAndHint() {
        val withFast = records + BriskRecord(
            id = 3, startedAt = ms(10, 7, 0), mode = BriskMode.INTERVAL, durationSec = 4000, distanceM = 5000, avgMPerMin = 75, fastSec = 3720,
        )
        rule.setContent { YurusakaTheme { BriskHistoryContent(withFast, now, {}, {}, {}, zone = BriskHistory.JST) } }
        // This week (11/16–11/22): interval without fast seconds + タイム挑戦 6:48 -> 6 min.
        rule.onNodeWithTag("brisk_goal_card").assertIsDisplayed()
        rule.onNodeWithText("今週の速歩 6/60分").assertIsDisplayed()
        rule.onNodeWithTag("brisk_goal_reached").assertDoesNotExist()
        rule.onNodeWithText("11/9〜").assertIsDisplayed()
        rule.onNodeWithText("62分 ✓").assertIsDisplayed()
        rule.onNodeWithText("速歩は「ややきつい」", substring = true).assertIsDisplayed()
    }

    @Test fun weeklyGoalCardCelebratesTheGoal() {
        val done = listOf(
            BriskRecord(id = 4, startedAt = ms(17, 7, 0), mode = BriskMode.INTERVAL, durationSec = 4000, distanceM = 5000, avgMPerMin = 75, fastSec = 3600),
        )
        rule.setContent { YurusakaTheme { BriskHistoryContent(done, now, {}, {}, {}, zone = BriskHistory.JST) } }
        rule.onNodeWithText("今週の速歩 60/60分").assertIsDisplayed()
        rule.onNodeWithTag("brisk_goal_reached").assertIsDisplayed()
    }

    @Test fun resultCardShowsNewBestAndOpensTheHistory() {
        var opened = false
        val result = BriskResult(BriskMode.TIME_ATTACK, true, 408, 560, 82, targetSec = 420, achieved = true, newBest = true)
        rule.setContent { YurusakaTheme { BriskResultCard(result, onDismiss = {}, onOpenHistory = { opened = true }) } }
        rule.onNodeWithText("自己ベスト更新！").assertIsDisplayed()
        rule.onNodeWithTag("brisk_result_history").performClick()
        assertEquals(true, opened)
    }

    @Test fun resultCardWithoutNewBestHasNoBadge() {
        val result = BriskResult(BriskMode.INTERVAL, false, 600, 800, 80, sets = 2)
        rule.setContent { YurusakaTheme { BriskResultCard(result, onDismiss = {}) } }
        rule.onNodeWithTag("brisk_new_best").assertDoesNotExist()
    }

    @Test fun myLocationIconChangesInHeadingUp() {
        var heading by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { YurusakaTheme { MyLocationButton(headingUp = heading, onClick = {}) } }
        rule.onNodeWithTag("my_location_icon_plain", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("my_location_icon_heading", useUnmergedTree = true).assertDoesNotExist()
        heading = true
        rule.waitForIdle()
        rule.onNodeWithTag("my_location_icon_heading", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("my_location_icon_plain", useUnmergedTree = true).assertDoesNotExist()
    }
}

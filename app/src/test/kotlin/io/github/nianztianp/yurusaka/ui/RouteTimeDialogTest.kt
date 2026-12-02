package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.ui.route.RouteTimeDialog
import io.github.nianztianp.yurusaka.ui.route.jstEpochMs
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class RouteTimeDialogTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.of(2026, 10, 20)
    private val now = jstEpochMs(today, 9, 0)

    private fun show(initial: RouteTime, mode: RouteTimeMode, onConfirm: (RouteTime) -> Unit) {
        rule.setContent {
            YurusakaTheme {
                RouteTimeDialog(
                    initial = initial,
                    initialMode = mode,
                    nowMs = now,
                    onConfirm = onConfirm,
                    onDismiss = {},
                )
            }
        }
    }

    /** The wheels show the time, the date row has the relative word, and 設定 applies the time as shown. */
    @Test
    fun settingAppliesTheTimeShownAndTheRelativeDateIsLabelled() {
        val applied = mutableListOf<RouteTime>()
        val at = jstEpochMs(today.plusDays(2), 10, 30)
        show(RouteTime(RouteTimeMode.DEPART_AT, at), RouteTimeMode.DEPART_AT) { applied += it }
        rule.onNodeWithText("10月22日(木) · 明後日").assertExists()
        rule.onNodeWithText("設定").performClick()
        assertEquals(listOf(RouteTime(RouteTimeMode.DEPART_AT, at)), applied)
    }

    /** Scrolling the hour wheel to 13 settles on 13 and 設定 applies 13:30 (default = now, 9:00, here). */
    @Test
    fun scrollingTheHourWheelChangesTheAppliedHour() {
        val applied = mutableListOf<RouteTime>()
        show(RouteTime(), RouteTimeMode.DEPART_AT) { applied += it }
        rule.onNodeWithTag("wheel_hour").performScrollToIndex(13)
        rule.waitForIdle()
        rule.onNodeWithText("設定").performClick()
        assertEquals(RouteTime(RouteTimeMode.DEPART_AT, jstEpochMs(today, 13, 0)), applied.single())
    }

    /** 最終 needs only the date: the wheels are hidden and the date row is still there. */
    @Test
    fun lastTrainHidesTheTimeWheels() {
        show(RouteTime(RouteTimeMode.LAST_TRAIN, now), RouteTimeMode.LAST_TRAIN) { }
        rule.onNodeWithTag("wheel_hour").assertDoesNotExist()
        rule.onNodeWithText("10月20日(火) · 今日").assertExists()
    }

    /** The modal's own tabs switch between 出発/到着/最終 as well. */
    @Test
    fun theHeaderTabsSwitchTheMode() {
        val applied = mutableListOf<RouteTime>()
        show(RouteTime(), RouteTimeMode.DEPART_AT) { applied += it }
        rule.onNodeWithText("最終").performClick()
        rule.onNodeWithTag("wheel_hour").assertDoesNotExist()
        rule.onNodeWithText("設定").performClick()
        assertEquals(RouteTimeMode.LAST_TRAIN, applied.single().mode)
    }
}

package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.route.RouteDateLabels
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

/** The modes the dialog's header tabs switch between. 今すぐ is not a time, so it is not here. */
private val TIME_MODES = listOf(RouteTimeMode.DEPART_AT, RouteTimeMode.ARRIVE_BY, RouteTimeMode.LAST_TRAIN)

/** The epoch millis of a JST wall-clock date and time (what [RouteTime.epochMs] holds). */
fun jstEpochMs(date: LocalDate, hour: Int, minute: Int): Long =
    date.atTime(hour, minute).atZone(RouteDateLabels.JST).toInstant().toEpochMilli()

/**
 * The 出発 / 到着 / 最終 time dialog, in the style of Google Maps: header tabs for the mode, then a 24-hour time (two
 * wheels, hour and minute), then the date with ‹ › arrows (tap the label for a calendar), then 現在の時刻にリセット.
 * 最終 (last train) only needs the date, so it hides the wheels. 設定 applies, キャンセル closes.
 *
 * [initial] is the request's current time; 今すぐ or no time means "now". [nowMs] is injected for tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteTimeDialog(
    initial: RouteTime,
    initialMode: RouteTimeMode,
    nowMs: Long,
    onConfirm: (RouteTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = Instant.ofEpochMilli(nowMs).atZone(RouteDateLabels.JST).toLocalDate()
    val base = Instant.ofEpochMilli(initial.epochMs?.takeIf { initial.mode != RouteTimeMode.NOW } ?: nowMs)
        .atZone(RouteDateLabels.JST)

    var mode by remember { mutableStateOf(if (initialMode in TIME_MODES) initialMode else RouteTimeMode.DEPART_AT) }
    var date by remember { mutableStateOf(base.toLocalDate()) }
    var hour by remember { mutableIntStateOf(base.hour) }
    var minute by remember { mutableIntStateOf(base.minute) }
    var pickingDate by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(RouteTime(mode, jstEpochMs(date, hour, minute))) }) {
                Text(stringResource(R.string.route_time_apply))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TabRow(selectedTabIndex = TIME_MODES.indexOf(mode)) {
                    TIME_MODES.forEach { m ->
                        Tab(
                            selected = mode == m,
                            onClick = { mode = m },
                            text = { Text(stringResource(modeTabLabel(m))) },
                        )
                    }
                }
                if (mode != RouteTimeMode.LAST_TRAIN) {
                    Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        TimeWheel(count = 24, selected = hour, testTag = "wheel_hour", onSelected = { hour = it })
                        Text(
                            ":",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        TimeWheel(count = 60, selected = minute, testTag = "wheel_minute", onSelected = { minute = it })
                    }
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { date = date.minusDays(1) }) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = stringResource(R.string.route_time_prev_day))
                    }
                    TextButton(onClick = { pickingDate = true }) {
                        Text(RouteDateLabels.label(date, today), style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = { date = date.plusDays(1) }) {
                        Icon(Icons.Default.KeyboardArrowRight, contentDescription = stringResource(R.string.route_time_next_day))
                    }
                }
                val nowLocal = Instant.ofEpochMilli(nowMs).atZone(RouteDateLabels.JST)
                TextButton(
                    onClick = {
                        date = today
                        hour = nowLocal.hour
                        minute = nowLocal.minute
                    },
                ) { Text(stringResource(R.string.route_time_reset)) }
            }
        },
    )

    if (pickingDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickingDate = false
                }) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        ) { DatePicker(pickerState) }
    }
}

private fun modeTabLabel(mode: RouteTimeMode): Int = when (mode) {
    RouteTimeMode.DEPART_AT -> R.string.route_mode_depart
    RouteTimeMode.ARRIVE_BY -> R.string.route_mode_arrive
    RouteTimeMode.LAST_TRAIN -> R.string.route_time_tab_last
    RouteTimeMode.NOW -> R.string.route_mode_now
}

/**
 * One scroll wheel of [count] values (hour 0–23 or minute 0–59, 1 step). The value nearest the middle row is the
 * selection; when a scroll settles the wheel re-centres on it and reports it. Item 0 and the last item are spacers so
 * the first and last values can sit in the middle too.
 */
@Composable
private fun TimeWheel(count: Int, selected: Int, testTag: String, onSelected: (Int) -> Unit) {
    val rowHeight = 44.dp
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected)
    val latestSelected by rememberUpdatedState(selected)
    val latestOnSelected by rememberUpdatedState(onSelected)

    // An outside change (リセット) moves the wheel.
    LaunchedEffect(selected) {
        if (!state.isScrollInProgress) state.scrollToItem(selected)
    }
    // A finished scroll snaps the nearest value to the middle and selects it. Keyed on the position too, because an
    // instant (programmatic) scroll never toggles isScrollInProgress.
    LaunchedEffect(state.isScrollInProgress, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) {
        if (!state.isScrollInProgress) {
            val value = centeredValue(state, count) ?: return@LaunchedEffect
            if (value != latestSelected) latestOnSelected(value)
            // Instant, not animated: an animation would move the position and restart this effect in a loop.
            state.scrollToItem(value)
        }
    }

    Box(Modifier.width(96.dp).height(rowHeight * 3), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().height(rowHeight)
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)),
        )
        LazyColumn(Modifier.fillMaxSize().testTag(testTag), state = state) {
            item(key = "top-spacer") { Spacer(Modifier.height(rowHeight)) }
            items(count) { value ->
                Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.Center) {
                    Text(
                        "%02d".format(value),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = if (value == selected) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item(key = "bottom-spacer") { Spacer(Modifier.height(rowHeight)) }
        }
    }
}

/** The value of the item nearest the middle of the wheel (item index v+1 is value v), or null before layout. */
private fun centeredValue(state: LazyListState, count: Int): Int? {
    val info = state.layoutInfo
    val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
    val item = info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) } ?: return null
    return (item.index - 1).coerceIn(0, count - 1)
}

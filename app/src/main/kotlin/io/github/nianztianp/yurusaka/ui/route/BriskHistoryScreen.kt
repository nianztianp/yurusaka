package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.route.walk.BriskCoach
import io.github.nianztianp.yurusaka.core.route.walk.BriskFormat
import io.github.nianztianp.yurusaka.core.route.walk.CoachAdvice
import io.github.nianztianp.yurusaka.core.route.walk.CoachKind
import io.github.nianztianp.yurusaka.core.route.walk.BriskHistory
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskRecord
import io.github.nianztianp.yurusaka.core.route.walk.BriskSummary
import io.github.nianztianp.yurusaka.core.route.walk.BriskWeek
import io.github.nianztianp.yurusaka.core.route.walk.BriskWeeklyGoal
import java.time.ZoneId

/** 「快走の記録」: the weekly 速歩 goal, this week / month totals, then the sessions grouped by date. A full screen (settings and the result card open it). */
@Composable
fun BriskHistoryScreen(onBack: () -> Unit, viewModel: BriskHistoryViewModel = hiltViewModel()) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    BriskHistoryContent(
        records = records,
        nowMs = System.currentTimeMillis(),
        onBack = onBack,
        onDelete = viewModel::delete,
        onDeleteAll = viewModel::deleteAll,
    )
}

/** Stateless body of the screen. [records] null = still loading. [zone] decides the weeks of the 速歩 goal card. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriskHistoryContent(
    records: List<BriskRecord>?,
    nowMs: Long,
    onBack: () -> Unit,
    onDelete: (Long) -> Unit,
    onDeleteAll: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    var deleting by remember { mutableStateOf<BriskRecord?>(null) }
    var confirmAll by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val list = records.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.brisk_history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("brisk_history_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.brisk_history_back))
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("brisk_history_menu")) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.brisk_history_menu))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.brisk_history_delete_all)) },
                            enabled = list.isNotEmpty(),
                            onClick = { menuOpen = false; confirmAll = true },
                            modifier = Modifier.testTag("brisk_history_delete_all"),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (records == null) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        val best = BriskHistory.bestIds(list)
        val days = BriskHistory.groupByDate(list)
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            item(key = "coach") {
                CoachCard(BriskCoach.advise(list, nowMs, zone), Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            }
            item(key = "goal") {
                WeeklyGoalCard(BriskWeeklyGoal.weeks(list, nowMs, zone), Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            }
            item(key = "summary") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SummaryCard(R.string.brisk_history_week, BriskHistory.thisWeek(list, nowMs), "brisk_summary_week", Modifier.weight(1f))
                    SummaryCard(R.string.brisk_history_month, BriskHistory.thisMonth(list, nowMs), "brisk_summary_month", Modifier.weight(1f))
                }
            }
            if (list.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.brisk_history_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp).testTag("brisk_history_empty"),
                    )
                }
            }
            days.forEach { day ->
                item(key = "day-${day.date}") {
                    Text(
                        BriskHistory.dateLabel(day.date),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(day.records, key = { it.id }) { record ->
                    RecordRow(record, isBest = record.id in best, onDelete = { deleting = record })
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }

    deleting?.let { record ->
        ConfirmDialog(
            message = stringResource(R.string.brisk_history_confirm_one),
            onConfirm = { onDelete(record.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
    if (confirmAll) {
        ConfirmDialog(
            message = stringResource(R.string.brisk_history_confirm_all),
            onConfirm = { onDeleteAll(); confirmAll = false },
            onDismiss = { confirmAll = false },
        )
    }
}

@Composable
private fun ConfirmDialog(message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.brisk_history_confirm_title)) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.testTag("brisk_history_confirm")) { Text(stringResource(R.string.brisk_history_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun SummaryCard(title: Int, summary: BriskSummary, tag: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier.testTag(tag)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            StatRow(R.string.brisk_history_stat_count, stringResource(R.string.brisk_history_times, summary.count))
            StatRow(R.string.brisk_history_stat_time, BriskHistory.totalTimeLabel(summary.totalSec))
            StatRow(R.string.brisk_history_stat_distance, BriskHistory.distanceLabel(summary.totalM))
            StatRow(R.string.brisk_history_stat_sets, stringResource(R.string.brisk_sets, summary.fastSets))
        }
    }
}

/** 「コーチ」: the templated advice of [BriskCoach] (1-3 lines) and the fixed safety line. */
@Composable
private fun CoachCard(advice: List<CoachAdvice>, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth().testTag("brisk_coach_card")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.brisk_coach_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            advice.forEachIndexed { i, item ->
                Text(coachText(item), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("brisk_coach_item_$i"))
            }
            Text(
                stringResource(R.string.brisk_coach_safety),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun coachText(a: CoachAdvice): String = when (a.kind) {
    CoachKind.FIRST_WALK -> stringResource(R.string.brisk_coach_first_walk)
    CoachKind.GOAL_REACHED -> stringResource(R.string.brisk_coach_goal_reached, a.a)
    CoachKind.GOAL_REMAINING -> stringResource(R.string.brisk_coach_goal_remaining, a.a, a.b, a.c)
    CoachKind.REST_DAY -> stringResource(R.string.brisk_coach_rest_day, a.a)
    CoachKind.BREAK -> stringResource(R.string.brisk_coach_break, a.a)
    CoachKind.TIME_TREND_UP -> stringResource(R.string.brisk_coach_time_up, a.a)
    CoachKind.TIME_TREND_FLAT -> stringResource(R.string.brisk_coach_time_flat)
    CoachKind.INCREASE_CAP -> stringResource(R.string.brisk_coach_cap, a.a, a.b)
    CoachKind.SETS_UP -> stringResource(R.string.brisk_coach_sets_up, a.a, a.b)
}

/** 「今週の速歩 38/60分」 with a bar, the earlier weeks and the 「ややきつい」 hint. [weeks]: this week first. */
@Composable
private fun WeeklyGoalCard(weeks: List<BriskWeek>, modifier: Modifier = Modifier) {
    val goal = BriskWeeklyGoal.GOAL_MIN
    val current = weeks.first()
    Card(modifier = modifier.fillMaxWidth().testTag("brisk_goal_card")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.brisk_goal_this_week, current.fastMinutes, goal),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("brisk_goal_title"),
            )
            LinearProgressIndicator(
                progress = { current.progress(goal) },
                modifier = Modifier.fillMaxWidth().testTag("brisk_goal_bar"),
                color = if (current.reached(goal)) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            )
            if (current.reached(goal)) {
                Text(
                    stringResource(R.string.brisk_goal_reached),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.testTag("brisk_goal_reached"),
                )
            }
            if (weeks.size > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    weeks.drop(1).forEach { week ->
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.brisk_goal_week_label, week.weekStart.monthValue, week.weekStart.dayOfMonth),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(
                                    if (week.reached(goal)) R.string.brisk_goal_week_minutes_reached else R.string.brisk_goal_week_minutes,
                                    week.fastMinutes,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.brisk_goal_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatRow(label: Int, value: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun RecordRow(record: BriskRecord, isBest: Boolean, onDelete: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
            false // the row springs back; the confirm dialog decides
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.brisk_history_delete), tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
        modifier = Modifier.testTag("brisk_record_${record.id}"),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = onDelete).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(headline(record), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                    if (isBest) BestBadge()
                }
                Text(detailLine(record), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                routeLine(record)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BestBadge() {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.testTag("brisk_best_badge"),
    ) {
        Text(
            stringResource(R.string.brisk_history_best),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** 「インターバル · 24:30」 / 「タイム挑戦 · 6:48 / 目標 7:00」. */
@Composable
private fun headline(r: BriskRecord): String {
    val clock = BriskFormat.clock(r.durationSec)
    return if (r.mode == BriskMode.INTERVAL) {
        stringResource(R.string.brisk_history_headline, stringResource(R.string.brisk_mode_interval), clock)
    } else {
        stringResource(R.string.brisk_history_time_headline, stringResource(R.string.brisk_mode_time), clock, BriskFormat.clock(r.targetSec))
    }
}

/** 「16:30 · 1.9 km · 速歩 4セット」 / 「16:30 · 0.8 km · 🎉 達成」. */
@Composable
private fun detailLine(r: BriskRecord): String {
    val parts = mutableListOf(BriskHistory.timeLabel(r.startedAt), BriskHistory.distanceLabel(r.distanceM))
    if (r.mode == BriskMode.INTERVAL) {
        parts += stringResource(R.string.brisk_result_interval, r.fastSets)
    } else {
        parts += stringResource(
            when {
                r.endedEarly -> R.string.brisk_history_ended_early
                r.achieved -> R.string.brisk_result_achieved
                else -> R.string.brisk_history_missed
            },
        )
    }
    return parts.joinToString(" · ")
}

/** 「自宅 → まいばすけっと」; null when the route had no named end. */
@Composable
private fun routeLine(r: BriskRecord): String? {
    if (r.fromName == null && r.toName == null) return null
    return stringResource(
        R.string.brisk_history_route,
        r.fromName ?: stringResource(R.string.brisk_history_here),
        r.toName ?: stringResource(R.string.brisk_history_destination),
    )
}

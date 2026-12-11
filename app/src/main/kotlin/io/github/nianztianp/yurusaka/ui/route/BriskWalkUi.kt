package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.route.walk.BriskFormat
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskResult
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
import io.github.nianztianp.yurusaka.core.route.walk.BriskUi
import kotlin.math.abs

/** Green: ahead of the target. */
val BriskAheadColor = Color(0xFF2E7D32)

/** Orange: behind the target. */
val BriskBehindColor = Color(0xFFE65100)

@Composable
private fun deltaText(seconds: Int): String {
    val s = abs(seconds)
    return if (s < 60) stringResource(R.string.brisk_sec, s) else stringResource(R.string.brisk_min_sec, s / 60, s % 60)
}

/**
 * The extra banner line of a running 快走 (`docs/BRISK_WALK.md`): インターバル 「速く 2:10 · ⏱ 8:12 · 2セット」;
 * タイム挑戦 「⏱ 3:12 · 目標 7:00 · +15秒 先行」 (green) / 「−20秒 遅れ」 (orange) / 「坂なので自分のペースで」.
 * With [onPause], a small ⏸ / ▶ button after it (一時停止 / 再開, tag `brisk_pause`); paused: 「⏱ 8:12 · 一時停止中」.
 */
@Composable
fun BriskLine(brisk: BriskUi, modifier: Modifier = Modifier, onPause: (() -> Unit)? = null) {
    if (onPause == null) {
        BriskText(brisk, modifier)
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BriskText(brisk, Modifier.weight(1f, fill = false))
        IconButton(onClick = onPause, modifier = Modifier.size(28.dp).testTag("brisk_pause")) {
            Icon(
                if (brisk.userPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = stringResource(if (brisk.userPaused) R.string.brisk_resume else R.string.brisk_pause),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun BriskText(brisk: BriskUi, modifier: Modifier) {
    val elapsed = stringResource(R.string.brisk_elapsed, BriskFormat.clock(brisk.elapsedSec))
    if (brisk.userPaused || brisk.paused) {
        // 一時停止 (user), or no fix for a while (BriskSession.NO_FIX_PAUSE_MS): the timer stands still.
        Text(
            listOf(elapsed, stringResource(if (brisk.userPaused) R.string.brisk_paused_user else R.string.brisk_paused_no_fix)).joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            modifier = modifier.testTag("brisk_line"),
        )
        return
    }
    if (brisk.mode == BriskMode.INTERVAL) {
        val phase = stringResource(if (brisk.fast) R.string.brisk_fast else R.string.brisk_slow, BriskFormat.clock(brisk.phaseRemainingSec))
        val text = listOfNotNull(
            phase, elapsed, stringResource(R.string.brisk_sets, brisk.sets).takeIf { brisk.sets > 0 },
        ).joinToString(" · ")
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (brisk.fast) FontWeight.Bold else FontWeight.Normal,
            color = if (brisk.fast) BriskBehindColor else BriskAheadColor,
            maxLines = 1,
            modifier = modifier.testTag("brisk_line"),
        )
        return
    }
    val ahead = brisk.aheadSec
    val judgement = when {
        brisk.onSlope -> stringResource(R.string.brisk_slope)
        ahead == null -> null
        ahead >= 0 -> stringResource(R.string.brisk_ahead, deltaText(ahead))
        else -> stringResource(R.string.brisk_behind, deltaText(ahead))
    }
    val color = when {
        brisk.onSlope || ahead == null -> Color.Unspecified
        ahead >= 0 -> BriskAheadColor
        else -> BriskBehindColor
    }
    Text(
        listOfNotNull(elapsed, stringResource(R.string.brisk_target, BriskFormat.clock(brisk.targetSec)), judgement).joinToString(" · "),
        style = MaterialTheme.typography.titleSmall,
        color = color,
        maxLines = 1,
        modifier = modifier.testTag("brisk_line"),
    )
}

/** The small result card after arrival or 終了. × and Back are [onDismiss]; 「記録」 opens the history (the session is saved by then). */
@Composable
fun BriskResultCard(result: BriskResult, onDismiss: () -> Unit, modifier: Modifier = Modifier, onOpenHistory: () -> Unit = {}) {
    val clock = BriskFormat.clock(result.elapsedSec)
    val avg = stringResource(R.string.brisk_result_avg, result.avgMPerMin)
    val text = if (result.mode == BriskMode.INTERVAL) {
        listOf(stringResource(R.string.brisk_result_interval, result.sets), stringResource(R.string.brisk_result_total, clock), avg)
    } else {
        listOfNotNull(
            stringResource(if (result.arrived) R.string.brisk_result_arrived else R.string.brisk_result_ended, clock),
            stringResource(R.string.brisk_target, BriskFormat.clock(result.targetSec)),
            avg,
            when (result.achieved) {
                true -> stringResource(R.string.brisk_result_achieved)
                false -> stringResource(R.string.brisk_result_miss, deltaText(result.missSec))
                null -> null
            },
        )
    }.joinToString(" · ")
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("brisk_result"),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleSmall)
                if (result.newBest) {
                    Text(
                        stringResource(R.string.brisk_result_new_best),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("brisk_new_best"),
                    )
                }
            }
            TextButton(onClick = onOpenHistory, modifier = Modifier.testTag("brisk_result_history")) {
                Text(stringResource(R.string.brisk_result_history))
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp).testTag("brisk_result_dismiss")) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.brisk_result_dismiss))
            }
        }
    }
}

/**
 * The tiny mode choice after 「🏃 快走」: two rows, the last used one preselected, then 開始. [goalTargetSec] is the route's
 * Google time times (1 − goal), shown so the owner sees the target before starting.
 */
@Composable
fun BriskModeDialog(
    settings: BriskSettings,
    googleSec: Int,
    onStart: (BriskMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(settings.mode) }
    val target = (googleSec * (1.0 - settings.goal)).toInt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.brisk_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ModeRow(
                    selected = mode == BriskMode.INTERVAL, tag = "brisk_mode_interval",
                    title = stringResource(R.string.brisk_mode_interval),
                    sub = stringResource(R.string.brisk_mode_interval_sub, settings.fastMin, settings.slowMin),
                ) { mode = BriskMode.INTERVAL }
                ModeRow(
                    selected = mode == BriskMode.TIME_ATTACK, tag = "brisk_mode_time",
                    title = stringResource(R.string.brisk_mode_time),
                    sub = stringResource(R.string.brisk_mode_time_sub, settings.goalPercent, BriskFormat.clock(target)),
                ) { mode = BriskMode.TIME_ATTACK }
            }
        },
        confirmButton = { TextButton(onClick = { onStart(mode) }, modifier = Modifier.testTag("brisk_start")) { Text(stringResource(R.string.brisk_start)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun ModeRow(selected: Boolean, tag: String, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

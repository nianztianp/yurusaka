package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.UTurnRight
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import io.github.nianztianp.yurusaka.core.route.walk.ManeuverKind
import io.github.nianztianp.yurusaka.core.route.walk.UphillHint
import io.github.nianztianp.yurusaka.core.route.walk.walkLeg
import io.github.nianztianp.yurusaka.core.route.walk.WalkEta
import io.github.nianztianp.yurusaka.core.route.walk.WalkInstructionText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R

/**
 * Follow mode readout (design §5 R1): the next instruction with the distance to it and the remaining distance.
 * The screen is kept on while this is shown. The camera does not follow (only the 現在地へ移動 button moves it).
 */
@Composable
fun FollowBanner(follow: FollowUi, onStop: () -> Unit, onAlongSearch: () -> Unit, modifier: Modifier = Modifier, onSteepTap: (() -> Unit)? = null, brisk: io.github.nianztianp.yurusaka.core.route.walk.BriskUi? = null, onBriskPause: (() -> Unit)? = null) {
    val context = LocalContext.current
    val p = follow.progress
    // The clock is re-read on every progress update and once a minute, so the arrival time stays right while standing still.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(p) { nowMs = System.currentTimeMillis() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }
    // 「…に着きました」 replaces the instruction for a few seconds after a 経由 stop was reached.
    var showReached by remember(follow.reachedStop) { mutableStateOf(follow.reachedStop != null) }
    LaunchedEffect(follow.reachedStop) {
        if (follow.reachedStop != null) {
            delay(REACHED_SHOWN_MS)
            showReached = false
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            val step = p?.takeIf { !it.arrived }?.let { it.nextStep ?: it.currentStep }
            val kind = step?.let { WalkInstructionText.maneuverKind(it.maneuver) }
            if (kind != null && p != null && !p.arrived) {
                Icon(maneuverIcon(kind), contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(28.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                when {
                    follow.noPermission -> Text(stringResource(R.string.follow_no_permission), style = MaterialTheme.typography.bodyMedium)
                    p == null -> Text(stringResource(R.string.follow_waiting), style = MaterialTheme.typography.bodyMedium)
                    p.arrived -> Text(stringResource(R.string.follow_arrived), style = MaterialTheme.typography.titleSmall)
                    else -> {
                        val seconds = WalkEta.remainingSeconds(p.remainingM, p.totalM, follow.route.durationMin, follow.route.durationSec, follow.route.walkLeg()?.slope)
                        val minutes = WalkEta.minutesShown(seconds)
                        val clock = WalkEta.arrivalClock(nowMs, seconds)
                        val eta = if (minutes == 0) stringResource(R.string.follow_eta_short, clock) else stringResource(R.string.follow_eta, minutes, clock)
                        val short = step?.let { WalkInstructionText.shorten(it.instruction) }
                        val reached = follow.reachedStop?.takeIf { showReached }
                        Text(
                            reached?.let { stringResource(R.string.follow_stop_reached, it.name) }
                                ?: short?.main ?: stringResource(R.string.follow_last_stretch),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.follow_in, RouteFormat.meters(context, p.distanceToNextM)) + " · " +
                                stringResource(R.string.follow_remaining, RouteFormat.meters(context, p.remainingM)) + " · " + eta,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        // 快走: phase countdown or lead over the target, directly under the distances (docs/BRISK_WALK.md).
                        if (brisk != null) BriskLine(brisk, onPause = onBriskPause)
                        p.nextStop?.let { stop ->
                            Text(
                                stringResource(R.string.follow_via_next, stop.name, RouteFormat.meters(context, p.distanceToStopM())),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("follow_via_next"),
                            )
                        }
                        // The remark (目的地は前方左側です) only matters near the end of the step.
                        if (short?.note != null && p.distanceToNextM <= NOTE_NEAR_M) {
                            Text(short.note, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        UphillHint.of(follow.route.walkLeg()?.slope, p.alongM.toDouble())?.let { hint ->
                            val text = when {
                                hint.onIt && hint.steep -> stringResource(R.string.follow_steep_now, RouteFormat.meters(context, hint.distanceM))
                                hint.onIt -> stringResource(R.string.follow_uphill_now, RouteFormat.meters(context, hint.distanceM))
                                hint.steep -> stringResource(R.string.follow_steep_ahead, RouteFormat.meters(context, hint.distanceM), RouteFormat.meters(context, hint.lengthM))
                                else -> stringResource(R.string.follow_uphill_ahead, RouteFormat.meters(context, hint.distanceM), RouteFormat.meters(context, hint.lengthM))
                            }
                            Text(
                                text,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hint.steep) SteepUphillColor else UphillColor,
                                maxLines = 1,
                                // The red warning opens the 「この坂を迂回」 card for the red stretch ahead (orange: nothing).
                                modifier = if (hint.steep && onSteepTap != null) Modifier.clickable(onClick = onSteepTap).testTag("follow_steep_hint") else Modifier,
                            )
                        }
                        if (follow.route.provider == io.github.nianztianp.yurusaka.core.model.Provider.VALHALLA_WALK) {
                            Text(stringResource(R.string.walk_osm_credit_short), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1)
                        }
                        // A steep downhill within 100 m (or being walked): a small purple hint, only when no uphill hint is shown.
                        val slope = follow.route.walkLeg()?.slope
                        if (UphillHint.of(slope, p.alongM.toDouble()) == null &&
                            slope?.downSpans?.any { it.toM > p.alongM && it.fromM - p.alongM <= DOWNHILL_NEAR_M } == true
                        ) {
                            Text(stringResource(R.string.follow_steep_down), style = MaterialTheme.typography.labelMedium, color = SteepDownhillColor, maxLines = 1)
                        }
                        if (p.offRoute) {
                            Text(stringResource(R.string.follow_off_route, p.offsetM), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            // Needs a fix: the search starts from where the owner stands.
            if (p != null && !p.arrived) {
                IconButton(onClick = onAlongSearch, modifier = Modifier.size(40.dp).testTag("follow_along")) {
                    Icon(Icons.Outlined.AddLocationAlt, contentDescription = stringResource(R.string.along_open))
                }
            }
            TextButton(onClick = onStop, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(stringResource(R.string.follow_stop)) }
        }
    }
}

private const val NOTE_NEAR_M = 100
private const val DOWNHILL_NEAR_M = 100
private const val REACHED_SHOWN_MS = 8_000L

private fun maneuverIcon(kind: ManeuverKind): ImageVector = when (kind) {
    ManeuverKind.STRAIGHT -> Icons.Default.Straight
    ManeuverKind.LEFT -> Icons.Default.TurnLeft
    ManeuverKind.RIGHT -> Icons.Default.TurnRight
    ManeuverKind.SLIGHT_LEFT -> Icons.Default.TurnSlightLeft
    ManeuverKind.SLIGHT_RIGHT -> Icons.Default.TurnSlightRight
    ManeuverKind.SHARP_LEFT -> Icons.Default.TurnSharpLeft
    ManeuverKind.SHARP_RIGHT -> Icons.Default.TurnSharpRight
    ManeuverKind.U_TURN_LEFT -> Icons.Default.UTurnLeft
    ManeuverKind.U_TURN_RIGHT -> Icons.Default.UTurnRight
}

package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.RouteClock

private val WalkGrey = Color(0xFF78909C)

/** The steps of a walking route, Google Maps style. [showTimes] adds the estimated clock times. */
@Composable
fun RouteCard(
    route: Route,
    showTimes: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        route.legs.forEachIndexed { index, leg ->
            when (leg) {
                is Leg.Walk -> WalkLeg(route, leg, index, showTimes, previous = route.legs.getOrNull(index - 1))
            }
        }
        val last = route.legs.lastOrNull()
        if (last != null) {
            val to = when (last) {
                is Leg.Walk -> last.to
            }
            val end = if (showTimes) RouteClock.legStart(route, last).plusMinutes(
                when (last) {
                    is Leg.Walk -> last.minutes
                }.toLong(),
            ) else null
            TimelineRow(end?.let(RouteFormat::clock), Color.Transparent, dot = true) {
                Text(to.name, style = MaterialTheme.typography.titleSmall)
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.card_total, route.durationMin), style = MaterialTheme.typography.labelLarge)
            // Whose route this is: Google's, or OpenStreetMap's (credit required by the ODbL).
            Text(
                stringResource(if (route.provider == Provider.VALHALLA_WALK) R.string.walk_osm_credit_short else R.string.card_walk_total_note),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun WalkLeg(route: Route, leg: Leg.Walk, index: Int, showTimes: Boolean, previous: Leg?) {
    val context = LocalContext.current
    var showSteps by rememberSaveable(route.provider, route.durationMin, index) { mutableStateOf(false) }
    TimelineRow(
        time = leg.takeIf { showTimes }?.let { RouteFormat.clock(RouteClock.legStart(route, it)) },
        color = WalkGrey,
        dot = true,
        dashed = true,
    ) {
        Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(leg.from.name, style = MaterialTheme.typography.titleSmall)
            leg.from.gateway?.let { g ->
                if (leg.exit == null) Text(stringResource(R.string.card_entrance, g), style = MaterialTheme.typography.bodySmall)
            }
            leg.exit?.let {
                Text(stringResource(R.string.card_exit, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = WalkGrey)
                Text(stringResource(R.string.card_walk, leg.minutes, leg.meters), style = MaterialTheme.typography.bodyMedium)
            }
            leg.to.gateway?.let { Text(stringResource(R.string.card_entrance, it), style = MaterialTheme.typography.bodySmall) }
            if (leg.steps.isNotEmpty()) {
                Text(
                    stringResource(if (showSteps) R.string.card_steps_hide else R.string.card_steps_show),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { showSteps = !showSteps }.padding(vertical = 4.dp),
                )
                if (showSteps) {
                    leg.steps.forEach { step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(RouteFormat.meters(context, step.meters), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                            Text(step.instruction, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeChip(text: String) {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** One row of the vertical timeline: time on the left, a coloured rail with an optional dot, content on the right. */
@Composable
private fun TimelineRow(
    time: String?,
    color: Color,
    dot: Boolean,
    dashed: Boolean = false,
    lineBelow: Boolean = true,
    /** Non-null: the time is a blue, underlined button (「ここから再検索」). */
    onTimeClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val timeClickLabel = stringResource(R.string.mid_search_a11y)
    // The rail is drawn behind the row: intrinsic height of the
    // FlowRow in the content came out too small and clipped the 停車駅 button and the last stops.
    val railWidth = if (dashed) 3.dp else 5.dp
    val railColor = if (dashed) color.copy(alpha = 0.5f) else color
    Row(
        Modifier.fillMaxWidth().drawBehind {
            if (lineBelow && color != Color.Transparent) {
                val x = 44.dp.toPx() + 10.dp.toPx() - railWidth.toPx() / 2
                drawRect(railColor, Offset(x, 0f), Size(railWidth.toPx(), size.height))
            }
        },
    ) {
        Text(
            time.orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = if (onTimeClick != null) MaterialTheme.colorScheme.primary else Color.Unspecified,
            textDecoration = if (onTimeClick != null) TextDecoration.Underline else null,
            modifier = Modifier.width(44.dp).padding(top = 2.dp).then(
                if (onTimeClick != null) Modifier.clickable(role = Role.Button, onClickLabel = timeClickLabel, onClick = onTimeClick)
                else Modifier,
            ),
        )
        Box(Modifier.width(20.dp), contentAlignment = Alignment.TopCenter) {
            if (dot) {
                Box(Modifier.padding(top = 4.dp).width(11.dp).height(11.dp).background(if (color == Color.Transparent) MaterialTheme.colorScheme.onSurface else color, CircleShape))
            }
        }
        Box(Modifier.weight(1f).padding(start = 8.dp)) { content() }
    }
}

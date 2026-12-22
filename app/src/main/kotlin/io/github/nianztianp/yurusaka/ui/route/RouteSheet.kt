package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.isWalk
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid
import io.github.nianztianp.yurusaka.core.route.walk.WalkChoice
import io.github.nianztianp.yurusaka.core.route.walk.WalkLabel
import io.github.nianztianp.yurusaka.core.route.walk.walkCandidate
import io.github.nianztianp.yurusaka.core.route.walk.walkLeg
import io.github.nianztianp.yurusaka.core.route.PatternKeys
import io.github.nianztianp.yurusaka.core.route.RouteClock
import io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest
import io.github.nianztianp.yurusaka.platform.gmaps.MapsHandoff
import io.github.nianztianp.yurusaka.platform.gmaps.MapsHandoffs
import io.github.nianztianp.yurusaka.platform.links.YahooHandoffs

/** Everything the sheet can ask for; the host (MapScreen) wires these to the view models and launchers. */
class RouteSheetActions(
    val onSelect: (String?) -> Unit,
    val onResearch: () -> Unit,
    val onFollow: (Route) -> Unit,
    val onOpenMaps: (MapsHandoff) -> Unit,
    val onOpenWebView: (String) -> Unit,
    val onOpenYahoo: (String) -> Unit,
    /** 「ルート沿いで探す」 on the walking card: opens the panel. */
    val onAlongSearch: () -> Unit = {},
    /** ✕ on a 「経由: …」 row: removes that stop and walks the route again. */
    val onRemoveStop: (String) -> Unit = {},
    /** Shows walking route i of [TabRouteState.walkOptions]. */
    val onSelectWalk: (Int) -> Unit = {},
    /** 「ほかに N ルート」: adds the hidden walks as chips. */
    val onShowHiddenWalks: () -> Unit = {},
    /** 「急坂なしなら +N分」: adds the quickest far red-free walk as a chip and selects it. */
    val onShowFarWalk: () -> Unit = {},
    /** Taps the 「経由」 chip made by 「ここを経由」: shows that route. */
    val onSelectManualVia: () -> Unit = {},
    /** ✕ on the 「経由」 chip: drops the manual via. */
    val onRemoveManualVia: () -> Unit = {},
    /** 「🏃 快走」 → mode chosen: starts follow mode and the exercise timer (`docs/BRISK_WALK.md`). */
    val onBrisk: (Route, io.github.nianztianp.yurusaka.core.route.walk.BriskMode) -> Unit = { _, _ -> },
)

/**
 * The walking result of the trip (with its hill-aware alternatives) and, when the walk is long or there is none, the
 * 「電車・バスで行く」 card that hands the trip to a transit app ([TransitSuggest]).
 */
@Composable
fun RouteSheet(
    request: RouteRequest,
    state: TabRouteState,
    nowMs: Long,
    actions: RouteSheetActions,
    modifier: Modifier = Modifier,
    /** Shrunk to a one-line bar so the map shows; the results stay in memory. */
    collapsed: Boolean = false,
    onCollapsedChange: (Boolean) -> Unit = {},
    /** 快走 settings: the preselected mode and what the mode choice shows. */
    brisk: io.github.nianztianp.yurusaka.core.route.walk.BriskSettings = io.github.nianztianp.yurusaka.core.route.walk.BriskSettings(),
    /** 設定 → 電車・バスの提案: walks longer than this get the transit card. */
    transitSuggestMin: Int = TransitSuggest.DEFAULT_MIN,
) {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val density = LocalDensity.current
    val defaultMaxHeight = (screenHeightDp * 0.55f).dp
    // Height the user dragged the top edge to, as a fraction of the screen; null = content height up to 55%.
    var heightFraction by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    var measuredListPx by remember { mutableIntStateOf(0) }
    val screenHeightPx = with(density) { screenHeightDp.dp.toPx() }
    val dragState = rememberDraggableState { delta ->
        val base = if (heightFraction.isNaN()) measuredListPx / screenHeightPx else heightFraction
        heightFraction = (base - delta / screenHeightPx).coerceIn(MIN_SHEET_FRACTION, MAX_SHEET_FRACTION)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        if (collapsed) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.loading) stringResource(R.string.route_searching)
                    else stringResource(R.string.route_results_summary, state.walkOptions.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onCollapsedChange(false) }) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.route_results_expand))
                }
            }
            return@Surface
        }
        Column {
        // Drag handle: pulling the top edge resizes the sheet, which stays anchored to the bottom.
        // The fold button sits on the handle row, so no extra row is spent on it.
        Box(
            Modifier.fillMaxWidth().height(40.dp).draggable(dragState, Orientation.Vertical),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(40.dp).height(4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
            IconButton(onClick = { onCollapsedChange(true) }, modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.route_results_collapse))
            }
        }
        LazyColumn(
            (if (heightFraction.isNaN()) Modifier.heightIn(max = defaultMaxHeight) else Modifier.height((heightFraction * screenHeightDp).dp))
                .onSizeChanged { measuredListPx = it.height },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.loading) {
                item("loading") {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.padding(2.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.route_searching))
                    }
                }
            }
            state.error?.let { error ->
                item("error") { ErrorCard(error, request, state, nowMs, actions) }
            }
            state.walk?.let { walk ->
                item("walk") {
                    WalkRow(request, walk, state, nowMs, selected = state.selectedKey == PatternKeys.WALK, actions, brisk)
                }
            }
            if (state.status == RouteStatus.LOADED && state.error == null &&
                TransitSuggest.shouldSuggest(state.walk?.durationMin, transitSuggestMin)
            ) {
                item("transit") { TransitCard(request, state, nowMs, actions) }
            }
        }
        }
    }
}

/**
 * 「電車・バスで行く」: this app has no transit routing, so a long walk (or no walk at all) is handed to a transit app with
 * the same start, goal and time: Google マップ (trains and buses), and Yahoo!乗換案内 when both ends have a name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransitCard(request: RouteRequest, state: TabRouteState, nowMs: Long, actions: RouteSheetActions) {
    val maps = MapsHandoffs.transit(request, state.origin)
    val today = RouteFormat.today(nowMs)
    val walkMin = state.walk?.durationMin
    Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth().testTag("transit_card")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.transit_title), style = MaterialTheme.typography.titleMedium)
            Text(
                if (walkMin != null) stringResource(R.string.transit_long_walk, walkMin) else stringResource(R.string.transit_no_walk),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (maps != null) {
                    FilledTonalButton(onClick = { actions.onOpenMaps(maps) }, modifier = Modifier.testTag("transit_maps")) {
                        Text(stringResource(R.string.transit_google) + (maps.time?.let { " · " + handoffTimeText(it, today) } ?: ""))
                    }
                    if (maps.web) {
                        TextButton(onClick = { actions.onOpenWebView(maps.url) }) { Text(stringResource(R.string.handoff_in_app_browser)) }
                    }
                }
                YahooHandoffs.names(request)?.let { (from, to) ->
                    val yahoo = YahooHandoffs.of(from, to, request.time, nowMs)
                    OutlinedButton(onClick = { actions.onOpenYahoo(yahoo.url) }, modifier = Modifier.testTag("transit_yahoo")) {
                        Text(stringResource(R.string.handoff_yahoo))
                    }
                }
            }
        }
    }
}

private const val MIN_SHEET_FRACTION = 0.15f
private const val MAX_SHEET_FRACTION = 0.9f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalkRow(request: RouteRequest, walk: Route, state: TabRouteState, nowMs: Long, selected: Boolean, actions: RouteSheetActions, brisk: io.github.nianztianp.yurusaka.core.route.walk.BriskSettings) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val leg = walk.walkLeg()
    val candidates = state.walkOptions.map { it.walkCandidate() }
    val fastest = WalkChoice.fastest(candidates)
    val flattest = WalkChoice.flattest(candidates)
    val shown = state.walkIndex.takeIf { it in state.walkOptions.indices } ?: 0
    // The route shown climbs less than the quickest one: say why it is not the quickest.
    val flatter = !state.manualSelected && shown != fastest && (leg?.slope?.ascentM ?: Int.MAX_VALUE) < (candidates.getOrNull(fastest)?.ascentM ?: 0)
    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = if (selected) 8.dp else 1.dp,
        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.clickable { actions.onSelect(if (selected) null else PatternKeys.WALK) }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.pattern_walk), style = MaterialTheme.typography.titleMedium)
                if (flatter) {
                    Text(stringResource(R.string.walk_flatter), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                listOfNotNull(
                    stringResource(R.string.pattern_duration, walk.durationMin),
                    leg?.let { RouteFormat.meters(context, it.meters) },
                    leg?.slope?.let { climbText(it.ascentM) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (selected) {
                if (state.walkOptions.size > 1 || state.manualVia != null) {
                    // One line, scrolling sideways (≤ 3 routes after WalkChoice.order), like Google Maps' route tabs.
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.walkOptions.forEachIndexed { i, option ->
                            val climb = option.walkLeg()?.slope?.ascentM
                            // 坂なし / 急坂なし (only the best route of each kind), with 最短 in front when it is the quickest too.
                            val avoidTag = when (WalkChoice.avoidLabel(i, candidates)) {
                                WalkLabel.NO_SLOPE -> stringResource(R.string.walk_option_no_slope)
                                WalkLabel.NO_STEEP -> stringResource(R.string.walk_option_no_steep)
                                WalkLabel.LESS_STEEP -> stringResource(R.string.walk_option_less_steep)
                                null -> null
                            }
                            val tag = when {
                                avoidTag != null && i == fastest -> stringResource(R.string.walk_option_fastest) + " · " + avoidTag
                                avoidTag != null -> avoidTag
                                i == fastest -> stringResource(R.string.walk_option_fastest)
                                i == flattest -> stringResource(R.string.walk_option_flattest)
                                else -> null
                            }
                            androidx.compose.material3.FilterChip(
                                selected = !state.manualSelected && i == shown,
                                onClick = { actions.onSelectWalk(i) },
                                label = {
                                    Text(
                                        listOfNotNull(
                                            tag, stringResource(R.string.pattern_duration, option.durationMin), climb?.let { climbText(it) },
                                            // Route data from OpenStreetMap (Valhalla): credited on the chip and in the card.
                                            stringResource(R.string.walk_option_osm).takeIf { option.provider == Provider.VALHALLA_WALK },
                                        ).joinToString(" · "),
                                    )
                                },
                            )
                        }
                        // 「ここを経由」: the walk through the long-pressed point, selected when made; ✕ drops it.
                        state.manualVia?.let { manual ->
                            val climb = manual.route.walkLeg()?.slope?.ascentM
                            androidx.compose.material3.FilterChip(
                                selected = state.manualSelected,
                                onClick = actions.onSelectManualVia,
                                label = {
                                    Text(
                                        listOfNotNull(
                                            stringResource(R.string.walk_option_manual_via),
                                            stringResource(R.string.pattern_duration, manual.route.durationMin),
                                            climb?.let { climbText(it) },
                                        ).joinToString(" · "),
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close, contentDescription = stringResource(R.string.manual_via_remove),
                                        modifier = Modifier.size(18.dp).clickable { actions.onRemoveManualVia() }.testTag("manual_via_remove"),
                                    )
                                },
                                modifier = Modifier.testTag("manual_via_chip"),
                            )
                        }
                    }
                }
                // One small grey line at most: no 急坂なし route within +12 min although the shown walk has red (any setting),
                // else the 坂を避ける setting found no 坂なし route.
                val farFor = WalkChoice.farPick(state.walkFar.map { it.walkCandidate() }, candidates, state.walkAvoid)?.let { state.walkFar[it] }
                if (state.manualSelected) {
                    // The notes below are about the chosen walks, not about the manual via route.
                } else if (farFor != null) {
                    val noSlope = farFor.walkCandidate().noSlope
                    Text(
                        stringResource(
                            if (noSlope) R.string.walk_far_no_slope else R.string.walk_far_no_steep,
                            farFor.durationMin - candidates.minOf { it.durationMin }, farFor.durationMin,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { actions.onShowFarWalk() }.padding(vertical = 4.dp).testTag("walk_far"),
                    )
                } else {
                    val noRedFree = walk.walkCandidate().hasSteep && candidates.none { it.noSteep }
                    val noAvoid = when {
                        noRedFree -> R.string.walk_no_red_free
                        state.walkAvoid == WalkAvoid.ALL && shown == 0 && walk.walkCandidate().hasUphill -> R.string.walk_avoid_none_all
                        else -> null
                    }
                    state.walkAvoid.limits?.let { lim ->
                        val over = walk.walkCandidate().load(lim)?.overLimitM ?: 0
                        if (over >= WalkChoice.PRESET_MIN_OVER_M) {
                            Text(
                                stringResource(R.string.walk_preset_over, stringResource(presetNameRes(state.walkAvoid)), lim.avoidUpPercent.toInt(), over),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("walk_preset_over"),
                            )
                        }
                        Text(
                            stringResource(R.string.settings_walk_preset_disclaimer),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (noAvoid != null) {
                        Text(stringResource(noAvoid), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (state.walkHidden.isNotEmpty()) {
                    Text(
                        stringResource(R.string.walk_hidden_more, state.walkHidden.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { actions.onShowHiddenWalks() }.padding(vertical = 4.dp).testTag("walk_hidden_more"),
                    )
                }
                leg?.slope?.let { slope ->
                    // One small line: steepest grade and the colour legend (only with coloured stretches), then the credit.
                    Text(
                        listOfNotNull(
                            slope.takeIf { it.spans.isNotEmpty() }?.let { stringResource(R.string.walk_steepest, it.steepestPercent) },
                            stringResource(R.string.walk_slope_legend).takeIf { slope.spans.isNotEmpty() },
                            stringResource(R.string.walk_slope_legend_down).takeIf { slope.downSpans.isNotEmpty() },
                            stringResource(R.string.walk_slope_source),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (walk.provider == Provider.VALHALLA_WALK) {
                    Text(stringResource(R.string.walk_osm_credit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // The step list is long and follow mode guides anyway: folded by default so the map keeps its room.
                var showSteps by rememberSaveable(shown) { mutableStateOf(false) }
                var showBrisk by rememberSaveable(shown) { mutableStateOf(false) }
                if (showBrisk) {
                    BriskModeDialog(
                        settings = brisk, googleSec = walk.durationSec ?: (walk.durationMin * 60),
                        onStart = { mode -> showBrisk = false; actions.onBrisk(walk, mode) },
                        onDismiss = { showBrisk = false },
                    )
                }
                if (showSteps) RouteCard(walk, showTimes = false)
                ViaStopRows(state, actions)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(onClick = { actions.onFollow(walk) }) { Text(stringResource(R.string.card_follow)) }
                    OutlinedButton(onClick = { showBrisk = true }, modifier = Modifier.testTag("brisk_open")) { Text(stringResource(R.string.brisk_button)) }
                    OutlinedButton(onClick = actions.onAlongSearch, modifier = Modifier.testTag("along_open")) {
                        Icon(Icons.Outlined.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.along_open), Modifier.padding(start = 6.dp))
                    }
                    TextButton(onClick = { showSteps = !showSteps }) {
                        Text(stringResource(if (showSteps) R.string.walk_hide_steps else R.string.walk_show_steps))
                    }
                }
                HandoffButtons(request, nowMs = nowMs, actions = actions)
            }
        }
    }
}

/** 「経由: {name}」 with a ✕ for each stop of the walk, the update spinner and the failure text. */
@Composable
private fun ViaStopRows(state: TabRouteState, actions: RouteSheetActions) {
    state.shownStops.forEach { stop ->
        Row(Modifier.fillMaxWidth().testTag("via_row"), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.via_stop_row, stop.name),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { actions.onRemoveStop(stop.id) }, enabled = !state.viaLoading, modifier = Modifier.testTag("via_remove")) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.via_remove))
            }
        }
    }
    if (state.viaLoading) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.via_updating), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (state.manualLoading && !state.viaLoading) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.via_updating), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (state.manualFailed && !state.viaFailed) {
        Text(stringResource(R.string.manual_via_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("manual_via_failed"))
    }
    if (state.viaFailed) {
        Text(stringResource(R.string.via_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("via_failed"))
    }
}

/** 「上り 12 m」, or 「ほぼ平坦」 under [FLAT_M]. */
@Composable
private fun climbText(ascentM: Int): String =
    if (ascentM < FLAT_M) stringResource(R.string.walk_flat) else stringResource(R.string.walk_climb, ascentM)

private const val FLAT_M = 3

/** 「Google マップで開く」 for the walk (the label shows the time it carries, if any). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HandoffButtons(request: RouteRequest, nowMs: Long, actions: RouteSheetActions) {
    val maps = MapsHandoffs.walking(request) ?: return
    val today = RouteFormat.today(nowMs)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = { actions.onOpenMaps(maps) }) { Text(mapsButtonLabel(maps.time, today)) }
        if (maps.web) {
            TextButton(onClick = { actions.onOpenWebView(maps.url) }) { Text(stringResource(R.string.handoff_in_app_browser)) }
        }
    }
}

/** The Japanese message for a failed search. */
@Composable
internal fun routeErrorMessage(error: RouteError): String = when (error) {
    RouteError.GoogleKeyMissing -> stringResource(R.string.route_error_google_key)
    RouteError.NoLocation -> stringResource(R.string.route_error_no_location)
    RouteError.Network -> stringResource(R.string.route_error_network)
    is RouteError.Api -> stringResource(R.string.route_error_api, error.httpCode) + (error.detail?.let { "\n$it" } ?: "")
}

/** An API failure: say what happened and offer Google マップ with the same time (design §7.7). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ErrorCard(error: RouteError, request: RouteRequest, state: TabRouteState, nowMs: Long, actions: RouteSheetActions) {
    val message = routeErrorMessage(error)
    val maps = MapsHandoffs.transit(request, state.origin)
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(stringResource(R.string.route_error_fallback), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (maps != null) {
                    FilledTonalButton(onClick = { actions.onOpenMaps(maps) }) { Text(mapsButtonLabel(maps.time, RouteFormat.today(nowMs))) }
                    if (maps.web) {
                        TextButton(onClick = { actions.onOpenWebView(maps.url) }) { Text(stringResource(R.string.handoff_in_app_browser)) }
                    }
                }
                if (error != RouteError.GoogleKeyMissing) {
                    TextButton(onClick = actions.onResearch) { Text(stringResource(R.string.route_research)) }
                }
            }
        }
    }
}

private fun presetNameRes(a: WalkAvoid): Int = when (a) {
    WalkAvoid.WHEELCHAIR -> R.string.walk_avoid_wheelchair
    WalkAvoid.STROLLER -> R.string.walk_avoid_stroller
    else -> R.string.walk_avoid_elderly
}

package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode

/** Which end the picker is editing. */
/** [VIA]: the picker opened from 「ルート沿いで探す」 to add a known place as a stop (no 現在地, no history of ends). */
enum class EndpointSlot { FROM, TO, VIA }

/**
 * The route search panel: start and goal, 今すぐ/出発/到着/終電 with a date-time (carried into the Google マップ /
 * Yahoo!乗換案内 handoffs) and 「検索」. It only edits the stored [RouteRequest]; changing the time never calls an API.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutePanel(
    tabId: String,
    request: RouteRequest,
    loading: Boolean,
    onEditEndpoint: (EndpointSlot) -> Unit,
    onSwap: () -> Unit,
    onClear: () -> Unit,
    onMode: (RouteTimeMode) -> Unit,
    /** Opens the date-time dialog for [mode] (the chips, and the time button with the current mode). */
    onPickTime: (RouteTimeMode) -> Unit,
    onResearch: () -> Unit,
    /** The bookmark star of this request (only for a complete request). */
    bookmarked: Boolean = false,
    onToggleBookmark: () -> Unit = {},
    /** Recent route searches, shown while the request is still being chosen. */
    history: List<RouteHistoryEntry> = emptyList(),
    onRunHistory: (RouteHistoryEntry) -> Unit = {},
    onToggleHistoryBookmark: (RouteHistoryEntry) -> Unit = {},
    onDeleteHistory: (RouteHistoryEntry) -> Unit = {},
    /** Changes when new results arrive (search time); the panel then folds to one line so the route shows. */
    resultsKey: Long = 0L,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(tabId) { mutableStateOf(true) }
    LaunchedEffect(resultsKey) { if (resultsKey != 0L) expanded = false }

    // Folded with a complete request: one line 「出発 → 目的」; a tap on it (or ⌄) opens the full panel again.
    if (!expanded && request.isComplete) {
        Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, shadowElevation = 4.dp) {
            Row(Modifier.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        if (bookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = stringResource(if (bookmarked) R.string.route_bookmark_remove else R.string.route_bookmark_add),
                    )
                }
                Text(
                    stringResource(R.string.route_summary, endpointName(request.from, R.string.route_choose_origin), endpointName(request.to, R.string.route_choose_destination)),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { expanded = true }.padding(vertical = 12.dp),
                )
                IconButton(onClick = { expanded = true }) { Icon(Icons.Default.ExpandMore, stringResource(R.string.route_expand)) }
                IconButton(onClick = onClear) { Icon(Icons.Default.Close, stringResource(R.string.route_clear)) }
            }
        }
        return
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 8.dp)) {
            // Header: bookmark on the left, collapse and close on the right. Nothing else, so it stays short.
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleBookmark, enabled = request.isComplete) {
                    Icon(
                        if (bookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = stringResource(if (bookmarked) R.string.route_bookmark_remove else R.string.route_bookmark_add),
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        stringResource(if (expanded) R.string.route_collapse else R.string.route_expand),
                    )
                }
                IconButton(onClick = onClear) { Icon(Icons.Default.Close, stringResource(R.string.route_clear)) }
            }

            // Endpoints take the full width; the swap sits at the end of the block. Names are never hidden.
            Row(Modifier.padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    EndpointRow(stringResource(R.string.route_from), request.from, R.string.route_choose_origin) { onEditEndpoint(EndpointSlot.FROM) }
                    EndpointRow(stringResource(R.string.route_to), request.to, R.string.route_choose_destination) { onEditEndpoint(EndpointSlot.TO) }
                }
                if (request.isComplete) {
                    IconButton(onClick = onSwap) { Icon(Icons.Default.SwapVert, stringResource(R.string.route_swap)) }
                }
            }

            if (expanded) {
                Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Mode chips and the date-time chip on one line when they fit (FlowRow wraps otherwise).
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RouteTimeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = request.time.mode == mode,
                                // 今すぐ switches at once; 出発/到着/終電 always open the time dialog, even when already selected.
                                onClick = { if (mode == RouteTimeMode.NOW) onMode(mode) else onPickTime(mode) },
                                label = { Text(stringResource(RouteFormat.modeLabelRes(mode))) },
                            )
                        }
                        if (request.time.mode != RouteTimeMode.NOW) {
                            AssistChip(
                                onClick = { onPickTime(request.time.mode) },
                                label = { Text(request.time.epochMs?.let { RouteFormat.dateTime(it) } ?: stringResource(R.string.route_pick_time)) },
                                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
            }

            // Footer: the one run button on the right (normal height).
            Row(Modifier.padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                // Runs (or re-runs) the search for start and goal.
                Button(
                    onClick = onResearch,
                    enabled = request.isComplete && !loading,
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.route_run_search), Modifier.padding(start = 6.dp))
                }
            }
            if (expanded && !request.isComplete && history.isNotEmpty()) {
                Text(
                    stringResource(R.string.route_history_recent),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 12.dp),
                )
                Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                    history.take(RECENT_IN_PANEL).forEach { entry ->
                        key(entry.id) {
                            RouteHistoryRow(
                                entry = entry,
                                onRun = { onRunHistory(entry) },
                                onToggleBookmark = { onToggleHistoryBookmark(entry) },
                                onDelete = { onDeleteHistory(entry) },
                            )
                        }
                    }
                }
            }
        }
    }

}

private const val RECENT_IN_PANEL = 5


@Composable
private fun endpointName(endpoint: RouteEndpoint?, missing: Int): String = when (endpoint) {
    null -> stringResource(missing)
    RouteEndpoint.MyLocation -> stringResource(R.string.route_my_location)
    is RouteEndpoint.AtPlace -> endpoint.ref.name
}

@Composable
private fun EndpointRow(label: String, endpoint: RouteEndpoint?, missing: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 44.dp),
        )
        Text(
            endpointName(endpoint, missing),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

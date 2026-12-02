package io.github.nianztianp.yurusaka.ui.route.along

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.route.along.AlongCandidate
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.core.search.Walking
import io.github.nianztianp.yurusaka.ui.route.AlongRouteState

/**
 * 「ルート沿いで探す」 results in follow mode (docs/ROUTE_SEARCH.md §3.2): a compact strip at the bottom instead of the
 * sheet, so the map stays usable. Each tile has 「経由する」 right on it; a tap on a tile (or its map marker) only
 * highlights it. When the results are [stale] the detour badges give way to a 「再検索」 chip (never searched again
 * automatically). The camera is never moved by anything here.
 */
@Composable
fun AlongResultStrip(
    state: AlongRouteState,
    stale: Boolean,
    selectedId: String?,
    onSelect: (Place) -> Unit,
    onVia: (Place) -> Unit,
    onLevel: (DetourLevel) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    onChangeKeywords: () -> Unit,
    modifier: Modifier = Modifier,
    /** Places already on the walk (shown as 経由中), a re-route in progress, and its failure. */
    viaIds: Set<String> = emptySet(),
    viaBusy: Boolean = false,
    viaFailed: Boolean = false,
) {
    val ranked = state.ranked()
    val list = rememberLazyListState()
    // A marker tap selects a tile: bring it into view.
    LaunchedEffect(selectedId) {
        val i = ranked.indexOfFirst { it.place.id == selectedId }
        if (i >= 0) list.animateScrollToItem(i)
    }
    Surface(
        modifier.fillMaxWidth().testTag("along_strip"),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(top = 2.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.along_results_title, state.keywords.joinToString("・"), ranked.size),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (stale) {
                    AssistChip(
                        onClick = onRefresh,
                        label = { Text(stringResource(R.string.along_refresh)) },
                        leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                        modifier = Modifier.testTag("along_refresh"),
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("along_close")) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.along_close))
                }
            }
            DetourLevelChips(state.level, onLevel, Modifier.padding(horizontal = 16.dp))
            when {
                viaFailed -> Text(
                    stringResource(R.string.via_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("via_failed"),
                )
                viaBusy -> Text(stringResource(R.string.via_updating), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            if (ranked.isEmpty()) {
                EmptyLevel(state, onLevel, onChangeKeywords)
            } else {
                LazyRow(
                    state = list,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(ranked, key = { _, c -> c.place.id }) { index, c ->
                        StripTile(index + 1, c, stale, c.place.id == selectedId, c.place.id in viaIds, viaBusy, onSelect, onVia)
                    }
                }
            }
        }
    }
}

@Composable
private fun StripTile(
    number: Int,
    c: AlongCandidate,
    stale: Boolean,
    selected: Boolean,
    added: Boolean,
    busy: Boolean,
    onSelect: (Place) -> Unit,
    onVia: (Place) -> Unit,
) {
    val place = c.place
    Card(
        onClick = { onSelect(place) },
        modifier = Modifier.width(200.dp).testTag("along_strip_tile"),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$number. ${place.name}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!stale) {
                    Text(
                        stringResource(if (c.estimated) R.string.along_detour_estimate else R.string.along_detour, c.detourMin),
                        style = MaterialTheme.typography.labelLarge,
                        color = detourColor(c.detourMin),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.along_off_route, Walking.minutes(c.offsetM)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { onVia(place) },
                    enabled = !added && !busy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("along_via"),
                ) { Text(stringResource(if (added) R.string.via_added else R.string.via_add), style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

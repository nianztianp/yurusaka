package io.github.nianztianp.yurusaka.ui.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.search.NearbyFormat
import io.github.nianztianp.yurusaka.core.search.ResultItem
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Horizontal strip of search results shown above the bottom edge while no place sheet is open.
 * A tap opens the place; a long press offers 「新しいタブで開く」 (design §7.5). Nearby results show the
 * distance and estimated walking time from the anchor (§7.4).
 *
 * @param snapshotSavedAtMs non-null while the list is the stored snapshot, shown as 「保存時点」
 * @param initialIndex scroll position to restore when the tab was saved
 */
@OptIn(ExperimentalFoundationApi::class, FlowPreview::class)
@Composable
fun ResultCards(
    results: List<ResultItem>,
    snapshotSavedAtMs: Long?,
    refreshing: Boolean,
    initialIndex: Int,
    initialOffsetPx: Int,
    onClick: (Place) -> Unit,
    onOpenInNewTab: (Place) -> Unit,
    onScrolled: (index: Int, offsetPx: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex.coerceIn(0, (results.size - 1).coerceAtLeast(0)),
        initialFirstVisibleItemScrollOffset = initialOffsetPx,
    )
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .debounce(400)
            .collect { (index, offset) -> onScrolled(index, offset) }
    }
    Column(modifier) {
        if (snapshotSavedAtMs != null) {
            val time = remember(snapshotSavedAtMs) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.JAPAN).format(Date(snapshotSavedAtMs))
            }
            Text(
                stringResource(if (refreshing) R.string.results_snapshot_updating else R.string.results_snapshot, time),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
            )
        }
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(results, key = { it.place.id }) { item -> ResultCard(item, onClick, onOpenInNewTab) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ResultCard(item: ResultItem, onClick: (Place) -> Unit, onOpenInNewTab: (Place) -> Unit) {
    val place = item.place
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Card(
            modifier = Modifier
                .width(240.dp)
                .combinedClickable(onClick = { onClick(place) }, onLongClick = { menuOpen = true }),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(place.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.distanceM != null && item.walkMinutes != null) {
                    Text(
                        stringResource(R.string.nearby_distance_walk, NearbyFormat.distance(item.distanceM), item.walkMinutes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val sub = listOfNotNull(
                    place.primaryTypeLabel,
                    place.rating?.let { stringResource(R.string.place_rating_no_count, String.format(Locale.JAPAN, "%.1f", it)) },
                ).joinToString("  ·  ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                place.address?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.result_open_in_new_tab)) },
                onClick = {
                    menuOpen = false
                    onOpenInNewTab(place)
                },
            )
        }
    }
}

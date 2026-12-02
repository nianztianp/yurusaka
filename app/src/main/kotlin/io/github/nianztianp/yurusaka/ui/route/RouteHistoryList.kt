package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.ui.common.ResizableSheet

/**
 * A route request as one line: 「A → B」 and its time mode. The star on the left toggles the bookmark; the ✕ on the
 * right, or a swipe to the left, deletes the entry (history and bookmark alike).
 */
@Composable
fun RouteHistoryRow(
    entry: RouteHistoryEntry,
    onRun: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val request = entry.request
    val time = buildString {
        append(stringResource(RouteFormat.modeLabelRes(request.time.mode)))
        request.time.epochMs?.let { append("  ").append(RouteFormat.dateTime(it)) }
    }
    SwipeToDeleteRow(
        onDelete = onDelete,
        deleteDescription = stringResource(R.string.route_history_delete),
        modifier = modifier,
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onRun).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    if (entry.bookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = stringResource(
                        if (entry.bookmarked) R.string.route_bookmark_remove else R.string.route_bookmark_add,
                    ),
                )
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    endpointLabel(request.from) + " → " + endpointLabel(request.to),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.route_history_delete))
            }
        }
    }
}

/** One row of the 場所 tab: a favorite or a recent search. The caller decides what opening and deleting do. */
class SheetPlace(
    val key: String,
    val name: String,
    val address: String?,
    val onOpen: () -> Unit,
    val onDelete: () -> Unit,
)

/** A place row: name and (when known) address. Tap opens it; ✕ or a swipe to the left deletes it. */
@Composable
fun SheetPlaceRow(place: SheetPlace, modifier: Modifier = Modifier) {
    SwipeToDeleteRow(
        onDelete = place.onDelete,
        deleteDescription = stringResource(R.string.route_list_place_delete),
        modifier = modifier,
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = place.onOpen).padding(vertical = 8.dp, horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    place.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                place.address?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = place.onDelete) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.route_list_place_delete))
            }
        }
    }
}

/**
 * Swipe-to-delete wrapper shared by the route and place rows: a red background with a trash icon appears as the row
 * moves to the left; a full swipe calls [onDelete]. The row's own content sits on an opaque tonal surface so the red
 * shows only where the row has moved.
 */
@Composable
internal fun SwipeToDeleteRow(
    onDelete: () -> Unit,
    deleteDescription: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val currentOnDelete by rememberUpdatedState(onDelete)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            val toEnd = value == SwipeToDismissBoxValue.EndToStart
            if (toEnd) currentOnDelete()
            toEnd
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Default.Delete, contentDescription = deleteDescription, tint = MaterialTheme.colorScheme.onError)
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp))) {
            content()
        }
    }
}

/** The tabs of the list sheets: 0 = ルート (routes, the default), 1 = 場所 (places). */
private const val TAB_ROUTES = 0
private const val TAB_PLACES = 1

/**
 * The list behind the bottom-left buttons: 履歴 (every past search) or ブックマーク (bookmarked ones only). Each has
 * a ルート tab (route requests; tapping one runs it again, the star toggles its bookmark) and a 場所 tab ([places]).
 * It sits where the place sheet would, above the nav bar. The selected tab is remembered while the sheet is open;
 * the caller keys the sheet by its mode so the two sheets do not share it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteListSheet(
    title: String,
    entries: List<RouteHistoryEntry>,
    emptyText: String,
    onRun: (RouteHistoryEntry) -> Unit,
    onToggleBookmark: (RouteHistoryEntry) -> Unit,
    onDelete: (RouteHistoryEntry) -> Unit,
    places: List<SheetPlace>,
    placesEmptyText: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_ROUTES) }
    ResizableSheet(
        modifier = modifier,
        defaultMaxFraction = 0.5f,
        // The title and the tabs stay put above the list; only the list scrolls and resizes.
        header = {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.route_list_close)) }
                }
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Tab(
                        selected = selectedTab == TAB_ROUTES,
                        onClick = { selectedTab = TAB_ROUTES },
                        text = { Text(stringResource(R.string.route_list_tab_routes)) },
                    )
                    Tab(
                        selected = selectedTab == TAB_PLACES,
                        onClick = { selectedTab = TAB_PLACES },
                        text = { Text(stringResource(R.string.route_list_tab_places)) },
                    )
                }
            }
        },
    ) { bodyModifier ->
        // Side padding for the list rows, and a little space under the last row.
        val listModifier = bodyModifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
        if (selectedTab == TAB_ROUTES) {
            if (entries.isEmpty()) {
                Column(listModifier) {
                    Text(emptyText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp))
                }
            } else {
                LazyColumn(listModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(entries, key = { it.id }) { entry ->
                        RouteHistoryRow(
                            entry = entry,
                            onRun = { onRun(entry) },
                            onToggleBookmark = { onToggleBookmark(entry) },
                            onDelete = { onDelete(entry) },
                        )
                    }
                }
            }
        } else {
            if (places.isEmpty()) {
                Column(listModifier) {
                    Text(placesEmptyText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp))
                }
            } else {
                LazyColumn(listModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(places, key = { it.key }) { place -> SheetPlaceRow(place = place) }
                }
            }
        }
    }
}

/** The text of one route end in a history row. */
@Composable
internal fun endpointLabel(endpoint: RouteEndpoint?): String = when (endpoint) {
    null -> stringResource(R.string.route_history_unset)
    RouteEndpoint.MyLocation -> stringResource(R.string.route_my_location)
    is RouteEndpoint.AtPlace -> endpoint.ref.name
}

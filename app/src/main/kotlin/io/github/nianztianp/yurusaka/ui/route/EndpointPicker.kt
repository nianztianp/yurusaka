package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.toRef
import io.github.nianztianp.yurusaka.core.search.CurrentLocationQuery
import io.github.nianztianp.yurusaka.core.search.PickerFavorites
import io.github.nianztianp.yurusaka.core.search.PickerHistoryItem
import io.github.nianztianp.yurusaka.core.search.PickerMerge
import io.github.nianztianp.yurusaka.core.search.PickerRow
import io.github.nianztianp.yurusaka.core.search.SuggestionDisplay
import io.github.nianztianp.yurusaka.ui.search.NearestBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the picker waits after the last keystroke before asking Google for suggestions. */
internal const val PICKER_SUGGEST_DEBOUNCE_MS = 300L

/**
 * The start / goal picker (design §7.1), as an inline panel that replaces the route panel while it is open, not a
 * dialog. One list under the field holds the history matching the text, the autocomplete suggestions that are not
 * already in history, and then the rest of the history (see [PickerMerge]). 現在地, the selected place and the pin sit
 * on top (always, while the field is empty or asks for the current location: 「現在位置」 and the like), so they are
 * never hidden behind the route sheet; マイプレイス is one collapsed row right below them (tap to expand inline); other text shows the matching my places first. The trailing ⓘ of a row with a place id opens
 * that place's sheet ([onShowDetails]). Back (see MapScreen) closes it.
 */
@Composable
fun EndpointPickerPanel(
    slot: EndpointSlot,
    myPlaces: List<LabeledPlace>,
    favorites: List<FavoritePlace> = emptyList(),
    selectedPlace: Place?,
    pin: LatLng?,
    history: List<PickerHistoryItem>,
    near: LatLng?,
    suggest: suspend (String, LatLng?) -> List<PlaceSuggestion>,
    resolve: suspend (String) -> PlaceRef?,
    onShowDetails: (placeId: String) -> Unit,
    onPick: (RouteEndpoint) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val pinName = stringResource(R.string.pin_title)
    val focus = remember { FocusRequester() }
    val rows = remember(query, suggestions, history) { PickerMerge.merge(query, suggestions, history) }
    val nearestId = remember(suggestions) { SuggestionDisplay.nearestPlaceId(suggestions) }
    val isVia = slot == EndpointSlot.VIA // adding a stop: no 現在地; マイプレイス (自宅 …) come first
    val wantsHere = !isVia && CurrentLocationQuery.matches(query)
    val topOptions = query.isBlank() || wantsHere
    var myPlacesOpen by remember { mutableStateOf(false) } // collapsed every time the picker opens
    var favoritesExpanded by remember { mutableStateOf(false) } // もっと見る
    val sortedFavorites = remember(favorites, near) { PickerFavorites.sortNearest(favorites, near) }
    val matchingFavorites = remember(query, favorites, near) {
        PickerFavorites.matching(favorites, query, near).take(PickerFavorites.MATCH_CAP)
    }
    val matchingMyPlaces = remember(query, myPlaces) {
        val q = query.trim()
        if (q.isEmpty()) emptyList() else myPlaces.filter { m ->
            m.label.contains(q, ignoreCase = true) || m.name.contains(q, ignoreCase = true) ||
                (m.address?.contains(q, ignoreCase = true) == true)
        }
    }

    LaunchedEffect(query) {
        if (query.isBlank() || wantsHere) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(PICKER_SUGGEST_DEBOUNCE_MS)
        suggestions = suggest(query.trim(), near)
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun pickPlaceId(placeId: String) = scope.launch {
        resolve(placeId)?.let { onPick(RouteEndpoint.AtPlace(it)) }
    }

    fun activate(row: PickerRow) = when (row) {
        is PickerRow.Suggestion -> pickPlaceId(row.suggestion.placeId)
        is PickerRow.History -> {
            val item = row.item
            when {
                item.ref != null -> onPick(RouteEndpoint.AtPlace(item.ref))
                item.placeId != null -> pickPlaceId(item.placeId)
                else -> query = item.text // a plain search text: fill the field, suggestions follow
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Text(
                stringResource(
                    when (slot) {
                        EndpointSlot.FROM -> R.string.picker_title_from
                        EndpointSlot.TO -> R.string.picker_title_to
                        EndpointSlot.VIA -> R.string.picker_title_via
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.picker_cancel))
                }
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (wantsHere) onPick(RouteEndpoint.MyLocation) else rows.firstOrNull()?.let(::activate)
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("picker_query"),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                )
            }
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                if (topOptions) {
                    if (!isVia) item { CurrentLocationRow { onPick(RouteEndpoint.MyLocation) } }
                    selectedPlace?.let { p ->
                        item { Option(stringResource(R.string.picker_selected_place, p.name), p.address) { onPick(RouteEndpoint.AtPlace(p.toRef())) } }
                    }
                    pin?.let { c ->
                        item { Option(stringResource(R.string.picker_pin), null) { onPick(RouteEndpoint.AtPlace(PlaceRef(null, pinName, c))) } }
                    }
                    if (myPlaces.isNotEmpty() || favorites.isNotEmpty()) {
                        item(key = "m-header") {
                            MyPlacesHeader(count = myPlaces.size + favorites.size, expanded = myPlacesOpen) { myPlacesOpen = !myPlacesOpen }
                        }
                        if (myPlacesOpen) {
                            if (myPlaces.isNotEmpty()) {
                                item(key = "m-sub") { SubHeader(stringResource(R.string.picker_section_my_places)) }
                                items(myPlaces, key = { "m-" + it.id }) { m ->
                                    MyPlaceRow(m, Modifier.animateItem()) { onPick(RouteEndpoint.AtPlace(m.toRef())) }
                                }
                            }
                            if (favorites.isNotEmpty()) {
                                item(key = "f-sub") { SubHeader(stringResource(R.string.picker_section_favorites)) }
                                val shown = if (favoritesExpanded) sortedFavorites else sortedFavorites.take(PickerFavorites.INITIAL)
                                items(shown, key = { "f-" + it.id }) { f ->
                                    FavoriteRow(f, near, Modifier.animateItem()) { onPick(RouteEndpoint.AtPlace(f.toRef())) }
                                }
                                if (!favoritesExpanded && sortedFavorites.size > PickerFavorites.INITIAL) {
                                    item(key = "f-more") {
                                        Text(
                                            stringResource(R.string.picker_favorites_more, sortedFavorites.size - PickerFavorites.INITIAL),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.fillMaxWidth().clickable { favoritesExpanded = true }
                                                .padding(start = 56.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)
                                                .testTag("picker_favorites_more"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { HorizontalDivider() }
                } else if (matchingMyPlaces.isNotEmpty()) {
                    // Typing other text: my places that match it come first, as ordinary rows.
                    items(matchingMyPlaces, key = { "mm-" + it.id }) { m ->
                        MyPlaceRow(m, Modifier) { onPick(RouteEndpoint.AtPlace(m.toRef())) }
                    }
                }
                if (!topOptions && matchingFavorites.isNotEmpty()) {
                    items(matchingFavorites, key = { "fm-" + it.id }) { f ->
                        FavoriteRow(f, near, Modifier) { onPick(RouteEndpoint.AtPlace(f.toRef())) }
                    }
                }
                if (query.isNotBlank() && !wantsHere && rows.isEmpty() && matchingMyPlaces.isEmpty() && matchingFavorites.isEmpty()) {
                    item { Text(stringResource(R.string.picker_no_results), Modifier.padding(12.dp)) }
                }
                items(rows, key = { row ->
                    when (row) {
                        is PickerRow.History -> "h-" + row.item.key
                        is PickerRow.Suggestion -> "s-" + row.suggestion.placeId
                    }
                }) { row ->
                    when (row) {
                        is PickerRow.History -> PickerLine(
                            icon = { Icon(Icons.Default.History, contentDescription = null) },
                            title = row.item.text,
                            subtitle = SuggestionDisplay.historySubtitle(row.item, near),
                            onClick = { activate(row) },
                            onCopy = { query = row.item.text },
                            onDetails = if (isVia) null else (row.item.placeId ?: row.item.ref?.placeId)?.let { id -> { onShowDetails(id) } },
                        )
                        is PickerRow.Suggestion -> PickerLine(
                            icon = { Icon(Icons.Default.Place, contentDescription = null) },
                            title = row.suggestion.mainText,
                            subtitle = SuggestionDisplay.subtitle(row.suggestion),
                            onClick = { activate(row) },
                            onCopy = { query = row.suggestion.mainText },
                            onDetails = if (isVia) null else ({ onShowDetails(row.suggestion.placeId) }),
                            badge = row.suggestion.placeId == nearestId,
                        )
                    }
                }
                if (rows.isNotEmpty()) item { HorizontalDivider() }
                if (!topOptions) {
                    // Typing something else: the short options are still one scroll away.
                    selectedPlace?.let { p ->
                        item { Option(stringResource(R.string.picker_selected_place, p.name), p.address) { onPick(RouteEndpoint.AtPlace(p.toRef())) } }
                    }
                    pin?.let { c ->
                        item { Option(stringResource(R.string.picker_pin), null) { onPick(RouteEndpoint.AtPlace(PlaceRef(null, pinName, c))) } }
                    }
                }
            }
        }
    }
}

/** The 現在地 row: a primary-coloured icon and bold text, so it is the first thing seen in the list. */
@Composable
private fun CurrentLocationRow(onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).testTag("picker_my_location"),
        leadingContent = { Icon(Icons.Default.MyLocation, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = {
            Text(
                stringResource(R.string.picker_my_location),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        },
    )
}

/**
 * A history or suggestion row: the whole row picks it; the trailing ⓘ ([onDetails], only with a place id) opens the
 * place sheet and the ↖ copies its text into the field. [badge] marks the nearest suggestion (最寄り).
 */
@Composable
private fun PickerLine(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onDetails: (() -> Unit)?,
    badge: Boolean = false,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = icon,
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                if (badge) NearestBadge(Modifier.padding(start = 8.dp))
            }
        },
        supportingContent = if (subtitle.isNullOrBlank()) null else ({ Text(subtitle, maxLines = 1) }),
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDetails != null) {
                    IconButton(onClick = onDetails) {
                        Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.picker_details))
                    }
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.NorthWest, contentDescription = stringResource(R.string.picker_copy_to_field))
                }
            }
        },
    )
}

@Composable
private fun Option(title: String, subtitle: String?, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The collapsed 「マイプレイス」 row: star, count and a chevron; tapping toggles the list under it. */
@Composable
private fun MyPlacesHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onToggle).testTag("picker_my_places"),
        leadingContent = { Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(stringResource(R.string.picker_my_places), style = MaterialTheme.typography.titleMedium) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.picker_my_places_count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.picker_my_places_collapse else R.string.picker_my_places_expand),
                )
            }
        },
    )
}

/** One my place: the label in bold (自宅, 実家 …), the address (else the name) under it. */
@Composable
private fun MyPlaceRow(m: LabeledPlace, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 56.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Text(m.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        val sub = m.address?.takeIf { it.isNotBlank() } ?: m.name
        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** A small heading inside the expanded 「保存した場所」 row. */
@Composable
private fun SubHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, top = 8.dp),
    )
}

/** One starred place: the name, then 「1.2 km · 住所」. */
@Composable
private fun FavoriteRow(f: FavoritePlace, near: LatLng?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 56.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Text(f.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        PickerFavorites.subtitle(f, near)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

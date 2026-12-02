package io.github.nianztianp.yurusaka.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.search.AnchorKind
import io.github.nianztianp.yurusaka.core.search.NearbyRadius
import io.github.nianztianp.yurusaka.core.tabs.TabState

/**
 * The two-field nearby keyword search (design §7.4): 「何を」 and 「どこの近く」, anchor shortcuts (selected
 * place, pin, my location, my places), the 300 m / 800 m / 2 km radius chips and the resolved anchor with a way
 * to change it.
 */
@Composable
fun NearbyPanel(
    tab: TabState,
    anchorCandidates: List<Place>,
    searching: Boolean,
    myPlaces: List<LabeledPlace>,
    onWhatChange: (String) -> Unit,
    onWhereChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRadius: (Int) -> Unit,
    onUseSelected: () -> Unit,
    onUsePin: () -> Unit,
    onUseMyLocation: () -> Unit,
    onUseMyPlace: (LabeledPlace) -> Unit,
    onPickCandidate: (Place) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = tab.search
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Every action that starts a search hides the soft keyboard and drops focus, so the result tiles are visible.
    val hideKeyboard: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }
    val submit = {
        onSubmit()
        hideKeyboard()
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = spec.query,
                    onValueChange = onWhatChange,
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.nearby_what)) },
                    placeholder = { Text(stringResource(R.string.nearby_what_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                // Folds the panel into the one-line search box; the search and its results stay.
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.ExpandLess, contentDescription = stringResource(R.string.nearby_collapse))
                }
            }
            OutlinedTextField(
                value = spec.whereText,
                onValueChange = onWhereChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.nearby_where)) },
                placeholder = { Text(stringResource(R.string.nearby_where_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
            )

            // Anchor shortcuts
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(end = 8.dp)) {
                item(key = "selected") {
                    FilterChip(
                        selected = spec.anchor?.kind == AnchorKind.SELECTED_PLACE,
                        enabled = tab.selectedPlace != null,
                        onClick = { onUseSelected(); hideKeyboard() },
                        label = { Text(stringResource(R.string.nearby_anchor_selected)) },
                    )
                }
                item(key = "pin") {
                    FilterChip(
                        selected = spec.anchor?.kind == AnchorKind.MAP_PIN,
                        enabled = tab.pin != null,
                        onClick = { onUsePin(); hideKeyboard() },
                        label = { Text(stringResource(R.string.nearby_anchor_pin)) },
                    )
                }
                item(key = "mylocation") {
                    FilterChip(
                        selected = spec.anchor?.kind == AnchorKind.MY_LOCATION,
                        onClick = { onUseMyLocation(); hideKeyboard() },
                        label = { Text(stringResource(R.string.nearby_anchor_my_location)) },
                    )
                }
                items(myPlaces.filter { it.pinned }, key = { "mp-" + it.id }) { p ->
                    FilterChip(
                        selected = spec.anchor?.kind == AnchorKind.MY_PLACE && spec.anchor.placeId == p.placeId && spec.anchor.label == p.name,
                        onClick = {
                            onUseMyPlace(p)
                            hideKeyboard()
                        },
                        label = { Text(p.label) },
                    )
                }
            }

            // Radius
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.nearby_radius), style = MaterialTheme.typography.labelLarge)
                NearbyRadius.OPTIONS_M.forEach { m ->
                    FilterChip(
                        selected = spec.radiusM == m,
                        onClick = {
                            onRadius(m)
                            hideKeyboard()
                        },
                        label = { Text(NearbyRadius.label(m)) },
                    )
                }
            }

            // Resolved anchor + change
            spec.anchor?.let { anchor ->
                var menuOpen by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.nearby_anchor, anchor.label),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (anchor.kind == AnchorKind.SEARCH_RESULT && anchorCandidates.size > 1) {
                        Box {
                            TextButton(onClick = { menuOpen = true }) { Text(stringResource(R.string.nearby_anchor_change)) }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                anchorCandidates.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text(listOfNotNull(c.name, c.address).joinToString(" / ")) },
                                        onClick = {
                                            menuOpen = false
                                            onPickCandidate(c)
                                            hideKeyboard()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(onClick = submit, enabled = !searching && spec.query.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Search, contentDescription = null)
                Text(stringResource(R.string.nearby_search), modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                stringResource(R.string.nearby_syntax_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

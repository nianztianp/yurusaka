package io.github.nianztianp.yurusaka.ui.search

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.core.search.SuggestionDisplay

/**
 * Search field with an autocomplete dropdown. Plain Material 3 components on purpose: the experimental
 * SearchBar API changes between releases and we need full control of focus and the suggestion list.
 */
@Composable
fun SearchBox(
    query: String,
    focused: Boolean,
    suggestions: List<PlaceSuggestion>,
    history: List<SearchHistoryEntry>,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onSuggestionClick: (PlaceSuggestion) -> Unit,
    onHistoryClick: (SearchHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onOpenNearby: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Every action that starts a search hides the soft keyboard and drops focus, so the result tiles are visible.
    val hideKeyboard: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChange(it.isFocused) },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                leadingIcon = {
                    if (focused) {
                        IconButton(onClick = { onFocusChange(false) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        }
                    } else {
                        Icon(Icons.Default.Search, contentDescription = null)
                    }
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = onClear) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_clear))
                            }
                        }
                        IconButton(onClick = onOpenNearby) {
                            Icon(Icons.Default.NearMe, contentDescription = stringResource(R.string.search_nearby_toggle))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onSubmit()
                    hideKeyboard()
                }),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
            )
            val showHistory = focused && query.isBlank() && history.isNotEmpty()
            if (focused && (suggestions.isNotEmpty() || showHistory)) {
                HorizontalDivider()
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    if (showHistory) {
                        item(key = "history-header") {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.search_history_recent),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onClearHistory) { Text(stringResource(R.string.search_history_clear)) }
                            }
                        }
                        items(history, key = { "h-" + it.id }) { h ->
                            ListItem(
                                modifier = Modifier.clickable {
                                    onHistoryClick(h)
                                    hideKeyboard()
                                },
                                leadingContent = { Icon(Icons.Default.History, contentDescription = null) },
                                headlineContent = { Text(h.text) },
                            )
                        }
                    }
                    val nearestId = SuggestionDisplay.nearestPlaceId(suggestions)
                    items(suggestions, key = { it.placeId }) { s ->
                        ListItem(
                            modifier = Modifier.clickable {
                                onSuggestionClick(s)
                                hideKeyboard()
                            },
                            leadingContent = { Icon(Icons.Default.Place, contentDescription = null) },
                            headlineContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.mainText, Modifier.weight(1f, fill = false))
                                    if (s.placeId == nearestId) NearestBadge(Modifier.padding(start = 8.dp))
                                }
                            },
                            supportingContent = SuggestionDisplay.subtitle(s)?.let { { Text(it) } },
                        )
                    }
                }
            }
        }
    }
}

/** Small padded error text shown under the search box. */
@Composable
fun ErrorBanner(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

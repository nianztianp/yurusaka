package io.github.nianztianp.yurusaka.ui.route.along

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.core.route.along.KeywordSet

/** 「寄り道なし」 / 「少し」 / 「しっかり」. */
@Composable
internal fun detourLevelName(level: DetourLevel): String = stringResource(
    when (level) {
        DetourLevel.NONE -> R.string.along_level_none
        DetourLevel.SLIGHT -> R.string.along_level_slight
        DetourLevel.FULL -> R.string.along_level_full
    },
)

/** 「寄り道なし」 / 「少し寄り道」 / 「しっかり寄り道」 for the one-line bar and the results title. */
@Composable
internal fun detourLevelPhrase(level: DetourLevel): String = when (level) {
    DetourLevel.NONE -> stringResource(R.string.along_level_none)
    DetourLevel.SLIGHT -> stringResource(R.string.along_level_slight) + stringResource(R.string.along_level_suffix)
    DetourLevel.FULL -> stringResource(R.string.along_level_full) + stringResource(R.string.along_level_suffix)
}

/** The three level chips; a tap only changes the local filter. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetourLevelChips(level: DetourLevel, onLevel: (DetourLevel) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DetourLevel.entries.forEach { l ->
            FilterChip(
                selected = l == level,
                onClick = { onLevel(l) },
                label = { Text(stringResource(R.string.along_level_chip, detourLevelName(l), l.limitMin)) },
                modifier = Modifier.testTag("along_level_${l.name}"),
            )
        }
    }
}

/**
 * The inline panel of 「ルート沿いで探す」 (docs/ROUTE_SEARCH.md §3.1): keyword chips (remembered), a field for other
 * keywords, the detour level (寄り道なし by default) and 探す. It sits where the route panel sits; Back closes it.
 *
 * @param keywords the preselected keywords (the current search's, else the last used)
 * @param level the level shown first (寄り道なし on a fresh open)
 * @param errorText why the last search failed, null when it did not
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlongRoutePanel(
    keywords: List<String>,
    level: DetourLevel,
    loading: Boolean,
    errorText: String?,
    onLevelChange: (DetourLevel) -> Unit,
    onSearch: (keywords: List<String>, level: DetourLevel) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** 経由地を指定: opens the place picker to add a known place (自宅, マイプレイス, an address) as a stop; null hides the button. */
    onPickVia: (() -> Unit)? = null,
) {
    var selected by remember(keywords) { mutableStateOf(keywords) }
    var lvl by remember(level) { mutableStateOf(level) }
    var typed by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun addTyped() {
        if (typed.isBlank()) return
        selected = KeywordSet.normalize(selected + KeywordSet.normalize(typed))
        typed = ""
    }

    fun submit() {
        addTyped()
        // Every search trigger hides the keyboard and clears focus.
        keyboard?.hide()
        focus.clearFocus()
        if (selected.isNotEmpty()) onSearch(selected, lvl)
    }

    Surface(modifier.fillMaxWidth().testTag("along_panel"), shape = MaterialTheme.shapes.medium, tonalElevation = 4.dp) {
        // Scrolls when the screen limits its height (follow mode keeps the banner visible above it).
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.along_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.ExpandLess, contentDescription = stringResource(R.string.nearby_collapse))
                }
            }
            if (onPickVia != null) {
                OutlinedButton(onClick = onPickVia, modifier = Modifier.fillMaxWidth().testTag("along_pick_via")) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.along_pick_via), Modifier.padding(start = 8.dp))
                }
            }
            Text(
                stringResource(R.string.along_keywords, KeywordSet.MAX_KEYWORDS),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Chosen keywords that are not quick choices (typed earlier) stay visible so they can be switched off.
                (KeywordSet.DEFAULT_CHIPS + selected.filterNot { it in KeywordSet.DEFAULT_CHIPS }).forEach { word ->
                    FilterChip(
                        selected = word in selected,
                        onClick = {
                            selected = if (word in selected) selected - word
                            else if (selected.size < KeywordSet.MAX_KEYWORDS) selected + word else selected
                        },
                        label = { Text(word) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    modifier = Modifier.weight(1f).testTag("along_keyword_field"),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.along_keyword_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                )
                TextButton(onClick = ::addTyped, enabled = typed.isNotBlank()) { Text(stringResource(R.string.along_keyword_add)) }
            }
            Text(
                stringResource(R.string.along_level),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DetourLevelChips(lvl, onLevel = {
                lvl = it
                onLevelChange(it)
            })
            errorText?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = ::submit,
                enabled = !loading && (selected.isNotEmpty() || typed.isNotBlank()),
                modifier = Modifier.fillMaxWidth().testTag("along_search"),
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Text(stringResource(R.string.along_searching), Modifier.padding(start = 8.dp))
                } else {
                    Text(stringResource(if (errorText != null) R.string.along_retry else R.string.along_search))
                }
            }
        }
    }
}

/** The panel folded into one line after a search: 「ルート沿い: コンビニ・スーパー · 寄り道なし ▸」; a tap opens it again. */
@Composable
fun AlongBar(keywords: List<String>, level: DetourLevel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = onClick,
        modifier = modifier.testTag("along_bar"),
        label = {
            Text(
                stringResource(R.string.along_bar, keywords.joinToString("・"), detourLevelPhrase(level)),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        },
        trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.along_bar_open)) },
        colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

package io.github.nianztianp.yurusaka.ui.tabs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R

/** One line of the overflow menu: a Japanese label and where it leads. [tag] is the UI-test tag. */
class MenuEntry(val label: Int, val tag: String, val onClick: () -> Unit)

/**
 * Browser-style tab strip at the top of the map (design §7.5): switch, close and add tabs, plus the overflow
 * menu that leads to every secondary screen (my places, favorites / history / lists, data & sync, request log, settings).
 */
@Composable
fun TabBar(
    tabs: List<TabChip>,
    activeId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onRename: (tabId: String, name: String) -> Unit,
    onAdd: () -> Unit,
    menu: List<MenuEntry>,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeIndex = tabs.indexOfFirst { it.id == activeId }
    LaunchedEffect(activeId, tabs.size) {
        if (activeIndex >= 0) listState.animateScrollToItem(activeIndex)
    }
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<TabChip?>(null) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(
                modifier = Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(tabs, key = { it.id }) { tab ->
                    TabChipView(
                        title = tab.title ?: stringResource(R.string.tab_new),
                        selected = tab.id == activeId,
                        onSelect = { onSelect(tab.id) },
                        onClose = { onClose(tab.id) },
                        onRename = { renaming = tab },
                    )
                }
            }
            renaming?.let { tab ->
                RenameTabDialog(
                    current = tab.customTitle,
                    onSave = { name ->
                        onRename(tab.id, name)
                        renaming = null
                    },
                    onReset = {
                        onRename(tab.id, "")
                        renaming = null
                    },
                    onDismiss = { renaming = null },
                )
            }
            IconButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.tab_add))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.tab_menu))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menu.forEach { entry ->
                        DropdownMenuItem(
                            text = { Text(stringResource(entry.label)) },
                            modifier = Modifier.testTag(entry.tag),
                            onClick = {
                                menuOpen = false
                                entry.onClick()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Rename dialog opened by a long press on a chip (design: タブの名前を変更). 「自動に戻す」 only when a name exists. */
@Composable
private fun RenameTabDialog(current: String?, onSave: (String) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tab_rename_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.tab_rename_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(stringResource(R.string.dialog_save)) } },
        dismissButton = {
            Row {
                if (current != null) {
                    TextButton(onClick = onReset) { Text(stringResource(R.string.tab_rename_reset)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabChipView(title: String, selected: Boolean, onSelect: () -> Unit, onClose: () -> Unit, onRename: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier.clip(shape).combinedClickable(onClick = onSelect, onLongClick = onRename),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 130.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.tab_close), modifier = Modifier.size(16.dp))
            }
        }
    }
}

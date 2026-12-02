package io.github.nianztianp.yurusaka.ui.saved

import io.github.nianztianp.yurusaka.ui.common.KeyboardAwareBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.ui.common.FormDialog
import io.github.nianztianp.yurusaka.core.export.ListsCsv
import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry

/**
 * 「お気に入り・履歴・リスト」: view / open / delete favorites and search history (clear all), and create, rename,
 * delete lists, open or remove their places and export them as CSV (design §5 R1, §7.8).
 * Opening a place sends the app back to the map, which shows it.
 */
@Composable
fun SavedScreen(onBack: () -> Unit, onShowOnMap: () -> Unit, viewModel: SavedViewModel = hiltViewModel()) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val csv by viewModel.csvResult.collectAsStateWithLifecycle()
    var exporting by remember { mutableStateOf<PlaceList?>(null) }
    var exportAll by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportCsv(it, if (exportAll) null else exporting) }
    }
    SavedContent(
        favorites = favorites,
        history = history,
        lists = lists,
        actions = viewModel.actions,
        csvResult = csv,
        onCsvResultShown = viewModel::onCsvResultShown,
        onBack = onBack,
        onShowOnMap = onShowOnMap,
        onExportCsv = { list ->
            exporting = list
            exportAll = list == null
            csvLauncher.launch(ListsCsv.fileName(list))
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedContent(
    favorites: List<FavoritePlace>,
    history: List<SearchHistoryEntry>,
    lists: List<PlaceList>,
    actions: SavedActions,
    csvResult: CsvResult?,
    onCsvResultShown: () -> Unit,
    onBack: () -> Unit,
    onShowOnMap: () -> Unit,
    onExportCsv: (PlaceList?) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openListId by rememberSaveable { mutableStateOf<String?>(null) }
    val openList = lists.firstOrNull { it.id == openListId }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    KeyboardAwareBackHandler(enabled = openList != null) { openListId = null }

    val doneText = stringResource(R.string.saved_csv_done)
    val failedText = stringResource(R.string.saved_csv_failed)
    LaunchedEffect(csvResult) {
        csvResult?.let {
            snackbar.showSnackbar(if (it == CsvResult.DONE) doneText else failedText)
            onCsvResultShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(openList?.name ?: stringResource(R.string.saved_title)) },
                navigationIcon = {
                    IconButton(onClick = { if (openList != null) openListId = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    if (openList == null && tab == 1) {
                        IconButton(onClick = { confirmClearHistory = true }, enabled = history.isNotEmpty()) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = stringResource(R.string.saved_history_clear_all))
                        }
                    }
                    if (openList != null) {
                        IconButton(onClick = { onExportCsv(openList) }) {
                            Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.saved_list_export_csv))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (openList != null) {
                ListDetail(openList, actions, onShowOnMap)
            } else {
                TabRow(selectedTabIndex = tab) {
                    listOf(R.string.saved_tab_favorites, R.string.saved_tab_history, R.string.saved_tab_lists).forEachIndexed { i, title ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(title)) })
                    }
                }
                when (tab) {
                    0 -> FavoritesTab(favorites, actions, onShowOnMap)
                    1 -> HistoryTab(history, actions, onShowOnMap)
                    else -> ListsTab(lists, actions, onOpen = { openListId = it.id }, onExportAll = { onExportCsv(null) })
                }
            }
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            text = { Text(stringResource(R.string.saved_history_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    actions.clearHistory()
                }) { Text(stringResource(R.string.saved_history_clear_all)) }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun EmptyText(res: Int) {
    Text(stringResource(res), modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun FavoritesTab(favorites: List<FavoritePlace>, actions: SavedActions, onShowOnMap: () -> Unit) {
    var deleting by remember { mutableStateOf<FavoritePlace?>(null) }
    if (favorites.isEmpty()) {
        EmptyText(R.string.saved_favorites_empty)
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            items(favorites, key = { it.id }) { fav ->
                ListItem(
                    modifier = Modifier.clickable {
                        actions.openFavorite(fav)
                        onShowOnMap()
                    },
                    leadingContent = { Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text(fav.name) },
                    supportingContent = fav.address?.let { a -> { Text(a) } },
                    trailingContent = {
                        IconButton(onClick = { deleting = fav }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.saved_delete))
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
    deleting?.let { fav ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text(stringResource(R.string.saved_favorite_delete_confirm, fav.name)) },
            confirmButton = {
                TextButton(onClick = {
                    actions.deleteFavorite(fav)
                    deleting = null
                }) { Text(stringResource(R.string.saved_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun HistoryTab(history: List<SearchHistoryEntry>, actions: SavedActions, onShowOnMap: () -> Unit) {
    if (history.isEmpty()) {
        EmptyText(R.string.saved_history_empty)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(history, key = { it.id }) { entry ->
            ListItem(
                modifier = Modifier.clickable {
                    actions.openHistory(entry)
                    onShowOnMap()
                },
                leadingContent = {
                    Icon(if (entry.placeId != null) Icons.Default.Place else Icons.Default.History, contentDescription = null)
                },
                headlineContent = { Text(entry.text) },
                supportingContent = {
                    Text(stringResource(if (entry.placeId != null) R.string.saved_history_kind_place else R.string.saved_history_kind_query))
                },
                trailingContent = {
                    IconButton(onClick = { actions.deleteHistory(entry) }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.saved_delete))
                    }
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun ListsTab(lists: List<PlaceList>, actions: SavedActions, onOpen: (PlaceList) -> Unit, onExportAll: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<PlaceList?>(null) }
    var deleting by remember { mutableStateOf<PlaceList?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.saved_list_new))
                }
                OutlinedButton(onClick = onExportAll, enabled = lists.any { it.items.isNotEmpty() }) {
                    Text(stringResource(R.string.saved_lists_export_all_csv))
                }
            }
            if (lists.isEmpty()) {
                EmptyText(R.string.saved_lists_empty)
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(lists, key = { it.id }) { list ->
                        ListItem(
                            modifier = Modifier.clickable { onOpen(list) },
                            headlineContent = { Text(list.name) },
                            supportingContent = { Text(stringResource(R.string.saved_list_count, list.items.size)) },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { renaming = list }) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.saved_list_rename))
                                    }
                                    IconButton(onClick = { deleting = list }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.saved_list_delete))
                                    }
                                }
                            },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }

        if (creating) {
            NameDialog(
                title = R.string.saved_list_new,
                confirm = R.string.saved_list_create,
                initial = "",
                onDismiss = { creating = false },
                onConfirm = {
                    actions.createList(it)
                    creating = false
                },
            )
        }
        renaming?.let { list ->
            NameDialog(
                title = R.string.saved_list_rename,
                confirm = R.string.dialog_save,
                initial = list.name,
                onDismiss = { renaming = null },
                onConfirm = {
                    actions.renameList(list, it)
                    renaming = null
                },
            )
        }
        deleting?.let { list ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                text = { Text(stringResource(R.string.saved_list_delete_confirm, list.name)) },
                confirmButton = {
                    TextButton(onClick = {
                        actions.deleteList(list)
                        deleting = null
                    }) { Text(stringResource(R.string.saved_list_delete)) }
                },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.dialog_cancel)) } },
            )
        }
    }
}

@Composable
private fun ListDetail(list: PlaceList, actions: SavedActions, onShowOnMap: () -> Unit) {
    if (list.items.isEmpty()) {
        EmptyText(R.string.saved_list_empty)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(list.items) { ref ->
            ListItem(
                modifier = Modifier.clickable {
                    actions.openListItem(ref)
                    onShowOnMap()
                },
                leadingContent = { Icon(Icons.Default.Place, contentDescription = null) },
                headlineContent = { Text(ref.name) },
                supportingContent = ref.address?.let { a -> { Text(a) } },
                trailingContent = {
                    IconButton(onClick = { actions.removeFromList(list, ref) }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.saved_list_remove_item))
                    }
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
internal fun NameDialog(title: Int, confirm: Int, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    FormDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.saved_list_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

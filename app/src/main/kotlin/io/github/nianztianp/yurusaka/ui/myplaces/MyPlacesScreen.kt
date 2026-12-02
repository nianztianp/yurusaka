package io.github.nianztianp.yurusaka.ui.myplaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.ui.common.FormDialog
import io.github.nianztianp.yurusaka.core.model.LabeledPlace

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPlacesScreen(onBack: () -> Unit, viewModel: MyPlacesViewModel = hiltViewModel()) {
    val places by viewModel.places.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<LabeledPlace?>(null) }
    var deleting by remember { mutableStateOf<LabeledPlace?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_places_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.my_places_back))
                    }
                },
            )
        },
    ) { padding ->
        if (places.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text(stringResource(R.string.my_places_empty), style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(places, key = { it.id }) { place ->
                    ListItem(
                        leadingContent = { Icon(myPlaceIcon(place.icon), contentDescription = null) },
                        headlineContent = { Text(place.label) },
                        supportingContent = {
                            Column {
                                Text(place.name)
                                place.address?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { viewModel.setPinned(place.id, !place.pinned) }) {
                                    Icon(
                                        Icons.Outlined.PushPin,
                                        contentDescription = stringResource(if (place.pinned) R.string.my_places_unpin else R.string.my_places_pin),
                                        tint = if (place.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { viewModel.move(place.id, -1) }) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.my_places_up))
                                }
                                IconButton(onClick = { viewModel.move(place.id, +1) }) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.my_places_down))
                                }
                                IconButton(onClick = { editing = place }) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.my_places_rename))
                                }
                                IconButton(onClick = { deleting = place }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.my_places_delete))
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    editing?.let { place ->
        RenameDialog(
            place = place,
            onDismiss = { editing = null },
            onSave = { label, name ->
                viewModel.rename(place.id, label, name)
                editing = null
            },
        )
    }
    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.my_places_delete)) },
            text = { Text(stringResource(R.string.my_places_delete_confirm, place.label + " " + place.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(place.id)
                    deleting = null
                }) { Text(stringResource(R.string.my_places_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun RenameDialog(place: LabeledPlace, onDismiss: () -> Unit, onSave: (label: String, name: String) -> Unit) {
    var label by remember(place.id) { mutableStateOf(place.label) }
    var name by remember(place.id) { mutableStateOf(place.name) }
    FormDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.my_places_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.my_places_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.my_places_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(label, name) }, enabled = label.isNotBlank() && name.isNotBlank()) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

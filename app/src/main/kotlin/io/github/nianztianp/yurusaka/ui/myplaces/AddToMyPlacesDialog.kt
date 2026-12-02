package io.github.nianztianp.yurusaka.ui.myplaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.ui.common.FormDialog
import io.github.nianztianp.yurusaka.core.model.MyPlaceLabels

/** 「マイプレイスに追加」: pick one of the default labels (自宅・実家・別宅・職場) or type a custom one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddToMyPlacesDialog(
    placeName: String,
    onDismiss: () -> Unit,
    onConfirm: (label: String, pinned: Boolean) -> Unit,
) {
    var picked by remember { mutableStateOf<String?>(MyPlaceLabels.HOME) }
    var custom by remember { mutableStateOf("") }
    var pinned by remember { mutableStateOf(true) }
    val label = if (custom.isNotBlank()) custom.trim() else picked.orEmpty()

    FormDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.my_places_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(placeName)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MyPlaceLabels.DEFAULTS.forEach { l ->
                        FilterChip(
                            selected = custom.isBlank() && picked == l,
                            onClick = {
                                picked = l
                                custom = ""
                            },
                            label = { Text(l) },
                        )
                    }
                }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text(stringResource(R.string.my_places_custom_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                    Text(stringResource(R.string.my_places_pin_chip))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(label, pinned) }, enabled = label.isNotBlank()) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

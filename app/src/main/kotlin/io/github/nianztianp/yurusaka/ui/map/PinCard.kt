package io.github.nianztianp.yurusaka.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R

/** Actions for a pin dropped with a long press on the map: use it as a search anchor or a route end. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinCard(
    onSearchNear: () -> Unit,
    onGoTo: () -> Unit,
    onGoFrom: () -> Unit,
    onAddToMyPlaces: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    /** 「ここを経由」: only while a walking route is open (the shown walk is routed through this point). */
    onViaHere: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pin_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onClear) { Text(stringResource(R.string.pin_clear)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onSearchNear) { Text(stringResource(R.string.action_search_nearby)) }
                if (onViaHere != null) {
                    FilledTonalButton(onClick = onViaHere, modifier = Modifier.testTag("pin_via_here")) { Text(stringResource(R.string.action_via_here)) }
                }
                FilledTonalButton(onClick = onGoTo) { Text(stringResource(R.string.action_go_here)) }
                OutlinedButton(onClick = onGoFrom) { Text(stringResource(R.string.action_go_from_here)) }
                OutlinedButton(onClick = onAddToMyPlaces) { Text(stringResource(R.string.action_add_my_place)) }
            }
        }
    }
}

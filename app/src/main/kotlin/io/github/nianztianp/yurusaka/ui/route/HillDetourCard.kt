package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import kotlin.math.roundToInt

/**
 * 「この坂を迂回」: a small card for one red stretch (not a list, so no `ResizableSheet`). Header with the stretch, then the
 * search / result. 迂回する is never automatic: [onApply] only runs on the button. × and Back are [onDismiss].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HillDetourCard(ui: DetourUi, onApply: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val span = ui.span
    val peak = span.peakPercent.takeIf { it > 0 } ?: (span.riseM / span.lengthM * 100).roundToInt()
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("detour_card"),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.detour_title, RouteFormat.meters(context, span.lengthM.roundToInt()), peak, ui.climbMin),
                    style = MaterialTheme.typography.titleSmall,
                    color = SteepUphillColor,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp).testTag("detour_dismiss")) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.detour_dismiss))
                }
            }
            when (val phase = ui.phase) {
                DetourPhase.Searching -> Row(
                    Modifier.padding(end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp).testTag("detour_progress"), strokeWidth = 2.dp)
                    Text(stringResource(R.string.detour_searching), style = MaterialTheme.typography.bodyMedium)
                }
                is DetourPhase.Found -> {
                    val c = phase.choice
                    val extra = c.extraMin.coerceAtLeast(0)
                    val text = when {
                        !phase.recommended -> stringResource(R.string.detour_found_other, extra)
                        c.ascentM != null -> stringResource(R.string.detour_found_recommended, extra, c.ascentM)
                        else -> stringResource(R.string.detour_found_recommended_flat, extra)
                    }
                    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp).testTag("detour_result"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 12.dp)) {
                        if (phase.recommended) {
                            FilledTonalButton(onClick = onApply, modifier = Modifier.testTag("detour_apply")) { Text(stringResource(R.string.detour_apply)) }
                            TextButton(onClick = onDismiss, modifier = Modifier.testTag("detour_keep")) { Text(stringResource(R.string.detour_keep)) }
                        } else {
                            OutlinedButton(onClick = onApply, modifier = Modifier.testTag("detour_apply")) { Text(stringResource(R.string.detour_apply_anyway)) }
                            FilledTonalButton(onClick = onDismiss, modifier = Modifier.testTag("detour_keep")) { Text(stringResource(R.string.detour_keep)) }
                        }
                    }
                }
                DetourPhase.None -> {
                    Text(stringResource(R.string.detour_none), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("detour_close")) { Text(stringResource(R.string.detour_close)) }
                }
            }
        }
    }
}

package io.github.nianztianp.yurusaka.ui.route.along

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.route.along.AlongCandidate
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.core.search.Walking
import io.github.nianztianp.yurusaka.ui.route.AlongRouteState
import java.util.Locale

/**
 * The results of 「ルート沿いで探す」: a strip of tiles sorted by detour (docs/ROUTE_SEARCH.md §3.1), the level chips,
 * and, when the chosen level has nothing, the message with the opt-in 「少し寄り道で探す？」 (a local filter switch, never
 * automatic and never a new request). A tap on a tile opens the place sheet.
 */
@Composable
fun AlongResultsSheet(
    state: AlongRouteState,
    onLevel: (DetourLevel) -> Unit,
    onOpen: (Place) -> Unit,
    onClose: () -> Unit,
    onChangeKeywords: () -> Unit,
    modifier: Modifier = Modifier,
    /** 経由する: the stops already on the walk (their tiles show 経由中), a route change in progress, and its failure. */
    viaIds: Set<String> = emptySet(),
    viaBusy: Boolean = false,
    viaFailed: Boolean = false,
    onVia: (Place) -> Unit = {},
) {
    val ranked = state.ranked()
    Surface(
        modifier.fillMaxWidth().testTag("along_results"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.along_results_title, state.keywords.joinToString("・"), ranked.size),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose, modifier = Modifier.testTag("along_close")) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.along_close))
                }
            }
            DetourLevelChips(state.level, onLevel, Modifier.padding(horizontal = 16.dp))
            if (viaFailed) {
                Text(
                    stringResource(R.string.via_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("via_failed"),
                )
            }
            if (ranked.isEmpty()) {
                EmptyLevel(state, onLevel, onChangeKeywords)
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(ranked, key = { _, c -> c.place.id }) { index, c ->
                        AlongTile(index + 1, c, state.keywords, onOpen, c.place.id in viaIds, viaBusy, onVia)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyLevel(state: AlongRouteState, onLevel: (DetourLevel) -> Unit, onChangeKeywords: () -> Unit) {
    val offer = state.offer()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(
                when (state.level) {
                    DetourLevel.NONE -> R.string.along_none_none
                    DetourLevel.SLIGHT -> R.string.along_none_slight
                    DetourLevel.FULL -> R.string.along_none_full
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("along_empty"),
        )
        if (offer != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onLevel(offer.level) }, modifier = Modifier.testTag("along_offer")) {
                    Text(stringResource(if (offer.level == DetourLevel.SLIGHT) R.string.along_offer_slight else R.string.along_offer_full))
                }
                Text(stringResource(R.string.along_offer_count, offer.count), style = MaterialTheme.typography.bodySmall)
            }
        } else if (state.level == DetourLevel.FULL) {
            TextButton(onClick = onChangeKeywords) { Text(stringResource(R.string.along_other_keywords)) }
        }
    }
}

@Composable
private fun AlongTile(
    number: Int,
    c: AlongCandidate,
    allKeywords: List<String>,
    onOpen: (Place) -> Unit,
    added: Boolean,
    busy: Boolean,
    onVia: (Place) -> Unit,
) {
    val place = c.place
    Card(onClick = { onOpen(place) }, modifier = Modifier.width(240.dp).testTag("along_tile")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$number. ${place.name}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(if (c.estimated) R.string.along_detour_estimate else R.string.along_detour, c.detourMin),
                    style = MaterialTheme.typography.labelLarge,
                    color = detourColor(c.detourMin),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            val tags = allKeywords.filter { it in c.keywords }.joinToString("・")
            val open = place.openingHours?.openNow?.let { stringResource(if (it) R.string.place_open_now else R.string.place_closed_now) }
            val rating = place.rating?.let { stringResource(R.string.place_rating_no_count, String.format(Locale.JAPAN, "%.1f", it)) }
            val sub = listOfNotNull(tags.takeIf { it.isNotEmpty() }, open, rating).joinToString("  ·  ")
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                stringResource(R.string.along_off_route, Walking.minutes(c.offsetM)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { onVia(place) },
                enabled = !added && !busy,
                modifier = Modifier.testTag("along_via"),
            ) { Text(stringResource(if (added) R.string.via_added else R.string.via_add)) }
        }
    }
}

/** Green up to 2 minutes, amber up to 5, red beyond (docs/ROUTE_SEARCH.md §3.1). */
internal fun detourColor(minutes: Int): Color = when {
    minutes <= DetourLevel.NONE.limitMin -> Color(0xFF2E7D32)
    minutes <= DetourLevel.SLIGHT.limitMin -> Color(0xFFB26A00)
    else -> Color(0xFFC62828)
}

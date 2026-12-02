package io.github.nianztianp.yurusaka.ui.myplaces

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.places.HomePicker

/**
 * Pinned my-places as chips under the search bar (design §7.8). A tap opens a small menu with 「ここへ行く」,
 * 「ここから」 and 「地図で見る」. When there is at least one home, a 「自宅へ」 chip goes straight to the nearest
 * (or most recently used) home; a long press lets the user pick another one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PinnedChips(
    pinned: List<LabeledPlace>,
    allPlaces: List<LabeledPlace>,
    onGoTo: (LabeledPlace) -> Unit,
    onGoFrom: (LabeledPlace) -> Unit,
    onShow: (LabeledPlace) -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val homes = remember(allPlaces) { HomePicker.homes(allPlaces) }
    if (pinned.isEmpty() && homes.isEmpty()) return
    var chooseHome by remember { mutableStateOf(false) }

    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
    ) {
        if (homes.isNotEmpty()) {
            item(key = "go-home") {
                ChipSurface(
                    onClick = onGoHome,
                    onLongClick = { if (homes.size > 1) chooseHome = true },
                ) {
                    Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.go_home), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        items(pinned, key = { it.id }) { place -> PlaceChip(place, onGoTo, onGoFrom, onShow) }
    }

    if (chooseHome) {
        AlertDialog(
            onDismissRequest = { chooseHome = false },
            title = { Text(stringResource(R.string.go_home_choose)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    HomePicker.ranked(allPlaces, from = null, strategy = io.github.nianztianp.yurusaka.core.places.HomeStrategy.MOST_RECENT).forEach { home ->
                        ListItem(
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = {
                                chooseHome = false
                                onGoTo(home)
                            }),
                            leadingContent = { Icon(myPlaceIcon(home.icon), contentDescription = null) },
                            headlineContent = { Text(home.label) },
                            supportingContent = { Text(home.name) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseHome = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun PlaceChip(
    place: LabeledPlace,
    onGoTo: (LabeledPlace) -> Unit,
    onGoFrom: (LabeledPlace) -> Unit,
    onShow: (LabeledPlace) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ChipSurface(onClick = { menuOpen = true }, onLongClick = { onShow(place) }) {
            Icon(myPlaceIcon(place.icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(place.label, style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chip_go_to)) },
                onClick = {
                    menuOpen = false
                    onGoTo(place)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chip_go_from)) },
                onClick = {
                    menuOpen = false
                    onGoFrom(place)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.my_places_show_on_map)) },
                onClick = {
                    menuOpen = false
                    onShow(place)
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChipSurface(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier.clip(shape).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 2.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

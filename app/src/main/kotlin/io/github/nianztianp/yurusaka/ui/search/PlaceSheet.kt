package io.github.nianztianp.yurusaka.ui.search

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Start
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Streetview
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlacePhoto
import io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsLauncher
import java.util.Locale

/**
 * Bottom sheet for the selected place (design §5 R1): name, address, hours, rating, photos, phone, website
 * and the three handoff buttons (§7.7 / §7.9 / §7.3).
 *
 * @param place the place to show, or null while the first details request is still running
 */
@OptIn(ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun PlaceSheet(
    place: Place?,
    loading: Boolean,
    isFavorite: Boolean,
    initialScrollPx: Int,
    photoUrl: (PlacePhoto) -> String,
    onClose: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSearchNear: () -> Unit,
    onAddToMyPlaces: () -> Unit,
    onAddToList: () -> Unit,
    onGoTo: () -> Unit,
    onGoFrom: () -> Unit,
    onScrolled: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 経由する (opened from the ルート沿い results): null hides the button; [viaAdded] shows it as done. */
    onVia: (() -> Unit)? = null,
    viaAdded: Boolean = false,
    viaBusy: Boolean = false,
    /** 駅から歩く (opened from the 駅の近く results): null hides the button; it hands off to Google Maps walking directions. */
    onWalkFromStation: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scrollState = key(place?.id) { rememberScrollState(initialScrollPx) }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value }.debounce(400).collect { onScrolled(it) }
    }
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(max = 520.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Box {
            if (place == null) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(scrollState).padding(bottom = 16.dp),
                ) {
                    if (place.photos.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(place.photos.take(10), key = { it.name }) { photo ->
                                AsyncImage(
                                    model = photoUrl(photo),
                                    contentDescription = stringResource(R.string.place_photo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 200.dp, height = 140.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            }
                        }
                    }
                    Column(Modifier.padding(horizontal = 16.dp, vertical = if (place.photos.isEmpty()) 16.dp else 0.dp)) {
                        Text(
                            place.name,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(end = 88.dp),
                        )
                        PlaceSubtitle(place)
                        place.address?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                        }
                        place.openingHours?.let { HoursSection(it.openNow, it.weekdayDescriptions) }
                        place.phone?.let { phone ->
                            ContactRow(
                                icon = { Icon(Icons.Default.Phone, contentDescription = stringResource(R.string.place_phone)) },
                                text = phone,
                                onClick = {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.filter { it.isDigit() || it == '+' }))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                },
                            )
                        }
                        place.websiteUri?.let { url ->
                            ContactRow(
                                icon = { Icon(Icons.Default.Language, contentDescription = stringResource(R.string.place_website)) },
                                text = url.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                                onClick = { GoogleMapsLauncher.openWebsite(context, url) },
                            )
                        }
                        FlowRow(
                            modifier = Modifier.padding(top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (onVia != null) {
                                if (viaAdded || viaBusy) {
                                    OutlinedButton(onClick = {}, enabled = false) {
                                        Text(stringResource(if (viaAdded) R.string.via_added else R.string.via_updating))
                                    }
                                } else {
                                    ActionButton(Icons.Default.AddLocationAlt, stringResource(R.string.via_add), onClick = onVia)
                                }
                            }
                            if (onWalkFromStation != null) {
                                ActionButton(Icons.AutoMirrored.Filled.DirectionsWalk, stringResource(R.string.station_walk_from), onClick = onWalkFromStation)
                            }
                            // The one filled button is the primary action; every other action is outlined with its own icon.
                            ActionButton(Icons.Default.Map, stringResource(R.string.action_open_google_maps), filled = true) {
                                GoogleMapsLauncher.openPlaceInMapsApp(context, place)
                            }
                            if (place.isEatery) {
                                ActionButton(Icons.Default.Restaurant, stringResource(R.string.action_open_tabelog)) {
                                    GoogleMapsLauncher.openTabelog(context, place)
                                }
                            }
                            ActionButton(Icons.Default.Translate, stringResource(R.string.action_open_google_maps_en)) {
                                GoogleMapsLauncher.openPlaceInFriendLanguage(context, place)
                            }
                            ActionButton(Icons.Default.Streetview, stringResource(R.string.action_open_street_view)) {
                                GoogleMapsLauncher.openStreetView(context, place)
                            }
                            ActionButton(Icons.Default.TravelExplore, stringResource(R.string.action_search_nearby), onClick = onSearchNear)
                            ActionButton(Icons.Default.Directions, stringResource(R.string.action_go_here), onClick = onGoTo)
                            ActionButton(Icons.Default.Start, stringResource(R.string.action_go_from_here), onClick = onGoFrom)
                            ActionButton(Icons.Default.PersonPin, stringResource(R.string.action_add_my_place), onClick = onAddToMyPlaces)
                            ActionButton(Icons.Default.PlaylistAdd, stringResource(R.string.action_add_to_list), onClick = onAddToList)
                        }
                    }
                }
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp).size(20.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            Row(Modifier.align(Alignment.TopEnd)) {
                if (place != null) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = stringResource(
                                if (isFavorite) R.string.action_favorite_remove else R.string.action_favorite_add,
                            ),
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.place_close))
                }
            }
        }
    }
}

/** An action under the place: the icon and the label; [filled] only for the primary action. */
@Composable
private fun ActionButton(icon: ImageVector, label: String, filled: Boolean = false, onClick: () -> Unit) {
    val content: @Composable RowScope.() -> Unit = {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 6.dp))
    }
    if (filled) Button(onClick = onClick, content = content) else OutlinedButton(onClick = onClick, content = content)
}

@Composable
private fun PlaceSubtitle(place: Place) {
    val parts = buildList {
        place.primaryTypeLabel?.let { add(it) }
        place.rating?.let { rating ->
            val r = String.format(Locale.JAPAN, "%.1f", rating)
            add(
                place.userRatingCount?.let { stringResource(R.string.place_rating, r, it) }
                    ?: stringResource(R.string.place_rating_no_count, r),
            )
        }
    }
    if (parts.isNotEmpty()) {
        Text(
            parts.joinToString("  ·  "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun HoursSection(openNow: Boolean?, weekdayDescriptions: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (openNow != null) {
                Text(
                    stringResource(if (openNow) R.string.place_open_now else R.string.place_closed_now),
                    color = if (openNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleSmall,
                )
            } else {
                Text(stringResource(R.string.place_hours), style = MaterialTheme.typography.titleSmall)
            }
            if (weekdayDescriptions.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.place_hours_hide else R.string.place_hours_show))
                }
            }
        }
        if (expanded) {
            weekdayDescriptions.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun ContactRow(icon: @Composable () -> Unit, text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

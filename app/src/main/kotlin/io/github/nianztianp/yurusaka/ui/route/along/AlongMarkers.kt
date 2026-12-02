package io.github.nianztianp.yurusaka.ui.route.along

import androidx.compose.runtime.Composable
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberMarkerState
import androidx.compose.ui.res.stringResource
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.along.AlongCandidate
import io.github.nianztianp.yurusaka.ui.map.toGms

/** One colour per keyword (blue and orange are the anchor and the pin). */
private val KEYWORD_HUES = floatArrayOf(
    BitmapDescriptorFactory.HUE_GREEN,
    BitmapDescriptorFactory.HUE_MAGENTA,
    BitmapDescriptorFactory.HUE_YELLOW,
    BitmapDescriptorFactory.HUE_VIOLET,
)

/** Markers of the shown candidates, numbered like the tiles and coloured by keyword (use inside the `GoogleMap { }` content). */
@Composable
@GoogleMapComposable
fun AlongMarkers(ranked: List<AlongCandidate>, keywords: List<String>, onClick: (Place) -> Unit) {
    ranked.forEachIndexed { index, c ->
        val hue = KEYWORD_HUES[keywords.indexOfFirst { it in c.keywords }.coerceAtLeast(0) % KEYWORD_HUES.size]
        Marker(
            state = rememberMarkerState(key = "along-${c.place.id}", position = c.place.location.toGms()),
            title = stringResource(R.string.along_marker_title, index + 1, c.place.name),
            icon = BitmapDescriptorFactory.defaultMarker(hue),
            zIndex = 1.5f,
            onClick = {
                onClick(c.place)
                true
            },
        )
    }
}

/** The 経由 stops of a walking route (use inside the `GoogleMap { }` content). */
@Composable
@GoogleMapComposable
fun ViaMarkers(route: Route?) {
    val stops = route?.legs?.filterIsInstance<Leg.Walk>()?.flatMap { it.stops }.orEmpty()
    stops.forEach { stop ->
        Marker(
            state = rememberMarkerState(key = "via-${stop.coord.lat},${stop.coord.lng}", position = stop.coord.toGms()),
            title = stringResource(R.string.via_stop_row, stop.name),
            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_CYAN),
            zIndex = 2f,
        )
    }
}

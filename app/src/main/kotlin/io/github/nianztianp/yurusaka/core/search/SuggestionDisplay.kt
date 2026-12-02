package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import java.util.Locale
import kotlin.math.roundToInt

/** How autocomplete suggestions are labelled: distance in front of the address, and the nearest one marked. */
object SuggestionDisplay {
    /** `350 m` (rounded to 10 m), `1.2 km`, `12 km` (whole km from 10 km). Locale independent. */
    fun distance(meters: Int): String = when {
        meters < 1_000 -> "${((meters / 10.0).roundToInt() * 10).coerceAtLeast(0)} m"
        meters < 10_000 -> String.format(Locale.ROOT, "%.1f", meters / 1_000.0).removeSuffix(".0") + " km"
        else -> "${(meters / 1_000.0).roundToInt()} km"
    }

    /** 「1.2 km · 横浜市中区…」; either part may be missing; null when both are. */
    fun subtitle(s: PlaceSuggestion): String? {
        val parts = listOfNotNull(s.distanceMeters?.let(::distance), s.secondaryText?.takeIf { it.isNotBlank() })
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /** The same 「1.2 km · 住所」 line for a history row that is a place; null for a plain search text. */
    fun historySubtitle(item: PickerHistoryItem, near: LatLng?): String? {
        val ref = item.ref ?: return null
        val parts = listOfNotNull(
            near?.let { distance(it.distanceTo(ref.coord).roundToInt()) },
            ref.address?.takeIf { it.isNotBlank() },
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /** The place id of the suggestion with the smallest distance, only when at least two suggestions have a distance. */
    fun nearestPlaceId(suggestions: List<PlaceSuggestion>): String? {
        val withDistance = suggestions.filter { it.distanceMeters != null }
        if (withDistance.size < 2) return null
        return withDistance.minBy { it.distanceMeters!! }.placeId
    }
}

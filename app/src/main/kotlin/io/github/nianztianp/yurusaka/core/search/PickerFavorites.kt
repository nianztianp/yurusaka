package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlin.math.roundToInt

/** The starred (お気に入り) places inside the endpoint picker's 「保存した場所」 row. */
object PickerFavorites {
    /** Starred places shown before 「もっと見る」. */
    const val INITIAL = 8

    /** Starred places matching typed text, besides the matching my places. */
    const val MATCH_CAP = 3

    /** Nearest first when [near] is known (the given order otherwise; the sort is stable). */
    fun sortNearest(favorites: List<FavoritePlace>, near: LatLng?): List<FavoritePlace> =
        if (near == null) favorites else favorites.sortedBy { it.coord.distanceTo(near) }

    /** Case-insensitive match on name or address; blank text matches nothing. */
    fun matching(favorites: List<FavoritePlace>, query: String, near: LatLng?): List<FavoritePlace> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return sortNearest(
            favorites.filter { it.name.contains(q, ignoreCase = true) || it.address?.contains(q, ignoreCase = true) == true },
            near,
        )
    }

    /** 「1.2 km · 住所」; either part may be missing; null when both are. */
    fun subtitle(f: FavoritePlace, near: LatLng?): String? {
        val parts = listOfNotNull(
            near?.let { SuggestionDisplay.distance(it.distanceTo(f.coord).roundToInt()) },
            f.address?.takeIf { it.isNotBlank() },
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }
}

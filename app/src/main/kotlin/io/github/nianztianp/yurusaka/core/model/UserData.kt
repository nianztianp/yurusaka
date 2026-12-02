package io.github.nianztianp.yurusaka.core.model

import kotlinx.serialization.Serializable

/**
 * A place with a label (design §7.8). Any number per label, so 自宅 can appear several times.
 * Rows are never removed: [deleted] marks a tombstone so deletes sync (last-write-wins by [updatedAt]).
 *
 * [lastUsedAt] is device-local (used to pick the most recently used home) and is not synced.
 */
@Serializable
data class LabeledPlace(
    val id: String,
    val label: String,
    val icon: String,
    val placeId: String?,
    val name: String,
    val coord: LatLng,
    val address: String?,
    val order: Int,
    val pinned: Boolean,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val lastUsedAt: Long = 0,
) {
    fun toRef() = PlaceRef(placeId, name, coord, address)
}

/** Default labels. These are stored values (users may add any text), not UI strings. */
object MyPlaceLabels {
    const val HOME = "自宅"
    const val FAMILY_HOME = "実家"
    const val SECOND_HOME = "別宅"
    const val WORK = "職場"

    val HOME_LABELS: Set<String> = setOf(HOME, FAMILY_HOME, SECOND_HOME)
    val DEFAULTS: List<String> = listOf(HOME, FAMILY_HOME, SECOND_HOME, WORK)

    const val ICON_HOME = "home"
    const val ICON_FAMILY = "family"
    const val ICON_SECOND_HOME = "second_home"
    const val ICON_WORK = "work"
    const val ICON_STAR = "star"

    fun iconFor(label: String): String = when (label.trim()) {
        HOME -> ICON_HOME
        FAMILY_HOME -> ICON_FAMILY
        SECOND_HOME -> ICON_SECOND_HOME
        WORK -> ICON_WORK
        else -> ICON_STAR
    }

    fun isHome(label: String): Boolean = label.trim() in HOME_LABELS
}

/** A starred place. The id is the Google place id (or a coordinate key), so favoriting twice is idempotent. */
@Serializable
data class FavoritePlace(
    val id: String,
    val placeId: String?,
    val name: String,
    val coord: LatLng,
    val address: String?,
    val updatedAt: Long,
    val deleted: Boolean = false,
) {
    fun toRef() = PlaceRef(placeId, name, coord, address)

    companion object {
        fun idFor(ref: PlaceRef): String = ref.placeId ?: "pt:${ref.coord.toQueryString()}"
    }
}

/** A named list of places. Items are embedded; the whole list is one synced row. */
@Serializable
data class PlaceList(
    val id: String,
    val name: String,
    val order: Int,
    val items: List<PlaceRef>,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

/** One search the user ran or one place they opened. */
@Serializable
data class SearchHistoryEntry(
    val id: String,
    val text: String,
    val placeId: String?,
    val updatedAt: Long,
    val deleted: Boolean = false,
) {
    companion object {
        /** Same query (ignoring case and spacing) or same place → same row, so repeats move to the top. */
        fun idFor(text: String, placeId: String?): String =
            if (placeId != null) "p:$placeId" else "q:" + text.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}

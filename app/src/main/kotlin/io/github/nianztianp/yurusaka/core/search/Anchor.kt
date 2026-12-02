package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import kotlinx.serialization.Serializable

@Serializable
enum class AnchorKind { SEARCH_RESULT, SELECTED_PLACE, MAP_PIN, MY_LOCATION, MY_PLACE }

/**
 * The centre of a nearby keyword search (design §7.4): a place found by text, the selected place, a dropped
 * pin, my location or one of my places.
 *
 * [sourceText] is the text in the 「どこの近く」 field that produced this anchor; when the field no longer
 * matches it, the anchor is resolved again.
 */
@Serializable
data class Anchor(
    val kind: AnchorKind,
    val label: String,
    val coord: LatLng,
    val placeId: String? = null,
    val sourceText: String? = null,
)

object Anchors {
    fun fromSearchResult(ref: PlaceRef, sourceText: String) =
        Anchor(AnchorKind.SEARCH_RESULT, ref.name, ref.coord, ref.placeId, sourceText)

    fun fromSelected(ref: PlaceRef) = Anchor(AnchorKind.SELECTED_PLACE, ref.name, ref.coord, ref.placeId, ref.name)

    fun fromMyPlace(ref: PlaceRef) = Anchor(AnchorKind.MY_PLACE, ref.name, ref.coord, ref.placeId, ref.name)

    fun fromPin(coord: LatLng, label: String) = Anchor(AnchorKind.MAP_PIN, label, coord, null, label)

    fun fromMyLocation(coord: LatLng, label: String) = Anchor(AnchorKind.MY_LOCATION, label, coord, null, label)

    /**
     * The anchor used when the query names none (「近くのカフェ」, 「カフェ @」): the selected place wins over
     * the pin. Falling back to my location needs a suspend lookup, so the caller does that when this is null.
     */
    fun implicit(selected: PlaceRef?, pin: LatLng?, pinLabel: String): Anchor? = when {
        selected != null -> fromSelected(selected)
        pin != null -> fromPin(pin, pinLabel)
        else -> null
    }
}

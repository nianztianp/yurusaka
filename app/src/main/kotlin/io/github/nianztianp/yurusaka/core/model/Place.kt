package io.github.nianztianp.yurusaka.core.model

/** A reference to a Places API (New) photo; resolved to an image URL by the data layer. */
data class PlacePhoto(
    /** Resource name such as `places/ChIJ.../photos/AUc7...`. */
    val name: String,
    val widthPx: Int,
    val heightPx: Int,
)

/** Opening hours as display text. All text is Japanese (we always request `languageCode=ja`). */
data class OpeningHours(
    val openNow: Boolean?,
    /** One line per weekday, e.g. 「月曜日: 11:00～22:00」, in the order the API returned them. */
    val weekdayDescriptions: List<String>,
)

/**
 * Provider independent place. Everything the search results need is in the "summary" fields; the
 * detail fields are null until Place Details has been fetched.
 */
data class Place(
    val id: String,
    val name: String,
    val address: String?,
    val location: LatLng,
    /** Google place types, e.g. `restaurant`, `train_station`. */
    val types: List<String> = emptyList(),
    val primaryType: String? = null,
    /** Localised label of the primary type, e.g. 「インド料理店」. */
    val primaryTypeLabel: String? = null,
    val rating: Double? = null,
    val userRatingCount: Int? = null,
    // ---- detail fields ----
    val openingHours: OpeningHours? = null,
    val phone: String? = null,
    val websiteUri: String? = null,
    /** Google's own canonical URL of the place (`googleMapsUri`). */
    val googleMapsUri: String? = null,
    val photos: List<PlacePhoto> = emptyList(),
    val priceLevel: String? = null,
) {
    /** True for restaurants, cafés, bars and the like: the places that get a 「食べログで見る」 button (§7.9). */
    val isEatery: Boolean get() = types.any { it in EATERY_TYPES } || primaryType in EATERY_TYPES

    companion object {
        /** Place types (Table A of Places API) for which a Tabelog lookup makes sense. */
        val EATERY_TYPES: Set<String> = setOf(
            "restaurant", "cafe", "coffee_shop", "bar", "bakery", "meal_takeaway", "meal_delivery",
            "food", "ramen_restaurant", "sushi_restaurant", "japanese_restaurant", "izakaya",
            "indian_restaurant", "chinese_restaurant", "korean_restaurant", "italian_restaurant",
            "french_restaurant", "fast_food_restaurant", "pizza_restaurant", "hamburger_restaurant",
            "seafood_restaurant", "steak_house", "barbecue_restaurant", "brunch_restaurant",
            "breakfast_restaurant", "ice_cream_shop", "dessert_shop", "confectionery", "pub",
            "wine_bar", "tea_house", "sandwich_shop", "vegan_restaurant", "vegetarian_restaurant",
            "thai_restaurant", "vietnamese_restaurant", "asian_restaurant", "buffet_restaurant",
            "family_restaurant", "udon_restaurant", "soba_restaurant", "tonkatsu_restaurant",
            "yakiniku_restaurant", "yakitori_restaurant", "okonomiyaki_restaurant",
        )
    }
}

/** One autocomplete suggestion (not yet a full [Place]). */
data class PlaceSuggestion(
    val placeId: String,
    /** Full text, e.g. 「高田馬場駅, 東京都新宿区高田馬場」. */
    val text: String,
    val mainText: String,
    val secondaryText: String?,
    val types: List<String> = emptyList(),
    /** Straight-line metres from the request `origin` (Places returns it only when an origin was sent). */
    val distanceMeters: Int? = null,
)

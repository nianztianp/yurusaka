package io.github.nianztianp.yurusaka.data.google

/**
 * Field masks for every Places (New) request (design §9: "Field masks on every Google request").
 * The mask decides the billing SKU, so keep each one as small as the UI allows.
 */
object PlacesFieldMasks {
    /** Search results: enough for the result list and the map markers. */
    const val SEARCH_RESULT = "places.id,places.displayName,places.formattedAddress,places.location," +
        "places.types,places.primaryType,places.primaryTypeDisplayName,places.rating,places.userRatingCount"

    /**
     * Text Search along a route: the result fields plus open-now, business status and the walking legs per place.
     * `routingSummaries` makes the request Text Search Enterprise + Atmosphere (about 6 yen after 1,000 free a month),
     * which is already the top tier, so the rating and opening fields cost nothing more.
     */
    const val ALONG_ROUTE = SEARCH_RESULT + ",places.currentOpeningHours.openNow,places.businessStatus,routingSummaries"

    /** Autocomplete suggestions. */
    const val AUTOCOMPLETE = "suggestions.placePrediction.placeId,suggestions.placePrediction.text," +
        "suggestions.placePrediction.structuredFormat,suggestions.placePrediction.types," +
        "suggestions.placePrediction.distanceMeters"

    /** Place sheet: summary + hours, phone, website, photos (no reviews: they are an Enterprise+ field). */
    const val DETAILS = "id,displayName,formattedAddress,location,types,primaryType,primaryTypeDisplayName," +
        "rating,userRatingCount,regularOpeningHours.openNow,regularOpeningHours.weekdayDescriptions," +
        "nationalPhoneNumber,websiteUri,googleMapsUri,photos.name,photos.widthPx,photos.heightPx,priceLevel"

    /**
     * Re-fetching a saved place (only its place id is stored, see `PlaceStorage`): name, address, position and type
     * label. Pro tier (displayName), fetched once per app run and kept in memory only.
     */
    const val SUMMARY = "id,displayName,formattedAddress,location,primaryTypeDisplayName"
}

package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.OpeningHours
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlacePhoto
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion

/** DTO → provider independent model. A place without coordinates can't be shown on a map, so it maps to null. */
internal fun PlaceDto.toPlace(): Place? {
    val loc = location ?: return null
    return Place(
        id = id,
        name = displayName?.text ?: formattedAddress ?: id,
        address = formattedAddress,
        location = LatLng(loc.latitude, loc.longitude),
        types = types,
        primaryType = primaryType,
        primaryTypeLabel = primaryTypeDisplayName?.text,
        rating = rating,
        userRatingCount = userRatingCount,
        openingHours = (currentOpeningHours ?: regularOpeningHours)?.let { OpeningHours(it.openNow, it.weekdayDescriptions) },
        phone = nationalPhoneNumber,
        websiteUri = websiteUri,
        googleMapsUri = googleMapsUri,
        photos = photos.map { PlacePhoto(it.name, it.widthPx, it.heightPx) },
        priceLevel = priceLevel,
    )
}

internal fun SuggestionDto.toSuggestion(): PlaceSuggestion? {
    val p = placePrediction ?: return null
    val id = p.placeId ?: return null
    val full = p.text?.text ?: p.structuredFormat?.mainText?.text ?: return null
    return PlaceSuggestion(
        placeId = id,
        text = full,
        mainText = p.structuredFormat?.mainText?.text ?: full,
        secondaryText = p.structuredFormat?.secondaryText?.text,
        types = p.types,
        distanceMeters = p.distanceMeters,
    )
}

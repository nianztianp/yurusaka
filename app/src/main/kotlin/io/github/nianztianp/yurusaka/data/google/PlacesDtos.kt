package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.i18n.AppLanguage
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------------------------
// Request bodies. languageCode / regionCode are constructor parameters with *fixed defaults* and
// the shared Json encodes defaults, so every request carries ja / JP (design G2, §7.3).
// ---------------------------------------------------------------------------------------------

@Serializable
data class LatLngDto(val latitude: Double = 0.0, val longitude: Double = 0.0)

@Serializable
data class CircleDto(val center: LatLngDto, val radius: Double)

@Serializable
data class RectangleDto(val low: LatLngDto, val high: LatLngDto)

@Serializable
data class LocationBiasDto(val circle: CircleDto)

@Serializable
data class LocationRestrictionDto(val rectangle: RectangleDto)

@Serializable
data class SearchTextRequest(
    val textQuery: String,
    val languageCode: String = AppLanguage.GOOGLE_LANGUAGE_CODE,
    val regionCode: String = AppLanguage.GOOGLE_REGION_CODE,
    val pageSize: Int = 20,
    val locationBias: LocationBiasDto? = null,
    val locationRestriction: LocationRestrictionDto? = null,
    /** `RELEVANCE` (default) or `DISTANCE`. */
    val rankPreference: String? = null,
)

@Serializable
data class AutocompleteRequest(
    val input: String,
    val sessionToken: String,
    val languageCode: String = AppLanguage.GOOGLE_LANGUAGE_CODE,
    val regionCode: String = AppLanguage.GOOGLE_REGION_CODE,
    val includedRegionCodes: List<String> = listOf("jp"),
    val locationBias: LocationBiasDto? = null,
    /** Where the user is: makes Places return `distanceMeters` for each prediction. */
    val origin: LatLngDto? = null,
)

// ---------------------------------------------------------------------------------------------
// Responses (only the fields we ask for through the field masks).
// ---------------------------------------------------------------------------------------------

@Serializable
data class LocalizedTextDto(val text: String? = null, val languageCode: String? = null)

@Serializable
data class PhotoDto(val name: String, val widthPx: Int = 0, val heightPx: Int = 0)

@Serializable
data class OpeningHoursDto(
    val openNow: Boolean? = null,
    val weekdayDescriptions: List<String> = emptyList(),
)

@Serializable
data class PlaceDto(
    val id: String,
    val displayName: LocalizedTextDto? = null,
    val formattedAddress: String? = null,
    val location: LatLngDto? = null,
    val types: List<String> = emptyList(),
    val primaryType: String? = null,
    val primaryTypeDisplayName: LocalizedTextDto? = null,
    val rating: Double? = null,
    val userRatingCount: Int? = null,
    val regularOpeningHours: OpeningHoursDto? = null,
    val currentOpeningHours: OpeningHoursDto? = null,
    val businessStatus: String? = null,
    val nationalPhoneNumber: String? = null,
    val websiteUri: String? = null,
    val googleMapsUri: String? = null,
    val photos: List<PhotoDto> = emptyList(),
    val priceLevel: String? = null,
)

@Serializable
data class SearchTextResponse(
    val places: List<PlaceDto> = emptyList(),
    /** Same order and length as [places] for an along-route search; an entry may be empty. */
    val routingSummaries: List<RoutingSummaryDto> = emptyList(),
)

@Serializable
data class StructuredFormatDto(
    val mainText: LocalizedTextDto? = null,
    val secondaryText: LocalizedTextDto? = null,
)

@Serializable
data class PlacePredictionDto(
    val placeId: String? = null,
    val text: LocalizedTextDto? = null,
    val structuredFormat: StructuredFormatDto? = null,
    val types: List<String> = emptyList(),
    val distanceMeters: Int? = null,
)

@Serializable
data class SuggestionDto(val placePrediction: PlacePredictionDto? = null)

@Serializable
data class AutocompleteResponse(val suggestions: List<SuggestionDto> = emptyList())

@Serializable
data class GoogleErrorEnvelope(val error: GoogleErrorDto? = null)

@Serializable
data class GoogleErrorDto(val code: Int? = null, val message: String? = null, val status: String? = null)

package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.i18n.AppLanguage
import kotlinx.serialization.Serializable

// Text Search along a route (ルート沿いで探す, docs/ROUTE_SEARCH.md §2.1 and §4).

@Serializable
data class PolylineDto(val encodedPolyline: String)

@Serializable
data class SearchAlongRouteParametersDto(val polyline: PolylineDto)

/** Durations are only returned when an origin is given; [travelMode] is WALK (TRANSIT is not supported there). */
@Serializable
data class RoutingParametersDto(val origin: LatLngDto, val travelMode: String = "WALK")

@Serializable
data class SearchAlongRouteRequest(
    val textQuery: String,
    val searchAlongRouteParameters: SearchAlongRouteParametersDto,
    val routingParameters: RoutingParametersDto,
    val languageCode: String = AppLanguage.GOOGLE_LANGUAGE_CODE,
    val regionCode: String = AppLanguage.GOOGLE_REGION_CODE,
    val pageSize: Int = 20,
)

@Serializable
data class RoutingLegDto(val duration: String? = null, val distanceMeters: Int? = null)

@Serializable
data class RoutingSummaryDto(val legs: List<RoutingLegDto> = emptyList())

package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.i18n.AppLanguage
import kotlinx.serialization.Serializable

/** Request / response of Routes API `computeRoutes` (walking only; design §7.2). */

@Serializable
data class RoutesWaypoint(
    val location: RoutesLocation,
    /**
     * On an intermediate: `false` = a real stop that starts a new leg, `true` = a pass-through detour point.
     * Null (not sent) on origin and destination.
     */
    val via: Boolean? = null,
)

@Serializable
data class RoutesLocation(val latLng: LatLngDto)

@Serializable
data class ComputeRoutesRequest(
    val origin: RoutesWaypoint,
    val destination: RoutesWaypoint,
    /**
     * Stops in order (「経由する」, `via=false`) and/or pass-through detour points in order (`via=true`, flatter walks).
     * Null (not sent) for a plain request; Google returns no alternatives when this is set.
     */
    val intermediates: List<RoutesWaypoint>? = null,
    val travelMode: String = "WALK",
    // Language is fixed here and nowhere else (design §7.3). Serialized because the Json has encodeDefaults.
    val languageCode: String = AppLanguage.GOOGLE_LANGUAGE_CODE,
    val regionCode: String = AppLanguage.GOOGLE_REGION_CODE,
    val units: String = "METRIC",
    val polylineEncoding: String = "ENCODED_POLYLINE",
    /** Up to three more routes besides the default (used to find a flatter walk). */
    val computeAlternativeRoutes: Boolean = true,
)

@Serializable
data class ComputeRoutesResponse(val routes: List<GRoute> = emptyList())

@Serializable
data class GRoute(
    val distanceMeters: Int? = null,
    /** `"957s"` */
    val duration: String? = null,
    val polyline: GPolyline? = null,
    val legs: List<GLeg> = emptyList(),
)

@Serializable
data class GPolyline(val encodedPolyline: String? = null)

@Serializable
data class GLeg(val steps: List<GStep> = emptyList())

@Serializable
data class GStep(
    val distanceMeters: Int? = null,
    val staticDuration: String? = null,
    val polyline: GPolyline? = null,
    val navigationInstruction: GNavInstruction? = null,
)

@Serializable
data class GNavInstruction(val maneuver: String? = null, val instructions: String? = null)

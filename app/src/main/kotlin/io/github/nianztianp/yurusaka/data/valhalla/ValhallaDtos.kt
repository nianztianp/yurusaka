package io.github.nianztianp.yurusaka.data.valhalla

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Request / response of the Valhalla `route` endpoint, pedestrian costing only (`docs/HILLS.md` "0.4.0"). */

@Serializable
data class ValhallaLocation(val lat: Double, val lon: Double)

@Serializable
data class ValhallaPedestrianOptions(
    /** 0 = avoid hills as much as possible, 1 = prefer them (default 0.5). */
    @SerialName("use_hills") val useHills: Double = 0.0,
    /** Seconds added to each transition onto steps / stairs; null = not sent (server default). See [ValhallaCosting]. */
    @SerialName("step_penalty") val stepPenalty: Double? = null,
)

@Serializable
data class ValhallaCostingOptions(val pedestrian: ValhallaPedestrianOptions = ValhallaPedestrianOptions())

@Serializable
data class ValhallaRequest(
    val locations: List<ValhallaLocation>,
    val costing: String = "pedestrian",
    @SerialName("costing_options") val costingOptions: ValhallaCostingOptions = ValhallaCostingOptions(),
    @SerialName("directions_options") val directionsOptions: ValhallaDirectionsOptions = ValhallaDirectionsOptions(),
)

/** The documented place for the text language (the server still mixes in English for names / features it cannot translate). */
@Serializable
data class ValhallaDirectionsOptions(
    val language: String = "ja-JP",
    @SerialName("directions_type") val directionsType: String = "instructions",
)

@Serializable
data class ValhallaResponse(val trip: ValhallaTrip? = null)

@Serializable
data class ValhallaTrip(
    val status: Int = 0,
    @SerialName("status_message") val statusMessage: String? = null,
    val summary: ValhallaSummary? = null,
    val legs: List<ValhallaLeg> = emptyList(),
)

/** [time] in seconds, [length] in kilometres (the request's default units). */
@Serializable
data class ValhallaSummary(val time: Double = 0.0, val length: Double = 0.0)

@Serializable
data class ValhallaLeg(
    val summary: ValhallaSummary? = null,
    /** Encoded polyline, precision 6. */
    val shape: String = "",
    val maneuvers: List<ValhallaManeuver> = emptyList(),
)

@Serializable
data class ValhallaManeuver(
    val type: Int = 0,
    val instruction: String? = null,
    @SerialName("street_names") val streetNames: List<String> = emptyList(),
    val time: Double = 0.0,
    /** Kilometres. */
    val length: Double = 0.0,
    @SerialName("begin_shape_index") val beginShapeIndex: Int = 0,
    @SerialName("end_shape_index") val endShapeIndex: Int = 0,
)

@Serializable
data class ValhallaError(
    @SerialName("error_code") val errorCode: Int? = null,
    val error: String? = null,
)

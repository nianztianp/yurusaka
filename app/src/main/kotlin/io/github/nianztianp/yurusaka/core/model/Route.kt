package io.github.nianztianp.yurusaka.core.model

import java.time.ZonedDateTime

/** Who computed a [Route]. [VALHALLA_WALK]: the optional OpenStreetMap candidate (`docs/HILLS.md`). */
enum class Provider { GOOGLE_WALK, VALHALLA_WALK }

/** Walking routes from either walking provider (Google Routes, or Valhalla / OpenStreetMap as an extra candidate). */
val Provider.isWalk: Boolean get() = this == Provider.GOOGLE_WALK || this == Provider.VALHALLA_WALK

/** A point on a route (start, goal or a stop). [gateway] is an entrance/exit label when known. */
data class Stop(
    val name: String,
    val code: String? = null,
    val coord: LatLng,
    val gateway: String? = null,
    val nodeId: String? = null,
)

/** One turn-by-turn instruction of a walking route. [startAlongM] is the distance from the route start. */
data class WalkStep(
    val instruction: String,
    val meters: Int,
    val startAlongM: Int,
    val maneuver: String? = null,
)

/** A stop the walk was routed through (「経由する」); [alongM] is the distance from the route start. */
data class WalkStop(val name: String, val coord: LatLng, val alongM: Int)

sealed interface Leg {
    /** Minutes after [Route.departAt] at which this leg starts (so the card can be re-timed locally, §7.10). */
    val offsetMin: Int

    data class Walk(
        val from: Stop,
        val to: Stop,
        val minutes: Int,
        val meters: Int,
        val polyline: List<LatLng>,
        val exit: String?,
        override val offsetMin: Int = 0,
        /** Turn-by-turn steps (Google walking routes only). */
        val steps: List<WalkStep> = emptyList(),
        /** Stops the walk goes through, in order (Google walking routes with `intermediates`). */
        val stops: List<WalkStop> = emptyList(),
        /** Climb and uphill stretches from the 国土地理院 DEM (Google walking routes only); null when unknown. */
        val slope: SlopeProfile? = null,
    ) : Leg

}

/** A provider independent walking route. All display text is Japanese. */
data class Route(
    val provider: Provider,
    val departAt: ZonedDateTime,
    val arriveAt: ZonedDateTime,
    val durationMin: Int,
    val fareYen: Int? = null,
    val transfers: Int = 0,
    val legs: List<Leg>,
    /** Exact duration in seconds when the provider gives it (Google walking); [durationMin] is that rounded up. */
    val durationSec: Int? = null,
)

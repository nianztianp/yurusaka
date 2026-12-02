package io.github.nianztianp.yurusaka.core.model

import kotlinx.serialization.Serializable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A WGS84 coordinate. Provider independent: the Maps SDK's own LatLng is only used inside `ui/map`.
 */
@Serializable
data class LatLng(val lat: Double, val lng: Double) {

    /** `lat,lng` as accepted by the Google Maps URLs API (7 decimals, locale independent). */
    fun toQueryString(): String = "${format(lat)},${format(lng)}"

    /**
     * Coordinate rounded to [decimals] places. Three decimals is about 110 m, which is what we send
     * to Google Places for biasing unless the user explicitly asked for a nearby search (design §8).
     */
    fun rounded(decimals: Int = PRIVACY_DECIMALS): LatLng {
        val f = 10.0.pow(decimals)
        return LatLng(round(lat * f) / f, round(lng * f) / f)
    }

    /** Great-circle distance in metres (haversine). */
    fun distanceTo(other: LatLng): Double {
        val dLat = Math.toRadians(other.lat - lat)
        val dLng = Math.toRadians(other.lng - lng)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a))
    }

    companion object {
        const val PRIVACY_DECIMALS = 3
        private const val EARTH_RADIUS_M = 6_371_008.8

        /** Tokyo Station; used as the initial camera target before a location fix is available. */
        val TOKYO_STATION = LatLng(35.681236, 139.767125)


        private fun format(v: Double): String = String.format(java.util.Locale.ROOT, "%.7f", v)
            .trimEnd('0').trimEnd('.')
    }
}

/** Axis-aligned bounding box (Places `locationRestriction.rectangle`). */
data class GeoBounds(val southWest: LatLng, val northEast: LatLng) {
    companion object {
        /** Square box of half-side [radiusMeters] around [center] (good enough for ≤ 50 km). */
        fun around(center: LatLng, radiusMeters: Double): GeoBounds {
            val dLat = Math.toDegrees(radiusMeters / 6_371_008.8)
            val dLng = dLat / kotlin.math.cos(Math.toRadians(center.lat)).coerceAtLeast(0.01)
            return GeoBounds(
                LatLng(center.lat - dLat, center.lng - dLng),
                LatLng(center.lat + dLat, center.lng + dLng),
            )
        }
    }
}

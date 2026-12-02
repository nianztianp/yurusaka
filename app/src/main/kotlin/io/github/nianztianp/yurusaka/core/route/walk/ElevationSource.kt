package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng

/** Ground heights for points (国土地理院 DEM in the app). */
fun interface ElevationSource {
    /** Height in metres of each of [points], null where it is unknown. Throws on network failure. */
    suspend fun heights(points: List<LatLng>): List<Double?>
}

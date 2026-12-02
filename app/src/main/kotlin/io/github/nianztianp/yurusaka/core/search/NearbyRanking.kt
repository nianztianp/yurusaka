package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A search result as shown in the result strip; distance fields are set for nearby searches only. */
data class ResultItem(
    val place: Place,
    /** Straight-line distance from the anchor in metres. */
    val distanceM: Double? = null,
    val walkMinutes: Int? = null,
)

/** The radius chips of the nearby search (design §7.4). */
object NearbyRadius {
    val OPTIONS_M: List<Int> = listOf(300, 800, 2_000)
    const val DEFAULT_M: Int = 800

    /** 「300 m」 / 「2 km」 */
    fun label(meters: Int): String = NearbyFormat.distance(meters.toDouble())
}

object Walking {
    /** Average walking speed used for the estimate (design §7.4 suggests 80 m/min). */
    const val METERS_PER_MINUTE = 80.0

    /** Whole minutes, rounded up, never below 1. */
    fun minutes(distanceM: Double, metersPerMinute: Double = METERS_PER_MINUTE): Int =
        ceil(distanceM / metersPerMinute).toInt().coerceAtLeast(1)
}

object NearbyFormat {
    /** `120 m` below 1 km (rounded to 10 m), `1.2 km` above. Locale independent. */
    fun distance(meters: Double): String = when {
        meters < 1_000 -> "${((meters / 10).roundToInt() * 10).coerceAtLeast(0)} m"
        else -> {
            val km = String.format(Locale.ROOT, "%.1f", meters / 1_000)
            "${km.removeSuffix(".0")} km"
        }
    }
}

object NearbyRanking {
    /**
     * Re-ranks Places results by straight-line distance to [anchor] (haversine), drops duplicates, and clips
     * to the circle of [radiusM] (the Places restriction is a rectangle, so its corners lie outside the circle).
     */
    fun rank(
        places: List<Place>,
        anchor: LatLng,
        radiusM: Double,
        metersPerMinute: Double = Walking.METERS_PER_MINUTE,
        clipToRadius: Boolean = true,
    ): List<ResultItem> = places
        .distinctBy { it.id }
        .map { it to anchor.distanceTo(it.location) }
        .filter { (_, d) -> !clipToRadius || d <= radiusM }
        .sortedWith(compareBy({ it.second }, { it.first.name }))
        .map { (p, d) -> ResultItem(p, d, Walking.minutes(d, metersPerMinute)) }
}

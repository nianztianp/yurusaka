package io.github.nianztianp.yurusaka.core.model

/** How steep an uphill stretch is, in the direction of travel. */
/** [STEEP_DOWN]: a steep downhill (purple on the map); only informational, never part of ascent or any choice. */
enum class SlopeLevel { UP, STEEP_UP, STEEP_DOWN }

/** An uphill stretch of a walking route, as distances from the route start. [riseM] is the height gained on it. */
data class SlopeSpan(
    val fromM: Double,
    val toM: Double,
    val level: SlopeLevel,
    val riseM: Double,
    /** Steepest grade on the stretch in percent (over 30 m, absolute); 0 when unknown. */
    val peakPercent: Int = 0,
) {
    val lengthM: Double get() = toM - fromM
}

/**
 * Height profile of a walking route: total climb and descent in metres, and the uphill stretches to colour on the map.
 * [spans] holds the [SlopeLevel.UP] stretches (≥ [io.github.nianztianp.yurusaka.core.route.walk.Slope.UP_GRADE]) and, overlapping them, the [SlopeLevel.STEEP_UP]
 * ones (≥ [io.github.nianztianp.yurusaka.core.route.walk.Slope.STEEP_GRADE]); both sorted by [SlopeSpan.fromM].
 */
data class SlopeProfile(
    val ascentM: Int,
    val descentM: Int,
    val spans: List<SlopeSpan>,
    /** Steepest uphill grade in percent (over 30 m). */
    val steepestPercent: Int,
    /**
     * Steep downhill stretches ([SlopeLevel.STEEP_DOWN], grade ≤ −8 %, [SlopeSpan.riseM] negative), only for drawing. Kept apart
     * from [spans] so nothing that counts or compares uphill stretches ever sees them.
     */
    val downSpans: List<SlopeSpan> = emptyList(),
    /**
     * Distances from the start of the 10 m samples the profile was made from, and the grade (rise / run over 30 m, smoothed
     * heights) of each interval between two of them (`sampleGrades.size == sampleAlongM.size - 1`). The input of the slope time
     * model ([io.github.nianztianp.yurusaka.core.route.walk.SlopeTime]); empty for a profile built without samples, which then
     * uses the old constant rules. Memory only, like the profile.
     */
    val sampleAlongM: List<Double> = emptyList(),
    val sampleGrades: List<Double> = emptyList(),
) {
    /** The first uphill stretch that ends after [alongM] (the one being walked or the next one). */
    fun nextUphill(alongM: Double): SlopeSpan? = spans.firstOrNull { it.level == SlopeLevel.UP && it.toM > alongM }
}

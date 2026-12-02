package io.github.nianztianp.yurusaka.core.route.walk

/**
 * 「電車・バスで行く」: the app has no transit routing of its own, so when the walk is long (or there is no walk at all)
 * the route card suggests opening the trip in a transit app (Google マップ, Yahoo!乗換案内). The threshold is a setting.
 */
object TransitSuggest {
    const val DEFAULT_MIN = 20
    const val MIN_MIN = 5
    const val MAX_MIN = 90
    const val STEP_MIN = 5

    fun clamp(minutes: Int?): Int = (minutes ?: DEFAULT_MIN).coerceIn(MIN_MIN, MAX_MIN)

    /**
     * Whether to show the card: no walking route was found (too far, or none), or the shown walk takes longer than
     * [thresholdMin] minutes.
     */
    fun shouldSuggest(walkMin: Int?, thresholdMin: Int): Boolean = walkMin == null || walkMin > thresholdMin
}

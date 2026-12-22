package io.github.nianztianp.yurusaka.core.route.walk

import kotlin.math.abs

/**
 * Grade limits and costs of the 歩き方 presets 車いす / ベビーカー / 高齢者 (`docs/HILLS.md`, "Walking presets", issue #10).
 *
 * Sources (concept and numbers only, no code copied):
 * * the profile table of shiwaku/mlit-hokonavi (`api/profiles.py`, MIT): wheelchair not passable above 8 %, ×2.0 on 5-8 %
 *   uphill, ×1.5 downhill; stroller not passable above 18 %, ×1.5 on 8-18 % uphill;
 * * the grade ranks of the MLIT 歩行空間ネットワークデータ整備仕様 (2024-07): A 0-5 %, B 5-8 %, C 8-18 %, Z above 18 %.
 *   (Read via a third-party PDF of one dataset; the elderly preset is this app's own choice from the same ranks.)
 *
 * "Not passable" is not enforced: a limit only means 「通れるが避ける」. [WalkChoice] prefers a route with no stretch beyond
 * the limit and, when none exists within [WalkChoice.AVOID_MAX_EXTRA_MIN], the route with the least of it; the route is
 * still shown with a warning. The DEM sees grades only, never steps, curbs or sidewalk width, so nothing here claims that
 * a route is passable.
 *
 * @property avoidUpPercent uphill grades above this (percent) count as beyond the limit.
 * @property avoidDownPercent downhill grades steeper than this (percent, absolute) count as beyond the limit.
 * @property upCosts (from-percent, multiplier) steps for uphill, ascending; the multiplier of the last step reached applies.
 * @property downCosts the same for downhill, on the absolute grade.
 */
data class SlopeLimits(
    val avoidUpPercent: Double,
    val avoidDownPercent: Double,
    val upCosts: List<Pair<Double, Double>>,
    val downCosts: List<Pair<Double, Double>>,
) {
    /** What a route asks of someone using these limits. [overLimitM] is the length beyond a limit, [extraMin] the extra effort. */
    data class Load(val overLimitM: Int, val extraMin: Double)

    /** The multiplier of a metre at [grade] (rise / run, signed): 1.0 below the first cost step. */
    fun multiplier(grade: Double): Double {
        val pct = abs(grade) * 100.0
        val steps = if (grade >= 0) upCosts else downCosts
        return steps.lastOrNull { pct >= it.first }?.second ?: 1.0
    }

    fun beyondLimit(grade: Double): Boolean =
        if (grade >= 0) grade * 100.0 > avoidUpPercent else -grade * 100.0 > avoidDownPercent

    /**
     * Integrates a route's 10 m samples ([alongM], and the [grades] of the intervals between them): metres beyond a limit and
     * the extra effort in minutes, `Σ length × (multiplier − 1)` at [WALK_M_PER_MIN]. Null without samples.
     */
    fun load(alongM: List<Double>, grades: List<Double>): Load? {
        if (grades.isEmpty() || alongM.size != grades.size + 1) return null
        var over = 0.0
        var extraM = 0.0
        for (i in grades.indices) {
            val len = alongM[i + 1] - alongM[i]
            if (len <= 0.0) continue
            if (beyondLimit(grades[i])) over += len
            extraM += len * (multiplier(grades[i]) - 1.0)
        }
        return Load(over.toInt(), extraM / WALK_M_PER_MIN)
    }

    companion object {
        /** Google's walking pace, 80 m per minute, converts extra metres of effort to minutes. */
        const val WALK_M_PER_MIN = 80.0

        /** 車いす: avoid above 8 % either way; uphill 5-8 % ×2.0 (8 %+ ×3.0), downhill 5 %+ ×1.5. */
        val WHEELCHAIR = SlopeLimits(8.0, 8.0, listOf(5.0 to 2.0, 8.0 to 3.0), listOf(5.0 to 1.5))

        /** ベビーカー: avoid above 18 % either way; uphill 8-18 % ×1.5, 5-8 % ×1.2. */
        val STROLLER = SlopeLimits(18.0, 18.0, listOf(5.0 to 1.2, 8.0 to 1.5), emptyList())

        /** 高齢者 (this app's own choice from the MLIT ranks): avoid above 8 % either way; uphill 5-8 % ×1.5, 8 %+ ×2.0; steep downhill 8 %+ ×1.5. */
        val ELDERLY = SlopeLimits(8.0, 8.0, listOf(5.0 to 1.5, 8.0 to 2.0), listOf(8.0 to 1.5))
    }
}

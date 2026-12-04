package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import kotlin.math.abs
import kotlin.math.exp

/**
 * How walking speed depends on the grade (`docs/HILLS.md`, "Tobler time model"). Implementations give the time per metre at a
 * grade relative to the time per metre on flat ground, so the user's (or Google's) flat pace scales it.
 */
fun interface PaceModel {
    /** Seconds per metre at [grade] (rise / run) divided by seconds per metre on the flat: 1.0 at grade 0. */
    fun timeFactor(grade: Double): Double
}

/**
 * Tobler's hiking function `v = 6 e^(-3.5 |s + 0.05|)` km/h, `s` = rise / run: fastest (6 km/h) at −5 %, 5.04 km/h on the flat,
 * 3.55 km/h at +10 % and, by symmetry around −5 %, 5.04 km/h again at −10 %. (Tobler's "6 km/h at −2.86°" is degrees:
 * tan 2.86° = 5 %. 5 km/h is reached at +0.2 % and −10.2 %.) A population average from hiking data, not measured on city
 * pavements; grades are clamped to ±[MAX_GRADE] so a DEM glitch cannot produce absurd times.
 */
object Tobler : PaceModel {
    const val PEAK_KMH = 6.0
    const val DECAY = 3.5
    /** The grade of the fastest walk (−5 %). */
    const val PEAK_GRADE = -0.05
    /** Grades beyond ±45 % are treated as ±45 % (the usual validity range of slope-cost fits). */
    const val MAX_GRADE = 0.45

    /** Tobler's speed on the flat, about 5.037 km/h. */
    val FLAT_KMH: Double = kmh(0.0)

    /** Tobler's speed in km/h at [grade]. */
    fun kmh(grade: Double): Double = PEAK_KMH * exp(-DECAY * abs(clamp(grade) - PEAK_GRADE))

    /** The speed at [grade] for someone who walks [flatKmh] on the flat (Tobler scaled by `flatKmh / 5.04`). */
    fun kmh(grade: Double, flatKmh: Double): Double = kmh(grade) * flatKmh / FLAT_KMH

    override fun timeFactor(grade: Double): Double = FLAT_KMH / kmh(grade)

    private fun clamp(grade: Double): Double = grade.coerceIn(-MAX_GRADE, MAX_GRADE)
}

/**
 * The pace model integrated over a [SlopeProfile]'s 10 m samples ([SlopeProfile.sampleAlongM] and the 30 m grade of each interval,
 * [SlopeProfile.sampleGrades]). Every function returns null (or the caller's fallback) when the profile has no samples.
 */
object SlopeTime {
    /**
     * Route choice weight of time above the flat time: a metre that Tobler says takes 20 % longer than on the flat counts as
     * `1 + 5 × 0.2 = 2` flat metres of effort. Time saved gently downhill is not credited (it would let a route that drops and
     * climbs back look cheaper than a flat one); steep descents (below −10 %, where Tobler is slower than the flat) cost.
     * Calibrated so that a 5–8 % climb costs about what the old rule did (4 m of climb = 1 minute at 80 m/min): 2 % → 4.4 m,
     * 5 % → 4.2 m, 8 % → 4.0 m, 15 % → 3.5 m of climb per minute, so steeper climbs cost a bit more per metre of height.
     */
    const val HILL_WEIGHT = 5.0

    /** Flat-equivalent metres between [fromM] and [toM] along the profile under [model] (each sample interval prorated). */
    fun weightedM(profile: SlopeProfile, fromM: Double, toM: Double, model: PaceModel = Tobler): Double? =
        integrate(profile, fromM, toM) { model.timeFactor(it) }

    /** Time on the route under [model] divided by the time of a flat route of the same length; null without samples. */
    fun timeFactor(profile: SlopeProfile, model: PaceModel = Tobler): Double? = average(profile) { model.timeFactor(it) }

    /**
     * The effort multiplier for [WalkChoice]: like [timeFactor], but time above the flat time counts [HILL_WEIGHT] times and time
     * below it is not credited. 1.0 on a flat (or gently downhill) route, never below; null without samples.
     */
    fun effortFactor(profile: SlopeProfile, model: PaceModel = Tobler): Double? = average(profile) { effort(model.timeFactor(it)) }

    /** The effort weight of one metre whose time factor is [factor]: `1 + HILL_WEIGHT × max(0, factor − 1)`. */
    fun effort(factor: Double): Double = 1.0 + HILL_WEIGHT * maxOf(0.0, factor - 1.0)

    /** The grade of the sample interval at [alongM] (the first / last one outside the profile); null without samples. */
    fun gradeAt(profile: SlopeProfile, alongM: Double): Double? {
        val a = profile.sampleAlongM
        val g = profile.sampleGrades
        if (g.isEmpty() || a.size != g.size + 1) return null
        var lo = 0
        var hi = g.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (a[mid] <= alongM) lo = mid else hi = mid - 1
        }
        return g[lo]
    }

    private fun average(profile: SlopeProfile, weight: (Double) -> Double): Double? {
        val a = profile.sampleAlongM
        if (a.size < 2) return null
        val total = a.last() - a.first()
        if (total <= 0.0) return null
        return integrate(profile, a.first(), a.last(), weight)?.div(total)
    }

    private fun integrate(profile: SlopeProfile, fromM: Double, toM: Double, weight: (Double) -> Double): Double? {
        val a = profile.sampleAlongM
        val g = profile.sampleGrades
        if (g.isEmpty() || a.size != g.size + 1) return null
        if (toM <= fromM) return 0.0
        var sum = 0.0
        for (i in g.indices) {
            val lo = maxOf(a[i], fromM)
            val hi = minOf(a[i + 1], toM)
            if (hi > lo) sum += (hi - lo) * weight(g[i])
        }
        return sum
    }
}

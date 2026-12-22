package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A walking route candidate as far as choosing goes: its time and, when the heights are known, its climb. */
data class WalkCandidate(
    val durationMin: Int,
    val ascentM: Int?,
    /** Some stretch is [io.github.nianztianp.yurusaka.core.model.SlopeLevel.STEEP_UP] (red). */
    val hasSteep: Boolean = false,
    /** Some stretch is [io.github.nianztianp.yurusaka.core.model.SlopeLevel.UP] or steeper (orange or red). */
    val hasUphill: Boolean = false,
    /** Metres of red stretches (0 when unknown or none). */
    val steepM: Int = 0,
    /** Steepest uphill grade in percent over the stretches (0 when unknown or none). */
    val steepestPercent: Int = 0,
    /**
     * [SlopeTime.effortFactor] of the profile (Tobler, uphill time weighted), or null when the profile has no samples: then
     * [WalkChoice.effort] falls back to the old `minutes + climb / 4 m`.
     */
    val effortFactor: Double? = null,
    /** The 10 m sample distances and interval grades of the profile ([SlopeProfile.sampleAlongM]); empty without heights. For the 歩き方 presets. */
    val sampleAlongM: List<Double> = emptyList(),
    val sampleGrades: List<Double> = emptyList(),
) {
    /** The load under [limits] (metres beyond the limit, extra effort); null without samples. */
    fun load(limits: SlopeLimits): SlopeLimits.Load? = limits.load(sampleAlongM, sampleGrades)

    /** Known to have no red stretch (unknown heights never qualify). */
    val noSteep: Boolean get() = ascentM != null && !hasSteep

    /** Known to have no orange or red stretch. */
    val noSlope: Boolean get() = ascentM != null && !hasUphill

    companion object {
        /** The candidate of a walk of [durationMin] with [slope] (null: heights unknown, nothing flagged). */
        fun of(durationMin: Int, slope: SlopeProfile?): WalkCandidate {
            val red = slope?.spans?.filter { it.level == SlopeLevel.STEEP_UP }.orEmpty()
            val anyUp = slope?.spans?.isNotEmpty() == true
            return WalkCandidate(
                durationMin, slope?.ascentM,
                hasSteep = red.isNotEmpty(),
                hasUphill = anyUp,
                steepM = red.sumOf { it.lengthM }.roundToInt(),
                steepestPercent = if (anyUp) slope!!.steepestPercent else 0,
                effortFactor = slope?.let { SlopeTime.effortFactor(it) },
                sampleAlongM = slope?.sampleAlongM.orEmpty(),
                sampleGrades = slope?.sampleGrades.orEmpty(),
            )
        }
    }
}

/**
 * Picks the walking route to show first: the one with the least effort ([effort]: Google's minutes times the route's
 * Tobler effort factor, [SlopeTime.effortFactor]; without height samples the old rule, every [CLIMB_M_PER_MIN] metres of
 * climb count as one more minute of walking). A flatter route may take at most
 * [MAX_EXTRA_MIN] minutes and [MAX_EXTRA_RATIO] longer than the fastest, and must save at least [MIN_GAIN_MIN] of
 * effort, so small differences in the height data never change Google's own pick.
 */
object WalkChoice {
    const val CLIMB_M_PER_MIN = 4.0
    const val MAX_EXTRA_MIN = 8
    const val MAX_EXTRA_RATIO = 0.35
    const val MIN_GAIN_MIN = 1.0

    /** The 急坂なし / 坂なし options may take this many minutes more than the fastest route (the chips show the minutes). */
    const val AVOID_MAX_EXTRA_MIN = 12

    /** Red-free routes up to this many minutes slower than the fastest are kept as "far" options (tap to show). */
    const val FAR_MAX_EXTRA_MIN = 30

    /** A walk with at least this much climb is worth looking for a flatter detour. */
    const val DETOUR_MIN_ASCENT_M = 8
    /** Straight-line distance above which no detours are requested (each one is a billed Routes call). */
    const val DETOUR_MAX_TRIP_M = 4_000.0

    /**
     * Effort in flat-walking minutes: `minutes × effortFactor` (`docs/HILLS.md`, "Tobler time model"), or the fallback
     * [legacyEffort] when the candidate has no factor (no height samples).
     */
    fun effort(c: WalkCandidate): Double = c.effortFactor?.let { c.durationMin * it } ?: legacyEffort(c)

    /** The rule before the Tobler model (kept as the fallback): minutes + climb / [CLIMB_M_PER_MIN]. */
    fun legacyEffort(c: WalkCandidate): Double = c.durationMin + (c.ascentM ?: 0) / CLIMB_M_PER_MIN

    /**
     * Index of the route to show first. [candidates]\[0] is Google's default; it stays when any climb is unknown.
     * With [avoid] set, the fastest route without red (or any) slope within [AVOID_MAX_EXTRA_MIN] wins, and when
     * there is none the [WalkAvoid.DEFAULT] pick stays.
     */
    fun best(candidates: List<WalkCandidate>, avoid: WalkAvoid = WalkAvoid.DEFAULT): Int {
        when (avoid) {
            WalkAvoid.DEFAULT -> Unit
            WalkAvoid.STEEP -> (bestAvoiding(candidates, WalkLabel.NO_STEEP) ?: leastSteep(candidates))?.let { return it }
            WalkAvoid.ALL -> bestAvoiding(candidates, WalkLabel.NO_SLOPE)?.let { return it }
            WalkAvoid.WHEELCHAIR, WalkAvoid.STROLLER, WalkAvoid.ELDERLY -> bestForLimits(candidates, avoid.limits!!)?.let { return it }
        }
        if (candidates.size < 2 || candidates.any { it.ascentM == null }) return 0
        val fastest = candidates.minOf { it.durationMin }
        val limit = minOf(fastest + MAX_EXTRA_MIN.toDouble(), fastest * (1 + MAX_EXTRA_RATIO)).coerceAtLeast(fastest + 1.0)
        val default = effort(candidates[0])
        var bestIndex = 0
        var bestEffort = default
        candidates.forEachIndexed { i, c ->
            if (i == 0 || c.durationMin > limit) return@forEachIndexed
            val e = effort(c)
            if (e < bestEffort && default - e >= MIN_GAIN_MIN) {
                bestIndex = i
                bestEffort = e
            }
        }
        return bestIndex
    }

    /**
     * The route for a 歩き方 preset with [limits]: among the routes at most [AVOID_MAX_EXTRA_MIN] slower than the fastest, the
     * quickest by minutes plus [SlopeLimits.Load.extraMin] with fewer than [PRESET_MIN_OVER_M] metres beyond a limit; when every
     * route has that much, the one with the least beyond the limit (then the lowest weighted time). Null (the おまかせ pick stays)
     * when no route has samples, or when the best route is not clearly better than the おまかせ pick (all beyond the limit and
     * less than [PRESET_MIN_OVER_M] metres between them).
     */
    fun bestForLimits(candidates: List<WalkCandidate>, limits: SlopeLimits): Int? {
        if (candidates.isEmpty()) return null
        val loads = candidates.map { it.load(limits) }
        if (loads.all { it == null }) return null
        val limit = candidates.minOf { it.durationMin } + AVOID_MAX_EXTRA_MIN
        val ok = candidates.indices.filter { loads[it] != null && candidates[it].durationMin <= limit }
        fun weighted(i: Int) = candidates[i].durationMin + loads[i]!!.extraMin
        val clean = ok.filter { loads[it]!!.overLimitM < PRESET_MIN_OVER_M }
        if (clean.isNotEmpty()) return clean.minWith(compareBy({ weighted(it) }, { it }))
        val least = ok.minWithOrNull(compareBy({ loads[it]!!.overLimitM }, { weighted(it) }, { it })) ?: return null
        val default = best(candidates, WalkAvoid.DEFAULT)
        val defaultOver = loads[default]?.overLimitM ?: return least
        return if (defaultOver - loads[least]!!.overLimitM >= PRESET_MIN_OVER_M) least else null
    }

    /** Less than this many metres beyond a preset's grade limit counts as none (the DEM and the 30 m smoothing are not that exact). */
    const val PRESET_MIN_OVER_M = 20

    /**
     * Index of the quickest route that has no red stretch ([WalkLabel.NO_STEEP]) or no orange and no red stretch
     * ([WalkLabel.NO_SLOPE]), at most [AVOID_MAX_EXTRA_MIN] slower than the fastest route; the one with less climb
     * on a tie. Null when there is none.
     */
    fun bestAvoiding(candidates: List<WalkCandidate>, label: WalkLabel): Int? {
        if (candidates.isEmpty()) return null
        val limit = candidates.minOf { it.durationMin } + AVOID_MAX_EXTRA_MIN
        return candidates.indices
            .filter { i ->
                val c = candidates[i]
                c.durationMin <= limit && if (label == WalkLabel.NO_SLOPE) c.noSlope else c.noSteep
            }
            .minWithOrNull(compareBy({ candidates[it].durationMin }, { candidates[it].ascentM ?: Int.MAX_VALUE }, { it }))
    }

    /**
     * The 急坂が少ない route: only when no 急坂なし route exists within [AVOID_MAX_EXTRA_MIN], the route with the fewest
     * red metres (then the lower steepest grade, then the quicker one) within that limit, provided it is clearly
     * less red than the quickest route: [LESS_STEEP_MIN_M] fewer red metres or a steepest grade [LESS_STEEP_MIN_PERCENT]
     * points lower. Null otherwise.
     */
    fun leastSteep(candidates: List<WalkCandidate>): Int? {
        if (candidates.isEmpty() || bestAvoiding(candidates, WalkLabel.NO_STEEP) != null) return null
        val quickest = fastest(candidates)
        val ref = candidates[quickest]
        if (ref.ascentM == null) return null
        val limit = ref.durationMin + AVOID_MAX_EXTRA_MIN
        val best = candidates.indices
            .filter { candidates[it].ascentM != null && candidates[it].durationMin <= limit }
            .minWithOrNull(compareBy({ candidates[it].steepM }, { candidates[it].steepestPercent }, { candidates[it].durationMin }, { it }))
            ?: return null
        val c = candidates[best]
        val clearly = ref.steepM - c.steepM >= LESS_STEEP_MIN_M || ref.steepestPercent - c.steepestPercent >= LESS_STEEP_MIN_PERCENT
        return best.takeIf { it != quickest && clearly }
    }

    /**
     * The 急坂なし / 坂なし / 急坂が少ない label of route [i]: only the best route of each kind carries one, and 坂なし wins when it is
     * both. Null for every other route.
     */
    fun avoidLabel(i: Int, candidates: List<WalkCandidate>): WalkLabel? = when {
        bestAvoiding(candidates, WalkLabel.NO_SLOPE) == i -> WalkLabel.NO_SLOPE
        bestAvoiding(candidates, WalkLabel.NO_STEEP) == i -> WalkLabel.NO_STEEP
        leastSteep(candidates) == i -> WalkLabel.LESS_STEEP
        // A far route the user added (more than +12 min): labelled by what it is.
        candidates[i].durationMin > candidates.minOf { it.durationMin } + AVOID_MAX_EXTRA_MIN && candidates[i].noSlope -> WalkLabel.NO_SLOPE
        candidates[i].durationMin > candidates.minOf { it.durationMin } + AVOID_MAX_EXTRA_MIN && candidates[i].noSteep -> WalkLabel.NO_STEEP
        else -> null
    }

    /**
     * The far route to offer with a tappable line, or null. [far] (quickest first) are red-free routes beyond +12 min,
     * [shown] the candidates already on the card. With [avoid] = ALL and no 坂なし route among [shown], the quickest far
     * 坂なし route; otherwise, when no route in [shown] is red-free, the quickest far one. Index into [far].
     */
    fun farPick(far: List<WalkCandidate>, shown: List<WalkCandidate>, avoid: WalkAvoid): Int? {
        if (far.isEmpty()) return null
        if (avoid == WalkAvoid.ALL && shown.none { it.noSlope }) {
            far.indices.filter { far[it].noSlope }.minWithOrNull(compareBy({ far[it].durationMin }, { far[it].ascentM ?: Int.MAX_VALUE }, { it }))?.let { return it }
        }
        if (shown.any { it.noSteep }) return null
        return far.indices.minWithOrNull(compareBy({ far[it].durationMin }, { far[it].ascentM ?: Int.MAX_VALUE }, { it }))
    }

    /** Index of the quickest route (the first one on a tie). */
    fun fastest(candidates: List<WalkCandidate>): Int = candidates.indices.minByOrNull { candidates[it].durationMin } ?: 0

    /** Index of the route with the least climb, or null when a climb is unknown. */
    fun flattest(candidates: List<WalkCandidate>): Int? =
        if (candidates.isEmpty() || candidates.any { it.ascentM == null }) null else candidates.indices.minByOrNull { candidates[it].ascentM!! }

    /**
     * The routes to offer, chosen one first, then by effort: at most [MAX_OPTIONS], and none that another route beats
     * on time, climb, red metres and steepest grade (slower *and* hillier *and* as red is never worth a tap; a route
     * with the same climb but less red stays). Climbs within [CLIMB_TOLERANCE_M], red within [STEEP_TOLERANCE_M] and
     * grades within [STEEPEST_TOLERANCE_PERCENT] count as equal, so 16 min / 49 m goes when 16 min / 48 m is there.
     *
     * The best 坂なし, 急坂なし and 急坂が少ない route ([bestAvoiding], [leastSteep]) are always offered, in that
     * priority: they skip the dominance filter (they are slower and flatter or less red on purpose) and cannot be
     * crowded out by the cap.
     */
    fun order(candidates: List<WalkCandidate>, avoid: WalkAvoid = WalkAvoid.DEFAULT): List<Int> {
        val first = best(candidates, avoid)
        val exempt = listOfNotNull(bestAvoiding(candidates, WalkLabel.NO_SLOPE), bestAvoiding(candidates, WalkLabel.NO_STEEP), leastSteep(candidates))
            .distinct().filter { it != first }.take(MAX_OPTIONS - 1)
        val rest = candidates.indices.filter { it != first && it !in exempt && !dominated(it, candidates) }
            .sortedBy { effort(candidates[it]) }
            .take((MAX_OPTIONS - 1 - exempt.size).coerceAtLeast(0))
        return listOf(first) + (exempt + rest).sortedBy { effort(candidates[it]) }
    }

    /** Indices of the routes [order] leaves out (dominated or over the cap). */
    fun hidden(candidates: List<WalkCandidate>, avoid: WalkAvoid = WalkAvoid.DEFAULT): List<Int> =
        order(candidates, avoid).let { shown -> candidates.indices.filter { it !in shown } }

    private fun dominated(j: Int, c: List<WalkCandidate>): Boolean {
        val b = c[j]
        val bUp = b.ascentM ?: return false
        return c.indices.any { i ->
            if (i == j) return@any false
            val a = c[i]
            val aUp = a.ascentM ?: return@any false
            val noWorse = a.durationMin <= b.durationMin && aUp <= bUp + CLIMB_TOLERANCE_M &&
                a.steepM <= b.steepM + STEEP_TOLERANCE_M && a.steepestPercent <= b.steepestPercent + STEEPEST_TOLERANCE_PERCENT
            val same = a.durationMin == b.durationMin && kotlin.math.abs(aUp - bUp) <= CLIMB_TOLERANCE_M &&
                kotlin.math.abs(a.steepM - b.steepM) <= STEEP_TOLERANCE_M &&
                kotlin.math.abs(a.steepestPercent - b.steepestPercent) <= STEEPEST_TOLERANCE_PERCENT
            noWorse && (!same || i < j)
        }
    }

    const val MAX_OPTIONS = 3
    const val CLIMB_TOLERANCE_M = 2

    /** Red metres / steepest grade within these count as equal when a route is checked for dominance. */
    const val STEEP_TOLERANCE_M = 10
    const val STEEPEST_TOLERANCE_PERCENT = 1

    /** 急坂が少ない needs this many red metres fewer, or a steepest grade this many points lower, than the quickest route. */
    const val LESS_STEEP_MIN_M = 20
    const val LESS_STEEP_MIN_PERCENT = 2

    /**
     * Where to put the time bubble of [line] on the map: the point (sampled every 25 m, the first and last 15 % left out)
     * farthest from all [others], so the bubbles of overlapping routes sit where the routes part. The middle when
     * there are no others.
     */
    fun labelPoint(line: List<LatLng>, others: List<List<LatLng>>): LatLng? {
        val samples = Slope.samples(line, 25.0)
        if (samples.isEmpty()) return null
        val total = samples.last().first
        val inner = samples.filter { it.first in total * 0.15..total * 0.85 }.ifEmpty { samples }
        val geometries = others.filter { it.size >= 2 }.map(::RouteGeometry)
        if (geometries.isEmpty()) return inner[inner.size / 2].second
        return inner.maxByOrNull { (_, p) -> geometries.minOf { g -> g.snap(p)?.offsetM ?: 0.0 } }?.second
    }

    /** The stretch to go around: the biggest red one, else the biggest orange one; null when the route has none. */
    fun biggestHill(profile: SlopeProfile): SlopeSpan? =
        profile.spans.filter { it.level == SlopeLevel.STEEP_UP }.maxByOrNull { it.riseM }
            ?: profile.spans.filter { it.level == SlopeLevel.UP }.maxByOrNull { it.riseM }

    /**
     * Via points for flatter detours around the biggest climb of [line] ([biggestHill]: a red stretch first): from
     * the middle of that stretch, [offsetsM] metres to either side of the direction of travel. Google snaps a via
     * point to the nearest path, so the detours run along parallel streets. Empty when the route has no uphill stretch.
     */
    fun detourVias(line: List<LatLng>, profile: SlopeProfile, offsetsM: List<Double> = listOf(250.0, 500.0)): List<LatLng> {
        val hill = biggestHill(profile) ?: return emptyList()
        return detourViasAround(line, hill, offsetsM)
    }

    /** [detourVias] around a given [span] of [line] (the 「この坂を迂回」 card goes around the span that was tapped). */
    fun detourViasAround(line: List<LatLng>, span: SlopeSpan, offsetsM: List<Double> = listOf(250.0, 500.0)): List<LatLng> {
        val hill = span
        val mid = (hill.fromM + hill.toM) / 2
        val a = Slope.slice(line, (mid - 30).coerceAtLeast(0.0), mid + 30)
        if (a.size < 2) return emptyList()
        val center = Slope.slice(line, mid, mid + 1).firstOrNull() ?: return emptyList()
        val p = a.first()
        val q = a.last()
        val kx = cos(Math.toRadians(center.lat))
        val dx = (q.lng - p.lng) * kx
        val dy = q.lat - p.lat
        if (dx == 0.0 && dy == 0.0) return emptyList()
        val heading = atan2(dy, dx)
        return offsetsM.flatMap { d -> listOf(1.0, -1.0).map { side -> offset(center, heading + side * Math.PI / 2, d) } }
    }

    private fun offset(p: LatLng, angle: Double, meters: Double): LatLng {
        val dLat = meters * sin(angle) / METERS_PER_DEGREE
        val dLng = meters * cos(angle) / (METERS_PER_DEGREE * cos(Math.toRadians(p.lat)))
        return LatLng(p.lat + dLat, p.lng + dLng)
    }

    private const val METERS_PER_DEGREE = 111_194.9
}

package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max

/** The two numbers behind 「この坂を迂回」 (設定 → 坂の避け方), already clamped. */
data class HillDetourSettings(
    val detourLimitMin: Int = HillDetour.DEFAULT_DETOUR_LIMIT_MIN,
    val longClimbMin: Int = HillDetour.DEFAULT_LONG_CLIMB_MIN,
)

/** A route that might go around the tapped slope: [via] is the point that produced it (null for a route already known). */
class DetourCandidate(val route: Route, val via: LatLng? = null, val known: Boolean = false)

/** The detour picked by [HillDetour.choose]: [extraMin] against the current route, [ascentM] of the detour (null without heights). */
class DetourChoice(val candidate: DetourCandidate, val extraMin: Int, val ascentM: Int?)

/**
 * Pure logic of the 「この坂を迂回」 card (owner request 2026-11-21, `docs/HILLS.md` "0.4.3"): the climb time of a red
 * stretch, the recommendation rule, which red stretch was meant, and which candidate route really goes around it.
 */
object HillDetour {
    const val DEFAULT_DETOUR_LIMIT_MIN = 10
    const val MIN_DETOUR_LIMIT_MIN = 2
    const val MAX_DETOUR_LIMIT_MIN = 30
    const val DEFAULT_LONG_CLIMB_MIN = 5
    const val MIN_LONG_CLIMB_MIN = 1
    const val MAX_LONG_CLIMB_MIN = 15

    /** Red points of a candidate within this of the tapped stretch mean the candidate still climbs it. */
    const val NEAR_M = 40.0

    /** A candidate must leave the stretch: at least half of its sampled points are this far from the candidate's line. */
    const val LEAVES_M = 30.0

    /** Red metres a detour may have beyond what the current route has elsewhere before it counts as adding new red. */
    const val NEW_RED_TOLERANCE_M = 20.0

    /** Detours slower than this are never offered (the far limit of the hill search). */
    const val MAX_EXTRA_MIN = WalkChoice.FAR_MAX_EXTRA_MIN

    /** Via offsets (m) to either side of the stretch: 4 Routes calls. */
    val VIA_OFFSETS_M = listOf(250.0, 500.0)

    fun clampDetourLimit(minutes: Int?): Int = (minutes ?: DEFAULT_DETOUR_LIMIT_MIN).coerceIn(MIN_DETOUR_LIMIT_MIN, MAX_DETOUR_LIMIT_MIN)

    fun clampLongClimb(minutes: Int?): Int = (minutes ?: DEFAULT_LONG_CLIMB_MIN).coerceIn(MIN_LONG_CLIMB_MIN, MAX_LONG_CLIMB_MIN)

    /**
     * Minutes to climb a red stretch of [lengthM] gaining [riseM]: Tobler's hiking function, `v = 6 e^(-3.5 |g + 0.05|)` km/h
     * with the mean grade `g = rise / length` (at least [Slope.STEEP_GRADE], the stretch is red). 14 % gives about 3.1 km/h
     * (51 m/min), 8 % about 3.9 km/h. It is slower than the route's own pace on purpose: it is the time the hill costs.
     * Rounded up to whole minutes, at least 1.
     */
    fun climbMinutes(lengthM: Double, riseM: Double): Int {
        if (lengthM <= 0.0) return 1
        val grade = max(riseM / lengthM, Slope.STEEP_GRADE)
        val kmh = 6.0 * exp(-3.5 * abs(grade + 0.05))
        val minutes = lengthM / (kmh * 1000.0 / 60.0)
        return max(1, ceil(minutes - 1e-9).toInt())
    }

    /** [climbMinutes] of [span]. */
    fun climbMinutes(span: SlopeSpan): Int = climbMinutes(span.lengthM, span.riseM)

    /**
     * Recommend the detour when it costs at most [detourLimit] minutes, or when the climb is long (more than [longClimbMin]
     * minutes) and the detour costs at most twice the climb time.
     */
    fun recommend(
        extraMin: Int,
        climbMin: Int,
        detourLimit: Int = DEFAULT_DETOUR_LIMIT_MIN,
        longClimbMin: Int = DEFAULT_LONG_CLIMB_MIN,
    ): Boolean = extraMin <= detourLimit || (climbMin > longClimbMin && extraMin <= 2 * climbMin)

    fun recommend(extraMin: Int, climbMin: Int, settings: HillDetourSettings): Boolean =
        recommend(extraMin, climbMin, settings.detourLimitMin, settings.longClimbMin)

    /** The red stretches of [profile], in route order. */
    fun redSpans(profile: SlopeProfile?): List<SlopeSpan> = profile?.spans.orEmpty().filter { it.level == SlopeLevel.STEEP_UP }

    /** The red stretch being walked at [alongM] or the next one ahead (the one the follow banner warns about); null when none is left. */
    fun nextRed(profile: SlopeProfile?, alongM: Double): SlopeSpan? = redSpans(profile).firstOrNull { it.toM > alongM }

    /** The red stretch of [profile] that [alongM] lies on (a tap on the line snapped to the route), within [slackM]; null elsewhere. */
    fun redAt(profile: SlopeProfile?, alongM: Double, slackM: Double = 0.0): SlopeSpan? =
        redSpans(profile).firstOrNull { alongM >= it.fromM - slackM && alongM <= it.toM + slackM }

    /** Metres of [route]'s red stretches lying on or within [NEAR_M] of [spanLine] (the tapped stretch); 0 means it stays clear of it. */
    fun redNearM(route: Route, spanLine: List<LatLng>): Double {
        val leg = route.walkLeg() ?: return 0.0
        if (spanLine.size < 2) return 0.0
        val geometry = RouteGeometry(spanLine)
        var near = 0.0
        for (red in redSpans(leg.slope)) {
            val part = Slope.slice(leg.polyline, red.fromM, red.toM)
            val samples = Slope.samples(part, Slope.SAMPLE_M)
            val hit = samples.count { (_, p) -> (geometry.snap(p)?.offsetM ?: Double.MAX_VALUE) <= NEAR_M }
            near += red.lengthM * hit / max(1, samples.size)
        }
        return near
    }

    /** True when at least half of [spanLine] (sampled every 10 m) is farther than [LEAVES_M] from [route]'s line. */
    fun leaves(route: Route, spanLine: List<LatLng>): Boolean {
        val line = route.walkLeg()?.polyline ?: return false
        if (line.size < 2 || spanLine.size < 2) return false
        val geometry = RouteGeometry(line)
        val samples = Slope.samples(spanLine, Slope.SAMPLE_M)
        val far = samples.count { (_, p) -> (geometry.snap(p)?.offsetM ?: Double.MAX_VALUE) > LEAVES_M }
        return far * 2 >= samples.size
    }

    /**
     * The quickest of [candidates] that really goes around [span] of [baseLine] (the current route's line): it has height
     * data, no red stretch on or within [NEAR_M] of the tapped stretch, it leaves the stretch ([leaves]) and it costs at
     * most [MAX_EXTRA_MIN] more than [baseMin]. Candidates that do not add red elsewhere (more than [NEW_RED_TOLERANCE_M]
     * beyond [baseOtherRedM], the red the current route has outside this stretch) come first; then the quickest, then the
     * flattest. Null when none qualifies.
     */
    fun choose(baseMin: Int, baseLine: List<LatLng>, span: SlopeSpan, baseOtherRedM: Double, candidates: List<DetourCandidate>): DetourChoice? {
        val spanLine = Slope.slice(baseLine, span.fromM, span.toM)
        val ok = candidates.mapNotNull { c ->
            val leg = c.route.walkLeg() ?: return@mapNotNull null
            if (leg.slope == null) return@mapNotNull null
            val extra = c.route.durationMin - baseMin
            if (extra > MAX_EXTRA_MIN) return@mapNotNull null
            if (redNearM(c.route, spanLine) > 0.0 || !leaves(c.route, spanLine)) return@mapNotNull null
            val newRed = leg.steepMeters() > baseOtherRedM + NEW_RED_TOLERANCE_M
            Triple(c, extra, newRed)
        }
        val best = ok.minWithOrNull(
            compareBy<Triple<DetourCandidate, Int, Boolean>>({ it.third }, { it.second }, { it.first.route.walkLeg()?.slope?.ascentM ?: Int.MAX_VALUE }),
        ) ?: return null
        return DetourChoice(best.first, best.second, best.first.route.walkLeg()?.slope?.ascentM)
    }
}

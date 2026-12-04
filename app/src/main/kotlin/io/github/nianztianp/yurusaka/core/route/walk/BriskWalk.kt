package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 快走 (`docs/BRISK_WALK.md`): the two exercise modes. */
enum class BriskMode {
    /** 能勢式インターバル速歩: alternating fast and slow phases (health). */
    INTERVAL,

    /** タイム挑戦: beat the route's Google time by a goal percentage (speed). */
    TIME_ATTACK;

    companion object {
        fun parse(name: String?): BriskMode = entries.firstOrNull { it.name == name } ?: INTERVAL
    }
}

/** The 快走 settings (DataStore, `RouteSettingsRepository`). [mode] is both the default and the last one used. */
data class BriskSettings(
    val mode: BriskMode = BriskMode.INTERVAL,
    val fastMin: Int = DEFAULT_PHASE_MIN,
    val slowMin: Int = DEFAULT_PHASE_MIN,
    val goalPercent: Int = DEFAULT_GOAL_PERCENT,
    val vibrate: Boolean = true,
    /** 声で知らせる (TextToSpeech, ja-JP): off by default, independent of [vibrate] (`BriskVoice`). */
    val voice: Boolean = false,
) {
    val fastSec: Int get() = clampPhaseMin(fastMin) * 60
    val slowSec: Int get() = clampPhaseMin(slowMin) * 60
    val goal: Double get() = clampGoal(goalPercent) / 100.0

    companion object {
        const val DEFAULT_PHASE_MIN = 3
        const val MIN_PHASE_MIN = 1
        const val MAX_PHASE_MIN = 5
        const val DEFAULT_GOAL_PERCENT = 30
        const val MIN_GOAL_PERCENT = 10
        const val MAX_GOAL_PERCENT = 50

        fun clampPhaseMin(v: Int?): Int = (v ?: DEFAULT_PHASE_MIN).coerceIn(MIN_PHASE_MIN, MAX_PHASE_MIN)
        fun clampGoal(v: Int?): Int = (v ?: DEFAULT_GOAL_PERCENT).coerceIn(MIN_GOAL_PERCENT, MAX_GOAL_PERCENT)
    }
}

/** A vibration cue. Each has its own pattern (off/on/off/on… in ms, starting with a pause) so they can be told apart in a pocket. */
enum class BriskBuzz(val pattern: LongArray) {
    /** インターバル: 速く (three short pulses). */
    FAST(longArrayOf(0, 150, 100, 150, 100, 150)),

    /** インターバル: ゆっくり (one long pulse). */
    SLOW(longArrayOf(0, 700)),

    /** タイム挑戦: fell 30 s behind (one short pulse). */
    BEHIND(longArrayOf(0, 250)),

    /** タイム挑戦: caught up again (double pulse). */
    CAUGHT_UP(longArrayOf(0, 120, 120, 120)),
}

/** The phase at one moment of [IntervalSchedule]. [completedSets]: fast phases already finished. */
data class IntervalState(val fast: Boolean, val phaseIndex: Int, val remainingSec: Int, val completedSets: Int)

/** Fast phase first, then slow, repeating. No warm-up phase (see the doc for the option). */
class IntervalSchedule(val fastSec: Int, val slowSec: Int) {
    private val cycle = (fastSec + slowSec).coerceAtLeast(1)

    fun at(elapsedSec: Int): IntervalState {
        val e = max(0, elapsedSec)
        val cycles = e / cycle
        val r = e % cycle
        val inFast = r < fastSec
        return IntervalState(
            fast = inFast,
            phaseIndex = cycles * 2 + if (inFast) 0 else 1,
            remainingSec = if (inFast) fastSec - r else cycle - r,
            completedSets = cycles + if (inFast) 0 else 1,
        )
    }

    /** Seconds walked fast within the first [elapsedSec] (the running fast phase counts as far as it went). */
    fun fastSecUpTo(elapsedSec: Int): Int {
        val e = max(0, elapsedSec)
        return (e / cycle) * fastSec + minOf(e % cycle, fastSec)
    }
}

/**
 * How a stretch is treated: [FREE] (steep up or down, red / purple) has no target and is left out of the judgement; [SOFT] (orange
 * uphill) and [NORMAL] are paced (by Tobler's function when the profile has samples, see [TimeAttackPlan]).
 */
enum class PaceClass { NORMAL, SOFT, FREE }

/**
 * タイム挑戦 pacing math. The target total is `googleSec × (1 − goal)`. Spread along the route:
 *  - [PaceClass.FREE] stretches (steep uphill = red, steep downhill = purple): no target; the plan gives them their share of the Google
 *    time as a nominal allowance only so that the headline target stays `googleSec × (1 − goal)`. Their real time is cut out of the
 *    judgement ([BriskSession] tracks it).
 *  - Every other metre gets a target proportional to its weight: with height samples ([SlopeProfile.sampleGrades]) Tobler's time
 *    factor of its grade ([Tobler.timeFactor]: about ×1.15 at +4 %, ×1.32 at +8 %, ×0.84 at −5 %), so the pace changes continuously
 *    with the slope. Without samples (the fallback) the old classes: [PaceClass.SOFT] (orange) `× (1 + goal / 2)`, [PaceClass.NORMAL] × 1.
 * The Google time is spread by the same weights (all 1 in the fallback) to price the allowance. [counted] is the target time for the
 * counted metres only; the allowance is not in it.
 */
class TimeAttackPlan(val totalM: Double, val googleSec: Int, val goal: Double, slope: SlopeProfile?) {
    private val starts: DoubleArray
    private val ends: DoubleArray
    private val classes: Array<PaceClass>
    private val weights: DoubleArray // target seconds per metre = normalSecPerM × weight
    private val cum: DoubleArray // counted target seconds at the end of each piece

    /** The headline target in seconds: `googleSec × (1 − goal)`. */
    val targetTotalSec: Int = (googleSec * (1.0 - goal)).roundToInt()

    /** Target pace of flat (weight 1) metres in seconds per metre. */
    val normalSecPerM: Double

    /** True when the pace follows Tobler's function (the profile has height samples). */
    val continuous: Boolean = slope != null && slope.sampleGrades.isNotEmpty() && slope.sampleAlongM.size == slope.sampleGrades.size + 1

    init {
        val cuts = sortedSetOf(0.0, totalM.coerceAtLeast(0.0))
        val free = ArrayList<Pair<Double, Double>>()
        val soft = ArrayList<Pair<Double, Double>>()
        if (slope != null) {
            for (s in slope.spans) {
                (if (s.level == SlopeLevel.STEEP_UP) free else soft) += s.fromM to s.toM
            }
            for (s in slope.downSpans) free += s.fromM to s.toM
            (free + soft).forEach { (a, b) ->
                cuts += a.coerceIn(0.0, totalM)
                cuts += b.coerceIn(0.0, totalM)
            }
            if (continuous) slope.sampleAlongM.forEach { if (it > 0.0 && it < totalM) cuts += it }
        }
        val points = cuts.toList()
        val st = ArrayList<Double>()
        val en = ArrayList<Double>()
        val cl = ArrayList<PaceClass>()
        val gw = ArrayList<Double>() // weight used to spread the Google time
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            if (b - a <= 0.0) continue
            val mid = (a + b) / 2
            st += a
            en += b
            cl += when {
                free.any { mid >= it.first && mid < it.second } -> PaceClass.FREE
                soft.any { mid >= it.first && mid < it.second } -> PaceClass.SOFT
                else -> PaceClass.NORMAL
            }
            gw += if (continuous) Tobler.timeFactor(SlopeTime.gradeAt(slope!!, mid) ?: 0.0) else 1.0
        }
        starts = st.toDoubleArray()
        ends = en.toDoubleArray()
        classes = cl.toTypedArray()
        weights = DoubleArray(classes.size) { i ->
            when {
                continuous -> gw[i]
                classes[i] == PaceClass.SOFT -> 1.0 + goal / 2
                else -> 1.0
            }
        }
        var all = 0.0 // Google-weighted metres of the whole route
        var freeW = 0.0 // ... of the free stretches
        var counted = 0.0 // target-weighted metres of the counted stretches
        for (i in classes.indices) {
            val len = ends[i] - starts[i]
            all += len * gw[i]
            if (classes[i] == PaceClass.FREE) freeW += len * gw[i] else counted += len * weights[i]
        }
        val base = if (all > 0) googleSec / all else 0.0 // Google seconds per weighted metre
        val target = googleSec * (1.0 - goal)
        val solved = if (counted > 0) (target - base * freeW) / counted else 0.0
        // A route that is nearly all slope would need an impossible pace: fall back to the plain goal pace.
        normalSecPerM = if (solved > base * MIN_PACE_SHARE) solved else base * (1.0 - goal)
        cum = DoubleArray(classes.size)
        var acc = 0.0
        for (i in classes.indices) {
            acc += counted(i, ends[i] - starts[i])
            cum[i] = acc
        }
    }

    private fun counted(i: Int, lenM: Double): Double = if (classes[i] == PaceClass.FREE) 0.0 else lenM * normalSecPerM * weights[i]

    /** The class of the stretch at [alongM] (the last one at or past the end). */
    fun classAt(alongM: Double): PaceClass {
        if (classes.isEmpty()) return PaceClass.NORMAL
        val i = pieceAt(alongM)
        return classes[i]
    }

    /** Target seconds for the counted metres from the start up to [alongM] (free stretches add nothing). */
    fun countedSecAt(alongM: Double): Double {
        if (classes.isEmpty()) return 0.0
        val x = alongM.coerceIn(0.0, totalM)
        val i = pieceAt(x)
        val before = if (i == 0) 0.0 else cum[i - 1]
        return before + counted(i, x - starts[i])
    }

    val countedTotalSec: Double get() = if (cum.isEmpty()) 0.0 else cum.last()

    /** The piece containing [alongM]: the first whose end is past it (binary search), the last one at or past the end. */
    private fun pieceAt(alongM: Double): Int {
        val x = alongM.coerceIn(0.0, totalM)
        var lo = 0
        var hi = ends.size - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (x < ends[mid]) hi = mid else lo = mid + 1
        }
        return lo
    }

    private companion object {
        /** The flat pace may not drop below this share of the Google pace. */
        const val MIN_PACE_SHARE = 0.3
    }
}

/**
 * The 30 s behind alarm with hysteresis: one [BriskBuzz.BEHIND] when [update] first sees the lead at or below −[BEHIND_SEC], then
 * nothing until the lead is back at 0 or more ([BriskBuzz.CAUGHT_UP], which re-arms it). A null lead (on a slope) changes nothing.
 */
class BehindAlarm {
    private var buzzed = false

    fun update(aheadSec: Int?): BriskBuzz? {
        if (aheadSec == null) return null
        if (!buzzed && aheadSec <= -BEHIND_SEC) {
            buzzed = true
            return BriskBuzz.BEHIND
        }
        if (buzzed && aheadSec >= 0) {
            buzzed = false
            return BriskBuzz.CAUGHT_UP
        }
        return null
    }

    companion object {
        const val BEHIND_SEC = 30
    }
}

/** What the banner shows, one snapshot per second. Time-attack fields are 0 / null in interval mode and the reverse. */
data class BriskUi(
    val mode: BriskMode,
    val elapsedSec: Int,
    val fast: Boolean = true,
    val phaseRemainingSec: Int = 0,
    val sets: Int = 0,
    val targetSec: Int = 0,
    /** Seconds ahead (positive) or behind; null before the first fix and on a slope. */
    val aheadSec: Int? = null,
    /** On a stretch without target (steep up or down): the banner says 「坂なので自分のペースで」. */
    val onSlope: Boolean = false,
    /** No fix for [BriskSession.NO_FIX_PAUSE_MS]: the timer stands still (「位置が取れていません（一時停止中）」). */
    val paused: Boolean = false,
    /** 一時停止 by the user ([BriskSession.pause], banner or notification): the timer stands still until 再開. */
    val userPaused: Boolean = false,
)

/** The result card (also the source of the saved `BriskRecord`). */
data class BriskResult(
    val mode: BriskMode,
    /** Reached the goal (follow's arrival detection); false = 終了 was pressed on the way. */
    val arrived: Boolean,
    val elapsedSec: Int,
    val distanceM: Int,
    val avgMPerMin: Int,
    val sets: Int = 0,
    /** インターバル: total seconds walked fast (for the history). */
    val fastSec: Int = 0,
    val targetSec: Int = 0,
    /** タイム挑戦 only: reached the target (slope time excluded); null unless [arrived]. */
    val achieved: Boolean? = null,
    /** Seconds missing when not [achieved]. */
    val missSec: Int = 0,
    /** 「自己ベスト更新！」: set after the record is saved (see `BriskHistory.beatsPreviousBest`). */
    val newBest: Boolean = false,
)

class BriskUpdate(val ui: BriskUi, val buzzes: List<BriskBuzz>)

/**
 * One 快走 in memory. Everything takes the caller's monotonic clock (`SystemClock.elapsedRealtime()`), never the wall clock.
 *
 * Time attack bookkeeping: the lead is `carry + plan.countedSecAt(along) − (elapsed − timeOnFreeStretches − planStart)`. The time spent
 * on stretches without target is measured here (the interval since the last call is added when the last known position was on one).
 * [reroute] (経由する, 迂回 in follow mode) swaps in the plan of the new route and keeps the current lead as `carry`, so the judgement
 * continues instead of restarting; the headline target becomes `elapsed now + carry + new route's goal time`.
 *
 * No-fix pause: once a first fix came, [NO_FIX_PAUSE_MS] without a fix ([onProgress]) pauses the timer (elapsed and the lead stand
 * still, [BriskUi.paused]); the next fix resumes it and the paused time never counts. [finish] can end the session at an earlier
 * moment (`atMs`, see `ArrivalTracker`): elapsed and the lead are then taken at that moment.
 *
 * Manual pause ([pause] / [resume], issue #7: the notification's 一時停止 / 再開 and the banner): the same clock spans as the no-fix
 * pause, so paused time counts neither as elapsed time, in the interval schedule nor against the lead. Fixes during a manual pause
 * still update the position (and arrival), and [resume] restarts the no-fix clock, so a long pause never turns into a no-fix pause.
 */
class BriskSession(
    val mode: BriskMode,
    val settings: BriskSettings,
    private val startMs: Long,
    plan: TimeAttackPlan? = null,
) {
    private var plan: TimeAttackPlan? = if (mode == BriskMode.TIME_ATTACK) plan else null
    private val schedule = IntervalSchedule(settings.fastSec, settings.slowSec)
    private val alarm = BehindAlarm()
    private var lastMs = startMs
    /** Time on FREE pieces (never inside a pause), as clock spans. */
    private val free = TimeSpans()
    /** Closed no-fix pauses, as clock spans. */
    private val pauses = TimeSpans()
    private var lastFixMs = startMs
    /** Start of the running manual pause, or null. */
    private var manualFromMs: Long? = null
    private var rerouteMs = startMs
    private var hasFix = false
    private var along = 0.0
    private var carriedM = 0.0
    private var carrySec = 0.0
    private var planStartAdjMs = 0L
    private var targetSec = this.plan?.targetTotalSec ?: 0
    private var lastPhase = -1

    /** Where the running no-fix pause starts (none before the first fix: the GPS may be starting, or there is no permission). */
    private fun pauseFromMs(): Long = manualFromMs ?: if (hasFix) lastFixMs + NO_FIX_PAUSE_MS else Long.MAX_VALUE

    /** True while paused by the user ([pause]). */
    val userPaused: Boolean get() = manualFromMs != null

    private fun activeAt(t: Long): Long = t - startMs - pauses.upTo(t) - max(0L, t - pauseFromMs())

    private fun adjustedAt(t: Long): Long = activeAt(t) - free.upTo(t)

    private fun advance(nowMs: Long) {
        val now = max(nowMs, lastMs)
        if (hasFix && plan?.classAt(along) == PaceClass.FREE) free.add(lastMs, min(now, max(lastMs, pauseFromMs())))
        lastMs = now
    }

    private fun elapsedMs(): Long = activeAt(lastMs)

    private fun adjustedMs(): Long = adjustedAt(lastMs)

    fun onProgress(nowMs: Long, alongM: Int) {
        advance(nowMs)
        val pausedFrom = pauseFromMs()
        // A fix ends a no-fix pause, never a manual one.
        if (manualFromMs == null && lastMs > pausedFrom) pauses.add(pausedFrom, lastMs)
        lastFixMs = lastMs
        hasFix = true
        along = alongM.toDouble()
    }

    /** 一時停止: the timer stands still from [nowMs] until [resume]. A running no-fix pause becomes part of it. No-op when paused. */
    fun pause(nowMs: Long) {
        if (manualFromMs != null) return
        advance(nowMs)
        val pausedFrom = pauseFromMs()
        if (lastMs > pausedFrom) pauses.add(pausedFrom, lastMs)
        manualFromMs = lastMs
    }

    /** 再開: the paused time is left out; the no-fix clock restarts now. No-op when not paused. */
    fun resume(nowMs: Long) {
        val from = manualFromMs ?: return
        advance(nowMs)
        pauses.add(from, lastMs)
        manualFromMs = null
        lastFixMs = lastMs
    }

    /** The lead in seconds (positive = ahead) at [atMs] ignoring the slope classification; null without a plan or fix. */
    private fun leadSec(atMs: Long = lastMs): Double? {
        val p = plan ?: return null
        if (!hasFix) return null
        return carrySec + p.countedSecAt(along) - (adjustedAt(atMs) - planStartAdjMs) / 1000.0
    }

    /** 経由する / 迂回 in follow mode: the followed route changed. [newPlan] is for the new route from the live position. */
    fun reroute(nowMs: Long, newPlan: TimeAttackPlan?) {
        advance(nowMs)
        val lead = leadSec() // on the old route, before the position restarts at 0
        rerouteMs = lastMs
        carriedM += along
        along = 0.0
        if (mode != BriskMode.TIME_ATTACK || newPlan == null) return
        carrySec = lead ?: carrySec
        plan = newPlan
        planStartAdjMs = adjustedMs()
        targetSec = ((elapsedMs() / 1000.0) + carrySec + newPlan.targetTotalSec).roundToInt()
    }

    fun update(nowMs: Long): BriskUpdate {
        advance(nowMs)
        val elapsed = (elapsedMs() / 1000).toInt()
        val userPaused = manualFromMs != null
        val paused = !userPaused && lastMs > pauseFromMs()
        val buzzes = ArrayList<BriskBuzz>(1)
        if (mode == BriskMode.INTERVAL) {
            val s = schedule.at(elapsed)
            if (s.phaseIndex != lastPhase) {
                lastPhase = s.phaseIndex
                buzzes += if (s.fast) BriskBuzz.FAST else BriskBuzz.SLOW
            }
            return BriskUpdate(BriskUi(mode, elapsed, s.fast, s.remainingSec, s.completedSets, paused = paused, userPaused = userPaused), buzzes)
        }
        val onSlope = hasFix && plan?.classAt(along) == PaceClass.FREE
        val ahead = if (onSlope) null else leadSec()?.roundToInt()
        alarm.update(ahead)?.let { buzzes += it }
        return BriskUpdate(BriskUi(mode, elapsed, targetSec = targetSec, aheadSec = ahead, onSlope = onSlope, paused = paused, userPaused = userPaused), buzzes)
    }

    /**
     * Ends the session. [atMs] (an earlier moment, e.g. when the user first came near the goal) is what elapsed time and the lead are
     * taken at; it is clamped to the last re-route and now. [endAlongM] replaces the last position (the route total on arrival).
     */
    fun finish(nowMs: Long, arrived: Boolean, atMs: Long? = null, endAlongM: Int? = null): BriskResult {
        advance(nowMs)
        if (endAlongM != null) along = endAlongM.toDouble()
        val endMs = atMs?.coerceIn(rerouteMs, lastMs) ?: lastMs
        val elapsed = (activeAt(endMs) / 1000).toInt()
        val distance = (carriedM + along).roundToInt()
        val avg = if (elapsed > 0) (distance / (elapsed / 60.0)).roundToInt() else 0
        if (mode == BriskMode.INTERVAL) {
            return BriskResult(mode, arrived, elapsed, distance, avg, sets = schedule.at(elapsed).completedSets, fastSec = schedule.fastSecUpTo(elapsed))
        }
        val lead = if (arrived) leadSec(endMs) else null
        return BriskResult(
            mode, arrived, elapsed, distance, avg, targetSec = targetSec,
            achieved = lead?.let { it >= 0.0 },
            missSec = lead?.takeIf { it < 0.0 }?.let { ceil(-it).toInt() } ?: 0,
        )
    }

    companion object {
        /** No fix for this long (after the first one) pauses the timer until the next fix. */
        const val NO_FIX_PAUSE_MS = 3 * 60_000L
    }
}

/** Disjoint clock spans added in increasing order (touching ones merge); [upTo] is their total length before `t`. */
private class TimeSpans {
    private val starts = ArrayList<Long>()
    private val ends = ArrayList<Long>()

    fun add(from: Long, to: Long) {
        if (to <= from) return
        if (ends.isNotEmpty() && ends.last() == from) ends[ends.size - 1] = to else {
            starts += from
            ends += to
        }
    }

    fun upTo(t: Long): Long {
        var sum = 0L
        for (i in starts.indices) {
            if (starts[i] >= t) break
            sum += min(t, ends[i]) - starts[i]
        }
        return sum
    }
}

/** 「8:12」 / 「1:02:03」. */
object BriskFormat {
    fun clock(seconds: Int): String {
        val s = max(0, seconds)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        val mm = m.toString().padStart(2, '0')
        val ss = sec.toString().padStart(2, '0')
        return if (h > 0) "$h:$mm:$ss" else "$m:$ss"
    }
}

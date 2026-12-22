package io.github.nianztianp.yurusaka.core.route.walk

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What one coach line says. The words live in `strings.xml` (`brisk_coach_*`); [CoachAdvice.a] / [b] are the numbers of the template. */
enum class CoachKind {
    /** No record yet. */
    FIRST_WALK,

    /** 週の目標を達成. a = minutes this week. */
    GOAL_REACHED,

    /** a = minutes still missing, b = days left this week including today, c = minutes per day to make it. */
    GOAL_REMAINING,

    /** Many walking days in a row. a = days. */
    REST_DAY,

    /** Days since the last walk (2 or more). a = days. */
    BREAK,

    /** タイム挑戦 pace is up. a = percent. */
    TIME_TREND_UP,

    /** タイム挑戦 pace is flat: try インターバル. */
    TIME_TREND_FLAT,

    /** Last week's minutes are far below the goal: do not jump. a = last week's minutes, b = this week's soft ceiling. */
    INCREASE_CAP,

    /** More インターバル sets than last week. a = sets this week, b = sets last week. */
    SETS_UP,
}

/** One templated advice item. Numbers only, never text: a later LLM coach can take the same list as its facts. */
data class CoachAdvice(val kind: CoachKind, val a: Int = 0, val b: Int = 0, val c: Int = 0)

/**
 * Rule-based 快走 coach (issue #9, `docs/BRISK_WALK.md` "Coach"): deterministic advice from the saved records alone (same records and
 * same `nowMs` give the same list). Pure; the zone is a parameter (the screen passes the device's zone, like the weekly goal card).
 * The advice is exercise guidance, not medical advice; the screen adds the fixed 「痛みや胸の症状…」 line.
 *
 * Plug-in point for a walker profile (issue #8): the thresholds below would be derived from it (age, target minutes); nothing here depends on it.
 */
object BriskCoach {
    /** At most this many items, in the priority order of [advise]. */
    const val MAX_ITEMS = 3

    /** This many walking days in a row (ending today or yesterday) -> suggest a rest day. */
    const val REST_AFTER_DAYS = 4

    /** This many days since the last walk -> 「N日ぶり」 note. */
    const val BREAK_DAYS = 2

    /** タイム挑戦 trend: the latest [TREND_WINDOW] arrivals against the [TREND_WINDOW] before them. Needs 1 earlier one at least. */
    const val TREND_WINDOW = 3

    /** Pace change (percent of the earlier average) from which a trend counts as up; within +-this it is flat. */
    const val TREND_PERCENT = 3

    /** Suggested weekly increase is at most this much over last week (10 %). */
    const val MAX_INCREASE = 1.10

    /** The increase cap only applies from this many minutes last week (below that, a 10 % step is meaningless). */
    const val CAP_MIN_BASE = 10

    fun advise(records: List<BriskRecord>, nowMs: Long, zone: ZoneId): List<CoachAdvice> {
        if (records.isEmpty()) return listOf(CoachAdvice(CoachKind.FIRST_WALK))
        val goal = BriskWeeklyGoal.GOAL_MIN
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val (thisWeek, lastWeek) = BriskWeeklyGoal.weeks(records, nowMs, zone, pastWeeks = 1)
        val out = mutableListOf<CoachAdvice>()

        val days = records.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.toSortedSet()
        val streak = streakDays(days, today)
        if (streak >= REST_AFTER_DAYS) out += CoachAdvice(CoachKind.REST_DAY, streak)

        if (thisWeek.reached(goal)) {
            out += CoachAdvice(CoachKind.GOAL_REACHED, thisWeek.fastMinutes)
        } else {
            val left = (goal - thisWeek.fastMinutes).coerceAtLeast(1)
            val daysLeft = 8 - today.dayOfWeek.value // Monday 7 ... Sunday 1
            out += CoachAdvice(CoachKind.GOAL_REMAINING, left, daysLeft, ceil(left / daysLeft.toDouble()).toInt())
        }

        val sinceLast = days.lastOrNull { !it.isAfter(today) }?.let { ChronoUnit.DAYS.between(it, today).toInt() }
        if (sinceLast != null && sinceLast >= BREAK_DAYS) out += CoachAdvice(CoachKind.BREAK, sinceLast)

        timeTrend(records)?.let { out += it }

        val cap = ceil(lastWeek.fastMinutes * MAX_INCREASE).toInt()
        if (lastWeek.fastMinutes >= CAP_MIN_BASE && cap < goal && thisWeek.fastMinutes < cap) {
            out += CoachAdvice(CoachKind.INCREASE_CAP, lastWeek.fastMinutes, cap)
        }

        val sets = setsOf(records, thisWeek.weekStart, zone)
        val lastSets = setsOf(records, lastWeek.weekStart, zone)
        if (lastSets > 0 && sets > lastSets) out += CoachAdvice(CoachKind.SETS_UP, sets, lastSets)

        return out.take(MAX_ITEMS)
    }

    /** Walking days in a row, counted back from today (or from yesterday when nothing was walked today yet). */
    internal fun streakDays(days: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in days) today else today.minusDays(1)
        var n = 0
        while (day in days) { n++; day = day.minusDays(1) }
        return n
    }

    private fun setsOf(records: List<BriskRecord>, weekStart: LocalDate, zone: ZoneId): Int = records
        .filter { BriskWeeklyGoal.weekStart(Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()) == weekStart }
        .sumOf { it.fastSets }

    /** タイム挑戦 that arrived (not 終了 early), by start time; average pace of the latest window against the one before. */
    private fun timeTrend(records: List<BriskRecord>): CoachAdvice? {
        val ta = records.filter { it.mode == BriskMode.TIME_ATTACK && !it.endedEarly && it.avgMPerMin > 0 }.sortedBy { it.startedAt }
        if (ta.size < 2) return null
        val recent = ta.takeLast(TREND_WINDOW.coerceAtMost(ta.size - 1))
        val before = ta.dropLast(recent.size).takeLast(TREND_WINDOW)
        val now = recent.map { it.avgMPerMin }.average()
        val then = before.map { it.avgMPerMin }.average()
        val percent = ((now - then) / then * 100).roundToInt()
        return when {
            percent >= TREND_PERCENT -> CoachAdvice(CoachKind.TIME_TREND_UP, percent)
            percent > -TREND_PERCENT -> CoachAdvice(CoachKind.TIME_TREND_FLAT)
            else -> null // slower: no comment (can be a hilly route or a tired day)
        }
    }
}

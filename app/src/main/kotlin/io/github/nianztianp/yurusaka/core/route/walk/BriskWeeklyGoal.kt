package io.github.nianztianp.yurusaka.core.route.walk

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** 速歩 time of one ISO week (Monday 00:00 to the next Monday, in the zone given to [BriskWeeklyGoal.weeks]). */
data class BriskWeek(val weekStart: LocalDate, val fastSec: Int) {
    /** Whole minutes (rounded down), as shown on the card. */
    val fastMinutes: Int get() = fastSec / 60

    fun reached(goalMin: Int = BriskWeeklyGoal.GOAL_MIN): Boolean = fastMinutes >= goalMin

    /** Bar fill, 0..1. */
    fun progress(goalMin: Int = BriskWeeklyGoal.GOAL_MIN): Float =
        if (goalMin <= 0) 1f else (fastSec / (goalMin * 60f)).coerceIn(0f, 1f)
}

/**
 * The weekly 速歩 goal of 「快走の記録」 (`docs/BRISK_WALK.md` "Weekly goal"): 能勢式 asks for 速歩 of 60 min or more per week.
 * Pure; the zone is a parameter (the screen passes the device's zone).
 */
object BriskWeeklyGoal {
    /** Minutes of 速歩 per week. A constant for now (a setting later). */
    const val GOAL_MIN = 60

    /** Earlier weeks shown under this week. */
    const val PAST_WEEKS = 3

    /**
     * 速歩 seconds of one record. インターバル: the stored fast seconds (the running fast phase of a walk ended early counts up to the
     * end), never more than the walk. タイム挑戦 has no fast / slow phases and the whole walk is paced above the usual speed, so all of
     * its time counts (slope stretches included: their time is not stored).
     */
    fun fastSecOf(record: BriskRecord): Int {
        val duration = record.durationSec.coerceAtLeast(0)
        return when (record.mode) {
            BriskMode.INTERVAL -> record.fastSec.coerceIn(0, duration)
            BriskMode.TIME_ATTACK -> duration
        }
    }

    /** The Monday of [date]'s ISO week. */
    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * This week first, then [pastWeeks] earlier weeks, newest first; weeks without records have 0. A record counts in the week of
     * its start time in [zone].
     */
    fun weeks(records: List<BriskRecord>, nowMs: Long, zone: ZoneId, pastWeeks: Int = PAST_WEEKS): List<BriskWeek> {
        val current = weekStart(Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate())
        val totals = records.groupBy { weekStart(Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()) }
            .mapValues { (_, list) -> list.sumOf(::fastSecOf) }
        return (0..pastWeeks.coerceAtLeast(0)).map { back ->
            val start = current.minusWeeks(back.toLong())
            BriskWeek(start, totals[start] ?: 0)
        }
    }

    /** This week only. */
    fun thisWeek(records: List<BriskRecord>, nowMs: Long, zone: ZoneId): BriskWeek = weeks(records, nowMs, zone, pastWeeks = 0).first()
}

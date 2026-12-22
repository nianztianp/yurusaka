package io.github.nianztianp.yurusaka.core.route.walk

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriskCoachTest {
    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")
    private fun ms(m: Int, d: Int, h: Int = 12, min: Int = 0) = ZonedDateTime.of(2026, m, d, h, min, 0, 0, tokyo).toInstant().toEpochMilli()

    // Thursday 2026-12-03; this week starts Monday 11-30.
    private val now = ms(12, 3, 18)

    private fun interval(at: Long, fastMin: Int, sets: Int = 0) =
        BriskRecord(startedAt = at, mode = BriskMode.INTERVAL, durationSec = fastMin * 120, distanceM = 2000, avgMPerMin = 80, fastSec = fastMin * 60, fastSets = sets)

    private fun ta(at: Long, pace: Int, early: Boolean = false) =
        BriskRecord(startedAt = at, mode = BriskMode.TIME_ATTACK, durationSec = 600, distanceM = pace * 10, avgMPerMin = pace, targetSec = 600, endedEarly = early)

    private fun advise(vararg r: BriskRecord, at: Long = now) = BriskCoach.advise(r.toList(), at, tokyo)
    private fun kinds(list: List<CoachAdvice>) = list.map { it.kind }

    @Test fun emptyHistoryGivesOnlyTheFirstWalkMessage() {
        assertEquals(listOf(CoachAdvice(CoachKind.FIRST_WALK)), advise())
    }

    @Test fun oneRecordGivesGoalRemainingPerDay() {
        val list = advise(interval(ms(12, 3, 8), fastMin = 38))
        // 60 - 38 = 22 min, Thursday: 4 days left, ceil(22/4) = 6 a day
        assertEquals(CoachAdvice(CoachKind.GOAL_REMAINING, 22, 4, 6), list.first())
    }

    @Test fun goalReachedReplacesRemaining() {
        val list = advise(interval(ms(12, 1), 35), interval(ms(12, 2), 25))
        assertEquals(CoachAdvice(CoachKind.GOAL_REACHED, 60), list.first())
        assertFalse(CoachKind.GOAL_REMAINING in kinds(list))
    }

    @Test fun lastDayOfTheWeekHasOneDayLeft() {
        val sunday = ms(12, 6, 20)
        assertEquals(1, advise(interval(ms(12, 6, 8), 10), at = sunday).first { it.kind == CoachKind.GOAL_REMAINING }.b)
        assertEquals(7, advise(interval(ms(11, 30, 8), 10), at = ms(11, 30, 20)).first { it.kind == CoachKind.GOAL_REMAINING }.b)
    }

    @Test fun weekBoundaryIsMondayMidnight() {
        // Sunday 23:59 belongs to last week, Monday 00:00 to this one
        val atBoundary = advise(interval(ms(11, 29, 23, 59), 50), interval(ms(11, 30, 0, 0), 10))
        assertEquals(50, atBoundary.first { it.kind == CoachKind.GOAL_REMAINING }.a)
        // last week's 50 min is not counted this week; this week only 10
        val remaining = advise(interval(ms(11, 29, 23, 59), 50), interval(ms(11, 30, 0, 0), 10)).first { it.kind == CoachKind.GOAL_REMAINING }
        assertEquals(50, remaining.a)
    }

    @Test fun breakNoteFromTwoDaysWithoutWalking() {
        assertFalse(CoachKind.BREAK in kinds(advise(interval(ms(12, 2), 5)))) // yesterday
        val list = advise(interval(ms(11, 29), 5)) // 4 days ago
        assertEquals(CoachAdvice(CoachKind.BREAK, 4), list.first { it.kind == CoachKind.BREAK })
    }

    @Test fun restDayAfterFourDaysInARowComesFirst() {
        val days = listOf(ms(12, 3, 8), ms(12, 2, 8), ms(12, 1, 8), ms(11, 30, 8)).map { interval(it, 5) }.toTypedArray()
        val list = advise(*days)
        assertEquals(CoachAdvice(CoachKind.REST_DAY, 4), list.first())
        // three days in a row: no rest note; the streak may also end yesterday
        assertFalse(CoachKind.REST_DAY in kinds(advise(*days.take(3).toTypedArray())))
        assertEquals(4, BriskCoach.streakDays(setOf(java.time.LocalDate.of(2026, 12, 2), java.time.LocalDate.of(2026, 12, 1),
            java.time.LocalDate.of(2026, 11, 30), java.time.LocalDate.of(2026, 11, 29)), java.time.LocalDate.of(2026, 12, 3)))
    }

    @Test fun timeTrendUpFlatAndSlower() {
        val earlier = listOf(ta(ms(11, 10), 100), ta(ms(11, 12), 100), ta(ms(11, 14), 100))
        fun with(vararg later: Int) = BriskCoach.advise(earlier + later.mapIndexed { i, p -> ta(ms(11, 20 + i), p) }, now, tokyo)
        // +10 % over the earlier three
        assertEquals(CoachAdvice(CoachKind.TIME_TREND_UP, 10), with(110, 110, 110).first { it.kind == CoachKind.TIME_TREND_UP })
        assertTrue(CoachKind.TIME_TREND_FLAT in kinds(with(101, 102, 100)))
        val slower = with(90, 90, 90)
        assertFalse(CoachKind.TIME_TREND_UP in kinds(slower) || CoachKind.TIME_TREND_FLAT in kinds(slower))
    }

    @Test fun timeTrendNeedsTwoArrivalsAndIgnoresEarlyEnds() {
        assertFalse(kinds(advise(ta(ms(12, 3), 100))).any { it == CoachKind.TIME_TREND_FLAT || it == CoachKind.TIME_TREND_UP })
        val list = advise(ta(ms(12, 1), 100), ta(ms(12, 2), 100), ta(ms(12, 3), 50, early = true))
        assertTrue(CoachKind.TIME_TREND_FLAT in kinds(list))
    }

    @Test fun increaseCapWhenLastWeekWasFarBelowTheGoal() {
        // last week 30 min, this week 5: ceil(33) = 33 cap
        val list = advise(interval(ms(11, 25), 30), interval(ms(12, 3, 8), 5))
        assertEquals(CoachAdvice(CoachKind.INCREASE_CAP, 30, 33), list.first { it.kind == CoachKind.INCREASE_CAP })
        // below the base, or already past the cap: none
        assertFalse(CoachKind.INCREASE_CAP in kinds(advise(interval(ms(11, 25), 8), interval(ms(12, 3, 8), 1))))
        assertFalse(CoachKind.INCREASE_CAP in kinds(advise(interval(ms(11, 25), 30), interval(ms(12, 3, 8), 34))))
        // last week 55 min: the cap (61) is above the goal, so the goal itself is the advice
        assertFalse(CoachKind.INCREASE_CAP in kinds(advise(interval(ms(11, 25), 55), interval(ms(12, 3, 8), 1))))
    }

    @Test fun setsUpOnlyWhenMoreThanLastWeek() {
        val list = advise(interval(ms(11, 25), 10, sets = 3), interval(ms(12, 3, 8), 10, sets = 5))
        assertEquals(CoachAdvice(CoachKind.SETS_UP, 5, 3), list.first { it.kind == CoachKind.SETS_UP })
        assertFalse(CoachKind.SETS_UP in kinds(advise(interval(ms(11, 25), 10, sets = 3), interval(ms(12, 3, 8), 10, sets = 3))))
        assertFalse(CoachKind.SETS_UP in kinds(advise(interval(ms(12, 3, 8), 10, sets = 5)))) // no last week
    }

    @Test fun neverMoreThanThreeAndSameInputSameOutput() {
        val r = listOf(
            interval(ms(11, 25), 30, sets = 2), interval(ms(11, 30), 5, sets = 4), interval(ms(12, 1), 5, sets = 4),
            interval(ms(12, 2), 5, sets = 4), interval(ms(12, 3, 8), 5, sets = 4),
            ta(ms(11, 1), 100), ta(ms(11, 2), 100), ta(ms(11, 3), 100), ta(ms(11, 4), 110),
        )
        val a = BriskCoach.advise(r, now, tokyo)
        assertEquals(BriskCoach.MAX_ITEMS, a.size)
        assertEquals(a, BriskCoach.advise(r.reversed(), now, tokyo))
        assertEquals(CoachKind.REST_DAY, a.first().kind)
    }
}

package io.github.nianztianp.yurusaka.core.route.walk

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriskWeeklyGoalTest {
    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")

    private fun ms(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0, zone: ZoneId = tokyo) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    private fun interval(at: Long, fastSec: Int, sec: Int = 1800, early: Boolean = false) =
        BriskRecord(startedAt = at, mode = BriskMode.INTERVAL, durationSec = sec, distanceM = 2000, avgMPerMin = 80, fastSec = fastSec, endedEarly = early)

    private fun timeAttack(at: Long, sec: Int, early: Boolean = false, achieved: Boolean = !early) =
        BriskRecord(startedAt = at, mode = BriskMode.TIME_ATTACK, durationSec = sec, distanceM = 800, avgMPerMin = 90, targetSec = 600, endedEarly = early, achieved = achieved)

    // 2026-12-03 is a Thursday; its ISO week starts Monday 2026-11-30.
    private val now = ms(2026, 12, 3, 18)

    @Test fun emptyHistoryGivesZeroWeeks() {
        val weeks = BriskWeeklyGoal.weeks(emptyList(), now, tokyo)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 9)),
            weeks.map { it.weekStart },
        )
        assertTrue(weeks.all { it.fastSec == 0 && it.fastMinutes == 0 && !it.reached() })
        assertEquals(0f, weeks.first().progress(), 0f)
    }

    @Test fun weekRunsMondayToSundayInTheGivenZone() {
        val records = listOf(
            interval(ms(2026, 11, 29, 23, 59), fastSec = 900), // Sunday: last week
            interval(ms(2026, 11, 30, 0, 0), fastSec = 600), // Monday 00:00: this week
            interval(ms(2026, 12, 6, 23, 59), fastSec = 300), // Sunday: this week
            interval(ms(2026, 12, 7, 0, 0), fastSec = 1200), // next Monday: not shown
        )
        val weeks = BriskWeeklyGoal.weeks(records, now, tokyo)
        assertEquals(900, weeks[0].fastSec)
        assertEquals(900, weeks[1].fastSec)
        assertEquals(0, weeks[2].fastSec)
    }

    @Test fun zoneDecidesTheWeek() {
        // Sunday 2026-11-29 20:00 UTC = Monday 2026-11-30 05:00 in Tokyo.
        val r = interval(ms(2026, 11, 29, 20, 0, ZoneOffset.UTC), fastSec = 600)
        assertEquals(600, BriskWeeklyGoal.thisWeek(listOf(r), now, tokyo).fastSec)
        assertEquals(0, BriskWeeklyGoal.thisWeek(listOf(r), now, ZoneOffset.UTC).fastSec)
        assertEquals(600, BriskWeeklyGoal.weeks(listOf(r), now, ZoneOffset.UTC)[1].fastSec)
    }

    @Test fun intervalCountsOnlyFastSecondsAlsoWhenEndedEarly() {
        // Ended after 7:30 with 3 + 3 min phases: 3 min of the first fast phase plus 1:30 of the second.
        val early = interval(ms(2026, 12, 1), fastSec = 270, sec = 450, early = true)
        assertEquals(270, BriskWeeklyGoal.fastSecOf(early))
        // A broken row never counts more than the walk itself.
        assertEquals(100, BriskWeeklyGoal.fastSecOf(interval(ms(2026, 12, 1), fastSec = 500, sec = 100)))
        assertEquals(0, BriskWeeklyGoal.fastSecOf(interval(ms(2026, 12, 1), fastSec = -5, sec = 100)))
    }

    @Test fun timeChallengeCountsTheWholeWalkWhateverTheOutcome() {
        assertEquals(408, BriskWeeklyGoal.fastSecOf(timeAttack(ms(2026, 12, 1), sec = 408)))
        assertEquals(200, BriskWeeklyGoal.fastSecOf(timeAttack(ms(2026, 12, 1), sec = 200, early = true)))
        assertEquals(700, BriskWeeklyGoal.fastSecOf(timeAttack(ms(2026, 12, 1), sec = 700, achieved = false)))
    }

    @Test fun minutesRoundDownAndGoalIsSixty() {
        val records = listOf(
            interval(ms(2026, 12, 1), fastSec = 1800),
            timeAttack(ms(2026, 12, 2), sec = 539), // 8:59
        )
        val week = BriskWeeklyGoal.thisWeek(records, now, tokyo)
        assertEquals(2339, week.fastSec)
        assertEquals(38, week.fastMinutes)
        assertFalse(week.reached())
        assertEquals(2339 / 3600f, week.progress(), 1e-6f)
        assertEquals(60, BriskWeeklyGoal.GOAL_MIN)
    }

    @Test fun reachingTheGoalFillsTheBar() {
        val week = BriskWeek(LocalDate.of(2026, 11, 30), 3600)
        assertTrue(week.reached())
        assertEquals(1f, week.progress(), 0f)
        assertEquals(1f, BriskWeek(LocalDate.of(2026, 11, 30), 9000).progress(), 0f)
        assertFalse(BriskWeek(LocalDate.of(2026, 11, 30), 3599).reached())
    }
}

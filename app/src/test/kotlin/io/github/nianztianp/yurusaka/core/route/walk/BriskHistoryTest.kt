package io.github.nianztianp.yurusaka.core.route.walk

import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriskHistoryTest {
    private fun ms(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, BriskHistory.JST).toInstant().toEpochMilli()

    private fun rec(
        at: Long, id: Long = 0, mode: BriskMode = BriskMode.INTERVAL, sec: Int = 600, m: Int = 800, sets: Int = 0,
        from: String? = "自宅", to: String? = "店", early: Boolean = false, achieved: Boolean = false,
    ) = BriskRecord(id = id, startedAt = at, mode = mode, durationSec = sec, distanceM = m, avgMPerMin = 80, fastSets = sets, fromName = from, toName = to, endedEarly = early, achieved = achieved)

    // 2026-11-21 is a Saturday.
    private val now = ms(2026, 11, 21, 16, 30)

    @Test fun skipsSessionsUnderAMinute() {
        assertFalse(BriskHistory.shouldSave(59))
        assertTrue(BriskHistory.shouldSave(60))
    }

    @Test fun weekIsMondayToSundayInJst() {
        assertEquals(ms(2026, 11, 16, 0), BriskHistory.weekStartMs(now))
        assertEquals(ms(2026, 11, 23, 0), BriskHistory.weekEndMs(now))
        val records = listOf(
            rec(ms(2026, 11, 15, 23, 59)), // Sunday of last week
            rec(ms(2026, 11, 16, 0, 0), sec = 100, m = 200, sets = 2), // Monday 00:00 JST
            rec(ms(2026, 11, 22, 23, 59), sec = 300, m = 400, sets = 1), // Sunday
            rec(ms(2026, 11, 23, 0, 0)), // next Monday
        )
        assertEquals(BriskSummary(2, 400, 600, 3), BriskHistory.thisWeek(records, now))
    }

    @Test fun weekBoundaryUsesJstNotUtc() {
        // 2026-11-22 16:00 UTC is Monday 2026-11-23 01:00 JST: next week.
        val utcSundayEvening = ZonedDateTime.of(2026, 11, 22, 16, 0, 0, 0, java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(0, BriskHistory.thisWeek(listOf(rec(utcSundayEvening)), now).count)
    }

    @Test fun monthRunsFromTheFirstToTheNextFirst() {
        val records = listOf(rec(ms(2026, 10, 31, 23, 59)), rec(ms(2026, 11, 1, 0, 0)), rec(ms(2026, 11, 30, 23, 59)), rec(ms(2026, 12, 1, 0, 0)))
        assertEquals(2, BriskHistory.thisMonth(records, now).count)
        assertEquals(BriskSummary.EMPTY, BriskHistory.thisMonth(emptyList(), now))
    }

    @Test fun groupsNewestFirstByJstDate() {
        val a = rec(ms(2026, 11, 20, 9), id = 1)
        val b = rec(ms(2026, 11, 21, 8), id = 2)
        val c = rec(ms(2026, 11, 21, 16), id = 3)
        val groups = BriskHistory.groupByDate(listOf(a, b, c))
        assertEquals(listOf(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 20)), groups.map { it.date })
        assertEquals(listOf(3L, 2L), groups[0].records.map { it.id })
    }

    @Test fun bestPerPairIsTheFastestCompletedTimeAttack() {
        val ta = BriskMode.TIME_ATTACK
        val records = listOf(
            rec(1, id = 1, mode = ta, sec = 420),
            rec(2, id = 2, mode = ta, sec = 408),
            rec(3, id = 3, mode = ta, sec = 300, early = true), // 終了 early: not comparable
            rec(4, id = 4, mode = ta, sec = 400, to = "駅"), // other pair
            rec(5, id = 5, mode = ta, sec = 200, from = null), // no pair
            rec(6, id = 6, mode = BriskMode.INTERVAL, sec = 100), // not a time attack
        )
        assertEquals(setOf(2L, 4L), BriskHistory.bestIds(records))
    }

    @Test fun newBestNeedsAnEarlierRecordOfTheSamePairThatIsSlower() {
        val ta = BriskMode.TIME_ATTACK
        val prev = listOf(rec(1, mode = ta, sec = 420), rec(2, mode = ta, sec = 410, to = "駅"))
        assertTrue(BriskHistory.beatsPreviousBest(prev, rec(3, mode = ta, sec = 400)))
        assertFalse(BriskHistory.beatsPreviousBest(prev, rec(3, mode = ta, sec = 420)))
        assertFalse(BriskHistory.beatsPreviousBest(emptyList(), rec(3, mode = ta, sec = 400)))
        assertFalse(BriskHistory.beatsPreviousBest(prev, rec(3, mode = ta, sec = 100, early = true)))
        assertFalse(BriskHistory.beatsPreviousBest(prev, rec(3, mode = BriskMode.INTERVAL, sec = 100)))
    }

    @Test fun pairKeyNeedsBothNames() {
        assertNull(BriskHistory.pairKey("自宅", null))
        assertNull(BriskHistory.pairKey(" ", "店"))
        assertEquals(BriskHistory.pairKey("自宅", "店"), BriskHistory.pairKey(" 自宅 ", "店"))
    }

    @Test fun labels() {
        assertEquals("11/21(土)", BriskHistory.dateLabel(LocalDate.of(2026, 11, 21)))
        assertEquals("11/20(金)", BriskHistory.dateLabel(LocalDate.of(2026, 11, 20)))
        assertEquals("16:30", BriskHistory.timeLabel(now))
        assertEquals("1.9 km", BriskHistory.distanceLabel(1900))
        assertEquals("850 m", BriskHistory.distanceLabel(850))
        assertEquals("2時間05分", BriskHistory.totalTimeLabel(7500))
        assertEquals("45分", BriskHistory.totalTimeLabel(2700))
    }

    @Test fun resultBecomesARecord() {
        val r = BriskResult(BriskMode.TIME_ATTACK, arrived = true, elapsedSec = 408, distanceM = 560, avgMPerMin = 82, targetSec = 420, achieved = true)
        val rec = r.toRecord(5, "自宅", "店")
        assertEquals(BriskMode.TIME_ATTACK, rec.mode)
        assertEquals(420, rec.targetSec)
        assertTrue(rec.achieved)
        assertFalse(rec.endedEarly)
        assertEquals(0, rec.fastSets)
        val i = BriskResult(BriskMode.INTERVAL, arrived = false, elapsedSec = 600, distanceM = 800, avgMPerMin = 80, sets = 2, fastSec = 360).toRecord(5, null, null)
        assertEquals(2, i.fastSets); assertEquals(360, i.fastSec); assertTrue(i.endedEarly)
    }
}

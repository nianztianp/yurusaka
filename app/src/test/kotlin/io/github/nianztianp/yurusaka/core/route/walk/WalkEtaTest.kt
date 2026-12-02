package io.github.nianztianp.yurusaka.core.route.walk

import org.junit.Assert.assertEquals
import org.junit.Test

class WalkEtaTest {
    @Test fun usesTheRoutesOwnPace() {
        // 1000 m in 10 min = 0.6 s/m: 604 m left is 362 s
        assertEquals(362, WalkEta.remainingSeconds(604, 1000, 10))
    }

    @Test fun fallsBackTo80mPerMinute() {
        assertEquals(60, WalkEta.remainingSeconds(80, 0, 0))
    }

    @Test fun roundsUpAndShowsUnderOneMinute() {
        assertEquals(0, WalkEta.minutesShown(59))
        assertEquals(1, WalkEta.minutesShown(60))
        assertEquals(7, WalkEta.minutesShown(362))
    }

    @Test fun arrivalClockIsJst() {
        // 2026-10-22 07:30:00 JST = 2026-10-21 22:30:00 UTC
        val now = java.time.Instant.parse("2026-10-21T22:30:00Z").toEpochMilli()
        assertEquals("7:39", WalkEta.arrivalClock(now, 9 * 60))
    }

    @Test fun exactSecondsBeatRoundedUpMinutes() {
        // 1000 m in 601 s (10 min rounded up is 600 s... here 11 min): 500 m left is 300.5 s, not 330 s
        assertEquals(300, WalkEta.remainingSeconds(500, 1000, 11, 601))
        assertEquals(330, WalkEta.remainingSeconds(500, 1000, 11, null))
    }
}

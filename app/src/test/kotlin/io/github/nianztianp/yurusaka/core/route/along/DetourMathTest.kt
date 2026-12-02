package io.github.nianztianp.yurusaka.core.route.along

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetourMathTest {
    @Test
    fun detourIsLegsMinusDirectWalk() {
        assertEquals(60L, DetourMath.detourSec(listOf(300L, 240L), 480L))
        assertEquals(1, DetourMath.minutes(60))
    }

    @Test
    fun aPlaceOnThePathNeverGivesANegativeDetour() {
        assertEquals(0L, DetourMath.detourSec(listOf(250L, 220L), 480L))
    }

    @Test
    fun minutesRoundUp() {
        assertEquals(0, DetourMath.minutes(0))
        assertEquals(1, DetourMath.minutes(1))
        assertEquals(2, DetourMath.minutes(120))
        assertEquals(3, DetourMath.minutes(121))
    }

    @Test
    fun levelBoundaries() {
        assertEquals(DetourLevel.NONE, DetourMath.levelOf(120))
        assertEquals(DetourLevel.SLIGHT, DetourMath.levelOf(121)) // Q3: 2:01 counts as 少し
        assertEquals(DetourLevel.SLIGHT, DetourMath.levelOf(300))
        assertEquals(DetourLevel.FULL, DetourMath.levelOf(301))
        assertEquals(DetourLevel.FULL, DetourMath.levelOf(720))
        assertNull(DetourMath.levelOf(721))
    }

    @Test
    fun levelsWidenInOrderAndStopAtTheWidest() {
        assertEquals(DetourLevel.SLIGHT, DetourLevel.NONE.next())
        assertEquals(DetourLevel.FULL, DetourLevel.SLIGHT.next())
        assertNull(DetourLevel.FULL.next())
        assertEquals(listOf(2, 5, 12), DetourLevel.entries.map { it.limitMin })
    }

    @Test
    fun estimateIsARoundTripAtEightyMetresPerMinute() {
        // 80 m out and back is exactly 2 minutes: 寄り道なし. 81 m is 2.025 minutes: 3 minutes, 少し.
        assertEquals(DetourLevel.NONE, DetourMath.levelOf(DetourEstimate.roundTripSec(80.0)))
        assertEquals(DetourLevel.SLIGHT, DetourMath.levelOf(DetourEstimate.roundTripSec(81.0)))
        assertEquals(DetourLevel.FULL, DetourMath.levelOf(DetourEstimate.roundTripSec(480.0)))
        assertNull(DetourMath.levelOf(DetourEstimate.roundTripSec(481.0)))
        assertTrue(DetourEstimate.withinReach(600.0))
        assertTrue(!DetourEstimate.withinReach(601.0))
    }
}

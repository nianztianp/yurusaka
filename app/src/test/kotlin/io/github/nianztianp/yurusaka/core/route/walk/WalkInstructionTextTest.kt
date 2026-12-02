package io.github.nianztianp.yurusaka.core.route.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalkInstructionTextTest {
    @Test fun dropsSignageAndSplitsDestinationNote() {
        val r = WalkInstructionText.shorten("浜松町（交差点） を左折して 東海道/国道1号 に入る (小田原/戸塚/東名高速道路 の表示) 目的地は前方左側です")
        assertEquals("浜松町を左折して 東海道/国道1号に入る", r.main)
        assertEquals("目的地は前方左側です", r.note)
    }

    @Test fun plainInstructionIsUnchanged() {
        val r = WalkInstructionText.shorten("右折します")
        assertEquals("右折します", r.main)
        assertNull(r.note)
    }

    @Test fun keepsOtherParentheses() {
        assertEquals("北口（東）へ進む", WalkInstructionText.shorten("北口（東）へ進む").main)
    }

    @Test fun destinationOnlyStaysMain() {
        val r = WalkInstructionText.shorten("目的地は右側です")
        assertEquals("目的地は右側です", r.main)
        assertNull(r.note)
    }

    @Test fun maneuvers() {
        assertEquals(ManeuverKind.LEFT, WalkInstructionText.maneuverKind("TURN_LEFT"))
        assertEquals(ManeuverKind.U_TURN_RIGHT, WalkInstructionText.maneuverKind("UTURN_RIGHT"))
        assertNull(WalkInstructionText.maneuverKind("MANEUVER_UNSPECIFIED"))
        assertNull(WalkInstructionText.maneuverKind(null))
    }
}

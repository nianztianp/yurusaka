package io.github.nianztianp.yurusaka.core.route.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadingUpTest {
    @Test fun outsideFollowATapJustCentres() {
        val o = HeadingUpState().tap(followFix = false, rawBearing = 90f, cameraBearing = 0f)
        assertEquals(HeadingTapAction.CENTER, o.action)
        assertFalse(o.state.active)
    }

    @Test fun inFollowATapEntersWithTheMarkerBearingThenExitsToNorthUp() {
        val enter = HeadingUpState().tap(true, 123f, 0f)
        assertEquals(HeadingTapAction.ENTER, enter.action)
        assertTrue(enter.state.active)
        assertEquals(123f, enter.state.bearing, 0.001f)
        val exit = enter.state.tap(true, 200f, 123f)
        assertEquals(HeadingTapAction.EXIT_NORTH_UP, exit.action)
        assertFalse(exit.state.active)
    }

    @Test fun withoutAHeadingYetTheCameraBearingIsKept() {
        assertEquals(40f, HeadingUpState().tap(true, null, 40f).state.bearing, 0.001f)
    }

    @Test fun smallJitterIsIgnoredAndBigTurnsFollow() {
        val s = HeadingUpState(true, 100f)
        assertEquals(100f, s.withHeading(105f).bearing, 0.001f)
        assertEquals(100f, s.withHeading(91f).bearing, 0.001f)
        assertEquals(115f, s.withHeading(115f).bearing, 0.001f)
        assertEquals(100f, s.withHeading(null).bearing, 0.001f)
    }

    @Test fun wrapAroundNorthIsHandled() {
        assertEquals(10f, HeadingUp.difference(355f, 5f), 0.001f)
        assertEquals(358f, HeadingUp.filter(358f, 2f), 0.001f) // 4 degrees apart across north: ignored
        assertEquals(350f, HeadingUp.filter(5f, 350f), 0.001f) // 15 degrees: follows
        assertEquals(350f, HeadingUp.normalize(-10f), 0.001f)
    }

    @Test fun inactiveStateIgnoresHeadingsAndUserMoveLeavesWithoutAction() {
        assertEquals(HeadingUpState(), HeadingUpState().withHeading(90f))
        assertEquals(HeadingUpState(), HeadingUpState(true, 90f).onUserMove())
    }
}

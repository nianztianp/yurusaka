package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.WalkStep
import io.github.nianztianp.yurusaka.core.model.WalkStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 経由 stops in follow mode: reaching one is not arriving and not leaving the route; it drops out of the rest. */
class FollowStopsTest {
    private fun at(m: Double, eastM: Double = 0.0) = LatLng(35.0 + m / 111_195.0, 139.7 + eastM / 91_100.0)

    /** 400 m north, with a stop 200 m along that sits 10 m east of the line (a shop front). */
    private val north = listOf(at(0.0), at(400.0))
    private val shop = WalkStop("まいばす", at(200.0, 10.0), 200)

    @Test fun theNextStopAndItsDistanceAreReported() {
        val s = FollowProgress(north, emptyList(), listOf(shop)).update(at(50.0))!!
        assertEquals(listOf(shop), s.pendingStops)
        assertEquals(shop, s.nextStop)
        assertEquals(150, s.distanceToStopM())
        assertNull(s.reachedStop)
    }

    @Test fun reachingAStopReportsItOnceAndDropsItFromTheRest() {
        val f = FollowProgress(north, emptyList(), listOf(shop))
        assertNull(f.update(at(150.0))!!.reachedStop) // 50 m before: not yet
        val reached = f.update(at(180.0))!! // 20 m + 10 m east: within 30 m
        assertEquals(shop, reached.reachedStop)
        assertTrue(reached.pendingStops.isEmpty())
        assertNull(reached.nextStop)
        val later = f.update(at(200.0))!!
        assertNull(later.reachedStop) // reported once
        assertTrue(later.pendingStops.isEmpty())
    }

    @Test fun reachingAStopIsNotArrivingAtTheGoal() {
        val s = FollowProgress(north, emptyList(), listOf(shop)).apply { update(at(100.0)) }.update(at(200.0, 10.0))!!
        assertEquals(shop, s.reachedStop)
        assertFalse(s.arrived)
        assertEquals(200, s.remainingM)
    }

    @Test fun aStopRightBeforeTheGoalIsReachedFirstAndTheGoalStillArrives() {
        val near = WalkStop("手前の店", at(385.0, 3.0), 385)
        val f = FollowProgress(north, emptyList(), listOf(near))
        val atStop = f.update(at(370.0))!! // 15 m before the shop: close, but 30 m from the goal
        assertEquals(near, atStop.reachedStop)
        assertFalse(atStop.arrived)
        assertFalse(atStop.offRoute)
        assertTrue(f.update(at(392.0))!!.arrived) // then the goal itself
    }

    @Test fun beingFarFromTheLineAtAStopIsNotOffRoute() {
        val inside = WalkStop("店", at(200.0, 55.0), 200) // 55 m east of the line
        val here = at(200.0, 55.0)
        assertTrue(FollowProgress(north, emptyList()).update(here)!!.offRoute) // without a stop it is
        val s = FollowProgress(north, emptyList(), listOf(inside)).update(here)!!
        assertFalse(s.offRoute)
        assertEquals(inside, s.reachedStop)
        // Further than the quiet zone it is off route again.
        assertTrue(FollowProgress(north, emptyList(), listOf(inside)).update(at(200.0, -50.0))!!.offRoute)
    }

    @Test fun aStopWalkedPastIsDroppedQuietlyAndDoesNotBlockArrival() {
        val farShop = WalkStop("遠い店", at(350.0, 100.0), 350) // 100 m off the line: never within 30 m
        val f = FollowProgress(north, emptyList(), listOf(farShop))
        val near = f.update(at(380.0))!!
        assertEquals(listOf(farShop), near.pendingStops) // not yet 40 m past it
        assertNull(near.reachedStop)
        val end = f.update(at(390.0))!!
        assertTrue(end.arrived)
        assertTrue(f.update(at(395.0))!!.pendingStops.isEmpty())
        assertNull(f.update(at(396.0))!!.reachedStop)
    }

    @Test fun aStopStillAheadOfTheUserKeepsTheGoalFromCountingAsArrived() {
        // The shop is the last thing before the goal: standing at the goal point first needs the shop.
        val last = WalkStop("奥の店", at(400.0, 100.0), 400) // alongM at the very end, 100 m east
        val s = FollowProgress(north, emptyList(), listOf(last)).update(at(392.0))!!
        assertFalse(s.arrived)
    }

    @Test fun aRestartedRouteStartsAtTheLiveFixWithTheStopsStillAhead() {
        val here = at(120.0, 5.0)
        // The new walk: from here through the shop to the goal.
        val route = listOf(here, at(200.0, 10.0), at(400.0))
        val stop = WalkStop("まいばす", at(200.0, 10.0), 90)
        val s = FollowProgress(route, emptyList(), listOf(stop)).update(here)!!
        assertEquals(s.totalM, s.remainingM + s.alongM)
        assertTrue(s.alongM <= 1)
        assertEquals(listOf(stop), s.pendingStops)
        assertFalse(s.arrived)
        assertFalse(s.offRoute)
    }
}

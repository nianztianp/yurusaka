package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.WalkStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 快走 arrival near the goal (`docs/BRISK_WALK.md`, "Arrival") and the session's no-fix pause and trimmed finish. */
class ArrivalTrackerTest {
    private fun at(m: Double, eastM: Double = 0.0) = LatLng(35.0 + m / 111_195.0, 139.7 + eastM / 91_100.0)

    private val s = 1000L

    /** 400 m north; the goal is its end. */
    private val north = listOf(at(0.0), at(400.0))
    private val goal = north.last()

    /** Feeds one fix through follow and the tracker, like `RouteViewModel` does. */
    private class Walk(points: List<LatLng>, stops: List<WalkStop> = emptyList()) {
        val follow = FollowProgress(points, emptyList(), stops)
        val tracker = ArrivalTracker()
        val end = points.last()
        var last: FollowState? = null

        fun fix(p: LatLng, ms: Long): BriskArrival? {
            last = follow.update(p)
            return tracker.onFix(p, end, last, ms)
        }
    }

    // ---- rule 1: within 30 m in a straight line --------------------------------------------------------------------

    @Test fun withinThirtyMetresOfTheEndArrivesWhereFollowDoesNot() {
        val w = Walk(north)
        assertNull(w.fix(at(300.0), 0))
        val a = w.fix(at(375.0, 15.0), 60 * s) // 25 m before the end, 15 m beside the line: 29 m straight
        assertFalse(w.last!!.arrived) // the follow banner still says not arrived (unchanged rule: 15 m)
        assertEquals(BriskArrival(60 * s, BriskArrival.Reason.AT_GOAL), a)
    }

    @Test fun followsOwnArrivalStillCounts() {
        val w = Walk(north)
        val a = w.fix(at(392.0), 10 * s)
        assertTrue(w.last!!.arrived)
        assertEquals(10 * s, a!!.atMs)
    }

    @Test fun thirtyOneMetresAwayIsNotYetAnArrival() {
        val w = Walk(north)
        assertNull(w.fix(at(369.0), 0))
        assertEquals(0L, w.tracker.firstNearAtMs) // but it is near
    }

    // ---- rules 2 and 5: the first near moment ----------------------------------------------------------------------

    @Test fun reachingTheGoalSoonAfterComingNearCountsUpToTheArrival() {
        val w = Walk(north)
        assertNull(w.fix(at(300.0), 0))
        assertNull(w.fix(at(355.0), 100 * s)) // 45 m: first near
        assertEquals(100 * s, w.tracker.firstNearAtMs)
        assertEquals(120 * s, w.fix(at(380.0), 120 * s)!!.atMs) // 20 s later: the arrival moment itself
    }

    @Test fun reachingTheGoalLongAfterComingNearCountsUpToTheFirstNearMoment() {
        val w = Walk(north)
        assertNull(w.fix(at(355.0), 100 * s))
        assertNull(w.fix(at(320.0), 110 * s)) // 80 m: drifted back out (the linger clock stops, firstNear stays)
        assertNull(w.fix(at(325.0), 140 * s)) // 75 m
        assertEquals(100 * s, w.tracker.firstNearAtMs)
        val a = w.fix(at(380.0), 170 * s)!!
        assertEquals(BriskArrival.Reason.AT_GOAL, a.reason)
        assertEquals(100 * s, a.atMs)
    }

    @Test fun leavingMoreThanAHundredMetresForgetsTheFirstNearMoment() {
        val w = Walk(north)
        w.fix(at(355.0), 100 * s)
        w.fix(at(290.0), 110 * s) // 110 m away
        assertNull(w.tracker.firstNearAtMs)
        w.fix(at(360.0), 200 * s)
        assertEquals(200 * s, w.tracker.firstNearAtMs)
    }

    // ---- rule 3: lingering near the goal ---------------------------------------------------------------------------

    @Test fun stayingNearTheGoalForThirtySecondsIsAnArrivalCountedFromTheFirstNearFix() {
        val w = Walk(north)
        assertNull(w.fix(at(300.0), 0))
        // The entrance is 45 m east of where the route ends on the road; the user goes in and stands there.
        assertNull(w.fix(at(400.0, 45.0), 200 * s))
        assertTrue(w.last!!.offRoute)
        assertNull(w.fix(at(400.0, 44.0), 215 * s))
        assertNull(w.fix(at(400.0, 46.0), 229 * s))
        val a = w.fix(at(400.0, 45.0), 230 * s)!!
        assertEquals(BriskArrival.Reason.LINGERED, a.reason)
        assertEquals(200 * s, a.atMs)
    }

    @Test fun gpsJitterAroundTheGoalKeepsTheLingerClockRunning() {
        val w = Walk(north)
        // Standing about 45 m away; readings jump between 35 and 68 m (city GPS).
        val readings = listOf(45.0, 62.0, 35.0, 68.0, 50.0, 66.0)
        readings.forEachIndexed { i, d -> assertNull(w.fix(at(400.0 - d), i * 5 * s)) }
        val a = w.fix(at(355.0), 30 * s)!!
        assertEquals(BriskArrival.Reason.LINGERED, a.reason)
        assertEquals(0L, a.atMs)
    }

    @Test fun aJumpBeyondSeventyMetresRestartsTheLingerClockButKeepsFirstNear() {
        val w = Walk(north)
        assertNull(w.fix(at(355.0), 0))
        assertNull(w.fix(at(315.0), 20 * s)) // 85 m
        assertNull(w.fix(at(355.0), 25 * s))
        assertNull(w.fix(at(355.0), 50 * s)) // 25 s since the clock restarted
        val a = w.fix(at(355.0), 55 * s)!!
        assertEquals(BriskArrival.Reason.LINGERED, a.reason)
        assertEquals(0L, a.atMs) // still counted from the first near fix
    }

    @Test fun walkingOnTheLineNearTheGoalWithMuchStillToWalkIsNotNear() {
        // East 500 m, north 40 m, back west to 30 m east of the start: the goal is 40 m from the first stretch.
        val loop = listOf(at(0.0), at(0.0, 500.0), at(40.0, 500.0), at(40.0, 30.0))
        val w = Walk(loop)
        for (t in 0..12) assertNull(w.fix(at(0.0, 30.0 + t), t * 5 * s))
        assertNull(w.tracker.firstNearAtMs)
        assertNull(w.tracker.onStop(70 * s)) // 終了 here is not an arrival either
    }

    // ---- 経由 stops --------------------------------------------------------------------------------------------------

    @Test fun aPendingStopNextToTheGoalDoesNotBlockArrival() {
        val shop = WalkStop("店", at(400.0, 35.0), 400) // 35 m east of the end, never reached
        val w = Walk(north, listOf(shop))
        assertNull(w.fix(at(300.0), 0))
        val a = w.fix(at(380.0, -15.0), 60 * s) // 25 m from the goal, 54 m from the shop
        assertEquals(listOf(shop), w.last!!.pendingStops)
        assertFalse(w.last!!.arrived)
        assertNotNull(a)
    }

    @Test fun aPendingStopNextToTheUserAtTheGoalDoesNotBlockArrival() {
        val shop = WalkStop("店", at(400.0, -55.0), 400) // 55 m from the end
        val w = Walk(north, listOf(shop))
        val a = w.fix(at(390.0, -20.0), 0) // 22 m from the goal, 36 m from the shop
        assertEquals(listOf(shop), w.last!!.pendingStops)
        assertNotNull(a)
    }

    @Test fun aPendingStopAwayFromTheGoalBlocksArrivalAndLingering() {
        val shop = WalkStop("店", at(400.0, 80.0), 400)
        val w = Walk(north, listOf(shop))
        for (t in 0..10) assertNull(w.fix(at(380.0, -15.0), t * 5 * s))
        // 終了 there is still an arrival (the user decided to stop at the goal).
        assertEquals(BriskArrival(0L, BriskArrival.Reason.STOPPED_NEAR), w.tracker.onStop(60 * s))
    }

    // ---- rule 4: 終了 near the goal ----------------------------------------------------------------------------------

    @Test fun stopWithinAHundredMetresIsAnArrival() {
        val w = Walk(north)
        w.fix(at(310.0), 50 * s) // 90 m: never near
        assertEquals(BriskArrival(80 * s, BriskArrival.Reason.STOPPED_NEAR), w.tracker.onStop(80 * s))
        w.fix(at(355.0), 90 * s) // near
        w.fix(at(330.0), 100 * s)
        assertEquals(90 * s, w.tracker.onStop(110 * s)!!.atMs)
    }

    @Test fun stopFartherAwayOrWithoutAFixIsNotAnArrival() {
        assertNull(ArrivalTracker().onStop(10 * s))
        val w = Walk(north)
        w.fix(at(290.0), 0)
        assertNull(w.tracker.onStop(10 * s))
    }

    @Test fun aNewGoalAfterARerouteStartsAfresh() {
        val t = ArrivalTracker()
        t.onFix(at(355.0), goal, null, 0)
        assertEquals(0L, t.firstNearAtMs)
        t.onFix(at(355.0), at(800.0), null, 10 * s)
        assertNull(t.firstNearAtMs)
    }

    // ---- BriskSession: no-fix pause ----------------------------------------------------------------------------------

    @Test fun noFixForThreeMinutesPausesTheTimerUntilTheNextFix() {
        val b = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        b.onProgress(10 * s, 50)
        assertFalse(b.update(190 * s).ui.paused)
        assertEquals(190, b.update(190 * s).ui.elapsedSec)
        val p = b.update(400 * s).ui
        assertTrue(p.paused)
        assertEquals(190, p.elapsedSec) // stood still since 190 s
        b.onProgress(400 * s, 60)
        val back = b.update(460 * s).ui
        assertFalse(back.paused)
        assertEquals(250, back.elapsedSec) // the 210 s without a fix do not count
        assertEquals(250, b.finish(460 * s, arrived = false).elapsedSec)
    }

    @Test fun noPauseBeforeTheFirstFix() {
        val b = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        val u = b.update(400 * s).ui
        assertFalse(u.paused)
        assertEquals(400, u.elapsedSec)
    }

    @Test fun theLeadStandsStillWhilePaused() {
        val b = BriskSession(BriskMode.TIME_ATTACK, BriskSettings(), 0, TimeAttackPlan(1000.0, 600, 0.3, null))
        b.onProgress(100 * s, 300) // 126 s target: 26 s ahead
        assertEquals(26 - 180, b.update(280 * s).ui.aheadSec)
        assertEquals(26 - 180, b.update(900 * s).ui.aheadSec)
        b.onProgress(900 * s, 300)
        assertEquals(26 - 180, b.update(900 * s).ui.aheadSec)
        assertEquals(26 - 190, b.update(910 * s).ui.aheadSec)
    }

    @Test fun theIntervalScheduleDoesNotMoveWhilePaused() {
        val b = BriskSession(BriskMode.INTERVAL, BriskSettings(fastMin = 5), 0)
        b.onProgress(0, 0)
        b.update(0)
        val u = b.update(1000 * s) // paused at 180 s: the 300 s fast phase never ends, no SLOW cue
        assertTrue(u.buzzes.isEmpty())
        assertTrue(u.ui.fast)
        assertEquals(120, u.ui.phaseRemainingSec)
    }

    // ---- BriskSession: finishing at an earlier moment ----------------------------------------------------------------

    @Test fun finishingAtTheFirstNearMomentCountsTimeAndLeadUpToIt() {
        val b = BriskSession(BriskMode.TIME_ATTACK, BriskSettings(), 0, TimeAttackPlan(1000.0, 600, 0.3, null))
        b.onProgress(400 * s, 955) // first near
        b.onProgress(440 * s, 980) // 40 s looking for the door
        val r = b.finish(440 * s, arrived = true, atMs = 400 * s, endAlongM = 1000)
        assertEquals(400, r.elapsedSec)
        assertEquals(1000, r.distanceM) // the route total
        assertEquals(true, r.achieved) // 420 s target: 20 s to spare at 400 s (it would be 20 s missing at 440 s)
        assertEquals(150, r.avgMPerMin)
    }

    @Test fun aPauseAfterTheFinishMomentDoesNotShortenIt() {
        val b = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        b.onProgress(100 * s, 900)
        b.onProgress(400 * s, 950) // 120 s of pause (280-400) after the near moment at 100 s
        val r = b.finish(400 * s, arrived = true, atMs = 100 * s, endAlongM = 1000)
        assertEquals(100, r.elapsedSec)
        val c = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        c.onProgress(10 * s, 0)
        c.onProgress(400 * s, 900) // paused 190-400
        assertEquals(240, c.finish(460 * s, arrived = true, atMs = 450 * s).elapsedSec) // 190 + 50
    }

    @Test fun theFinishMomentIsNeverBeforeTheLastRerouteOrAfterNow() {
        val b = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        b.onProgress(100 * s, 300)
        b.reroute(120 * s, null)
        b.onProgress(130 * s, 10)
        assertEquals(120, b.finish(140 * s, arrived = true, atMs = 50 * s).elapsedSec)
        val c = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        c.onProgress(100 * s, 300)
        assertEquals(110, c.finish(110 * s, arrived = true, atMs = 500 * s).elapsedSec)
    }
}

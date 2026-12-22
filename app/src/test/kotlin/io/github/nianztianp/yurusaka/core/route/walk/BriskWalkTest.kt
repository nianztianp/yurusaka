package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 快走 (`docs/BRISK_WALK.md`): settings, interval schedule, pacing math, the behind alarm and the session bookkeeping. */
class BriskWalkTest {

    // ---- settings -----------------------------------------------------------------------------------------------

    @Test fun defaultsAreIntervalThreeThreeThirtyPercentWithVibration() {
        val s = BriskSettings()
        assertEquals(BriskMode.INTERVAL, s.mode)
        assertEquals(3, s.fastMin)
        assertEquals(3, s.slowMin)
        assertEquals(30, s.goalPercent)
        assertTrue(s.vibrate)
        assertEquals(180, s.fastSec)
        assertEquals(0.3, s.goal, 1e-9)
    }

    @Test fun valuesAreClampedAndNullFallsBackToTheDefault() {
        assertEquals(1, BriskSettings.clampPhaseMin(0))
        assertEquals(5, BriskSettings.clampPhaseMin(99))
        assertEquals(3, BriskSettings.clampPhaseMin(null))
        assertEquals(10, BriskSettings.clampGoal(-5))
        assertEquals(50, BriskSettings.clampGoal(80))
        assertEquals(30, BriskSettings.clampGoal(null))
        // The derived values clamp too, so a bad stored value cannot make a zero-length phase.
        assertEquals(60, BriskSettings(fastMin = 0).fastSec)
        assertEquals(0.5, BriskSettings(goalPercent = 90).goal, 1e-9)
    }

    @Test fun modeParsingFallsBackToInterval() {
        assertEquals(BriskMode.TIME_ATTACK, BriskMode.parse("TIME_ATTACK"))
        assertEquals(BriskMode.INTERVAL, BriskMode.parse("nonsense"))
        assertEquals(BriskMode.INTERVAL, BriskMode.parse(null))
    }

    @Test fun everyCueHasItsOwnPattern() {
        val patterns = BriskBuzz.entries.map { it.pattern.toList() }
        assertEquals(patterns.size, patterns.toSet().size)
        assertEquals(6, BriskBuzz.FAST.pattern.size) // three pulses
        assertEquals(2, BriskBuzz.SLOW.pattern.size) // one long pulse
    }

    @Test fun clockFormat() {
        assertEquals("0:00", BriskFormat.clock(0))
        assertEquals("8:12", BriskFormat.clock(492))
        assertEquals("24:30", BriskFormat.clock(1470))
        assertEquals("1:02:03", BriskFormat.clock(3723))
        assertEquals("0:00", BriskFormat.clock(-4))
    }

    // ---- interval schedule --------------------------------------------------------------------------------------

    private val schedule = IntervalSchedule(180, 180)

    @Test fun startsFastAndCountsDown() {
        val s = schedule.at(0)
        assertTrue(s.fast)
        assertEquals(180, s.remainingSec)
        assertEquals(0, s.phaseIndex)
        assertEquals(0, s.completedSets)
        assertEquals(10, schedule.at(170).remainingSec)
        assertEquals(1, schedule.at(179).remainingSec)
    }

    @Test fun switchesToSlowAtTheBoundaryAndCountsTheFinishedSet() {
        val s = schedule.at(180)
        assertFalse(s.fast)
        assertEquals(1, s.phaseIndex)
        assertEquals(180, s.remainingSec)
        assertEquals(1, s.completedSets)
        assertEquals(1, schedule.at(359).completedSets)
        assertEquals(1, schedule.at(359).remainingSec)
    }

    @Test fun nextCycleStartsFastAgainWithoutCountingTheRunningSet() {
        val s = schedule.at(360)
        assertTrue(s.fast)
        assertEquals(2, s.phaseIndex)
        assertEquals(1, s.completedSets)
        assertEquals(2, schedule.at(540).completedSets)
        assertEquals(4, schedule.at(4 * 360 - 1).completedSets)
    }

    @Test fun unequalPhasesAndNegativeElapsed() {
        val s = IntervalSchedule(60, 240)
        assertEquals(240, s.at(60).remainingSec)
        assertFalse(s.at(60).fast)
        assertTrue(s.at(300).fast)
        assertEquals(0, s.at(-10).phaseIndex)
    }

    // ---- pacing plan --------------------------------------------------------------------------------------------

    private fun span(from: Double, to: Double, level: SlopeLevel) =
        SlopeSpan(from, to, level, riseM = if (level == SlopeLevel.STEEP_DOWN) -(to - from) * 0.1 else (to - from) * 0.1)

    private fun profile(ups: List<SlopeSpan> = emptyList(), downs: List<SlopeSpan> = emptyList()) =
        SlopeProfile(ascentM = 10, descentM = 0, spans = ups, steepestPercent = 12, downSpans = downs)

    @Test fun flatRouteTargetIsGoogleTimeTimesOneMinusGoal() {
        val plan = TimeAttackPlan(1000.0, 600, 0.3, null)
        assertEquals(420, plan.targetTotalSec)
        assertEquals(420.0, plan.countedTotalSec, 1e-6)
        assertEquals(210.0, plan.countedSecAt(500.0), 1e-6)
        assertEquals(PaceClass.NORMAL, plan.classAt(500.0))
        assertEquals(0.0, plan.countedSecAt(0.0), 1e-9)
        assertEquals(420.0, plan.countedSecAt(5000.0), 1e-6) // clamped to the end
    }

    @Test fun redAndPurpleStretchesHaveNoTarget() {
        val plan = TimeAttackPlan(
            1000.0, 600, 0.3,
            profile(ups = listOf(span(200.0, 300.0, SlopeLevel.UP), span(200.0, 300.0, SlopeLevel.STEEP_UP)), downs = listOf(span(600.0, 700.0, SlopeLevel.STEEP_DOWN))),
        )
        assertEquals(PaceClass.FREE, plan.classAt(250.0))
        assertEquals(PaceClass.FREE, plan.classAt(650.0))
        assertEquals(PaceClass.NORMAL, plan.classAt(100.0))
        // Walking through a free stretch adds nothing to the target.
        assertEquals(plan.countedSecAt(200.0), plan.countedSecAt(300.0), 1e-9)
        assertEquals(plan.countedSecAt(600.0), plan.countedSecAt(700.0), 1e-9)
        assertTrue(plan.countedSecAt(400.0) > plan.countedSecAt(300.0))
    }

    @Test fun theHeadlineTargetStaysGoogleTimesOneMinusGoalWithSlopeAllowance() {
        // Free metres get the plain Google pace as an allowance, the rest of the target is spread over the counted metres.
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(ups = listOf(span(200.0, 300.0, SlopeLevel.STEEP_UP))))
        val allowance = 100 * 0.6
        assertEquals(420.0, plan.countedTotalSec + allowance, 1e-6)
        assertEquals(420, plan.targetTotalSec)
        // 900 normal metres on 360 s: faster than the flat 0.42 s/m because the slope took allowance at the Google pace.
        assertEquals(0.4, plan.normalSecPerM, 1e-9)
    }

    @Test fun orangeStretchesAreSofterByHalfTheGoal() {
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(ups = listOf(span(400.0, 600.0, SlopeLevel.UP))))
        assertEquals(PaceClass.SOFT, plan.classAt(500.0))
        val normalPace = plan.normalSecPerM
        val softPace = (plan.countedSecAt(600.0) - plan.countedSecAt(400.0)) / 200.0
        assertEquals(normalPace * 1.15, softPace, 1e-9)
        assertTrue(softPace < 0.6) // still faster than the Google pace
        assertEquals(420.0, plan.countedTotalSec, 1e-6)
    }

    @Test fun anAlmostAllSlopeRouteFallsBackToTheGoalPace() {
        val plan = TimeAttackPlan(1000.0, 600, 0.3, profile(ups = listOf(span(0.0, 990.0, SlopeLevel.STEEP_UP))))
        assertEquals(0.42, plan.normalSecPerM, 1e-9)
        assertTrue(plan.countedTotalSec > 0.0)
        val allSlope = TimeAttackPlan(1000.0, 600, 0.3, profile(ups = listOf(span(0.0, 1000.0, SlopeLevel.STEEP_UP))))
        assertEquals(0.0, allSlope.countedTotalSec, 1e-9)
        assertEquals(PaceClass.FREE, allSlope.classAt(10.0))
    }

    @Test fun emptyRouteDoesNotCrash() {
        val plan = TimeAttackPlan(0.0, 0, 0.3, null)
        assertEquals(0, plan.targetTotalSec)
        assertEquals(0.0, plan.countedSecAt(10.0), 1e-9)
        assertEquals(PaceClass.NORMAL, plan.classAt(0.0))
    }

    // ---- behind alarm -------------------------------------------------------------------------------------------

    @Test fun buzzesOnceAtThirtySecondsBehindThenStaysQuiet() {
        val alarm = BehindAlarm()
        assertNull(alarm.update(10))
        assertNull(alarm.update(-29))
        assertEquals(BriskBuzz.BEHIND, alarm.update(-30))
        assertNull(alarm.update(-31))
        assertNull(alarm.update(-90))
        assertNull(alarm.update(-30)) // hovering around the threshold does not buzz again
        assertNull(alarm.update(-10)) // closer but not yet caught up
    }

    @Test fun doubleBuzzWhenCaughtUpThenItRearms() {
        val alarm = BehindAlarm()
        alarm.update(-40)
        assertNull(alarm.update(-5))
        assertEquals(BriskBuzz.CAUGHT_UP, alarm.update(0))
        assertNull(alarm.update(5)) // no repeat
        assertEquals(BriskBuzz.BEHIND, alarm.update(-35)) // armed again
    }

    @Test fun noCaughtUpBuzzWithoutAPriorBehindBuzzAndNullIsIgnored() {
        val alarm = BehindAlarm()
        assertNull(alarm.update(20))
        assertNull(alarm.update(null))
        alarm.update(-50)
        assertNull(alarm.update(null)) // on a slope: nothing changes
        assertEquals(BriskBuzz.CAUGHT_UP, alarm.update(3))
    }

    // ---- session: interval --------------------------------------------------------------------------------------

    private val ms = 1000L

    @Test fun intervalSessionBuzzesAtEachPhaseSwitchAndCountsSets() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(), 10_000)
        val first = s.update(10_000)
        assertEquals(listOf(BriskBuzz.FAST), first.buzzes) // the start announces the first fast phase
        assertEquals(180, first.ui.phaseRemainingSec)
        assertTrue(s.update(10_000 + 100 * ms).buzzes.isEmpty())
        val slow = s.update(10_000 + 180 * ms)
        assertEquals(listOf(BriskBuzz.SLOW), slow.buzzes)
        assertFalse(slow.ui.fast)
        assertEquals(1, slow.ui.sets)
        assertTrue(s.update(10_000 + 181 * ms).buzzes.isEmpty())
        assertEquals(listOf(BriskBuzz.FAST), s.update(10_000 + 360 * ms).buzzes)
        // A long gap (screen was busy) skips phases but still gives exactly one cue for the current one.
        val late = s.update(10_000 + 1000 * ms)
        assertEquals(1, late.buzzes.size)
        assertEquals(1000, late.ui.elapsedSec)
    }

    @Test fun intervalResultHasSetsTotalAndAveragePace() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(fastMin = 3, slowMin = 3), 0)
        s.onProgress(1470 * ms, 2300)
        val r = s.finish(1470 * ms, arrived = true)
        // 24:30 = 1470 s: 4 cycles done (1440 s), then 30 s of fast phase 5: four finished fast phases.
        assertEquals(4, r.sets)
        assertEquals(1470, r.elapsedSec)
        assertEquals(2300, r.distanceM)
        assertEquals(94, r.avgMPerMin) // 2300 / 24.5 min
        assertNull(r.achieved)
    }

    @Test fun intervalElapsedFollowsTheGivenClockNotTheCallCount() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(), 5_000)
        assertEquals(0, s.update(5_000).ui.elapsedSec)
        assertEquals(492, s.update(5_000 + 492 * ms).ui.elapsedSec)
        // A clock that appears to go backwards is ignored, never negative.
        assertEquals(492, s.update(5_000 + 100 * ms).ui.elapsedSec)
    }

    // ---- session: time attack -----------------------------------------------------------------------------------

    private fun attack(slope: SlopeProfile? = null, startMs: Long = 0) =
        BriskSession(BriskMode.TIME_ATTACK, BriskSettings(), startMs, TimeAttackPlan(1000.0, 600, 0.3, slope))

    @Test fun noJudgementBeforeTheFirstFix() {
        val s = attack()
        val u = s.update(60 * ms)
        assertNull(u.ui.aheadSec)
        assertFalse(u.ui.onSlope)
        assertEquals(420, u.ui.targetSec)
        assertTrue(u.buzzes.isEmpty()) // 60 s without a fix must not count as behind
    }

    @Test fun aheadAndBehindAgainstTheTargetForTheDistanceCovered() {
        val s = attack()
        // 500 m target time = 210 s. At 195 s the walker is 15 s ahead, at 230 s he is 20 s behind.
        s.onProgress(195 * ms, 500)
        assertEquals(15, s.update(195 * ms).ui.aheadSec)
        val t = attack()
        t.onProgress(230 * ms, 500)
        assertEquals(-20, t.update(230 * ms).ui.aheadSec)
    }

    @Test fun standingStillLosesTheLeadSecondBySecond() {
        val s = attack()
        s.onProgress(100 * ms, 300) // target 126 s: 26 s ahead
        assertEquals(26, s.update(100 * ms).ui.aheadSec)
        assertEquals(6, s.update(120 * ms).ui.aheadSec)
        assertEquals(-14, s.update(140 * ms).ui.aheadSec)
    }

    @Test fun slopeTimeIsExcludedFromTheJudgementAndNoLeadIsShownThere() {
        val s = attack(profile(ups = listOf(span(400.0, 500.0, SlopeLevel.STEEP_UP))))
        s.onProgress(100 * ms, 300)
        val before = s.update(100 * ms).ui.aheadSec!!
        // Enters the red stretch and spends 200 s crawling up it.
        s.onProgress(101 * ms, 410)
        assertTrue(s.update(101 * ms).ui.onSlope)
        assertNull(s.update(101 * ms).ui.aheadSec)
        s.onProgress(301 * ms, 495)
        val onIt = s.update(301 * ms).ui
        assertTrue(onIt.onSlope)
        assertNull(onIt.aheadSec)
        // Leaves the stretch and reaches 600 m at 322 s. The 201 s spent on the red stretch are cut out: adjusted time 121 s against the
        // counted target 200 s (0.4 s/m on 400 m before the slope, none on it, 100 m after) = 79 s ahead.
        s.onProgress(302 * ms, 501)
        s.onProgress(322 * ms, 600)
        val after = s.update(322 * ms).ui
        assertFalse(after.onSlope)
        assertEquals(79, after.aheadSec)
        assertTrue(before < after.aheadSec!!)
    }

    @Test fun orangeStretchesUseTheSofterTarget() {
        val flat = attack()
        val hilly = attack(profile(ups = listOf(span(0.0, 1000.0, SlopeLevel.UP))))
        flat.onProgress(250 * ms, 600)
        hilly.onProgress(250 * ms, 600)
        // A walker doing 600 m in 250 s: the all-orange plan (pace 0.42 x 1.15 = 0.483 ... normalised to the total) is easier to beat.
        val f = flat.update(250 * ms).ui.aheadSec!!
        val h = hilly.update(250 * ms).ui.aheadSec!!
        assertEquals(2, f) // 252 - 250
        assertEquals(2, h) // all-soft route: the normalisation makes the total 420 s again
        val mixed = attack(profile(ups = listOf(span(0.0, 500.0, SlopeLevel.UP))))
        mixed.onProgress(150 * ms, 400)
        // 400 m of orange at 0.42 * 1.15 * norm: more time allowed than on the flat (168 s)
        assertTrue(mixed.update(150 * ms).ui.aheadSec!! > flat.also { it.onProgress(150 * ms, 400) }.update(150 * ms).ui.aheadSec!!)
    }

    @Test fun fallingBehindBuzzesOnceAndCatchingUpBuzzesTwiceShort() {
        val s = attack()
        s.onProgress(10 * ms, 100) // target 42 s: 32 ahead
        assertTrue(s.update(10 * ms).buzzes.isEmpty())
        s.onProgress(100 * ms, 100) // 58 behind
        assertEquals(listOf(BriskBuzz.BEHIND), s.update(100 * ms).buzzes)
        assertTrue(s.update(101 * ms).buzzes.isEmpty())
        assertTrue(s.update(120 * ms).buzzes.isEmpty())
        s.onProgress(130 * ms, 400) // target 168 s: 38 ahead
        assertEquals(listOf(BriskBuzz.CAUGHT_UP), s.update(130 * ms).buzzes)
        assertTrue(s.update(131 * ms).buzzes.isEmpty())
    }

    @Test fun noBuzzOnASlopeEvenWhenFarBehindThenTheJudgementResumes() {
        val s = attack(profile(ups = listOf(span(100.0, 900.0, SlopeLevel.STEEP_UP))))
        s.onProgress(10 * ms, 50)
        s.update(10 * ms)
        s.onProgress(500 * ms, 500)
        val u = s.update(500 * ms)
        assertTrue(u.ui.onSlope)
        assertTrue(u.buzzes.isEmpty())
    }

    @Test fun finishAtArrivalJudgesAgainstTheTargetAndSaysHowManySecondsAreMissing() {
        val ok = attack()
        ok.onProgress(408 * ms, 1000)
        val won = ok.finish(408 * ms, arrived = true)
        assertEquals(true, won.achieved)
        assertEquals(408, won.elapsedSec)
        assertEquals(420, won.targetSec)
        assertEquals(1000, won.distanceM)
        assertEquals(147, won.avgMPerMin) // 1000 m in 6.8 min

        val miss = attack()
        miss.onProgress(431 * ms + 200, 1000)
        val lost = miss.finish(431 * ms + 200, arrived = true)
        assertEquals(false, lost.achieved)
        assertEquals(12, lost.missSec) // 11.2 s, rounded up
    }

    @Test fun slopeTimeAlsoDoesNotCountAgainstTheFinalResult() {
        // 1000 m, red stretch 400-500. Plan: 0.4 s/m on the 900 normal metres = 360 s of counted target.
        val s = attack(profile(ups = listOf(span(400.0, 500.0, SlopeLevel.STEEP_UP))))
        s.onProgress(150 * ms, 400)
        s.update(150 * ms)
        s.onProgress(151 * ms, 450)
        s.onProgress(251 * ms, 475) // a fix at least every 3 min, else the timer pauses
        s.onProgress(351 * ms, 500) // 200 s crawling up
        s.onProgress(352 * ms, 501)
        s.onProgress(452 * ms, 750)
        s.onProgress(560 * ms, 1000)
        val r = s.finish(560 * ms, arrived = true)
        // Raw 560 s is more than the headline 420 s, but 200 s on the slope do not count: adjusted 359 s <= 360 s.
        assertEquals(560, r.elapsedSec)
        assertEquals(true, r.achieved)
    }

    @Test fun finishBeforeArrivalGivesNoVerdict() {
        val s = attack()
        s.onProgress(200 * ms, 300)
        val r = s.finish(200 * ms, arrived = false)
        assertNull(r.achieved)
        assertEquals(0, r.missSec)
        assertFalse(r.arrived)
        assertEquals(300, r.distanceM)
        assertEquals(90, r.avgMPerMin)
    }

    @Test fun rerouteKeepsTheLeadAndRebasesTheTarget() {
        val s = attack()
        s.onProgress(100 * ms, 300) // target 126 s: 26 s ahead
        assertEquals(26, s.update(100 * ms).ui.aheadSec)
        // 経由する: a new route of 800 m, Google says 480 s; the walker starts it at once.
        s.reroute(100 * ms, TimeAttackPlan(800.0, 480, 0.3, null))
        s.onProgress(100 * ms, 0)
        val start = s.update(100 * ms).ui
        assertEquals(26, start.aheadSec) // the lead carried over
        // New headline: elapsed now + carried lead + the new route's goal time (336 s).
        assertEquals(100 + 26 + 336, start.targetSec)
        // 400 m of the new route: 168 s target; done in 160 s after the restart -> 26 + 8
        s.onProgress(260 * ms, 400)
        assertEquals(34, s.update(260 * ms).ui.aheadSec)
        // The distance of both routes counts.
        val r = s.finish(260 * ms, arrived = false)
        assertEquals(700, r.distanceM)
    }

    @Test fun rerouteWhileBehindCarriesTheDeficitAndFreeTimeBeforeItStaysExcluded() {
        val s = attack(profile(ups = listOf(span(100.0, 200.0, SlopeLevel.STEEP_UP))))
        s.onProgress(10 * ms, 150)
        s.update(10 * ms)
        s.onProgress(110 * ms, 150) // 100 s standing on the red stretch
        s.update(110 * ms)
        s.onProgress(120 * ms, 300)
        val lead = s.update(120 * ms).ui.aheadSec!!
        s.reroute(120 * ms, TimeAttackPlan(500.0, 300, 0.3, null))
        s.onProgress(120 * ms, 0)
        assertEquals(lead, s.update(120 * ms).ui.aheadSec)
    }

    @Test fun rerouteInIntervalModeKeepsTheTimerAndAddsTheDistance() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        s.onProgress(100 * ms, 150)
        s.reroute(100 * ms, null)
        s.onProgress(130 * ms, 40)
        assertEquals(130, s.update(130 * ms).ui.elapsedSec)
        assertEquals(190, s.finish(130 * ms, arrived = false).distanceM)
    }

    @Test fun updateShapeDiffersByMode() {
        assertNotEquals(BriskMode.INTERVAL, attack().mode)
        val i = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0).update(0).ui
        assertEquals(0, i.targetSec)
        assertNull(i.aheadSec)
    }

    // ---- manual pause (issue #7: notification / banner 一時停止 / 再開) -----------------------------------------------

    @Test fun aManualPauseFreezesTheIntervalTimerAndItsCues() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        assertEquals(listOf(BriskBuzz.FAST), s.update(0).buzzes)
        s.pause(100 * ms)
        assertTrue(s.userPaused)
        val during = s.update(300 * ms) // would be the slow phase without the pause
        assertEquals(100, during.ui.elapsedSec)
        assertTrue(during.ui.userPaused)
        assertFalse(during.ui.paused) // not the no-fix pause
        assertTrue(during.buzzes.isEmpty())
        s.resume(400 * ms)
        assertFalse(s.userPaused)
        val after = s.update(470 * ms)
        assertEquals(170, after.ui.elapsedSec)
        assertTrue(after.ui.fast)
        assertTrue(after.buzzes.isEmpty())
        assertEquals(listOf(BriskBuzz.SLOW), s.update(480 * ms).buzzes) // 180 s of walking
    }

    @Test fun aManualPauseKeepsTheLeadWhereItWas() {
        val s = attack()
        s.onProgress(100 * ms, 300) // 26 s ahead
        assertEquals(26, s.update(100 * ms).ui.aheadSec)
        s.pause(100 * ms)
        s.onProgress(250 * ms, 300) // a fix while paused: position only
        assertEquals(26, s.update(250 * ms).ui.aheadSec)
        s.resume(250 * ms)
        assertEquals(26, s.update(250 * ms).ui.aheadSec)
        s.onProgress(260 * ms, 300)
        assertEquals(16, s.update(260 * ms).ui.aheadSec)
        val r = s.finish(260 * ms, arrived = false)
        assertEquals(110, r.elapsedSec)
    }

    @Test fun aLongManualPauseNeverBecomesANoFixPauseAndTheNoFixClockRestartsOnResume() {
        val s = attack()
        s.onProgress(10 * ms, 50)
        s.pause(20 * ms)
        s.resume(620 * ms) // 10 min paused, no fix meanwhile
        val u = s.update(680 * ms).ui
        assertEquals(80, u.elapsedSec)
        assertFalse(u.paused)
        assertFalse(u.userPaused)
        // 3 min without a fix after the resume: the no-fix pause starts then.
        assertTrue(s.update((620 + 181) * ms).ui.paused)
        assertEquals(20 + 180, s.update((620 + 300) * ms).ui.elapsedSec)
    }

    @Test fun pausingDuringANoFixPauseJoinsTheTwoWithoutCountingTwice() {
        val s = attack()
        s.onProgress(10 * ms, 50)
        s.pause(250 * ms) // the no-fix pause began at 190 s
        assertEquals(190, s.update(260 * ms).ui.elapsedSec)
        s.resume(300 * ms)
        assertEquals(200, s.update(310 * ms).ui.elapsedSec)
    }

    @Test fun finishingWhilePausedCountsUpToThePauseAndPauseResumeAreIdempotent() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(), 0)
        s.resume(10 * ms) // not paused: nothing
        s.pause(50 * ms)
        s.pause(70 * ms) // already paused: nothing
        assertEquals(50, s.finish(500 * ms, arrived = false).elapsedSec)
    }
}

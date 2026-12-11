package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Voice cues: one per vibration cue, same moment, same order; the numbers come from the same snapshot. */
class BriskVoiceTest {
    private val ms = 1000L

    @Test fun voiceIsOffByDefaultAndIndependentOfVibration() {
        assertFalse(BriskSettings().voice)
        assertTrue(BriskSettings().vibrate)
        assertTrue(BriskSettings(vibrate = false, voice = true).voice)
    }

    @Test fun eachBuzzMapsToItsCue() {
        val interval = BriskUi(BriskMode.INTERVAL, elapsedSec = 0)
        assertEquals(BriskVoiceCue(BriskVoiceKind.FAST), BriskVoice.cueFor(BriskBuzz.FAST, interval))
        assertEquals(BriskVoiceCue(BriskVoiceKind.SLOW), BriskVoice.cueFor(BriskBuzz.SLOW, interval.copy(fast = false, sets = 1)))
        val attack = BriskUi(BriskMode.TIME_ATTACK, elapsedSec = 100, aheadSec = -30)
        assertEquals(BriskVoiceCue(BriskVoiceKind.BEHIND, seconds = BehindAlarm.BEHIND_SEC), BriskVoice.cueFor(BriskBuzz.BEHIND, attack))
        assertEquals(BriskVoiceCue(BriskVoiceKind.CAUGHT_UP), BriskVoice.cueFor(BriskBuzz.CAUGHT_UP, attack.copy(aheadSec = 0)))
    }

    @Test fun aFastPhaseAfterSetsSaysHowManyAreDone() {
        val ui = BriskUi(BriskMode.INTERVAL, elapsedSec = 720, fast = true, sets = 2)
        assertEquals(BriskVoiceCue(BriskVoiceKind.FAST_AFTER_SETS, sets = 2), BriskVoice.cueFor(BriskBuzz.FAST, ui))
    }

    @Test fun noBuzzNoCue() {
        assertTrue(BriskVoice.cuesFor(emptyList(), BriskUi(BriskMode.INTERVAL, 10)).isEmpty())
    }

    @Test fun intervalSessionSpeaksAtExactlyTheVibrationMoments() {
        val s = BriskSession(BriskMode.INTERVAL, BriskSettings(fastMin = 3, slowMin = 3), 0)
        val spoken = mutableListOf<Pair<Int, BriskVoiceCue>>()
        for (sec in 0..720) {
            val u = s.update(sec * ms)
            val cues = BriskVoice.cuesFor(u)
            assertEquals(u.buzzes.size, cues.size)
            cues.forEach { spoken += sec to it }
        }
        assertEquals(
            listOf(
                0 to BriskVoiceCue(BriskVoiceKind.FAST),
                180 to BriskVoiceCue(BriskVoiceKind.SLOW),
                360 to BriskVoiceCue(BriskVoiceKind.FAST_AFTER_SETS, sets = 1),
                540 to BriskVoiceCue(BriskVoiceKind.SLOW),
                720 to BriskVoiceCue(BriskVoiceKind.FAST_AFTER_SETS, sets = 2),
            ),
            spoken,
        )
    }

    @Test fun timeAttackSpeaksBehindOnceThenCaughtUp() {
        val plan = TimeAttackPlan(1000.0, 600, 0.3, null as SlopeProfile?)
        val s = BriskSession(BriskMode.TIME_ATTACK, BriskSettings(), 0, plan)
        // Well over 30 s behind the target for the first 100 m.
        val late = kotlin.math.ceil(plan.countedSecAt(100.0)).toLong() + BehindAlarm.BEHIND_SEC + 1
        s.onProgress(late * ms, 100)
        assertEquals(listOf(BriskVoiceCue(BriskVoiceKind.BEHIND, seconds = 30)), BriskVoice.cuesFor(s.update(late * ms)))
        s.onProgress((late + 1) * ms, 101) // still behind: quiet (hysteresis, like the vibration)
        assertTrue(BriskVoice.cuesFor(s.update((late + 1) * ms)).isEmpty())
        s.onProgress((late + 2) * ms, 1000) // far ahead again
        assertEquals(listOf(BriskVoiceCue(BriskVoiceKind.CAUGHT_UP)), BriskVoice.cuesFor(s.update((late + 2) * ms)))
    }
}

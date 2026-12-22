package io.github.nianztianp.yurusaka.ui

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.walk.BriskBuzz
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskVoiceCue
import io.github.nianztianp.yurusaka.core.route.walk.BriskVoiceKind
import io.github.nianztianp.yurusaka.ui.route.RouteViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The 快走 timer inside [RouteViewModel]: it starts and stops with follow mode and runs on the injected elapsed clock. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class RouteViewModelBriskTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var graph: TestGraph
    private lateinit var vm: RouteViewModel

    private val line = listOf(LatLng(35.0, 139.0), LatLng(35.009, 139.0)) // about 1 km

    private fun route(minutes: Int = 10) = Route(
        Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, minutes), minutes, null, 0,
        listOf(TestFixtures.walk(minutes).copy(polyline = line)), durationSec = minutes * 60,
    )

    @Before fun setUp() {
        graph = TestGraph(ApplicationProvider.getApplicationContext<Application>(), tmp.root, preloadSettings = true)
        graph.awaitSettingsLoaded()
        graph.clockMs = 1_000_000
        vm = graph.routeViewModel()
    }

    @After fun tearDown() = graph.close()

    private fun advance(seconds: Int) {
        graph.clockMs += seconds * 1000L
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds.toLong() + 1))
    }

    @Test fun startingStartsFollowAndTheTimerTogetherAndAnnouncesTheFirstFastPhase() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(vm.follow.value)
        val ui = vm.brisk.value!!
        assertEquals(BriskMode.INTERVAL, ui.mode)
        assertTrue(ui.fast)
        assertEquals(listOf(BriskBuzz.FAST), graph.vibrator.buzzes)
        assertNull(vm.briskResult.value)
    }

    @Test fun phasesSwitchOnTheElapsedClockWithADistinctCue() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        advance(180)
        assertEquals(listOf(BriskBuzz.FAST, BriskBuzz.SLOW), graph.vibrator.buzzes)
        assertEquals(1, vm.brisk.value!!.sets)
        assertEquals(false, vm.brisk.value!!.fast)
    }

    @Test fun endingFollowStopsTheTimerAndShowsTheResultUntilDismissed() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        advance(400)
        vm.stopFollow()
        assertNull(vm.follow.value)
        assertNull(vm.brisk.value)
        val r = vm.briskResult.value!!
        assertEquals(1, r.sets) // 180 s fast, 180 s slow done; the second fast phase is running
        assertEquals(400, r.elapsedSec)
        assertEquals(false, r.arrived)
        // The timer is really off: no more cues, nothing republished.
        val cues = graph.vibrator.buzzes.size
        advance(600)
        assertEquals(cues, graph.vibrator.buzzes.size)
        assertNull(vm.brisk.value)
        vm.dismissBriskResult()
        assertNull(vm.briskResult.value)
    }

    @Test fun plainFollowHasNoTimerAndNoResult() {
        vm.startFollow("t", route())
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.brisk.value)
        vm.stopFollow()
        assertNull(vm.briskResult.value)
    }

    @Test fun startingAPlainFollowDropsAWorkoutAndItsResult() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        vm.stopFollow()
        assertNotNull(vm.briskResult.value)
        vm.startFollow("t", route())
        assertNull(vm.briskResult.value)
        assertNull(vm.brisk.value)
    }

    @Test fun timeAttackShowsTheTargetFromTheRoutesGoogleTime() {
        vm.startBrisk("t", route(minutes = 10), BriskMode.TIME_ATTACK)
        shadowOf(Looper.getMainLooper()).idle()
        val ui = vm.brisk.value!!
        assertEquals(BriskMode.TIME_ATTACK, ui.mode)
        assertEquals(420, ui.targetSec) // 600 s x (1 - 30 %)
        assertNull(ui.aheadSec) // no fix yet
        assertTrue(graph.vibrator.buzzes.isEmpty()) // and no cue for being "behind" before the walk is under way
    }

    @Test fun aRerouteKeepsTheTimerRunning() {
        vm.startBrisk("t", route(), BriskMode.TIME_ATTACK)
        shadowOf(Looper.getMainLooper()).idle()
        advance(60)
        val session = vm.follow.value!!.session
        vm.restartFollow(route(minutes = 12))
        assertTrue(vm.follow.value!!.session != session)
        advance(30)
        val ui = vm.brisk.value!!
        assertEquals(90, ui.elapsedSec)
        // The goal time of the new route (720 s x 0.7) counts from the re-route: 60 s (elapsed) + 504 s.
        assertEquals(60 + 504, ui.targetSec)
    }

    @Test fun theChosenModeIsRememberedForNextTime() {
        vm.startBrisk("t", route(), BriskMode.TIME_ATTACK)
        val deadline = System.currentTimeMillis() + 5_000
        while (graph.controller.settings.value.brisk.mode != BriskMode.TIME_ATTACK && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(BriskMode.TIME_ATTACK, graph.controller.settings.value.brisk.mode)
    }

    @Test fun aFinishedSessionIsSavedAndAShortOneIsNot() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        advance(400)
        vm.stopFollow()
        awaitRecords(1)
        val saved = kotlinx.coroutines.runBlocking { graph.db.briskRecordDao().getAll() }.single()
        assertEquals(400, saved.durationSec)
        assertEquals("INTERVAL", saved.mode)
        assertEquals(1, saved.fastSets)

        vm.dismissBriskResult()
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        advance(30)
        vm.stopFollow()
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, kotlinx.coroutines.runBlocking { graph.db.briskRecordDao().getAll() }.size)
    }

    @Test fun voiceCuesAreOffByDefault() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        advance(180)
        assertEquals(listOf(BriskBuzz.FAST, BriskBuzz.SLOW), graph.vibrator.buzzes)
        assertEquals(0, graph.speaker.prepares) // the engine is not even started
        assertTrue(graph.speaker.cues.isEmpty())
    }

    @Test fun voiceCuesFollowTheVibrationMomentsAndTheEngineIsReleasedWhenTheWalkEnds() {
        kotlinx.coroutines.runBlocking { graph.routePrefs.setBriskVoice(true) }
        val deadline = System.currentTimeMillis() + 5_000
        while (!graph.controller.settings.value.brisk.voice && System.currentTimeMillis() < deadline) Thread.sleep(20)
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, graph.speaker.prepares)
        advance(180)
        advance(180)
        assertEquals(listOf(BriskBuzz.FAST, BriskBuzz.SLOW, BriskBuzz.FAST), graph.vibrator.buzzes)
        assertEquals(
            listOf(BriskVoiceCue(BriskVoiceKind.FAST), BriskVoiceCue(BriskVoiceKind.SLOW), BriskVoiceCue(BriskVoiceKind.FAST_AFTER_SETS, sets = 1)),
            graph.speaker.cues,
        )
        vm.stopFollow()
        assertFalse(graph.speaker.prepared)
        val spoken = graph.speaker.cues.size
        advance(600)
        assertEquals(spoken, graph.speaker.cues.size)
    }

    private fun awaitRecords(n: Int) {
        repeat(50) {
            shadowOf(Looper.getMainLooper()).idle()
            if (kotlinx.coroutines.runBlocking { graph.db.briskRecordDao().getAll() }.size >= n) return
            Thread.sleep(50)
        }
    }
}

package io.github.nianztianp.yurusaka.ui

import android.Manifest
import android.app.Application
import android.app.Notification
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.walk.BriskBuzz
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskUi
import io.github.nianztianp.yurusaka.service.BriskNotice
import io.github.nianztianp.yurusaka.service.BriskNotifications
import io.github.nianztianp.yurusaka.service.BriskWalkService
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

/**
 * 快走 pocket mode (issue #7): the walk runs in the app-scoped `BriskRunner`, which starts the location foreground service with the
 * walk and stops it when the walk ends; the notification's actions pause, resume and stop it; fixes delivered with the screen off
 * (no UI involved) still end the walk at the goal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class BriskRunnerTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var app: Application
    private lateinit var graph: TestGraph
    private lateinit var vm: RouteViewModel

    private val start = LatLng(35.0, 139.0)
    private val goal = LatLng(35.009, 139.0)
    private val line = listOf(start, goal) // about 1 km

    private fun route(minutes: Int = 10) = Route(
        Provider.GOOGLE_WALK, TestFixtures.at(8, 0), TestFixtures.at(8, minutes), minutes, null, 0,
        listOf(TestFixtures.walk(minutes).copy(polyline = line)), durationSec = minutes * 60,
    )

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        graph = TestGraph(app, tmp.root, preloadSettings = true)
        graph.awaitSettingsLoaded()
        graph.clockMs = 1_000_000
        vm = graph.routeViewModel()
    }

    @After fun tearDown() = graph.close()

    private fun grantLocation() = shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun advance(seconds: Int) {
        graph.clockMs += seconds * 1000L
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds.toLong() + 1))
    }

    private fun fix(p: LatLng) {
        graph.fixes.tryEmit(p)
        idle()
    }

    private fun startedServices() = generateSequence { shadowOf(app).nextStartedService }.toList()

    private fun stoppedServices() = generateSequence { shadowOf(app).nextStoppedService }.toList()

    @Test fun startingAWorkoutStartsTheLocationServiceAndFinishingStopsIt() {
        grantLocation()
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        val started = startedServices().single()
        assertEquals(BriskWalkService::class.java.name, started.component?.className)
        assertEquals(BriskWalkService.ACTION_START, started.action)
        assertTrue(graph.runner.isForeground)
        assertTrue(stoppedServices().isEmpty())

        advance(120)
        vm.stopFollow()
        assertEquals(BriskWalkService::class.java.name, stoppedServices().single().component?.className)
        assertFalse(graph.runner.isForeground)
        assertNotNull(vm.briskResult.value)
    }

    @Test fun plainFollowNeverStartsTheService() {
        grantLocation()
        vm.startFollow("t", route())
        idle()
        assertTrue(startedServices().isEmpty())
        assertEquals(0, graph.foreground.starts)
        vm.stopFollow()
        assertEquals(0, graph.foreground.stops)
        assertNull(graph.runner.running.value)
    }

    @Test fun withoutLocationPermissionTheTimerRunsInTheAppOnlyAsBefore() {
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        assertEquals(0, graph.foreground.starts)
        assertTrue(startedServices().isEmpty())
        advance(10)
        assertEquals(10, vm.brisk.value!!.elapsedSec)
        assertNull(vm.briskNotice.value)
    }

    @Test fun aRefusedForegroundStartKeepsTheWalkGoingAndLeavesAHint() {
        grantLocation()
        graph.foreground.foregroundAllowed = false
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        assertEquals(BriskNotice.NO_BACKGROUND, vm.briskNotice.value)
        assertFalse(graph.runner.isForeground)
        advance(5)
        assertEquals(5, vm.brisk.value!!.elapsedSec)
        vm.dismissBriskNotice()
        assertNull(vm.briskNotice.value)
        // A promotion refused inside the service ends the same way.
        graph.foreground.foregroundAllowed = true
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        assertTrue(graph.runner.isForeground)
        graph.runner.onForegroundFailed()
        assertEquals(BriskNotice.NO_BACKGROUND, vm.briskNotice.value)
        assertNotNull(vm.brisk.value)
    }

    @Test fun fixesWithTheScreenOffEndTheWalkAtTheGoalAndStopTheService() {
        grantLocation()
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        startedServices()
        advance(60)
        fix(start)
        advance(150) // fixes keep coming (less than 3 min apart, else the no-fix pause would cut time)
        fix(LatLng(35.003, 139.0))
        advance(150)
        fix(LatLng(35.006, 139.0))
        advance(150)
        // At the goal: the runner ends the walk by itself (ArrivalTracker), no UI involved.
        fix(goal)
        val r = vm.briskResult.value!!
        assertTrue(r.arrived)
        assertEquals(510, r.elapsedSec)
        assertNull(vm.brisk.value)
        assertNull(graph.runner.running.value)
        assertEquals(1, stoppedServices().size)
        // Follow mode itself goes on (the banner says 到着 from its own rule); only the walk ended.
        assertNotNull(vm.follow.value)
        awaitRecords(1)
    }

    @Test fun notificationActionsPauseResumeAndStop() {
        grantLocation()
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        advance(100)

        val running = BriskNotifications.build(app, vm.brisk.value)
        assertEquals(listOf(BriskWalkService.ACTION_PAUSE, BriskWalkService.ACTION_STOP), actions(running))
        assertEquals(listOf("一時停止", "終了"), running.actions.map { it.title.toString() })
        assertTrue(running.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(running.contentIntent)

        BriskWalkService.handle(graph.runner, BriskWalkService.ACTION_PAUSE)
        assertTrue(vm.brisk.value!!.userPaused)
        val buzzes = graph.vibrator.buzzes.toList()
        advance(300) // would be the slow phase at 180 s
        assertEquals(100, vm.brisk.value!!.elapsedSec)
        assertEquals(buzzes, graph.vibrator.buzzes)
        val paused = BriskNotifications.build(app, vm.brisk.value)
        assertEquals(listOf(BriskWalkService.ACTION_RESUME, BriskWalkService.ACTION_STOP), actions(paused))
        assertEquals("⏱ 1:40 · 一時停止中", BriskNotifications.text(app, vm.brisk.value!!))

        BriskWalkService.handle(graph.runner, BriskWalkService.ACTION_RESUME)
        assertFalse(vm.brisk.value!!.userPaused)
        advance(80)
        assertEquals(listOf(BriskBuzz.FAST, BriskBuzz.SLOW), graph.vibrator.buzzes)

        startedServices()
        BriskWalkService.handle(graph.runner, BriskWalkService.ACTION_STOP)
        idle()
        val r = vm.briskResult.value!!
        assertEquals(180, r.elapsedSec)
        assertFalse(r.arrived)
        // 終了 in the notification ends follow mode too, and the service.
        assertNull(vm.follow.value)
        assertEquals(1, stoppedServices().size)
        // A stale action after the end does nothing.
        BriskWalkService.handle(graph.runner, BriskWalkService.ACTION_PAUSE)
        assertNull(vm.brisk.value)
    }

    @Test fun theBannerButtonTogglesTheSamePause() {
        vm.startBrisk("t", route(), BriskMode.TIME_ATTACK)
        idle()
        advance(30)
        vm.toggleBriskPause()
        assertTrue(vm.brisk.value!!.userPaused)
        advance(60)
        vm.toggleBriskPause()
        advance(10)
        assertEquals(40, vm.brisk.value!!.elapsedSec)
    }

    @Test fun notificationTextIsTheBannerLine() {
        assertEquals("速く 2:10 · ⏱ 8:12 · 2セット", BriskNotifications.text(app, BriskUi(BriskMode.INTERVAL, 492, fast = true, phaseRemainingSec = 130, sets = 2)))
        assertEquals("⏱ 3:12 · 目標 7:00 · +15秒 先行", BriskNotifications.text(app, BriskUi(BriskMode.TIME_ATTACK, 192, targetSec = 420, aheadSec = 15)))
        assertEquals("⏱ 8:12 · 位置が取れていません（一時停止中）", BriskNotifications.text(app, BriskUi(BriskMode.INTERVAL, 492, paused = true)))
    }

    @Test fun aNewViewModelPicksUpAWalkThatWentOnInTheBackground() {
        grantLocation()
        vm.startBrisk("t", route(), BriskMode.INTERVAL)
        idle()
        advance(20)
        val again = graph.routeViewModel()
        assertEquals("t", again.follow.value?.tabId)
        assertEquals(20, again.brisk.value!!.elapsedSec)
    }

    private fun actions(n: Notification): List<String?> = n.actions.map { shadowOf(it.actionIntent).savedIntent.action }

    private fun awaitRecords(n: Int) {
        repeat(50) {
            idle()
            if (kotlinx.coroutines.runBlocking { graph.db.briskRecordDao().getAll() }.size >= n) return
            Thread.sleep(50)
        }
        assertEquals(n, kotlinx.coroutines.runBlocking { graph.db.briskRecordDao().getAll() }.size)
    }
}

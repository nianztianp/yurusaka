package io.github.nianztianp.yurusaka.service

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.isWalk
import io.github.nianztianp.yurusaka.core.model.toRef
import io.github.nianztianp.yurusaka.core.places.PlaceStorage
import io.github.nianztianp.yurusaka.core.route.walk.ArrivalTracker
import io.github.nianztianp.yurusaka.core.route.walk.BriskHistory
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskResult
import io.github.nianztianp.yurusaka.core.route.walk.BriskSession
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
import io.github.nianztianp.yurusaka.core.route.walk.BriskUi
import io.github.nianztianp.yurusaka.core.route.walk.BriskVoice
import io.github.nianztianp.yurusaka.core.route.walk.FollowProgress
import io.github.nianztianp.yurusaka.core.route.walk.FollowState
import io.github.nianztianp.yurusaka.core.route.walk.NamedPoint
import io.github.nianztianp.yurusaka.core.route.walk.NearbyNaming
import io.github.nianztianp.yurusaka.core.route.walk.TimeAttackPlan
import io.github.nianztianp.yurusaka.core.route.walk.toRecord
import io.github.nianztianp.yurusaka.core.route.walk.walkLeg
import io.github.nianztianp.yurusaka.data.local.BriskRecordRepository
import io.github.nianztianp.yurusaka.data.local.UserDataRepository
import io.github.nianztianp.yurusaka.platform.haptics.BriskVibrator
import io.github.nianztianp.yurusaka.platform.haptics.ElapsedClock
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import io.github.nianztianp.yurusaka.platform.voice.BriskSpeaker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The 快走 that is running: which tab and route it belongs to (the route changes on a re-route). */
data class BriskRun(val tabId: String, val route: Route, val mode: BriskMode)

/** A short hint the map screen shows once (Japanese text in `strings.xml`). */
enum class BriskNotice {
    /** The foreground service could not start: the walk runs in the app only and may stop with the screen off. */
    NO_BACKGROUND,
}

/**
 * The live 快走 (`docs/BRISK_WALK.md`, "Pocket mode"): the session, arrival detection, the 1 s ticker, the location fixes that
 * feed them, the vibration / voice cues and saving the record. App-scoped (Hilt singleton, main thread), so it keeps running
 * when the screen is off or the activity is gone; [BriskForeground] keeps the process in the foreground meanwhile (a location
 * foreground service with a notification, started only when location permission is granted). `RouteViewModel` delegates to it
 * and the UI observes [brisk] / [result]. Memory only: process death ends the walk without a record.
 *
 * Follow mode without a 快走 never touches this class.
 */
@Singleton
class BriskRunner @Inject constructor(
    private val location: LocationProvider,
    private val vibrator: BriskVibrator,
    private val speaker: BriskSpeaker,
    private val clock: ElapsedClock,
    private val records: BriskRecordRepository,
    private val userData: UserDataRepository,
    private val foreground: BriskForeground,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The location fixes while a 快走 runs; replaceable in tests (Robolectric has no fused provider). */
    internal var fixes: () -> Flow<LatLng> = { location.updates() }

    private var session: BriskSession? = null
    private var arrival = ArrivalTracker()
    private var progress: FollowProgress? = null
    private var lastState: FollowState? = null
    private var tickJob: Job? = null
    private var fixJob: Job? = null
    private var inForeground = false
    private var startedAt = 0L
    private var from: String? = null
    private var to: String? = null
    private var fromAt: LatLng? = null
    private var toAt: LatLng? = null

    private val _running = MutableStateFlow<BriskRun?>(null)

    /** The running 快走, or null. */
    val running: StateFlow<BriskRun?> = _running

    private val _brisk = MutableStateFlow<BriskUi?>(null)

    /** The running 快走 as the banner and the notification show it (one snapshot per second and per fix), or null. */
    val brisk: StateFlow<BriskUi?> = _brisk

    private val _result = MutableStateFlow<BriskResult?>(null)

    /** The result card after arrival or 終了, until dismissed. */
    val result: StateFlow<BriskResult?> = _result

    private val _notice = MutableStateFlow<BriskNotice?>(null)
    val notice: StateFlow<BriskNotice?> = _notice

    private val _stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** 終了 pressed in the notification: the walk has ended, follow mode should end too. */
    val stopRequests: SharedFlow<Unit> = _stopRequests

    /** True while the foreground service holds the walk (location permission granted and the start was allowed). */
    val isForeground: Boolean get() = inForeground

    /**
     * Starts a 快走 on [route] (follow mode is started by the caller at the same moment). The settings are read once. With location
     * permission, the fixes are collected here and the foreground service is started; without it the timer simply runs, as before.
     * [fromKey] / [toKey]: the route ends as `gp:<place id>` keys (PlaceStorage), null for 現在地 and pins.
     */
    fun start(tabId: String, route: Route, settings: BriskSettings, fromKey: String?, toKey: String?) {
        if (!route.provider.isWalk) return
        val walk = route.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
        discard()
        val mode = settings.mode
        val p = FollowProgress(walk.polyline, walk.steps, walk.stops)
        progress = p
        lastState = null
        val plan = if (mode == BriskMode.TIME_ATTACK) plan(route, p.totalM, settings.goal) else null
        session = BriskSession(mode, settings, clock.nowMs(), plan)
        arrival = ArrivalTracker()
        // Voice cues: the engine starts now (asynchronously) so that the first cue can be spoken; released when the walk ends.
        if (settings.voice) speaker.prepare()
        startedAt = System.currentTimeMillis()
        from = fromKey
        to = toKey
        fromAt = walk.polyline.firstOrNull()
        toAt = walk.polyline.lastOrNull()
        _running.value = BriskRun(tabId, route, mode)
        tickJob = scope.launch {
            while (true) {
                publish()
                delay(TICK_MS)
            }
        }
        if (location.hasPermission()) {
            fixJob = scope.launch { fixes().collect { onFix(it) } }
            inForeground = foreground.start()
            if (!inForeground) _notice.value = BriskNotice.NO_BACKGROUND
        }
    }

    /** 経由する / 迂回 in follow mode: the walk continues on [route] (タイム挑戦 carries the lead, see [BriskSession.reroute]). */
    fun reroute(route: Route) {
        val s = session ?: return
        val walk = route.legs.filterIsInstance<Leg.Walk>().firstOrNull() ?: return
        val p = FollowProgress(walk.polyline, walk.steps, walk.stops)
        progress = p
        s.reroute(clock.nowMs(), plan(route, p.totalM, s.settings.goal))
        _running.value = _running.value?.copy(route = route)
        publish()
    }

    /** One location fix (from [fixes]). Arrival near the goal ([ArrivalTracker]) ends the walk; the time counts up to the first moment near it. */
    internal fun onFix(position: LatLng) {
        val s = session ?: return
        val p = progress ?: return
        val state = p.update(position) ?: return
        lastState = state
        val now = clock.nowMs()
        s.onProgress(now, state.alongM)
        val end = _running.value?.route?.walkLeg()?.polyline?.lastOrNull()
        val arrived = end?.let { arrival.onFix(position, it, state, now) }
        if (arrived != null) finish(arrived = true, arrived.atMs, state.totalM) else publish()
    }

    /** 一時停止 (notification or banner). */
    fun pause() {
        val s = session ?: return
        s.pause(clock.nowMs())
        publish()
    }

    /** 再開. */
    fun resume() {
        val s = session ?: return
        s.resume(clock.nowMs())
        publish()
    }

    fun togglePause() {
        if (session?.userPaused == true) resume() else pause()
    }

    /** 終了 (in the app, or follow ended): within 100 m of the goal it counts as arrival ([ArrivalTracker.onStop]). No-op without a walk. */
    fun stop() {
        session ?: return
        val near = arrival.onStop(clock.nowMs())
        if (near != null) finish(arrived = true, near.atMs, lastState?.totalM ?: progress?.totalM) else finish(arrived = false)
    }

    /** 終了 in the notification: [stop], then asks the app to end follow mode too ([stopRequests]). */
    fun stopFromNotification() {
        if (session == null) return
        stop()
        _stopRequests.tryEmit(Unit)
    }

    /** Drops the walk and its result without saving (a new plain follow, a new 快走). */
    fun discard() {
        endSession()
        _result.value = null
    }

    fun dismissResult() {
        _result.value = null
    }

    fun dismissNotice() {
        _notice.value = null
    }

    /** The foreground service could not be promoted (see `BriskWalkService`): the walk goes on in the app only. */
    fun onForegroundFailed() {
        if (!inForeground) return
        inForeground = false
        if (session != null) _notice.value = BriskNotice.NO_BACKGROUND
    }

    private fun plan(route: Route, totalM: Int, goal: Double) =
        TimeAttackPlan(totalM.toDouble(), route.durationSec ?: (route.durationMin * 60), goal, route.walkLeg()?.slope)

    private fun publish() {
        val s = session ?: return
        val update = s.update(clock.nowMs())
        _brisk.value = update.ui
        if (s.settings.vibrate) update.buzzes.forEach(vibrator::vibrate)
        // Spoken at exactly the vibration moments (independent of the vibration setting); silent without a Japanese voice.
        if (s.settings.voice) BriskVoice.cuesFor(update).forEach(speaker::speak)
    }

    private fun finish(arrived: Boolean, atMs: Long? = null, endAlongM: Int? = null) {
        val s = session ?: return
        val r = s.finish(clock.nowMs(), arrived, atMs, endAlongM)
        endSession()
        _result.value = r
        save(r)
    }

    /** Stops the ticker, the fixes, the voice engine and the foreground service. */
    private fun endSession() {
        tickJob?.cancel()
        tickJob = null
        fixJob?.cancel()
        fixJob = null
        session = null
        progress = null
        lastState = null
        _brisk.value = null
        _running.value = null
        speaker.shutdown()
        if (inForeground) foreground.stop()
        inForeground = false
    }

    /**
     * Saves the finished walk in Room (under a minute is skipped) and marks the card 「自己ベスト更新！」 when a タイム挑戦 beats the
     * earlier best of the same route pair. A failure only means no record.
     */
    private fun save(result: BriskResult) {
        if (!BriskHistory.shouldSave(result.elapsedSec)) return
        val startedAt = startedAt
        val from = from
        val to = to
        val fromAt = fromAt
        val toAt = toAt
        scope.launch {
            try {
                withContext(NonCancellable) {
                    val known = if ((from == null && fromAt != null) || (to == null && toAt != null)) knownPoints() else null
                    val record = result.toRecord(
                        startedAt,
                        from ?: fromAt?.let { known?.let { k -> NearbyNaming.resolve(it, k.first, k.second) } },
                        to ?: toAt?.let { known?.let { k -> NearbyNaming.resolve(it, k.first, k.second) } },
                    )
                    val best = BriskHistory.beatsPreviousBest(records.all(), record)
                    records.add(record)
                    if (best) _result.value = _result.value?.takeIf { it === result }?.copy(newBest = true) ?: _result.value
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    /** My places, and (favourites + named ends of recent routes), as already stored: no network. */
    private suspend fun knownPoints(): Pair<List<NamedPoint>, List<NamedPoint>> {
        val mine = userData.myPlaces.first().map { NamedPoint(it.label, it.coord) }
        // Favourites and route ends are Google places: named by `gp:<place id>`, never by Google's name (see PlaceStorage).
        val fav = userData.favoriteList.first().filter { !PlaceStorage.isStub(it.toRef()) }
            .map { NamedPoint(PlaceStorage.placeKey(it.toRef()) ?: it.name, it.coord) }
        val ends = userData.routeHistory.first().flatMap { listOf(it.request.from, it.request.to) }
            .mapNotNull { e ->
                (e as? RouteEndpoint.AtPlace)?.ref?.takeIf { it.placeId != null && it.name.isNotEmpty() }
                    ?.let { NamedPoint(PlaceStorage.placeKey(it)!!, it.coord) }
            }
        return mine to (fav + ends)
    }

    /** Tests: stops everything this runner launched. */
    internal fun close() {
        endSession()
        scope.cancel()
    }

    internal val job: Job get() = scope.coroutineContext[Job]!!

    private companion object {
        const val TICK_MS = 1_000L
    }
}

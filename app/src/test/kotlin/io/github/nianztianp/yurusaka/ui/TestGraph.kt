package io.github.nianztianp.yurusaka.ui

import okhttp3.HttpUrl.Companion.toHttpUrl
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import io.github.nianztianp.yurusaka.data.google.PlacesApi
import io.github.nianztianp.yurusaka.data.google.PlacesRepository
import io.github.nianztianp.yurusaka.data.google.RoutesApi
import io.github.nianztianp.yurusaka.data.local.AesGcmSecretCipher
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.ApiKeys
import io.github.nianztianp.yurusaka.data.local.YurusakaDatabase
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.data.local.TabRepository
import io.github.nianztianp.yurusaka.data.local.UserDataRepository
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRepository
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import io.github.nianztianp.yurusaka.ui.map.MapRequests
import io.github.nianztianp.yurusaka.ui.map.MapViewModel
import io.github.nianztianp.yurusaka.ui.route.AlongRouteController
import io.github.nianztianp.yurusaka.ui.route.RouteController
import io.github.nianztianp.yurusaka.ui.route.RouteViewModel
import io.github.nianztianp.yurusaka.ui.tabs.TabsViewModel
import kotlinx.coroutines.CoroutineScope
import android.os.Looper
import androidx.lifecycle.ViewModel
import org.robolectric.Shadows.shadowOf
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import javax.crypto.KeyGenerator

/**
 * The app's object graph built by hand on an in-memory Room database and a temp DataStore, for Robolectric tests
 * (Hilt itself is not involved). The Google key is set, so nothing reports "key missing"; no test makes a network call.
 */
class TestGraph(private val context: Context, dir: File, googleKey: String = "test-google-key", preloadSettings: Boolean = false) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db: YurusakaDatabase = Room.inMemoryDatabaseBuilder(context, YurusakaDatabase::class.java).allowMainThreadQueries().build()
    private val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(dir, "settings.preferences_pb") })
    private val fixedKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    val settings = SettingsRepository(store, AesGcmSecretCipher({ fixedKey }))
    val keys = ApiKeyProvider(ApiKeys(googleMaps = googleKey), settings, scope)
    /**
     * Stands in for Google Place Details: saved Google places are stored as their place id only (PlaceStorage), so a test
     * that saves one and reads it back needs its data here. Pre-filled with the [UiFixtures] place; tests may add more.
     */
    val knownPlaces = java.util.concurrent.ConcurrentHashMap<String, io.github.nianztianp.yurusaka.core.model.PlaceRef>().apply {
        UiFixtures.place().let { put(it.id, io.github.nianztianp.yurusaka.core.model.PlaceRef(it.id, it.name, it.location, it.address, it.primaryTypeLabel)) }
    }
    val hydrator = object : io.github.nianztianp.yurusaka.core.places.PlaceHydrator {
        override fun cached(placeIds: Set<String>) = placeIds.mapNotNull { id -> knownPlaces[id]?.let { id to it } }.toMap()
        override suspend fun fetch(placeIds: Set<String>) = cached(placeIds)
    }
    val userData = UserDataRepository(db.labeledPlaceDao(), db.favoriteDao(), db.placeListDao(), db.searchHistoryDao(), db.routeHistoryDao(), hydrator)
    val requestLog = RequestLogRepository(db.requestLogDao(), scope)
    val mapRequests = MapRequests()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val client = OkHttpClient()
    private val location = LocationProvider(context)
    private val places = PlacesRepository(PlacesApi(client, json))
    val routePrefs = RouteSettingsRepository(store)

    /**
     * DataStore 1.1.7 can lose a write that lands while a collector is still subscribing (the collector then keeps the old value
     * for good; reproduced in isolation). [controller] subscribes to the settings in its constructor, so a test that writes a
     * setting right away must first wait until those collectors have their first value: with [preloadSettings] a marker value is
     * stored BEFORE the controller exists, and [awaitSettingsLoaded] waits until `controller.settings` shows it (the combine only
     * emits once every source has delivered), so the later write cannot race the subscription.
     */
    private val preloaded = if (preloadSettings) kotlinx.coroutines.runBlocking { routePrefs.setTransitSuggestMin(PRELOAD_TRANSIT_MIN) } else Unit
    val controller = RouteController(
        RoutesApi(client, json), io.github.nianztianp.yurusaka.data.valhalla.ValhallaApi(client, json, { "http://localhost:1/route".toHttpUrl() }, "test"), io.github.nianztianp.yurusaka.core.route.walk.ElevationSource { pts -> pts.map { null } }, location, keys, routePrefs, scope, hydrator,
    )

    val along = AlongRouteController(places, keys, routePrefs, scope)

    /** See [preloadSettings]. */
    fun awaitSettingsLoaded() = kotlinx.coroutines.runBlocking {
        kotlinx.coroutines.withTimeout(10_000) { controller.settings.first { it.transitSuggestMin == PRELOAD_TRANSIT_MIN } }
    }

    private val viewModels = mutableListOf<ViewModel>()
    private fun <T : ViewModel> track(vm: T): T = vm.also { viewModels += it }

    fun tabsViewModel() = track(TabsViewModel(context.applicationContext, places, keys, location, TabRepository(db.tabDao(), hydrator), userData, controller, mapRequests))
    fun mapViewModel() = track(MapViewModel(settings, location))
    val vibrator = FakeBriskVibrator()
    val speaker = FakeBriskSpeaker()
    var clockMs = 0L
    private val clock = io.github.nianztianp.yurusaka.platform.haptics.ElapsedClock { clockMs }
    /** Records the foreground-service calls; [foregroundAllowed] = false plays a start refused by Android. */
    val foreground = RecordingBriskForeground(io.github.nianztianp.yurusaka.service.AndroidBriskForeground(context))
    val runner = io.github.nianztianp.yurusaka.service.BriskRunner(
        location, vibrator, speaker, clock, io.github.nianztianp.yurusaka.data.local.BriskRecordRepository(db.briskRecordDao(), hydrator), userData, foreground,
    ).also { r ->
        // Robolectric has no fused location provider: tests push fixes with `runner.onFix` (or [fixes]).
        r.fixes = { fixes }
    }
    val fixes = kotlinx.coroutines.flow.MutableSharedFlow<io.github.nianztianp.yurusaka.core.model.LatLng>(extraBufferCapacity = 64)
    fun routeViewModel() = track(RouteViewModel(controller, along, places, location, runner))

    /**
     * Stops every collector, THEN closes the database. A Room query still running when the pool closes would throw "connection pool has
     * been closed" in a coroutine nobody awaits and fail whichever test happens to be running. Call it after the Compose rule has
     * disposed its content (see the rule order in the tests that compose a screen).
     */
    fun close() {
        val vmJobs = viewModels.mapNotNull { it.viewModelScope.coroutineContext[Job] } + runner.job
        vmJobs.forEach { it.cancel() }
        val job = scope.coroutineContext[Job]!!
        job.cancel()
        // The ViewModel scopes run on the (Robolectric) main looper, which is this thread: pump it while waiting instead of blocking it.
        val deadline = System.nanoTime() + 10_000_000_000L
        while ((vmJobs + job).any { !it.isCompleted }) {
            check(System.nanoTime() < deadline) { "collectors did not stop" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.yield()
        }
        db.close()
    }

    private companion object {
        const val PRELOAD_TRANSIT_MIN = 35
    }
}

/** Passes the calls to the real starter (so Robolectric sees the service intents) and counts them. */
class RecordingBriskForeground(private val real: io.github.nianztianp.yurusaka.service.BriskForeground) : io.github.nianztianp.yurusaka.service.BriskForeground {
    var foregroundAllowed = true
    var starts = 0
    var stops = 0
    override fun start(): Boolean {
        starts++
        return foregroundAllowed && real.start()
    }
    override fun stop() {
        stops++
        real.stop()
    }
}

/** Records the cues instead of vibrating. */
class FakeBriskVibrator : io.github.nianztianp.yurusaka.platform.haptics.BriskVibrator {
    val buzzes = mutableListOf<io.github.nianztianp.yurusaka.core.route.walk.BriskBuzz>()
    override fun vibrate(buzz: io.github.nianztianp.yurusaka.core.route.walk.BriskBuzz) { buzzes += buzz }
}

/** Records the spoken cues and the engine lifetime instead of talking. */
class FakeBriskSpeaker : io.github.nianztianp.yurusaka.platform.voice.BriskSpeaker {
    val cues = mutableListOf<io.github.nianztianp.yurusaka.core.route.walk.BriskVoiceCue>()
    var prepared = false
    var prepares = 0
    var shutdowns = 0
    override fun prepare() { prepared = true; prepares++ }
    override fun speak(cue: io.github.nianztianp.yurusaka.core.route.walk.BriskVoiceCue) { if (prepared) cues += cue }
    override fun shutdown() { prepared = false; shutdowns++ }
}

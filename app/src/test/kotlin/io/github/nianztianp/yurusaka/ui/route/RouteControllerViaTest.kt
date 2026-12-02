package io.github.nianztianp.yurusaka.ui.route

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.route.PatternKeys
import io.github.nianztianp.yurusaka.core.route.along.ViaStop
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import io.github.nianztianp.yurusaka.data.google.RoutesApi
import io.github.nianztianp.yurusaka.data.local.AesGcmSecretCipher
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.ApiKeys
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import javax.crypto.KeyGenerator

/**
 * 経由する through [RouteController]: a stop re-routes the Google walk (one Routes request, stops ordered along the
 * base route), ✕ re-routes again, a failure keeps the old route, and the request / selected row never change.
 */
@RunWith(RobolectricTestRunner::class)
class RouteControllerViaTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var controller: RouteController

    private val from = LatLng(35.0, 139.0)
    private val to = LatLng(35.0, 139.01)
    private val tab = "t1"
    private val early = ViaStop("p-early", "まいばすけっと", LatLng(35.0002, 139.003))
    private val late = ViaStop("p-late", "カフェ", LatLng(35.0001, 139.007))
    private val routesBodies = ArrayList<String>()
    @Volatile private var routesFail = false
    private val valhallaRequests = ArrayList<RecordedRequest>()
    @Volatile private var valhallaCode = 200
    private val viaPoint = LatLng(35.0004, 139.005)

    private fun enc(vararg p: LatLng) = PolylineCodec.encode(p.toList()).replace("\\", "\\\\")

    private fun step(m: Int, a: LatLng, b: LatLng) =
        """{"distanceMeters":$m,"staticDuration":"${m}s","polyline":{"encodedPolyline":"${enc(a, b)}"},"navigationInstruction":{"maneuver":"STRAIGHT","instructions":"直進"}}"""

    /** The Routes answer for the request body: the plain walk, or one leg per intermediate. */
    private fun routesAnswer(body: String): String {
        val stops = Regex("\"intermediates\":\\[(.*?)\\],\"travelMode\"").find(body)?.let {
            Regex("\"longitude\":([0-9.]+)").findAll(it.groupValues[1]).map { m -> m.groupValues[1].toDouble() }.toList()
        }.orEmpty()
        val pts = listOf(from) + stops.map { lng -> if (lng < 139.005) early.coord else late.coord } + to
        val legs = pts.zipWithNext().joinToString(",") { (a, b) -> """{"steps":[${step(400, a, b)}]}""" }
        return """{"routes":[{"distanceMeters":${400 * (pts.size - 1)},"duration":"${300 * (pts.size - 1)}s","polyline":{"encodedPolyline":"${enc(*pts.toTypedArray())}"},"legs":[$legs]}]}"""
    }

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath.endsWith("/valhalla/route")) {
                    synchronized(valhallaRequests) { valhallaRequests += request }
                    return if (valhallaCode == 200) MockResponse.Builder().code(200).body(io.github.nianztianp.yurusaka.TestFixtures.resource("valhalla/pedestrian_hill.json")).build()
                    else MockResponse.Builder().code(valhallaCode).body("{}").build()
                }
                if (request.url.encodedPath.contains("computeRoutes")) {
                    val body = request.body!!.utf8()
                    synchronized(routesBodies) { routesBodies += body }
                    return if (routesFail && "intermediates" in body) MockResponse.Builder().code(500).body("{}").build()
                    else MockResponse.Builder().code(200).body(routesAnswer(body)).build()
                }
                return MockResponse.Builder().code(200).body("""{"items":[]}""").build()
            }
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "settings.preferences_pb") })
        val cipherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val settings = SettingsRepository(store, AesGcmSecretCipher({ cipherKey }))
        val keys = ApiKeyProvider(ApiKeys(googleMaps = "test-google-key"), settings, scope)
        val prefs = RouteSettingsRepository(store)
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
        val client = OkHttpClient()
        controller = RouteController(
            RoutesApi(client, json, server.url("/")),
            io.github.nianztianp.yurusaka.data.valhalla.ValhallaApi(client, json, { server.url("/valhalla/route") }, "test"),
            io.github.nianztianp.yurusaka.core.route.walk.ElevationSource { pts -> pts.map { null } },
            LocationProvider(context),
            keys,
            prefs,
            scope,
        )
    }

    @After fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun searchedTab() = runBlocking {
        val request = RouteRequest(
            from = RouteEndpoint.AtPlace(PlaceRef("p-from", "出発", from)),
            to = RouteEndpoint.AtPlace(PlaceRef("p-to", "到着", to)),
            time = RouteTime(RouteTimeMode.NOW),
            chosenPatternKey = PatternKeys.WALK,
        )
        controller.onRouteRequested(tab, request)
        withTimeout(10_000) { controller.states.first { it[tab]?.status == RouteStatus.LOADED } }
    }

    private fun awaitIdle(): TabRouteState = runBlocking {
        withTimeout(10_000) { controller.states.first { it[tab]?.viaLoading == false } }[tab]!!
    }

    private fun waitFor(check: (TabRouteState) -> Boolean): TabRouteState = runBlocking {
        withTimeout(10_000) { controller.states.first { it[tab]?.let(check) == true } }[tab]!!
    }

    private fun stops(s: TabRouteState) = (s.walk!!.legs.single() as Leg.Walk).stops.map { it.name }

    @Test fun addingStopsReRoutesTheWalkInOrderAlongTheRoute() {
        searchedTab()
        val before = controller.states.value[tab]!!
        assertTrue(before.viaStops.isEmpty())

        controller.addStop(tab, late)
        val one = waitFor { it.viaStops.size == 1 && !it.viaLoading }
        assertEquals(listOf("カフェ"), stops(one))
        // The later stop was added first, the earlier one second: the walk still goes early -> late.
        controller.addStop(tab, early)
        val two = waitFor { it.viaStops.size == 2 && !it.viaLoading }

        assertEquals(listOf("p-early", "p-late"), two.viaStops.map { it.id })
        assertEquals(listOf("まいばすけっと", "カフェ"), stops(two))
        // Selection, request and base route are untouched; the stops are not in the request.
        assertEquals(PatternKeys.WALK, two.selectedKey)
        assertEquals(before.request, two.request)
        assertSame(before.baseWalk, two.baseWalk)
        assertFalse(two.viaFailed)
        val last = synchronized(routesBodies) { routesBodies.last() }
        assertTrue(last.indexOf("139.003") in 0 until last.indexOf("139.007"))
    }

    @Test fun removingAStopReRoutesAndTheLastOneRestoresTheBaseRoute() {
        searchedTab()
        controller.addStop(tab, early)
        waitFor { it.viaStops.size == 1 && !it.viaLoading }
        controller.addStop(tab, late)
        waitFor { it.viaStops.size == 2 && !it.viaLoading }
        val requests = synchronized(routesBodies) { routesBodies.size }

        controller.removeStop(tab, "p-early")
        val one = waitFor { it.viaStops.size == 1 && !it.viaLoading }
        assertEquals(listOf("カフェ"), stops(one))
        assertEquals(requests + 1, synchronized(routesBodies) { routesBodies.size })

        controller.removeStop(tab, "p-late")
        val none = awaitIdle()
        assertTrue(none.viaStops.isEmpty())
        assertSame(none.baseWalk, none.walk)
        assertEquals(PatternKeys.WALK, none.selectedKey)
        assertEquals(requests + 1, synchronized(routesBodies) { routesBodies.size }) // the base route needs no request
    }

    @Test fun aFailedReRouteKeepsTheOldRouteAndSaysSo() {
        searchedTab()
        controller.addStop(tab, early)
        val ok = waitFor { it.viaStops.size == 1 && !it.viaLoading }
        routesFail = true

        controller.addStop(tab, late)
        val failed = waitFor { it.viaFailed && !it.viaLoading }

        assertSame(ok.walk, failed.walk)
        assertEquals(listOf("p-early"), failed.viaStops.map { it.id })
        // The next attempt clears the message.
        routesFail = false
        controller.addStop(tab, late)
        val retried = waitFor { it.viaStops.size == 2 && !it.viaLoading }
        assertFalse(retried.viaFailed)
    }

    @Test fun aNewSearchDropsTheStops() {
        searchedTab()
        controller.addStop(tab, early)
        waitFor { it.viaStops.size == 1 && !it.viaLoading }
        val searchedAt = controller.states.value[tab]!!.searchedAtMs
        Thread.sleep(5)

        controller.research(tab)
        val again = waitFor { it.status == RouteStatus.LOADED && it.searchedAtMs != searchedAt }

        assertTrue(again.viaStops.isEmpty())
        assertSame(again.baseWalk, again.walk)
    }

    // ---- 経由する during follow ------------------------------------------------------------------------------

    @Test fun followViaWalksFromTheLiveFixThroughTheStopsOrderedAlongWhatIsLeft() {
        val here = LatLng(35.0, 139.002)
        val route = runBlocking { controller.walkFrom(here, listOf(late, early), to, listOf(here, to)) }!!

        val body = synchronized(routesBodies) { routesBodies.last() }
        val at = listOf("139.002", "139.01", "139.003", "139.007").map { body.indexOf("\"longitude\":$it") }
        assertTrue(body, at.all { it >= 0 })
        assertEquals(at.sorted(), at) // origin (the live fix), destination, then the stops: early before late
        assertEquals(listOf("まいばすけっと", "カフェ"), (route.legs.single() as Leg.Walk).stops.map { it.name })
        assertEquals(1, synchronized(routesBodies) { routesBodies.size })
        // Only the walk: no tab state is created or changed, and nothing else is requested.
        assertTrue(controller.states.value.isEmpty())
    }

    @Test fun followViaFailureGivesNoRouteSoTheOldOneKeepsBeingFollowed() {
        routesFail = true
        val here = LatLng(35.0, 139.002)
        assertEquals(null, runBlocking { controller.walkFrom(here, listOf(early), to, listOf(here, to)) })
    }

    // ---- 「ここを経由」 (manual via) ---------------------------------------------------------------------------

    @Test fun manualViaMakesASelectedChipAndKeepsTheOtherWalks() {
        searchedTab()
        val before = controller.states.value[tab]!!
        controller.addManualVia(tab, viaPoint)
        val s = waitFor { it.manualVia != null && !it.manualLoading }

        assertTrue(s.manualSelected)
        assertSame(s.manualVia!!.route, s.walk)
        assertEquals(viaPoint, s.manualVia!!.point)
        assertEquals(before.walkOptions, s.walkOptions)
        assertSame(before.baseWalk, s.baseWalk)
        assertEquals(before.walkOptions + s.manualVia!!.route, s.mapWalks)
        assertEquals(before.walkOptions.size, s.mapWalkIndex)
        // One request, a pass-through point (via=true), no stop, request and selected row untouched.
        val last = synchronized(routesBodies) { routesBodies.last() }
        assertTrue(last, last.contains("\"via\":true") && !last.contains("\"via\":false") && last.contains("139.005"))
        assertEquals(before.request, s.request)
        assertTrue(s.viaStops.isEmpty())

        // Picking another chip shows that walk; the manual chip stays and can be selected again.
        controller.selectWalk(tab, 0)
        val base = controller.states.value[tab]!!
        assertFalse(base.manualSelected)
        assertSame(base.baseWalk, base.walk)
        assertEquals(s.manualVia, base.manualVia)
        assertEquals(0, base.mapWalkIndex)
        controller.selectManual(tab)
        assertSame(s.manualVia!!.route, controller.states.value[tab]!!.walk)

        // ✕ drops it.
        controller.removeManualVia(tab)
        val gone = controller.states.value[tab]!!
        assertEquals(null, gone.manualVia)
        assertFalse(gone.manualSelected)
        assertSame(gone.baseWalk, gone.walk)
        assertEquals(gone.walkOptions, gone.mapWalks)
    }

    @Test fun aSecondManualViaReplacesTheFirst() {
        searchedTab()
        controller.addManualVia(tab, viaPoint)
        val first = waitFor { it.manualVia != null && !it.manualLoading }
        val second = LatLng(35.0002, 139.008)
        controller.addManualVia(tab, second)
        val s = waitFor { it.manualVia?.point == second && !it.manualLoading }
        assertEquals(first.walkOptions, s.walkOptions)
        assertTrue(s.manualSelected)
        assertEquals(1, s.mapWalks.size - s.walkOptions.size)
        // A tapped chip other than the manual one, then a new via: selected again.
        controller.selectWalk(tab, 0)
        controller.addManualVia(tab, viaPoint)
        assertTrue(waitFor { it.manualVia?.point == viaPoint && !it.manualLoading }.manualSelected)
    }

    @Test fun manualViaKeepsTheStopsAndPutsItselfInOrderAlongTheRoute() {
        searchedTab()
        controller.addStop(tab, late)
        waitFor { it.viaStops.size == 1 && !it.viaLoading }
        controller.addStop(tab, early)
        waitFor { it.viaStops.size == 2 && !it.viaLoading }

        controller.addManualVia(tab, viaPoint)
        val s = waitFor { it.manualVia != null && !it.manualLoading }
        assertEquals(listOf("p-early", "p-late"), s.manualVia!!.stops.map { it.id })
        assertEquals(listOf("p-early", "p-late"), s.shownStops.map { it.id })
        assertEquals(listOf("まいばすけっと", "カフェ"), stops(s))
        // Early stop (139.003), the via point (139.005), late stop (139.007); stops are real stops, the point is not.
        val body = synchronized(routesBodies) { routesBodies.last() }
        val order = listOf("139.003", "139.005", "139.007").map { body.indexOf("\"longitude\":$it") }
        assertTrue(body, order.all { it >= 0 } && order == order.sorted())
        assertEquals(2, Regex("\"via\":false").findAll(body).count())
        assertEquals(1, Regex("\"via\":true").findAll(body).count())
        // The walk with only the stops is still there for the other chips.
        assertEquals(listOf("p-early", "p-late"), s.viaStops.map { it.id })
    }

    @Test fun stopsChangedOnTheManualRouteKeepTheViaPoint() {
        searchedTab()
        controller.addManualVia(tab, viaPoint)
        waitFor { it.manualVia != null && !it.manualLoading }

        controller.addStop(tab, late)
        val s = waitFor { it.manualVia?.stops?.size == 1 && !it.manualLoading && !it.viaLoading }
        assertEquals(viaPoint, s.manualVia!!.point)
        assertEquals(listOf("カフェ"), stops(s))
        assertTrue(s.viaStops.isEmpty()) // the plain walks are untouched
        val body = synchronized(routesBodies) { routesBodies.last() }
        assertTrue(body, body.contains("\"via\":true") && body.contains("\"via\":false"))

        controller.removeStop(tab, "p-late")
        val back = waitFor { it.manualVia?.stops?.isEmpty() == true && !it.manualLoading && !it.viaLoading }
        assertEquals(viaPoint, back.manualVia!!.point)
        assertTrue(back.manualSelected)
    }

    @Test fun aFailedManualViaKeepsTheWalkAndTheOldChip() {
        searchedTab()
        controller.addManualVia(tab, viaPoint)
        val ok = waitFor { it.manualVia != null && !it.manualLoading }
        routesFail = true
        controller.addManualVia(tab, LatLng(35.0002, 139.008))
        val failed = waitFor { it.manualFailed && !it.manualLoading }
        assertSame(ok.manualVia, failed.manualVia)
        assertTrue(failed.manualSelected)
        // Without a chip yet: nothing appears, the walk stays.
        controller.removeManualVia(tab)
        controller.addManualVia(tab, viaPoint)
        val none = waitFor { it.manualFailed && !it.manualLoading }
        assertEquals(null, none.manualVia)
        assertSame(none.baseWalk, none.walk)
    }

    @Test fun aNewSearchDropsTheManualVia() {
        searchedTab()
        controller.addManualVia(tab, viaPoint)
        waitFor { it.manualVia != null && !it.manualLoading }
        val searchedAt = controller.states.value[tab]!!.searchedAtMs
        Thread.sleep(5)
        controller.research(tab)
        val again = waitFor { it.status == RouteStatus.LOADED && it.searchedAtMs != searchedAt }
        assertEquals(null, again.manualVia)
        assertFalse(again.manualSelected)
    }

    // ---- Valhalla as an extra candidate -------------------------------------------------------------------------

    @Test fun aWalkSearchAsksValhallaOnceWithTheUserAgentAndNeverAgainWhenReRouting() {
        searchedTab()
        val hits = synchronized(valhallaRequests) { valhallaRequests.toList() }
        assertEquals(1, hits.size)
        assertEquals("test", hits[0].headers["User-Agent"])
        controller.addStop(tab, early)
        waitFor { it.viaStops.size == 1 && !it.viaLoading }
        controller.addManualVia(tab, viaPoint)
        waitFor { it.manualVia != null && !it.manualLoading }
        assertEquals(1, synchronized(valhallaRequests) { valhallaRequests.size })
    }

    @Test fun valhallaFailureLeavesTheGoogleWalkAlone() {
        valhallaCode = 503
        searchedTab()
        val s = controller.states.value[tab]!!
        assertEquals(1, synchronized(valhallaRequests) { valhallaRequests.size })
        assertTrue(s.walkOptions.isNotEmpty())
        assertTrue(s.walkOptions.all { it.provider == io.github.nianztianp.yurusaka.core.model.Provider.GOOGLE_WALK })
    }

    @Test fun noValhallaRequestForALongWalk() = runBlocking {
        val far = LatLng(35.0, 139.06) // about 5.5 km: Google yes (<= 8 km), Valhalla no (> 4 km)
        controller.onRouteRequested(tab, RouteRequest(
            from = RouteEndpoint.AtPlace(PlaceRef("p-from", "出発", from)),
            to = RouteEndpoint.AtPlace(PlaceRef("p-to", "到着", far)),
            time = RouteTime(RouteTimeMode.NOW),
            chosenPatternKey = PatternKeys.WALK,
        ))
        withTimeout(10_000) { controller.states.first { it[tab]?.status == RouteStatus.LOADED } }
        assertEquals(0, synchronized(valhallaRequests) { valhallaRequests.size })
        assertTrue(synchronized(routesBodies) { routesBodies.isNotEmpty() })
    }
}

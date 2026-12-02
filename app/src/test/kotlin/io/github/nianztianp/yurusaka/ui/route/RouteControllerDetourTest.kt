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
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import io.github.nianztianp.yurusaka.core.route.walk.walkLeg
import io.github.nianztianp.yurusaka.core.route.walk.steepMeters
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * 「この坂を迂回」 through [RouteController]: [RouteController.findDetour] uses known walks without a request, otherwise asks Routes
 * for four via points around the stretch (through the stops); [RouteController.applyDetour] shows the result like a chip.
 * The ground is a fake: a hill (about 11 %) on the straight 900 m walk, flat everywhere else.
 */
@RunWith(RobolectricTestRunner::class)
class RouteControllerDetourTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var controller: RouteController

    private val from = LatLng(35.0, 139.0)
    private val to = LatLng(35.0, 139.01)
    private val tab = "t1"
    private val routesBodies = ArrayList<String>()

    private fun enc(vararg p: LatLng) = PolylineCodec.encode(p.toList()).replace("\\", "\\\\")

    private fun step(a: LatLng, b: LatLng) =
        """{"distanceMeters":400,"staticDuration":"300s","polyline":{"encodedPolyline":"${enc(a, b)}"},"navigationInstruction":{"maneuver":"STRAIGHT","instructions":"直進"}}"""

    /** The plain walk (5 min), or from -> each via -> to with 5 min per leg. */
    private fun routesAnswer(body: String): String {
        val section = Regex("\"intermediates\":\\[(.*?)\\],\"travelMode\"").find(body)?.groupValues?.get(1).orEmpty()
        val lats = Regex("\"latitude\":([0-9.]+)").findAll(section).map { it.groupValues[1].toDouble() }.toList()
        val lngs = Regex("\"longitude\":([0-9.]+)").findAll(section).map { it.groupValues[1].toDouble() }.toList()
        val pts = listOf(from) + lats.zip(lngs).map { (a, b) -> LatLng(a, b) } + to
        val legs = pts.zipWithNext().joinToString(",") { (a, b) -> """{"steps":[${step(a, b)}]}""" }
        return """{"routes":[{"distanceMeters":${400 * (pts.size - 1)},"duration":"${300 * (pts.size - 1)}s","polyline":{"encodedPolyline":"${enc(*pts.toTypedArray())}"},"legs":[$legs]}]}"""
    }

    /** A 25 m ramp between lng 139.004 and 139.0065 along the straight walk (within 55 m of it); flat elsewhere (the drop after it is downhill). */
    private fun height(p: LatLng): Double? {
        if (Math.abs(p.lat - 35.0) > 0.0005 || p.lng < 139.004 || p.lng > 139.0065) return 0.0
        return (p.lng - 139.004) / 0.0025 * 25.0
    }

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath.endsWith("/valhalla/route")) return MockResponse.Builder().code(500).body("{}").build()
                if (request.url.encodedPath.contains("computeRoutes")) {
                    val body = request.body!!.utf8()
                    synchronized(routesBodies) { routesBodies += body }
                    return MockResponse.Builder().code(200).body(routesAnswer(body)).build()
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
            io.github.nianztianp.yurusaka.core.route.walk.ElevationSource { pts -> pts.map { height(it) } },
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

    private fun searchedTab(): TabRouteState = runBlocking {
        val request = RouteRequest(
            from = RouteEndpoint.AtPlace(PlaceRef("p-from", "出発", from)),
            to = RouteEndpoint.AtPlace(PlaceRef("p-to", "到着", to)),
            time = RouteTime(RouteTimeMode.NOW),
            chosenPatternKey = PatternKeys.WALK,
        )
        controller.onRouteRequested(tab, request)
        withTimeout(10_000) { controller.states.first { it[tab]?.status == RouteStatus.LOADED } }[tab]!!
    }

    private fun viaRequests() = synchronized(routesBodies) { routesBodies.count { "intermediates" in it } }

    private fun spec(s: TabRouteState, known: List<io.github.nianztianp.yurusaka.core.model.Route>): DetourSpec {
        val base = s.walk!!
        val leg = base.walkLeg()!!
        val red = HillDetour.redSpans(leg.slope).single()
        return DetourSpec(
            from = s.origin!!, to = s.destination!!, departAt = base.departAt, baseLine = leg.polyline, span = red,
            baseMin = base.durationMin, baseOtherRedM = 0.0, known = known, stops = emptyList(), orderLine = leg.polyline,
        )
    }

    @Test fun theBaseWalkHasOneRedStretch() {
        val s = searchedTab()
        val red = HillDetour.redSpans(s.walk!!.walkLeg()!!.slope)
        assertEquals(1, red.size)
        assertTrue(red.single().lengthM > 150)
        assertEquals(SlopeLevel.STEEP_UP, red.single().level)
    }

    @Test fun aKnownWalkAroundTheHillIsUsedWithoutAnyRequest() {
        val s = searchedTab()
        val known = s.walkOptions + s.walkHidden + s.walkFar
        val before = synchronized(routesBodies) { routesBodies.size }
        val choice = runBlocking { controller.findDetour(spec(s, known.filter { it !== s.walk })) }
        assertNotNull(choice)
        assertTrue(choice!!.candidate.known)
        assertEquals(before, synchronized(routesBodies) { routesBodies.size })
        assertTrue(choice.extraMin in 1..HillDetour.MAX_EXTRA_MIN)
    }

    @Test fun withNothingKnownFourViaWalksAreRequestedAndTheQuickestFlatOneWins() {
        val s = searchedTab()
        val before = viaRequests()
        val choice = runBlocking { controller.findDetour(spec(s, emptyList())) }
        assertEquals(before + 4, viaRequests())
        assertNotNull(choice)
        assertFalse(choice!!.candidate.known)
        assertNotNull(choice.candidate.via)
        assertEquals(5, choice.extraMin) // from -> via -> to is two 5-min legs against 5
        assertEquals(0.0, choice.candidate.route.walkLeg()!!.steepMeters(), 0.0)
        // The nearer pair of via points (250 m) is requested before 500 m in the body order; every request is a pass-through via.
        val last = synchronized(routesBodies) { routesBodies.takeLast(4) }
        assertTrue(last.all { "\"via\":true" in it })
    }

    @Test fun applyingANewDetourSelectsItAsTheViaChipAndTheOtherWalksStay() {
        val s = searchedTab()
        val choice = runBlocking { controller.findDetour(spec(s, emptyList())) }!!
        controller.applyDetour(tab, choice, s.searchedAtMs)
        val now = controller.states.value[tab]!!
        assertTrue(now.manualSelected)
        assertSame(choice.candidate.route, now.walk)
        assertEquals(choice.candidate.via, now.manualVia!!.point)
        assertEquals(s.walkOptions, now.walkOptions)
    }

    @Test fun applyingAKnownWalkSelectsItsChip() {
        val s = searchedTab()
        val others = (s.walkOptions + s.walkHidden + s.walkFar).filter { it !== s.walk }
        val choice = runBlocking { controller.findDetour(spec(s, others)) }!!
        controller.applyDetour(tab, choice, s.searchedAtMs)
        val now = controller.states.value[tab]!!
        assertFalse(now.manualSelected)
        assertSame(choice.candidate.route, now.walk)
        assertTrue(now.walkOptions.any { it === choice.candidate.route })
    }

    @Test fun aDetourForAnOldSearchIsIgnored() {
        val s = searchedTab()
        val choice = runBlocking { controller.findDetour(spec(s, emptyList())) }!!
        controller.applyDetour(tab, choice, s.searchedAtMs - 1)
        assertSame(s.walk, controller.states.value[tab]!!.walk)
        assertNull(controller.states.value[tab]!!.manualVia)
    }
}

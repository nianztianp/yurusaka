package io.github.nianztianp.yurusaka.data.valhalla

import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.isWalk
import io.github.nianztianp.yurusaka.core.route.walk.FollowProgress
import io.github.nianztianp.yurusaka.core.route.walk.ManeuverKind
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry
import io.github.nianztianp.yurusaka.core.route.walk.WalkInstructionText
import io.github.nianztianp.yurusaka.core.route.walk.walkLeg
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Valhalla request, the answer recorded from valhalla1.openstreetmap.de on 2026-10-25 and its mapping to a [io.github.nianztianp.yurusaka.core.model.Route]. */
class ValhallaApiTest {
    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val from = LatLng(35.4425, 139.6237) // a station at the foot of a hill
    private val to = LatLng(35.4495, 139.6175) // the hilltop

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.close()

    private fun api() = ValhallaApi(OkHttpClient(), json, { server.url("/route") }, ValhallaApi.userAgent("0.4.0"))

    @Test fun noServerUrlMeansNoRequestAndNoRoute() = runBlocking {
        val off = ValhallaApi(OkHttpClient(), json, { null }, ValhallaApi.userAgent("0.4.0"))
        org.junit.Assert.assertFalse(off.enabled)
        org.junit.Assert.assertNull(off.walk(from, to, TestFixtures.at(8, 0)))
        assertEquals(0, server.requestCount)
    }

    @Test fun parseUrlAcceptsHttpsOnlyNonBlank() {
        org.junit.Assert.assertNull(ValhallaApi.parseUrl("  "))
        org.junit.Assert.assertNull(ValhallaApi.parseUrl("ftp://x.example/route"))
        assertEquals("https://x.example/route", ValhallaApi.parseUrl(" https://x.example/route ").toString())
    }

    private fun answer() = MockResponse.Builder().body(TestFixtures.resource("valhalla/pedestrian_hill.json")).build()

    @Test fun requestIsPedestrianWithoutHillsInJapaneseAndCarriesTheUserAgent() = runBlocking {
        server.enqueue(answer())
        api().walk(from, to, TestFixtures.at(8, 0))
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/route", req.url.encodedPath)
        assertEquals("Yurusaka/0.4.0 (+https://github.com/nianztianp/yurusaka)", req.headers["User-Agent"])
        val body = json.parseToJsonElement(req.body!!.utf8()).jsonObject
        assertEquals("pedestrian", body["costing"]!!.jsonPrimitive.content)
        val options = body["directions_options"]!!.jsonObject
        assertEquals("ja-JP", options["language"]!!.jsonPrimitive.content)
        assertEquals("instructions", options["directions_type"]!!.jsonPrimitive.content)
        val hills = body["costing_options"]!!.jsonObject["pedestrian"]!!.jsonObject["use_hills"]!!.jsonPrimitive.content
        assertEquals(0.0, hills.toDouble(), 0.0)
        val locations = body["locations"]!!.toString()
        assertTrue(locations, locations.contains("\"lat\":35.4425") && locations.contains("\"lon\":139.6237"))
        assertTrue(locations, locations.contains("\"lat\":35.4495") && locations.contains("\"lon\":139.6175"))
    }

    private fun pedestrianBody(avoid: io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid, stairs: Boolean): kotlinx.serialization.json.JsonObject = runBlocking {
        server.enqueue(answer())
        api().walk(from, to, TestFixtures.at(8, 0), ValhallaCosting.pedestrian(avoid, stairs))
        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        body["costing_options"]!!.jsonObject["pedestrian"]!!.jsonObject
    }

    @Test fun defaultsSendNoStepPenalty() {
        val p = pedestrianBody(io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.DEFAULT, false)
        assertEquals(setOf("use_hills"), p.keys)
        assertEquals(0.0, p["use_hills"]!!.jsonPrimitive.content.toDouble(), 0.0)
    }

    @Test fun avoidStairsSwitchSendsStepPenalty300() {
        val p = pedestrianBody(io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.DEFAULT, true)
        assertEquals(300.0, p["step_penalty"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(0.0, p["use_hills"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(setOf("use_hills", "step_penalty"), p.keys)
    }

    @Test fun slopeAvoidanceSettingsSendStepPenalty() {
        assertEquals(120.0, pedestrianBody(io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.STEEP, false)["step_penalty"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(300.0, pedestrianBody(io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.ALL, false)["step_penalty"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(300.0, pedestrianBody(io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.STEEP, true)["step_penalty"]!!.jsonPrimitive.content.toDouble(), 0.0)
    }

    @Test fun mapsTheRecordedAnswerToAWalkRoute() = runBlocking {
        server.enqueue(answer())
        val route = api().walk(from, to, TestFixtures.at(8, 0))!!
        assertEquals(Provider.VALHALLA_WALK, route.provider)
        assertTrue(route.provider.isWalk)
        // trip.summary: time 1138.6 s, length 1.464 km.
        assertEquals(19, route.durationMin)
        assertEquals(1139, route.durationSec)
        assertEquals(TestFixtures.at(8, 0).plusMinutes(19), route.arriveAt)
        val leg = route.walkLeg()!!
        assertEquals(1464, leg.meters)
        assertEquals(19, leg.minutes)
        // The polyline is precision 6: 133 points from the station to the goal, within metres of both.
        assertEquals(133, leg.polyline.size)
        assertTrue(leg.polyline.first().distanceTo(from) < 30)
        assertTrue(leg.polyline.last().distanceTo(to) < 30)
        assertEquals(1464.0, RouteGeometry(leg.polyline).totalM, 60.0)
        assertTrue(leg.slope == null && leg.stops.isEmpty())
    }

    @Test fun stepsCarryJapaneseTextManeuversAndDistancesAlongTheLine() = runBlocking {
        server.enqueue(answer())
        val leg = api().walk(from, to, TestFixtures.at(8, 0))!!.walkLeg()!!
        assertEquals(11, leg.steps.size)
        assertEquals("南東方向です", leg.steps[0].instruction) // the trailing 。 is dropped
        assertEquals("DEPART", leg.steps[0].maneuver)
        assertEquals(0, leg.steps[0].startAlongM)
        assertEquals("TURN_RIGHT", leg.steps[1].maneuver)
        assertEquals("左方向です。その先坂道Aです", leg.steps[3].instruction)
        assertEquals("TURN_LEFT", leg.steps[3].maneuver)
        assertEquals(289, leg.steps[3].meters)
        assertEquals("目的地に到着しました", leg.steps.last().instruction)
        assertNull(leg.steps.last().maneuver)
        // Increasing, starting where the previous manoeuvre ends (within the rounding of the shape).
        val starts = leg.steps.map { it.startAlongM }
        assertEquals(starts.sorted(), starts)
        assertEquals(46.0, starts[1].toDouble(), 6.0)
        assertEquals(1464.0, starts.last().toDouble(), 60.0)
        // The banner's arrows understand the maneuver names.
        assertEquals(ManeuverKind.RIGHT, WalkInstructionText.maneuverKind(leg.steps[1].maneuver))
        assertEquals(ManeuverKind.LEFT, WalkInstructionText.maneuverKind(leg.steps[3].maneuver))
    }

    @Test fun followModeWorksOnTheMappedRoute() = runBlocking {
        server.enqueue(answer())
        val leg = api().walk(from, to, TestFixtures.at(8, 0))!!.walkLeg()!!
        val progress = FollowProgress(leg.polyline, leg.steps)
        val start = progress.update(leg.polyline.first())!!
        assertEquals("南東方向です", start.currentStep!!.instruction)
        assertEquals("右方向です", start.nextStep!!.instruction)
        // 300 m along: inside the second manoeuvre, the next one is the third.
        val geometry = RouteGeometry(leg.polyline)
        val at300 = leg.polyline.minByOrNull { kotlin.math.abs(geometry.cumulative[leg.polyline.indexOf(it)] - 300) }!!
        val mid = progress.update(at300)!!
        assertEquals("右方向です", mid.currentStep!!.instruction)
        assertTrue(!mid.offRoute && !mid.arrived)
        val end = progress.update(leg.polyline.last())!!
        assertTrue(end.arrived)
    }

    @Test fun errorsAndEmptyAnswersAreNotRoutes() = runBlocking {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error_code":171,"error":"No suitable edges near location","status_code":400,"status":"Bad Request"}""").build())
        val e = assertThrows(ValhallaException::class.java) { runBlocking { api().walk(from, to, TestFixtures.at(8, 0)) } }
        assertEquals(400, e.code)
        assertEquals("No suitable edges near location", e.message)
        server.enqueue(MockResponse.Builder().body("""{"trip":{"status":0,"legs":[]}}""").build())
        assertNull(api().walk(from, to, TestFixtures.at(8, 0)))
        server.enqueue(MockResponse.Builder().body("not json").build())
        assertThrows(ValhallaException::class.java) { runBlocking { api().walk(from, to, TestFixtures.at(8, 0)) } }
        Unit
    }

    @Test fun decodesPolylineWithPrecisionSix() {
        val pts = listOf(LatLng(35.442416, 139.623649), LatLng(35.449483, 139.617502), LatLng(35.4, 139.6))
        val encoded = PolylineCodec.encode(pts, 6)
        assertEquals(pts, PolylineCodec.decode(encoded, 6))
        // Read at precision 5 the same text lands ten times too far out: the precision matters.
        assertTrue(PolylineCodec.decode(encoded, 5).first().lat > 300)
        // Precision 5 stays the default.
        assertEquals(listOf(LatLng(38.5, -120.2), LatLng(40.7, -120.95), LatLng(43.252, -126.453)), PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@"))
    }

    @Test fun maneuverNamesCoverTheTurns() {
        assertEquals("TURN_SLIGHT_RIGHT", ValhallaRouteMapper.maneuverName(9))
        assertEquals("TURN_SHARP_LEFT", ValhallaRouteMapper.maneuverName(14))
        assertEquals("KEEP_LEFT", ValhallaRouteMapper.maneuverName(24))
        assertEquals("STRAIGHT", ValhallaRouteMapper.maneuverName(22))
        assertNull(ValhallaRouteMapper.maneuverName(4))
    }

    @Test fun englishLeftInAnInstructionIsReplacedOrFallsBackToTheManeuver() {
        // Recorded from the server on 2026-11-21.
        assertEquals("右方向です。その先横断歩道です", ValhallaRouteMapper.japanese("右方向です。その先the crosswalkです", "TURN_RIGHT"))
        assertEquals("右方向です。その先関内さくら通りです", ValhallaRouteMapper.japanese("右方向です。その先関内さくら通り/Kannai Sakura-dori Avenueです", "TURN_RIGHT"))
        assertEquals("左方向です", ValhallaRouteMapper.japanese("左方向です", "TURN_LEFT"))
        assertEquals("左へ", ValhallaRouteMapper.japanese("Turn left onto Some Street", "TURN_LEFT"))
        assertEquals("直進", ValhallaRouteMapper.japanese("Continue on Foo Bar", "STRAIGHT"))
        assertNull(ValhallaRouteMapper.japanese("Walk onto Foo Bar", null))
        assertNull(ValhallaRouteMapper.japanese("", "STRAIGHT"))
    }
}

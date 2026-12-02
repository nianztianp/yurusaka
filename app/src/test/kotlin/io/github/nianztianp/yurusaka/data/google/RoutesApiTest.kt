package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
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

class RoutesApiTest {
    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val from = LatLng(35.6553, 139.6985)
    private val to = LatLng(35.6581, 139.7017)

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.close()

    private fun api() = RoutesApi(OkHttpClient(), json, server.url("/"))

    @Test fun requestIsJapaneseWalkWithTightFieldMask() = runBlocking {
        server.enqueue(MockResponse.Builder().body(TestFixtures.resource("google/compute_routes_walk.json")).build())
        api().walk(from, to, TestFixtures.at(8, 0))
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/directions/v2:computeRoutes", req.url.encodedPath)
        assertEquals(RoutesFieldMasks.WALK, req.headers["X-Goog-FieldMask"])
        val body = json.parseToJsonElement(req.body!!.utf8()).jsonObject
        assertEquals("WALK", body["travelMode"]!!.jsonPrimitive.content)
        assertEquals("ja", body["languageCode"]!!.jsonPrimitive.content)
        assertEquals("JP", body["regionCode"]!!.jsonPrimitive.content)
        val o = body["origin"]!!.jsonObject["location"]!!.jsonObject["latLng"]!!.jsonObject
        assertEquals("35.6553", o["latitude"]!!.jsonPrimitive.content)
        assertEquals("139.6985", o["longitude"]!!.jsonPrimitive.content)
    }

    @Test fun fieldMaskNamesOnlyWhatWeRead() {
        val parts = RoutesFieldMasks.WALK.split(",")
        assertTrue(parts.all { it.startsWith("routes.") })
        assertTrue("*" !in RoutesFieldMasks.WALK)
        assertTrue(parts.none { it.contains("travelAdvisory") || it.contains("localizedValues") })
    }

    @Test fun mapsToAWalkRouteWithStepsAndPolyline() = runBlocking {
        server.enqueue(MockResponse.Builder().body(TestFixtures.resource("google/compute_routes_walk.json")).build())
        val r = api().walk(from, to, TestFixtures.at(8, 0))!!
        assertEquals(Provider.GOOGLE_WALK, r.provider)
        assertEquals(7, r.durationMin) // 396 s rounded up
        assertEquals(TestFixtures.at(8, 7), r.arriveAt)
        assertEquals(0, r.transfers)
        assertNull(r.fareYen)
        val walk = r.legs.single() as Leg.Walk
        assertEquals(480, walk.meters)
        assertEquals(7, walk.polyline.size)
        assertEquals(from.lat, walk.polyline.first().lat, 1e-9)
        assertEquals(listOf("北東に進む", "右折して 道玄坂 に入る", "左折"), walk.steps.map { it.instruction })
        assertEquals(listOf(0, 140, 310), walk.steps.map { it.startAlongM })
        assertEquals("TURN_RIGHT", walk.steps[1].maneuver)
    }

    @Test fun plainRequestAsksForAlternativesAndMapsThemAll() = runBlocking {
        val one = json.parseToJsonElement(TestFixtures.resource("google/compute_routes_walk.json")).jsonObject
        val route = one["routes"]!!.jsonArray.single().toString()
        server.enqueue(MockResponse.Builder().body("{\"routes\":[$route,$route]}").build())
        val routes = api().walks(from, to, TestFixtures.at(8, 0))
        assertEquals(2, routes.size)
        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("true", body["computeAlternativeRoutes"]!!.jsonPrimitive.content)
        assertNull(body["intermediates"])
    }

    @Test fun viaRequestPassesThroughThePointWithoutAlternatives() = runBlocking {
        server.enqueue(MockResponse.Builder().body(TestFixtures.resource("google/compute_routes_walk.json")).build())
        api().walks(from, to, TestFixtures.at(8, 0), vias = listOf(LatLng(35.656, 139.7)))
        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("false", body["computeAlternativeRoutes"]!!.jsonPrimitive.content)
        val via = body["intermediates"]!!.jsonArray.single().jsonObject
        assertEquals("true", via["via"]!!.jsonPrimitive.content)
        assertEquals("35.656", via["location"]!!.jsonObject["latLng"]!!.jsonObject["latitude"]!!.jsonPrimitive.content)
    }

    @Test fun twoViasAreSentInOrderAsPassThroughPoints() = runBlocking {
        server.enqueue(MockResponse.Builder().body(TestFixtures.resource("google/compute_routes_walk.json")).build())
        api().walks(from, to, TestFixtures.at(8, 0), vias = listOf(LatLng(35.651, 139.7), LatLng(35.656, 139.71)))
        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        val inter = body["intermediates"]!!.jsonArray.map { it.jsonObject }
        assertEquals(2, inter.size)
        assertTrue(inter.all { it["via"]!!.jsonPrimitive.content == "true" })
        assertEquals("35.651", inter[0]["location"]!!.jsonObject["latLng"]!!.jsonObject["latitude"]!!.jsonPrimitive.content)
        assertEquals("35.656", inter[1]["location"]!!.jsonObject["latLng"]!!.jsonObject["latitude"]!!.jsonPrimitive.content)
    }

    @Test fun noRouteGivesNull() = runBlocking {
        server.enqueue(MockResponse.Builder().body("{}").build())
        assertNull(api().walk(from, to, TestFixtures.at(8, 0)))
    }

    @Test fun errorsBecomeGoogleApiExceptions() {
        server.enqueue(MockResponse.Builder().code(403).body("""{"error":{"code":403,"message":"Routes API has not been used","status":"PERMISSION_DENIED"}}""").build())
        val e = assertThrows(GoogleApiException::class.java) { runBlocking { api().walk(from, to, TestFixtures.at(8, 0)) } }
        assertEquals(403, e.code)
        assertEquals("PERMISSION_DENIED", e.status)
    }

    @Test fun secondsParsing() {
        assertEquals(957L, WalkRouteMapper.parseSeconds("957s"))
        assertEquals(958L, WalkRouteMapper.parseSeconds("957.5s"))
        assertNull(WalkRouteMapper.parseSeconds(null))
    }

    @Test fun aBodyOfTheWrongShapeIsAnApiErrorNotACrash() {
        server.enqueue(MockResponse.Builder().body("""{"routes": 5}""").build())
        val e = assertThrows(GoogleApiException::class.java) { runBlocking { api().walk(from, to, TestFixtures.at(8, 0)) } }
        assertEquals(200, e.code)
    }
}

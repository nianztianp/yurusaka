package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** `intermediates` on the walking request (経由する) and the multi-leg response mapping. */
class RoutesApiViaTest {
    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val from = LatLng(35.0, 139.0)
    private val to = LatLng(35.0, 139.01)
    private val shop = Stop("まいばすけっと", coord = LatLng(35.0003, 139.004))
    private val cafe = Stop("カフェ", coord = LatLng(35.0001, 139.007))

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.close()

    private fun api() = RoutesApi(OkHttpClient(), json, server.url("/"))

    private fun step(m: Int, text: String?, a: LatLng, b: LatLng) =
        """{"distanceMeters":$m,"staticDuration":"${m}s","polyline":{"encodedPolyline":"${PolylineCodec.encode(listOf(a, b)).replace("\\", "\\\\")}"}""" +
            (text?.let { ""","navigationInstruction":{"maneuver":"STRAIGHT","instructions":"$it"}""" } ?: "") + "}"

    /** from -> shop -> cafe -> to: three legs of 300 m, 250 m and 300 m. */
    private fun threeLegResponse(): String {
        val line = PolylineCodec.encode(listOf(from, shop.coord, cafe.coord, to)).replace("\\", "\\\\")
        return """{"routes":[{"distanceMeters":850,"duration":"700s","polyline":{"encodedPolyline":"$line"},"legs":[
            {"steps":[${step(300, "直進", from, shop.coord)}]},
            {"steps":[${step(250, "直進", shop.coord, cafe.coord)}]},
            {"steps":[${step(300, "直進", cafe.coord, to)}]}]}]}"""
    }

    @Test fun intermediatesAreStopsInTheGivenOrderWithTheSameMask() = runBlocking {
        server.enqueue(MockResponse.Builder().body(threeLegResponse()).build())
        api().walkVia(from, listOf(shop, cafe), to, TestFixtures.at(8, 0))
        val req = server.takeRequest()
        assertEquals(RoutesFieldMasks.WALK, req.headers["X-Goog-FieldMask"])
        val body = json.parseToJsonElement(req.body!!.utf8()).jsonObject
        assertEquals("false", body["computeAlternativeRoutes"]!!.jsonPrimitive.content)
        assertEquals("WALK", body["travelMode"]!!.jsonPrimitive.content)
        val mid = body["intermediates"]!!.jsonArray
        assertEquals(2, mid.size)
        val first = mid[0].jsonObject
        assertEquals("35.0003", first["location"]!!.jsonObject["latLng"]!!.jsonObject["latitude"]!!.jsonPrimitive.content)
        assertEquals("139.004", first["location"]!!.jsonObject["latLng"]!!.jsonObject["longitude"]!!.jsonPrimitive.content)
        assertEquals("false", first["via"]!!.jsonPrimitive.content)
        assertEquals("139.007", mid[1].jsonObject["location"]!!.jsonObject["latLng"]!!.jsonObject["longitude"]!!.jsonPrimitive.content)
        // Origin and destination are plain waypoints: no `via` key.
        assertFalse(body["origin"]!!.jsonObject.containsKey("via"))
        assertFalse(body["destination"]!!.jsonObject.containsKey("via"))
    }

    @Test fun aPlainWalkSendsNoIntermediates() = runBlocking {
        server.enqueue(MockResponse.Builder().body(TestFixtures.resource("google/compute_routes_walk.json")).build())
        api().walk(from, to, TestFixtures.at(8, 0))
        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertFalse(body.containsKey("intermediates"))
    }

    @Test fun legsAreConcatenatedIntoOneWalkWithTheStops() = runBlocking {
        server.enqueue(MockResponse.Builder().body(threeLegResponse()).build())
        val route = api().walkVia(from, listOf(shop, cafe), to, TestFixtures.at(8, 0))!!
        val walk = route.legs.single() as Leg.Walk
        assertEquals(12, route.durationMin) // 700 s, rounded up
        assertEquals(850, walk.meters)
        assertEquals(4, walk.polyline.size)
        // Steps of every leg, with distances running on across the legs.
        assertEquals(listOf(0, 300, 550), walk.steps.map { it.startAlongM })
        assertEquals(listOf("まいばすけっと", "カフェ"), walk.stops.map { it.name })
        assertEquals(listOf(300, 550), walk.stops.map { it.alongM })
        assertEquals(shop.coord, walk.stops[0].coord)
    }

    @Test fun noRouteGivesNullAlsoWithStops() = runBlocking {
        server.enqueue(MockResponse.Builder().body("{}").build())
        assertNull(api().walkVia(from, listOf(shop), to, TestFixtures.at(8, 0)))
    }
}

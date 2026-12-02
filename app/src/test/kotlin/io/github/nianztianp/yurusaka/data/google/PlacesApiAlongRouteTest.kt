package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

class PlacesApiAlongRouteTest {
    private lateinit var server: MockWebServer
    private lateinit var api: PlacesApi
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val origin = LatLng(35.0, 139.0)

    /** A 1 km route with 500 points, so the simplifier has something to do. */
    private val route = (0..500).map { LatLng(35.0 + (if (it % 2 == 0) 0.0 else 0.0003), 139.0 + it * 0.00002) }

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        api = PlacesApi(OkHttpClient(), json, server.url("/"))
    }

    @After fun tearDown() = server.close()

    private fun enqueue(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun bodyOf(request: mockwebserver3.RecordedRequest): JsonObject = json.parseToJsonElement(request.body!!.utf8()).jsonObject

    @Test
    fun sendsTheAlongRouteBodyWithWalkRoutingAndTheFieldMask() = runBlocking {
        enqueue(RESPONSE)
        api.searchAlongRoute("コンビニ", route, origin)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/v1/places:searchText", req.url.encodedPath)
        val mask = req.headers["X-Goog-FieldMask"]!!
        assertEquals(PlacesFieldMasks.ALONG_ROUTE, mask)
        assertTrue(mask.contains("routingSummaries"))
        val body = bodyOf(req)
        assertEquals("コンビニ", body["textQuery"]!!.jsonPrimitive.content)
        assertEquals("ja", body["languageCode"]!!.jsonPrimitive.content)
        assertEquals("JP", body["regionCode"]!!.jsonPrimitive.content)
        val routing = body["routingParameters"]!!.jsonObject
        assertEquals("WALK", routing["travelMode"]!!.jsonPrimitive.content)
        assertEquals("35.0", routing["origin"]!!.jsonObject["latitude"]!!.jsonPrimitive.content)
        assertNull(body["locationBias"])
        assertNull(body["locationRestriction"])
        val points = PolylineCodec.decode(
            body["searchAlongRouteParameters"]!!.jsonObject["polyline"]!!.jsonObject["encodedPolyline"]!!.jsonPrimitive.content,
        )
        assertTrue("simplified to ${points.size}", points.size in 2..PlacesApi.MAX_ALONG_POINTS)
    }

    @Test
    fun pairsEachPlaceWithItsTwoWalkingLegsAndDropsClosedPlaces() = runBlocking {
        enqueue(RESPONSE)
        val hits = api.searchAlongRoute("コンビニ", route, origin)

        assertEquals(listOf("A", "B"), hits.map { it.place.id }) // C is CLOSED_PERMANENTLY
        assertEquals(listOf(597L, 120L), hits[0].legSec)
        assertEquals(true, hits[0].place.openingHours?.openNow)
        assertTrue(hits[1].legSec.isEmpty()) // empty summary entry: the caller estimates
    }

    @Test
    fun aSummaryWithAnotherNumberOfLegsIsTreatedAsMissing() = runBlocking {
        enqueue(
            """{"places":[{"id":"A","displayName":{"text":"ア"},"location":{"latitude":35.0,"longitude":139.0}}],
               "routingSummaries":[{"legs":[{"duration":"60s"}]}]}""",
        )
        assertTrue(api.searchAlongRoute("x", route, origin).single().legSec.isEmpty())
    }

    @Test
    fun noRoutingSummariesAtAllStillReturnsThePlaces() = runBlocking {
        enqueue("""{"places":[{"id":"A","displayName":{"text":"ア"},"location":{"latitude":35.0,"longitude":139.0}}]}""")
        val hit = api.searchAlongRoute("x", route, origin).single()
        assertEquals("A", hit.place.id)
        assertTrue(hit.legSec.isEmpty())
    }

    @Test
    fun anInvalidArgumentIsRetriedOnceWithHalfThePoints() = runBlocking {
        enqueue("""{"error":{"code":400,"status":"INVALID_ARGUMENT","message":"polyline too long"}}""", code = 400)
        enqueue("{}")
        assertTrue(api.searchAlongRoute("x", route, origin).isEmpty())

        fun count(r: mockwebserver3.RecordedRequest) = PolylineCodec.decode(
            bodyOf(r)["searchAlongRouteParameters"]!!.jsonObject["polyline"]!!.jsonObject["encodedPolyline"]!!.jsonPrimitive.content,
        ).size
        val first = count(server.takeRequest())
        val second = count(server.takeRequest())
        assertEquals(2, server.requestCount)
        assertTrue("$second should be at most half of the limit", second <= PlacesApi.MAX_ALONG_POINTS / 2)
        assertTrue(first >= second)
    }

    @Test
    fun otherErrorsAreNotRetried() {
        enqueue("""{"error":{"code":403,"status":"PERMISSION_DENIED","message":"no"}}""", code = 403)
        val e = assertThrows(GoogleApiException::class.java) { runBlocking { api.searchAlongRoute("x", route, origin) } }
        assertEquals(403, e.code)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aSecond400IsReported() {
        repeat(2) { enqueue("""{"error":{"code":400,"status":"INVALID_ARGUMENT","message":"bad"}}""", code = 400) }
        val e = assertThrows(GoogleApiException::class.java) { runBlocking { api.searchAlongRoute("x", route, origin) } }
        assertEquals(400, e.code)
        assertEquals(2, server.requestCount)
    }

    private companion object {
        val RESPONSE = """
            {"places":[
              {"id":"A","displayName":{"text":"セブン"},"location":{"latitude":35.0001,"longitude":139.0005},
               "currentOpeningHours":{"openNow":true},"businessStatus":"OPERATIONAL","rating":4.0},
              {"id":"B","displayName":{"text":"ローソン"},"location":{"latitude":35.0002,"longitude":139.0006}},
              {"id":"C","displayName":{"text":"閉店"},"location":{"latitude":35.0003,"longitude":139.0007},"businessStatus":"CLOSED_PERMANENTLY"}
             ],
             "routingSummaries":[
              {"legs":[{"duration":"597s","distanceMeters":480},{"duration":"120s","distanceMeters":150}]},
              {},
              {"legs":[{"duration":"10s"},{"duration":"10s"}]}
             ]}
        """.trimIndent()
    }
}

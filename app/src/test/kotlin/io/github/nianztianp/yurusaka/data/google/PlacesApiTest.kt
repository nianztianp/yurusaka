package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.GeoBounds
import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlacesApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: PlacesApi
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = PlacesApi(OkHttpClient(), json, server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(body: String, code: Int = 200) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun bodyOf(request: mockwebserver3.RecordedRequest): JsonObject =
        json.parseToJsonElement(request.body!!.utf8()).jsonObject

    @Test
    fun textSearchAlwaysSendsJapaneseRegionAndFieldMask() = runBlocking {
        enqueue(SEARCH_RESPONSE)
        val places = api.searchText("インド料理", bias = LocationBias(LatLng(35.7127, 139.7038), 5000.0))

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/v1/places:searchText", req.url.encodedPath)
        assertEquals(PlacesFieldMasks.SEARCH_RESULT, req.headers["X-Goog-FieldMask"])
        val body = bodyOf(req)
        assertEquals("インド料理", body["textQuery"]!!.jsonPrimitive.content)
        assertEquals("ja", body["languageCode"]!!.jsonPrimitive.content)
        assertEquals("JP", body["regionCode"]!!.jsonPrimitive.content)
        assertEquals(
            "5000.0",
            body["locationBias"]!!.jsonObject["circle"]!!.jsonObject["radius"]!!.jsonPrimitive.content,
        )
        assertNull(body["locationRestriction"])

        assertEquals(2, places.size)
        val first = places[0]
        assertEquals("ChIJ1", first.id)
        assertEquals("ナマステ", first.name)
        assertEquals("インド料理店", first.primaryTypeLabel)
        assertEquals(4.3, first.rating!!, 0.0)
        assertTrue(first.isEatery)
    }

    @Test
    fun nearbyRestrictionUsesRectangleAndDistanceRanking() = runBlocking {
        enqueue("{}")
        val result = api.searchText(
            "カレー",
            restrictTo = GeoBounds(LatLng(35.0, 139.0), LatLng(36.0, 140.0)),
            rankByDistance = true,
        )
        assertTrue(result.isEmpty())
        val body = bodyOf(server.takeRequest())
        val rect = body["locationRestriction"]!!.jsonObject["rectangle"]!!.jsonObject
        assertEquals("35.0", rect["low"]!!.jsonObject["latitude"]!!.jsonPrimitive.content)
        assertEquals("140.0", rect["high"]!!.jsonObject["longitude"]!!.jsonPrimitive.content)
        assertEquals("DISTANCE", body["rankPreference"]!!.jsonPrimitive.content)
    }

    @Test
    fun autocompleteSendsSessionTokenJapaneseAndJpOnly() = runBlocking {
        enqueue(AUTOCOMPLETE_RESPONSE)
        val s = api.autocomplete("高田", "session-1")

        val req = server.takeRequest()
        assertEquals("/v1/places:autocomplete", req.url.encodedPath)
        assertEquals(PlacesFieldMasks.AUTOCOMPLETE, req.headers["X-Goog-FieldMask"])
        val body = bodyOf(req)
        assertEquals("session-1", body["sessionToken"]!!.jsonPrimitive.content)
        assertEquals("ja", body["languageCode"]!!.jsonPrimitive.content)
        assertEquals("JP", body["regionCode"]!!.jsonPrimitive.content)
        assertEquals("jp", body["includedRegionCodes"]!!.toString().trim('[', ']', '"'))

        assertEquals(1, s.size) // the query prediction without a place is skipped
        assertEquals("ChIJbaba", s[0].placeId)
        assertEquals("高田馬場駅", s[0].mainText)
        assertEquals("東京都新宿区", s[0].secondaryText)
    }

    @Test
    fun autocompleteSendsTheOriginAndParsesDistanceMeters() = runBlocking {
        enqueue(
            """{"suggestions":[
              {"placePrediction":{"placeId":"A","text":{"text":"やまもと歯科"},"distanceMeters":1240,
                "structuredFormat":{"mainText":{"text":"やまもと歯科"},"secondaryText":{"text":"横浜市中区"}}}},
              {"placePrediction":{"placeId":"B","text":{"text":"やまもと歯科"}}}]}""",
        )
        val s = api.autocomplete("やまもと歯科", "t", origin = LatLng(35.4437, 139.638))

        val req = server.takeRequest()
        assertEquals(true, PlacesFieldMasks.AUTOCOMPLETE.contains("suggestions.placePrediction.distanceMeters"))
        val origin = bodyOf(req)["origin"]!!.jsonObject
        assertEquals(35.4437, origin["latitude"]!!.jsonPrimitive.double, 1e-9)
        assertEquals(139.638, origin["longitude"]!!.jsonPrimitive.double, 1e-9)
        assertEquals(1240, s[0].distanceMeters)
        assertEquals(null, s[1].distanceMeters)
    }

    @Test
    fun autocompleteWithoutAnOriginSendsNone() = runBlocking {
        enqueue(AUTOCOMPLETE_RESPONSE)
        api.autocomplete("高田", "t")
        assertEquals(false, bodyOf(server.takeRequest()).containsKey("origin"))
    }

    @Test
    fun detailsRequestHasLanguageRegionSessionAndFieldMask() = runBlocking {
        enqueue(DETAILS_RESPONSE)
        val place = api.details("ChIJ1", "session-1")

        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/v1/places/ChIJ1", req.url.encodedPath)
        assertEquals("ja", req.url.queryParameter("languageCode"))
        assertEquals("JP", req.url.queryParameter("regionCode"))
        assertEquals("session-1", req.url.queryParameter("sessionToken"))
        assertEquals(PlacesFieldMasks.DETAILS, req.headers["X-Goog-FieldMask"])

        assertEquals("03-1234-5678", place.phone)
        assertEquals("https://example.com/", place.websiteUri)
        assertEquals(true, place.openingHours!!.openNow)
        assertEquals(7, place.openingHours!!.weekdayDescriptions.size)
        assertEquals("places/ChIJ1/photos/P1", place.photos.single().name)
    }

    @Test
    fun apiErrorsBecomeGoogleApiException() {
        enqueue("""{"error":{"code":403,"message":"API key not valid","status":"PERMISSION_DENIED"}}""", code = 403)
        val e = assertThrows(GoogleApiException::class.java) { runBlocking { api.details("x") } }
        assertEquals(403, e.code)
        assertEquals("PERMISSION_DENIED", e.status)
        assertTrue(e.message!!.contains("API key not valid"))
    }

    @Test
    fun photoUrlPointsAtMediaEndpoint() {
        val url = api.photoUrl("places/ChIJ1/photos/P1", 600)
        assertEquals(server.url("/v1/places/ChIJ1/photos/P1/media?maxWidthPx=600").toString(), url)
        assertFalse(url.contains("key="))
    }

    @Test
    fun headersInterceptorAddsKeyPackageAndCertOnlyForGoogleHosts() {
        val seen = mutableListOf<okhttp3.Headers>()
        val client = OkHttpClient.Builder()
            .addInterceptor(
                GoogleApiHeadersInterceptor(
                    apiKey = { "KEY1" }, packageName = "io.github.nianztianp.yurusaka", certSha1 = { "ABCD" },
                    appliesTo = { it.url.encodedPath.startsWith("/v1/") },
                ),
            )
            .addInterceptor { chain -> seen += chain.request().headers; chain.proceed(chain.request()) }
            .build()
        enqueue("{}"); enqueue("{}")

        client.newCall(okhttp3.Request.Builder().url(server.url("/v1/places/a")).build()).execute().close()
        client.newCall(okhttp3.Request.Builder().url(server.url("/other")).build()).execute().close()

        assertEquals("KEY1", seen[0]["X-Goog-Api-Key"])
        assertEquals("io.github.nianztianp.yurusaka", seen[0]["X-Android-Package"])
        assertEquals("ABCD", seen[0]["X-Android-Cert"])
        assertNull(seen[1]["X-Goog-Api-Key"])
        assertNotNull(seen[0])
    }

    @Test
    fun sessionRotatesToANewToken() {
        var n = 0
        val s = PlacesSession { "t${n++}" }
        assertEquals("t0", s.current())
        assertEquals("t0", s.current())
        s.rotate()
        assertEquals("t1", s.current())
    }

    private companion object {
        const val SEARCH_RESPONSE = """{"places":[
          {"id":"ChIJ1","displayName":{"text":"ナマステ","languageCode":"ja"},"formattedAddress":"東京都新宿区高田馬場1-1",
           "location":{"latitude":35.7127,"longitude":139.7038},"types":["indian_restaurant","restaurant","food"],
           "primaryType":"indian_restaurant","primaryTypeDisplayName":{"text":"インド料理店","languageCode":"ja"},
           "rating":4.3,"userRatingCount":210},
          {"id":"ChIJ2","displayName":{"text":"カレー堂"},"location":{"latitude":35.71,"longitude":139.70},"types":["restaurant"]},
          {"id":"ChIJnoloc","displayName":{"text":"位置なし"}}
        ]}"""

        const val AUTOCOMPLETE_RESPONSE = """{"suggestions":[
          {"placePrediction":{"place":"places/ChIJbaba","placeId":"ChIJbaba",
            "text":{"text":"高田馬場駅, 東京都新宿区"},
            "structuredFormat":{"mainText":{"text":"高田馬場駅"},"secondaryText":{"text":"東京都新宿区"}},
            "types":["train_station"]}},
          {"queryPrediction":{"text":{"text":"高田馬場 カレー"}}}
        ]}"""

        const val DETAILS_RESPONSE = """{"id":"ChIJ1","displayName":{"text":"ナマステ"},"formattedAddress":"東京都新宿区",
          "location":{"latitude":35.7,"longitude":139.7},"types":["restaurant"],
          "regularOpeningHours":{"openNow":true,"weekdayDescriptions":["月曜日: 11:00～22:00","火曜日: 11:00～22:00","水曜日: 11:00～22:00","木曜日: 11:00～22:00","金曜日: 11:00～22:00","土曜日: 11:00～22:00","日曜日: 定休日"]},
          "nationalPhoneNumber":"03-1234-5678","websiteUri":"https://example.com/",
          "photos":[{"name":"places/ChIJ1/photos/P1","widthPx":800,"heightPx":600}]}"""
    }

    @Test
    fun aBodyOfTheWrongShapeIsAnApiErrorNotACrash() {
        enqueue("""{"places": "not-a-list"}""")
        val e = assertThrows(GoogleApiException::class.java) { runBlocking { api.searchText("x") } }
        assertEquals(200, e.code)
        enqueue("not json at all")
        assertThrows(GoogleApiException::class.java) { runBlocking { api.details("ChIJ1") } }
    }

    @Test
    fun repeatedPlaceIdsAreDroppedBecauseTheyAreListKeys() = runBlocking {
        enqueue(
            """{"suggestions":[
              {"placePrediction":{"placeId":"A","text":{"text":"a"}}},
              {"placePrediction":{"placeId":"A","text":{"text":"a again"}}},
              {"placePrediction":{"placeId":"B","text":{"text":"b"}}}]}""",
        )
        assertEquals(listOf("A", "B"), api.autocomplete("a", "token").map { it.placeId })
        enqueue("""{"places":[{"id":"P","location":{"latitude":35.0,"longitude":139.0}},{"id":"P","location":{"latitude":35.0,"longitude":139.0}}]}""")
        assertEquals(1, api.searchText("p").size)
    }
}

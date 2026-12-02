package io.github.nianztianp.yurusaka.data.netlog

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class RequestLogInterceptorTest {
    private val records = mutableListOf<RequestLogRecord>()
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        var now = 1_000L
        client = OkHttpClient.Builder()
            .addInterceptor(RequestLogInterceptor({ records += it }, clock = { now.also { now += 25 } }))
            .build()
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun recordsGetWithMaskedQueryAndResponseSize() {
        server.enqueue(MockResponse.Builder().code(200).body("""{"ok":true}""").build())
        val url = server.url("/v1/places/abc").newBuilder()
            .addQueryParameter("languageCode", "ja").addQueryParameter("key", "AIzaSECRET").build()

        client.newCall(Request.Builder().url(url).header("X-Goog-FieldMask", "id,displayName").build()).execute().close()

        val r = records.single()
        assertEquals("GET", r.method)
        assertEquals(server.hostName, r.host)
        assertEquals("/v1/places/abc", r.endpoint)
        assertEquals("languageCode=ja&key=***", r.params)
        assertEquals("id,displayName", r.fieldMask)
        assertEquals(200, r.statusCode)
        assertEquals(11L, r.responseBytes)
        assertEquals(1_000L, r.timestampMs)
        assertEquals(25L, r.durationMs)
        assertNull(r.body)
        assertNull(r.error)
    }

    @Test
    fun recordsPostBodyMaskedAndNeverTheKeyHeader() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val body = """{"input":"カレー","sessionToken":"tok-1"}""".toRequestBody("application/json".toMediaType())

        client.newCall(
            Request.Builder().url(server.url("/v1/places:autocomplete"))
                .header("X-Goog-Api-Key", "AIzaSECRET").post(body).build(),
        ).execute().close()

        val r = records.single()
        assertEquals("POST", r.method)
        assertEquals("/v1/places:autocomplete", r.endpoint)
        assertNotNull(r.body)
        assertTrue(r.body!!.contains("カレー"))
        assertFalse(r.body!!.contains("tok-1"))
        assertFalse(r.toString().contains("AIzaSECRET"))
    }

    @Test
    fun recordsHttpErrorStatus() {
        server.enqueue(MockResponse.Builder().code(403).body("""{"error":{}}""").build())
        client.newCall(Request.Builder().url(server.url("/x")).build()).execute().close()
        assertEquals(403, records.single().statusCode)
    }

    @Test
    fun recordsNetworkFailureAndRethrows() {
        server.enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build())
        val failed = try {
            client.newCall(Request.Builder().url(server.url("/x")).build()).execute().close()
            false
        } catch (_: IOException) {
            true
        }
        assertTrue(failed)
        val r = records.single()
        assertEquals(0, r.statusCode)
        assertEquals(-1L, r.responseBytes)
        assertNotNull(r.error)
    }

    @Test
    fun keysAreRedactedFromEndpointParamsBodyAndErrorEvenInOddPlaces() {
        val secret = "TopSecretValue123"
        val secretClient = OkHttpClient.Builder()
            .addInterceptor(RequestLogInterceptor({ records += it }, knownSecrets = { listOf(secret) }))
            .build()
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val url = server.url("/v1/$secret/things").newBuilder().addQueryParameter("foo", "a-$secret-b").build()
        val body = """{"note":"use $secret here","password":"pw"}""".toRequestBody("application/json".toMediaType())
        secretClient.newCall(
            Request.Builder().url(url).header("Authorization", "Bearer $secret").header("apikey", secret)
                .header("x-rapidapi-key", secret).post(body).build(),
        ).execute().close()

        val r = records.single()
        val all = r.toString()
        assertFalse(all, all.contains(secret))
        assertFalse(all, all.contains("pw\""))
        assertEquals("/v1/***/things", r.endpoint)
    }

    @Test
    fun bearerAndSupabaseHeadersNeverAppearInTheRecord() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.c2lnbmF0dXJl"
        client.newCall(
            Request.Builder().url(server.url("/rest/v1/favorites?apikey=$jwt&token=t0k3n"))
                .header("Authorization", "Bearer $jwt").header("apikey", jwt).build(),
        ).execute().close()
        val all = records.single().toString()
        assertFalse(all, all.contains(jwt))
        assertFalse(all, all.contains("t0k3n"))
    }

    @Test
    fun errorMessagesAreScrubbed() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.c2lnbmF0dXJl"
        val failing = OkHttpClient.Builder()
            .addInterceptor(RequestLogInterceptor({ records += it }))
            .addInterceptor { throw IOException("failed for Bearer $jwt key=AIza${"y".repeat(35)}") }
            .build()
        runCatching { failing.newCall(Request.Builder().url(server.url("/x")).build()).execute().close() }
        val error = records.single().error!!
        assertFalse(error, error.contains(jwt))
        assertFalse(error, error.contains("AIzay"))
    }

    @Test
    fun keysOfTheSecondAndThirdRapidApiSlotAreMaskedInThePath() {
        val masking = OkHttpClient.Builder()
            .addInterceptor(RequestLogInterceptor({ records += it }, knownSecrets = { listOf("SLOT2-KEY-VALUE", "SLOT3-KEY-VALUE") }))
            .build()
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val url = server.url("/route_transit/SLOT2-KEY-VALUE").newBuilder().addQueryParameter("note", "SLOT3-KEY-VALUE").build()
        masking.newCall(Request.Builder().url(url).build()).execute().close()
        val r = records.single()
        assertFalse(r.endpoint.contains("SLOT2-KEY-VALUE"))
        assertFalse(r.params.contains("SLOT3-KEY-VALUE"))
    }

    @Test
    fun aRequestTaggedAsBodyOptOutIsLoggedWithoutItsBody() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val body = """{"locationRestriction":{"rectangle":{"low":{"latitude":35.46,"longitude":139.62}}}}""".toRequestBody("application/json".toMediaType())

        client.newCall(
            Request.Builder().url(server.url("/v1/places:searchText")).header("X-Goog-FieldMask", "places.id")
                .tag(RequestLogBodyOptOut::class.java, RequestLogBodyOptOut).post(body).build(),
        ).execute().close()

        val r = records.single()
        assertNull(r.body)
        assertEquals("places.id", r.fieldMask)
        assertEquals(200, r.statusCode)
    }
}

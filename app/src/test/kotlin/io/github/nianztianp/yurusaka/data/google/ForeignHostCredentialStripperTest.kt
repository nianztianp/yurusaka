package io.github.nianztianp.yurusaka.data.google

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** A place photo redirects to googleusercontent.com: the API key and the app identity must not follow it there. */
class ForeignHostCredentialStripperTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.close()

    @Test fun credentialsStayOnTheirOwnHostAcrossARedirect() {
        val port = server.port
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "http://localhost:$port/image").build())
        server.enqueue(MockResponse.Builder().code(200).body("img").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(
                GoogleApiHeadersInterceptor(
                    apiKey = { "KEY1" }, packageName = "io.github.nianztianp.yurusaka", certSha1 = { "ABCD" },
                    appliesTo = { true },
                ),
            )
            // 127.0.0.1 plays places.googleapis.com, localhost plays the CDN host.
            .addNetworkInterceptor(ForeignHostCredentialStripper(googleHosts = setOf("127.0.0.1")))
            .build()

        client.newCall(Request.Builder().url("http://127.0.0.1:$port/v1/places/a/photos/b/media").build()).execute().close()

        val first = server.takeRequest()
        assertEquals("KEY1", first.headers["X-Goog-Api-Key"])
        assertEquals("io.github.nianztianp.yurusaka", first.headers["X-Android-Package"])
        assertEquals("ABCD", first.headers["X-Android-Cert"])
        val second = server.takeRequest()
        assertEquals("/image", second.url.encodedPath)
        assertNull(second.headers["X-Goog-Api-Key"])
        assertNull(second.headers["X-Android-Package"])
        assertNull(second.headers["X-Android-Cert"])
    }

    @Test fun aGoogleKeyWithAnInvisibleCharacterFailsAsIoErrorNotACrash() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(GoogleApiHeadersInterceptor(apiKey = { "AIza\nbroken" }, packageName = "p", certSha1 = { null }, appliesTo = { true }))
            .build()
        org.junit.Assert.assertThrows(java.io.IOException::class.java) {
            client.newCall(Request.Builder().url(server.url("/x")).build()).execute().close()
        }
    }
}

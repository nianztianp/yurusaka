package io.github.nianztianp.yurusaka.data.update

import io.github.nianztianp.yurusaka.data.ApiJson
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class GithubReleaseApiTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var other: MockWebServer
    private lateinit var api: GithubReleaseApi

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        other = MockWebServer().apply { start() }
        api = GithubReleaseApi(OkHttpClient(), ApiJson.instance, server.url("/"), "owner/repo")
    }

    @After
    fun tearDown() {
        server.close()
        other.close()
    }

    private fun respond(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private val release = """
        {"tag_name":"v0.3.6","name":"0.3.6","body":"  ・共有先に追加  ","draft":false,
         "assets":[{"id":11,"name":"notes.txt","size":3},{"id":42,"name":"yurusaka-0.3.6.apk","size":4,"state":"uploaded"}]}
    """.trimIndent()

    private fun rel(tag: String, draft: Boolean = false, apk: Boolean = true) =
        """{"tag_name":"$tag","body":"n $tag","draft":$draft,"prerelease":${tag.contains("-dev")},"assets":[""" +
            (if (apk) """{"id":${tag.hashCode().toLong() and 0xffff},"name":"yurusaka-$tag.apk","size":4,"state":"uploaded"}""" else "") + "]}"

    @Test
    fun `with previews the highest version wins, skipping drafts, releases without an apk and odd tags`() = runBlocking {
        respond(
            "[" + listOf(
                rel("v0.3.0-dev.9"), rel("v0.3.0-dev.10"), rel("v0.3.1-dev.1", draft = true), rel("v0.3.2-dev.1", apk = false),
                rel("nightly"), rel("v0.2.1"),
            ).joinToString(",") + "]",
        )
        val info = api.latest("tok", includePreviews = true)
        assertEquals("v0.3.0-dev.10", info.tag)
        assertEquals("0.3.0-dev.10", info.versionName)
        val request = server.takeRequest()
        assertEquals("/repos/owner/repo/releases", request.url.encodedPath)
        assertEquals("30", request.url.queryParameter("per_page"))
    }

    @Test
    fun `with previews a stable release beats its own preview`() = runBlocking {
        respond("[" + listOf(rel("v0.3.0-dev.12"), rel("v0.3.0"), rel("v0.2.9")).joinToString(",") + "]")
        assertEquals("0.3.0", api.latest("", includePreviews = true).versionName)
    }

    @Test
    fun `with previews an empty or unusable list is NO_RELEASE`() {
        respond("[]")
        assertEquals(UpdateException.Kind.NO_RELEASE, assertThrows(UpdateException::class.java) { runBlocking { api.latest("", true) } }.kind)
        respond("[" + rel("v0.3.0", draft = true) + "]")
        assertEquals(UpdateException.Kind.NO_RELEASE, assertThrows(UpdateException::class.java) { runBlocking { api.latest("", true) } }.kind)
    }

    @Test
    fun `without previews the latest endpoint is still used`() = runBlocking {
        respond(release)
        api.latest("")
        assertEquals("/repos/owner/repo/releases/latest", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `latest reads the version and picks the apk asset`() = runBlocking {
        respond(release)
        val info = api.latest("tok")
        assertEquals("v0.3.6", info.tag)
        assertEquals("0.3.6", info.versionName)
        assertEquals(42L, info.assetId)
        assertEquals("yurusaka-0.3.6.apk", info.assetName)
        assertEquals(4L, info.sizeBytes)
        assertEquals("・共有先に追加", info.notes)
        val request = server.takeRequest()
        assertEquals("/repos/owner/repo/releases/latest", request.url.encodedPath)
        assertEquals("Bearer tok", request.headers["Authorization"])
        assertEquals("application/vnd.github+json", request.headers["Accept"])
    }

    @Test
    fun `a release without an apk is reported`() {
        respond("""{"tag_name":"v0.3.6","assets":[{"id":1,"name":"readme.txt"}]}""")
        val e = assertThrows(UpdateException::class.java) { runBlocking { api.latest("tok") } }
        assertEquals(UpdateException.Kind.NO_APK, e.kind)
    }

    @Test
    fun `http errors map to kinds`() {
        listOf(401 to UpdateException.Kind.UNAUTHORIZED, 403 to UpdateException.Kind.UNAUTHORIZED, 404 to UpdateException.Kind.NOT_FOUND, 500 to UpdateException.Kind.SERVER)
            .forEach { (code, kind) ->
                respond("{}", code)
                if (code == 404) respond("{}", 404) // the repository probe: not visible either
                val e = assertThrows(UpdateException::class.java) { runBlocking { api.latest("tok") } }
                assertEquals("HTTP $code", kind, e.kind)
            }
    }

    @Test
    fun `a 404 for the latest release but a readable repository means no release yet`() {
        respond("{}", 404)
        respond("""{"full_name":"owner/repo"}""")
        val e = assertThrows(UpdateException::class.java) { runBlocking { api.latest("tok") } }
        assertEquals(UpdateException.Kind.NO_RELEASE, e.kind)
        assertEquals("/repos/owner/repo/releases/latest", server.takeRequest().url.encodedPath)
        assertEquals("/repos/owner/repo", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `a body of an unexpected shape is a bad response`() {
        respond("[1,2,3]")
        val e = assertThrows(UpdateException::class.java) { runBlocking { api.latest("tok") } }
        assertEquals(UpdateException.Kind.BAD_RESPONSE, e.kind)
    }

    @Test
    fun `a tag that is not a version is a bad response`() {
        respond("""{"tag_name":"nightly","assets":[{"id":1,"name":"a.apk"}]}""")
        val e = assertThrows(UpdateException::class.java) { runBlocking { api.latest("tok") } }
        assertEquals(UpdateException.Kind.BAD_RESPONSE, e.kind)
    }

    @Test
    fun `download follows the redirect without the token and writes the file`() = runBlocking {
        val bytes = byteArrayOf(1, 2, 3, 4)
        other.enqueue(MockResponse.Builder().code(200).body(okio.Buffer().write(bytes)).build())
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", other.url("/blob").toString()).build())
        val target = tmp.newFile("update.apk").apply { delete() }
        val progress = mutableListOf<Pair<Long, Long>>()
        api.download(ReleaseInfo("v0.3.6", "0.3.6", 42, "a.apk", 4, ""), "tok", target) { d, t -> progress += d to t }

        assertArrayEquals(bytes, target.readBytes())
        assertEquals(4L to 4L, progress.last())
        assertFalse(java.io.File(target.parentFile, target.name + ".part").exists())
        val first = server.takeRequest()
        assertEquals("/repos/owner/repo/releases/assets/42", first.url.encodedPath)
        assertEquals("application/octet-stream", first.headers["Accept"])
        assertEquals("Bearer tok", first.headers["Authorization"])
        assertNull("the token must not follow the redirect to another host", other.takeRequest().headers["Authorization"])
    }

    @Test
    fun `a short download is an error and leaves no file`() {
        server.enqueue(MockResponse.Builder().code(200).body(okio.Buffer().write(byteArrayOf(1, 2))).build())
        val target = tmp.newFile("update.apk").apply { delete() }
        assertThrows(IOException::class.java) {
            runBlocking { api.download(ReleaseInfo("v1", "1", 1, "a.apk", 4, ""), "tok", target) { _, _ -> } }
        }
        assertFalse(target.exists())
        assertTrue(tmp.root.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }
}

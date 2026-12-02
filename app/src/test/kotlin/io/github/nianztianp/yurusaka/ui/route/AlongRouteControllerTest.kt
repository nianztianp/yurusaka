package io.github.nianztianp.yurusaka.ui.route

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.route.along.DetourLevel
import io.github.nianztianp.yurusaka.data.google.PlacesApi
import io.github.nianztianp.yurusaka.data.google.PlacesRepository
import io.github.nianztianp.yurusaka.data.local.AesGcmSecretCipher
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.ApiKeys
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.ui.search.SearchError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.crypto.KeyGenerator

class AlongRouteControllerTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var prefs: RouteSettingsRepository
    private lateinit var store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private lateinit var controller: AlongRouteController
    private val tab = "t1"

    private val from = LatLng(35.0, 139.0)
    private val to = LatLng(35.0, 139.011)
    private val now = ZonedDateTime.of(2026, 10, 22, 12, 0, 0, 0, ZoneId.of("Asia/Tokyo"))
    private val walk = Route(
        Provider.GOOGLE_WALK, now, now.plusMinutes(10), 10, null, 0,
        listOf(Leg.Walk(Stop("出発地", coord = from), Stop("目的地", coord = to), 10, 900, listOf(from, to), null)),
        durationSec = 600,
    )

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "settings.preferences_pb") })
        val cipherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val settings = SettingsRepository(store, AesGcmSecretCipher({ cipherKey }))
        val keys = ApiKeyProvider(ApiKeys(googleMaps = "test-google-key"), settings, scope)
        prefs = RouteSettingsRepository(store)
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
        controller = AlongRouteController(PlacesRepository(PlacesApi(OkHttpClient(), json, server.url("/"))), keys, prefs, scope)
    }

    @After fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun enqueueStore(id: String, legs: String = "[{\"duration\":\"330s\"},{\"duration\":\"300s\"}]") = server.enqueue(
        MockResponse.Builder().code(200).body(
            """{"places":[{"id":"$id","displayName":{"text":"$id"},"location":{"latitude":35.0005,"longitude":139.005}}],
               "routingSummaries":[{"legs":$legs}]}""",
        ).build(),
    )

    private fun await(): AlongRouteState = runBlocking {
        withTimeout(10_000) { controller.states.first { it[tab]?.loading == false } }[tab]!!
    }

    @Test fun oneRequestPerKeywordAndTheDetourIsLegsMinusTheDirectWalk() {
        enqueueStore("A")
        enqueueStore("B")
        controller.search(tab, 1L, walk, listOf("コンビニ", "スーパー"), DetourLevel.NONE)
        val state = await()

        assertEquals(AlongStatus.LOADED, state.status)
        assertEquals(2, server.requestCount)
        // 330 + 300 - 600 = 30 s: both are within 寄り道なし
        assertEquals(setOf("A", "B"), state.ranked().map { it.place.id }.toSet())
        assertTrue(state.ranked().all { it.detourSec == 30L && !it.estimated })
    }

    @Test fun changingTheLevelAndRepeatingAKeywordMakeNoNewRequest() {
        enqueueStore("A", "[{\"duration\":\"400s\"},{\"duration\":\"400s\"}]") // 200 s: 少し
        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.NONE)
        val first = await()
        assertTrue(first.ranked().isEmpty())
        assertEquals(DetourLevel.SLIGHT, first.offer()?.level)

        controller.setLevel(tab, DetourLevel.SLIGHT)
        assertEquals(listOf("A"), controller.states.value[tab]!!.ranked().map { it.place.id })

        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.SLIGHT) // same route, same keyword: cached
        await()
        assertEquals(1, server.requestCount)
        assertEquals(listOf("A"), controller.states.value[tab]!!.ranked().map { it.place.id })
    }

    @Test fun aChangedRouteDropsTheResultsAndTheCache() {
        enqueueStore("A")
        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.NONE)
        await()
        controller.retain(tab, 1L)
        assertEquals(AlongStatus.LOADED, controller.states.value[tab]?.status)

        controller.retain(tab, 2L)
        assertNull(controller.states.value[tab])
        enqueueStore("A")
        controller.search(tab, 2L, walk, listOf("コンビニ"), DetourLevel.NONE)
        await()
        assertEquals(2, server.requestCount)
    }

    @Test fun clearKeepsTheCacheForTheSameRoute() {
        enqueueStore("A")
        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.NONE)
        await()
        controller.clear(tab)
        assertNull(controller.states.value[tab])
        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.NONE)
        await()
        assertEquals(1, server.requestCount)
    }

    @Test fun missingLegsGiveAnEstimate() {
        enqueueStore("A", "[]")
        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.FULL)
        val c = await().ranked().single()
        assertTrue(c.estimated)
    }

    @Test fun anApiErrorFailsTheSearchWithoutCrashing() {
        server.enqueue(MockResponse.Builder().code(403).body("""{"error":{"code":403,"status":"PERMISSION_DENIED","message":"no"}}""").build())
        controller.search(tab, 1L, walk, listOf("コンビニ"), DetourLevel.NONE)
        val state = await()
        assertEquals(AlongStatus.FAILED, state.status)
        assertEquals(SearchError.Api(403, "PERMISSION_DENIED"), state.error)
    }

    @Test fun theKeywordsAreRememberedForNextTime() {
        enqueueStore("A")
        controller.search(tab, 1L, walk, listOf("コンビニ", "まいばすけっと"), DetourLevel.NONE)
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        await()
        // The write follows the state change; poll the stored value rather than wait on the flow.
        val remembered = runBlocking {
            withTimeout(10_000) {
                var stored = prefs.alongLastKeywords.first()
                while (stored.isEmpty()) {
                    delay(50)
                    stored = prefs.alongLastKeywords.first()
                }
                stored
            }
        }
        assertEquals(listOf("コンビニ", "まいばすけっと"), remembered)
    }

    @Test fun followSearchStartsAtTheLiveFixAlongTheRemainingRouteAndIsAlwaysFresh() {
        val here = LatLng(35.0, 139.004)
        val remaining = listOf(here, to)
        enqueueStore("A")
        enqueueStore("A")

        controller.searchRemaining(tab, -1L, remaining, here, 240L, listOf("コンビニ"), DetourLevel.NONE)
        val first = await()

        // The origin of the request is the live fix, the polyline is the remaining part only.
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body, body.contains("\"origin\":{\"latitude\":35.0,\"longitude\":139.004}"))
        assertTrue(body, body.contains(io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec.encode(remaining).replace("\\", "\\\\")))
        assertEquals(here, first.origin)
        assertEquals(-1L, first.routeKey)
        // The detour is measured against the remaining direct walk (240 s): 330 + 300 - 240 = 390 s = 7 min.
        assertTrue(first.ranked().isEmpty())
        controller.setLevel(tab, DetourLevel.FULL)
        assertEquals(390L, controller.states.value[tab]!!.ranked().single().detourSec)

        // A second search for the same keyword asks again: follow searches are never served from a cache.
        controller.searchRemaining(tab, -1L, remaining, here, 240L, listOf("コンビニ"), DetourLevel.NONE)
        await()
        assertEquals(2, server.requestCount)
    }

    @Test fun followResultsBelongToTheirSessionAndGoWithIt() {
        val here = LatLng(35.0, 139.004)
        enqueueStore("A")
        controller.searchRemaining(tab, -1L, listOf(here, to), here, 240L, listOf("コンビニ"), DetourLevel.NONE)
        await()
        controller.retain(tab, -1L)
        assertEquals(AlongStatus.LOADED, controller.states.value[tab]?.status)
        controller.retain(tab, -2L) // follow restarted (経由する): the old detours do not apply
        assertNull(controller.states.value[tab])
    }
}

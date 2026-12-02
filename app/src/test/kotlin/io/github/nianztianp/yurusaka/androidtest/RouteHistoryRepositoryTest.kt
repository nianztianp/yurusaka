package io.github.nianztianp.yurusaka.androidtest

import androidx.room.Room
import io.github.nianztianp.yurusaka.data.local.YurusakaDatabase
import io.github.nianztianp.yurusaka.data.local.RouteHistoryEntity
import io.github.nianztianp.yurusaka.data.local.UserDataRepository
import io.github.nianztianp.yurusaka.data.local.toDomainOrNull
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Route history stores requests and bookmarks only; these tests pin the rules around that. */
@RunWith(RobolectricTestRunner::class)
class RouteHistoryRepositoryTest {
    /** Stand-in for Place Details: a stored place id `p-<name>` comes back with that name (PlaceStorage keeps ids only). */
    private val names = object : io.github.nianztianp.yurusaka.core.places.PlaceHydrator {
        override fun cached(placeIds: Set<String>) =
            placeIds.associateWith { PlaceRef(it, it.removePrefix("p-"), LatLng(35.7, 139.7)) }
        override suspend fun fetch(placeIds: Set<String>) = cached(placeIds)
    }

    private lateinit var db: YurusakaDatabase
    private lateinit var repo: UserDataRepository

    private fun route(from: String, to: String) = RouteRequest(
        RouteEndpoint.AtPlace(PlaceRef("p-$from", from, LatLng(35.68, 139.76))),
        RouteEndpoint.AtPlace(PlaceRef("p-$to", to, LatLng(35.71, 139.70))),
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), YurusakaDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = UserDataRepository(db.labeledPlaceDao(), db.favoriteDao(), db.placeListDao(), db.searchHistoryDao(), db.routeHistoryDao(), names)
    }

    @After
    fun tearDown() = db.close()

    private fun history(): List<RouteHistoryEntry> = runBlocking { repo.routeHistory.first() }
    private fun bookmarks(): List<RouteHistoryEntry> = runBlocking { repo.bookmarkedRoutes.first() }

    @Test
    fun aSearchIsRecordedOnceAndMovesToTheTop() = runBlocking {
        // Pauses keep updatedAt distinct so the order is well defined.
        repo.recordRoute(route("新宿駅", "高田馬場駅"))
        Thread.sleep(2)
        repo.recordRoute(route("新宿駅", "渋谷駅"))
        Thread.sleep(2)
        repo.recordRoute(route("新宿駅", "高田馬場駅"))
        assertEquals(listOf("新宿駅 → 高田馬場駅", "新宿駅 → 渋谷駅"), history().map { it.request.from.label() + " → " + it.request.to.label() })
    }

    @Test
    fun anIncompleteRequestIsNotRecorded() = runBlocking {
        repo.recordRoute(RouteRequest(from = RouteEndpoint.MyLocation))
        assertTrue(history().isEmpty())
    }

    @Test
    fun bookmarkingAddsTheRequestAndSurvivesALaterSearch() = runBlocking {
        val r = route("新宿駅", "渋谷駅")
        repo.setRouteBookmarked(r, true)
        assertEquals(1, bookmarks().size)
        repo.recordRoute(r)
        assertTrue(bookmarks().single().bookmarked)
        repo.setRouteBookmarked(r, false)
        assertTrue(bookmarks().isEmpty())
        assertEquals(1, history().size)
    }

    @Test
    fun theCapNeverDropsABookmark() = runBlocking {
        repo.setRouteBookmarked(route("A", "B"), true)
        repeat(RouteHistoryEntry.KEEP_UNBOOKMARKED + 5) { repo.recordRoute(route("X$it", "Y")) }
        assertEquals(RouteHistoryEntry.KEEP_UNBOOKMARKED + 1, history().size)
        assertEquals(1, bookmarks().size)
    }

    @Test
    fun deletingRemovesTheEntryAndItsBookmark() = runBlocking {
        val r = route("新宿駅", "渋谷駅")
        repo.setRouteBookmarked(r, true)
        repo.deleteRoute(RouteHistoryEntry.idFor(r))
        assertTrue(history().isEmpty())
        assertTrue(bookmarks().isEmpty())
    }

    @Test
    fun theStoredRowHoldsTheRequestAndNoResponseFields() = runBlocking {
        repo.recordRoute(route("新宿駅", "渋谷駅").copy(chosenPatternKey = "pattern-1"))
        val row = db.routeHistoryDao().observeRecent(10).first().single()
        val json = row.requestJson
        assertTrue(json.contains("新宿駅") && json.contains("pattern-1"))
        for (responseWord in listOf("duration", "fare", "legs", "polyline", "arriveAt", "departAt")) {
            assertFalse(json.contains(responseWord))
        }
        assertNull(RouteHistoryEntity("x", "not json", false, 0, false).toDomainOrNull())
    }

    private fun RouteEndpoint?.label(): String = (this as? RouteEndpoint.AtPlace)?.ref?.name ?: "-"
}

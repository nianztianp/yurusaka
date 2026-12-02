package io.github.nianztianp.yurusaka.core.sync

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTest {
    private fun row(id: String, at: Long, deleted: Boolean = false) =
        SyncRow(id, at, deleted, buildJsonObject { put("id", id); put("updated_at", at); put("deleted", deleted) })

    private class FakeCollection(override val table: String, rows: List<SyncRow>) : SyncCollection {
        val rows = rows.associateBy { it.id }.toMutableMap()
        override suspend fun localRows() = rows.values.toList()
        override suspend fun applyPulled(rows: List<SyncRow>) {
            for (r in rows) if ((this.rows[r.id]?.updatedAt ?: Long.MIN_VALUE) <= r.updatedAt) this.rows[r.id] = r
        }
    }

    private class FakeRemote(initial: Map<String, List<SyncRow>> = emptyMap()) : RemoteSyncStore {
        val tables = initial.mapValues { (_, v) -> v.associateBy { it.id }.toMutableMap() }.toMutableMap()
        val upsertCalls = mutableListOf<Pair<String, Int>>()
        val fetched = mutableListOf<String>()
        override suspend fun fetch(table: String): List<SyncRow> { fetched += table; return tables[table]?.values?.toList().orEmpty() }
        override suspend fun upsert(table: String, rows: List<SyncRow>) {
            upsertCalls += table to rows.size
            val t = tables.getOrPut(table) { mutableMapOf() }
            rows.forEach { t[it.id] = it }
        }
    }

    @Test fun syncsBothDirectionsAndReports() = runBlocking {
        val places = FakeCollection(SyncTables.LABELED_PLACES, listOf(row("home", 5), row("old", 1)))
        val remote = FakeRemote(mapOf(SyncTables.LABELED_PLACES to listOf(row("old", 4), row("work", 2))))
        val report = SyncEngine(listOf(places)).sync(remote)

        assertEquals(setOf("home", "old", "work"), places.rows.keys)
        assertEquals(4L, places.rows["old"]!!.updatedAt)
        assertEquals(setOf("home", "old", "work"), remote.tables[SyncTables.LABELED_PLACES]!!.keys)
        assertEquals(1, report.pushed[SyncTables.LABELED_PLACES])
        assertEquals(2, report.pulled[SyncTables.LABELED_PLACES])
        assertEquals(1, report.totalPushed)
        assertEquals(2, report.totalPulled)
    }

    @Test fun secondSyncIsANoOp() = runBlocking {
        val places = FakeCollection(SyncTables.FAVORITES, listOf(row("a", 5)))
        val remote = FakeRemote(mapOf(SyncTables.FAVORITES to listOf(row("b", 6))))
        val engine = SyncEngine(listOf(places))
        engine.sync(remote)
        remote.upsertCalls.clear()
        val second = engine.sync(remote)
        assertEquals(0, second.totalPushed + second.totalPulled)
        assertTrue(remote.upsertCalls.isEmpty())
    }

    @Test fun disabledTablesAreNeitherFetchedNorTouched() = runBlocking {
        val history = FakeCollection(SyncTables.SEARCH_HISTORY, listOf(row("q:x", 1)))
        val favorites = FakeCollection(SyncTables.FAVORITES, listOf(row("f", 1)))
        val remote = FakeRemote()
        val report = SyncEngine(listOf(favorites, history)).sync(remote, SyncTables.enabled(historySync = false))
        assertEquals(listOf(SyncTables.FAVORITES), remote.fetched)
        assertNull(remote.tables[SyncTables.SEARCH_HISTORY])
        assertEquals(setOf(SyncTables.FAVORITES), report.pushed.keys)

        SyncEngine(listOf(favorites, history)).sync(remote, SyncTables.enabled(historySync = true))
        assertEquals(setOf("q:x"), remote.tables[SyncTables.SEARCH_HISTORY]!!.keys)
    }

    @Test fun pushesInBatches() = runBlocking {
        val many = (1..450).map { row("r$it", 1) }
        val remote = FakeRemote()
        SyncEngine(listOf(FakeCollection(SyncTables.LISTS, many)), batchSize = 200).sync(remote)
        assertEquals(listOf(200, 200, 50), remote.upsertCalls.map { it.second })
    }

    @Test fun importMergesWithLastWriteWins() = runBlocking {
        val places = FakeCollection(SyncTables.LABELED_PLACES, listOf(row("keep", 9), row("update", 1), row("deleted", 10, deleted = true)))
        val applied = SyncEngine(listOf(places)).importRows(
            mapOf(SyncTables.LABELED_PLACES to listOf(row("keep", 3), row("update", 5), row("new", 2), row("deleted", 4))),
        )
        assertEquals(9L, places.rows["keep"]!!.updatedAt)
        assertEquals(5L, places.rows["update"]!!.updatedAt)
        assertTrue(places.rows["deleted"]!!.deleted)
        assertEquals(setOf("keep", "update", "deleted", "new"), places.rows.keys)
        assertEquals(2, applied[SyncTables.LABELED_PLACES])
    }
}

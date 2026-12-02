package io.github.nianztianp.yurusaka.core.export

import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.core.sync.SyncCodecs
import io.github.nianztianp.yurusaka.core.sync.SyncTables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UserDataExportTest {
    private fun place(id: String, deleted: Boolean = false) =
        LabeledPlace(id, "自宅", "home", null, "自宅 $id", LatLng(35.0, 139.0), "住所", 0, true, 10, deleted)

    @Test fun roundTripsRowsPerTable() {
        val rows = mapOf(
            SyncTables.LABELED_PLACES to listOf(place("a"), place("b")).map(SyncCodecs.labeledPlaces::toRow),
            SyncTables.SEARCH_HISTORY to listOf(SearchHistoryEntry("q:x", "x", null, 3)).map(SyncCodecs.searchHistory::toRow),
        )
        val text = UserDataExport.encode(rows, exportedAtMs = 42)
        val back = UserDataExport.decode(text)
        assertEquals(listOf("a", "b"), back.getValue(SyncTables.LABELED_PLACES).map { it.id })
        assertEquals(place("a"), SyncCodecs.labeledPlaces.fromRow(back.getValue(SyncTables.LABELED_PLACES)[0]))
        assertEquals(1, back.getValue(SyncTables.SEARCH_HISTORY).size)
        assertTrue(back.getValue(SyncTables.FAVORITES).isEmpty())
        assertTrue(back.getValue(SyncTables.LISTS).isEmpty())
    }

    @Test fun headerIsSelfDescribing() {
        val text = UserDataExport.encode(emptyMap(), 42)
        assertTrue(text, "\"app\": \"yurusaka\"" in text)
        assertTrue(text, "\"version\": 1" in text)
        assertTrue(text, "\"exportedAt\": 42" in text)
    }

    @Test fun tombstonesAreExcludedUnlessAsked() {
        val rows = mapOf(SyncTables.LABELED_PLACES to listOf(place("a"), place("gone", deleted = true)).map(SyncCodecs.labeledPlaces::toRow))
        assertEquals(1, UserDataExport.decode(UserDataExport.encode(rows, 1)).getValue(SyncTables.LABELED_PLACES).size)
        assertEquals(2, UserDataExport.decode(UserDataExport.encode(rows, 1, includeDeleted = true)).getValue(SyncTables.LABELED_PLACES).size)
    }

    @Test fun japaneseTextIsNotEscaped() {
        val rows = mapOf(SyncTables.LABELED_PLACES to listOf(SyncCodecs.labeledPlaces.toRow(place("a"))))
        assertTrue("自宅 a" in UserDataExport.encode(rows, 1))
    }

    @Test fun rejectsFilesThatAreNotOurs() {
        assertThrows(ImportException::class.java) { UserDataExport.decode("not json") }
        assertThrows(ImportException::class.java) { UserDataExport.decode("[1,2]") }
        assertThrows(ImportException::class.java) { UserDataExport.decode("""{"app":"other","version":1,"tables":{}}""") }
        assertThrows(ImportException::class.java) { UserDataExport.decode("""{"app":"yurusaka","tables":{}}""") }
        assertThrows(ImportException::class.java) { UserDataExport.decode("""{"app":"yurusaka","version":99,"tables":{}}""") }
        assertThrows(ImportException::class.java) { UserDataExport.decode("""{"app":"yurusaka","version":1}""") }
    }

    @Test fun skipsMalformedRowsButKeepsTheRest() {
        val text = """{"app":"yurusaka","version":1,"tables":{"favorites":[{"id":"ok","updated_at":1,"name":"n","lat":1,"lng":2},{"nope":1},"junk"]}}"""
        assertEquals(listOf("ok"), UserDataExport.decode(text).getValue(SyncTables.FAVORITES).map { it.id })
    }
}

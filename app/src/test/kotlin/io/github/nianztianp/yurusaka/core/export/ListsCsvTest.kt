package io.github.nianztianp.yurusaka.core.export

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListsCsvTest {
    private fun ref(name: String, id: String? = "ChIJ$name", address: String? = null) =
        PlaceRef(id, name, LatLng(35.7123, 139.7), address)

    @Test
    fun headerThenOneRowPerPlaceWithCrlf() {
        val csv = ListsCsv.encode(listOf(PlaceList("1", "カレー", 0, listOf(ref("A", address = "東京都新宿区"), ref("B", id = null)), 0)))
        val lines = csv.split("\r\n")
        assertEquals("リスト,名前,住所,緯度,経度,Place ID,Google マップ", lines[0])
        assertEquals(4, lines.size - 1 + 1) // header + 2 rows + trailing empty
        // A Google place: its id and a link only (name, address and position are Google's content, see PlaceStorage).
        assertTrue(lines[1], lines[1].startsWith("カレー,,,,,ChIJA,https://www.google.com/maps/search/?api=1&query="))
        assertTrue(lines[1], lines[1].endsWith("&query_place_id=ChIJA"))
        assertTrue(lines[2], lines[2].startsWith("カレー,B,,35.7123,139.7,,"))
        assertTrue(lines[2], lines[2].endsWith(",https://www.google.com/maps/search/?api=1&query=35.7123%2C139.7"))
        assertEquals("", lines.last())
    }

    @Test
    fun fieldsWithCommasQuotesAndNewlinesAreQuoted() {
        val csv = ListsCsv.encode(listOf(PlaceList("1", "a,b", 0, listOf(ref("He said \"hi\"", id = null, address = "1行目\n2行目")), 0)))
        assertTrue(csv, csv.contains("\"a,b\",\"He said \"\"hi\"\"\",\"1行目\n2行目\""))
    }

    @Test
    fun formulaLikeTextIsNeutralised() {
        val csv = ListsCsv.encode(listOf(PlaceList("1", "=SUM(A1)", 0, listOf(ref("+81 cafe", id = null), ref("@x", id = null), ref("-y", id = null)), 0)))
        assertTrue(csv, csv.contains("'=SUM(A1),'+81 cafe"))
        assertTrue(csv, csv.contains("'@x"))
        assertTrue(csv, csv.contains("'-y"))
    }

    @Test
    fun emptyListsGiveHeaderOnly() {
        assertEquals("リスト,名前,住所,緯度,経度,Place ID,Google マップ\r\n", ListsCsv.encode(emptyList()))
        assertEquals("リスト,名前,住所,緯度,経度,Place ID,Google マップ\r\n", ListsCsv.encode(listOf(PlaceList("1", "x", 0, emptyList(), 0))))
    }

    @Test
    fun fileNamesAreSafe() {
        assertEquals("yurusaka-lists.csv", ListsCsv.fileName(null))
        assertEquals("yurusaka-カレー_巡り.csv", ListsCsv.fileName(PlaceList("1", "カレー/巡り", 0, emptyList(), 0)))
        assertEquals("yurusaka-lists.csv", ListsCsv.fileName(PlaceList("1", "///", 0, emptyList(), 0)))
    }
}

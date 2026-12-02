package io.github.nianztianp.yurusaka.core.sync

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCodecsTest {
    private val ref = PlaceRef("p1", "高田馬場駅", LatLng(35.7125, 139.7038), "東京都新宿区", "駅")

    @Test fun labeledPlaceRoundTripsWithSnakeCaseColumns() {
        val p = LabeledPlace("id1", "実家", "family", "p1", "実家", LatLng(34.7, 135.5), "大阪府", 3, true, 123, false, lastUsedAt = 55)
        val row = SyncCodecs.labeledPlaces.toRow(p)
        assertEquals("id1", row.id)
        assertEquals(123, row.updatedAt)
        assertEquals(3, row.data["sort_order"]!!.jsonPrimitive.content.toInt())
        assertTrue(row.data.containsKey("place_id"))
        // lastUsedAt is device-local and never leaves the phone
        assertEquals(p.copy(lastUsedAt = 0), SyncCodecs.labeledPlaces.fromRow(row))
    }

    @Test fun nullablesSurviveAsJsonNull() {
        val p = LabeledPlace("i", "自宅", "home", null, "自宅", LatLng(1.0, 2.0), null, 0, false, 1)
        val row = SyncCodecs.labeledPlaces.toRow(p)
        assertEquals(JsonNull, row.data["place_id"])
        assertEquals(p, SyncCodecs.labeledPlaces.fromRow(row))
    }

    @Test fun favoriteRoundTrips() {
        val f = FavoritePlace("p1", "p1", "高田馬場駅", ref.coord, "東京都", 77, true)
        assertEquals(f, SyncCodecs.favorites.fromRow(SyncCodecs.favorites.toRow(f)))
    }

    @Test fun listRoundTripsItsEmbeddedItems() {
        val l = PlaceList("l1", "行きたい店", 2, listOf(ref, PlaceRef(null, "ピン", LatLng(1.0, 2.0))), 88)
        val row = SyncCodecs.lists.toRow(l)
        assertEquals(2, (row.data["items"] as kotlinx.serialization.json.JsonArray).size)
        assertEquals(l, SyncCodecs.lists.fromRow(row))
    }

    @Test fun historyRoundTrips() {
        val h = SearchHistoryEntry("q:ramen", "ラーメン", null, 5)
        assertEquals(h, SyncCodecs.searchHistory.fromRow(SyncCodecs.searchHistory.toRow(h)))
    }

    @Test fun remoteRowsAreParsedFromPostgrestJson() {
        val remote = Json.parse("""{"id":"x","user_id":"u","label":"職場","icon":"work","place_id":null,"name":"本社",
            "lat":35.1,"lng":139.2,"address":null,"sort_order":1,"pinned":true,"updated_at":1760000000123,"deleted":false}""")
        val row = SyncRow.fromJson(remote)!!
        assertEquals(1760000000123, row.updatedAt)
        val p = SyncCodecs.labeledPlaces.fromRow(row)!!
        assertEquals("職場", p.label)
        assertTrue(p.pinned)
        assertNull(p.placeId)
    }

    @Test fun malformedRowsAreSkippedNotFatal() {
        assertNull(SyncRow.fromJson(buildJsonObject { put("id", "x") }))
        assertNull(SyncRow.fromJson(buildJsonObject { put("updated_at", 1) }))
        val noName = SyncRow("x", 1, false, buildJsonObject { put("id", "x"); put("label", "自宅") })
        assertNull(SyncCodecs.labeledPlaces.fromRow(noName))
        assertNull(SyncCodecs.favorites.fromRow(noName))
    }

    private object Json {
        fun parse(s: String): JsonObject = kotlinx.serialization.json.Json.parseToJsonElement(s) as JsonObject
    }
}

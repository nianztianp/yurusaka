package io.github.nianztianp.yurusaka.core.places

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.MyPlaceLabels
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyPlacesTest {
    private fun lp(
        id: String, label: String = MyPlaceLabels.HOME, at: LatLng = LatLng(35.0, 139.0), order: Int = 0,
        used: Long = 0, deleted: Boolean = false, name: String = id,
    ) = LabeledPlace(id, label, MyPlaceLabels.iconFor(label), null, name, at, null, order, false, 1, deleted, used)

    // Tokyo-ish positions: 実家 in Osaka, 自宅 in Tokyo, 別宅 in Nagoya
    private val tokyo = LatLng(35.68, 139.76)
    private val osaka = LatLng(34.69, 135.50)
    private val nagoya = LatLng(35.18, 136.91)

    @Test fun nearestHomeWins() {
        val homes = listOf(lp("osaka", MyPlaceLabels.FAMILY_HOME, osaka), lp("tokyo", MyPlaceLabels.HOME, tokyo), lp("nagoya", MyPlaceLabels.SECOND_HOME, nagoya))
        assertEquals("tokyo", HomePicker.pick(homes, LatLng(35.7, 139.7))!!.id)
        assertEquals("osaka", HomePicker.pick(homes, LatLng(34.7, 135.5))!!.id)
        assertEquals(listOf("nagoya", "osaka", "tokyo"), HomePicker.ranked(homes, LatLng(35.1, 136.9)).map { it.id })
    }

    @Test fun mostRecentlyUsedWinsWhenAsked() {
        val homes = listOf(lp("a", at = tokyo, used = 5), lp("b", at = osaka, used = 9), lp("c", at = nagoya, used = 1))
        assertEquals("b", HomePicker.pick(homes, tokyo, HomeStrategy.MOST_RECENT)!!.id)
    }

    @Test fun withoutPositionNearestFallsBackToMostRecent() {
        val homes = listOf(lp("a", used = 1, order = 0), lp("b", used = 7, order = 1))
        assertEquals("b", HomePicker.pick(homes, null)!!.id)
    }

    @Test fun neverUsedHomesFallBackToOrder() {
        val homes = listOf(lp("second", order = 1), lp("first", order = 0))
        assertEquals("first", HomePicker.pick(homes, null)!!.id)
    }

    @Test fun nearestTieBreaksByRecentUse() {
        val homes = listOf(lp("a", at = tokyo, used = 1), lp("b", at = tokyo, used = 2))
        assertEquals("b", HomePicker.pick(homes, tokyo)!!.id)
    }

    @Test fun onlyHomeLabelsAndLiveRowsCount() {
        val places = listOf(lp("work", MyPlaceLabels.WORK), lp("gone", deleted = true), lp("custom", "祖母の家"), lp("ok", MyPlaceLabels.SECOND_HOME))
        assertEquals(listOf("ok"), HomePicker.homes(places).map { it.id })
        assertNull(HomePicker.pick(listOf(lp("work", MyPlaceLabels.WORK)), tokyo))
    }

    @Test fun iconsFollowLabels() {
        assertEquals("home", MyPlaceLabels.iconFor("自宅"))
        assertEquals("work", MyPlaceLabels.iconFor(" 職場 "))
        assertEquals("star", MyPlaceLabels.iconFor("祖母の家"))
        assertTrue(MyPlaceLabels.isHome("実家"))
    }

    @Test fun moveDownSwapsNeighboursAndStampsOnlyChangedRows() {
        val places = listOf(lp("a", order = 0), lp("b", order = 1), lp("c", order = 2))
        val changed = MyPlacesOrdering.move(places, "a", +1, nowMs = 99)
        assertEquals(setOf("a", "b"), changed.map { it.id }.toSet())
        assertEquals(1, changed.first { it.id == "a" }.order)
        assertEquals(0, changed.first { it.id == "b" }.order)
        assertTrue(changed.all { it.updatedAt == 99L })
    }

    @Test fun moveAtTheEdgeDoesNothing() {
        val places = listOf(lp("a", order = 0), lp("b", order = 1))
        assertTrue(MyPlacesOrdering.move(places, "a", -1, 1).isEmpty())
        assertTrue(MyPlacesOrdering.move(places, "b", +1, 1).isEmpty())
        assertTrue(MyPlacesOrdering.move(places, "zzz", +1, 1).isEmpty())
    }

    @Test fun moveRenumbersGappedOrders() {
        val places = listOf(lp("a", order = 10), lp("b", order = 20), lp("c", order = 30))
        val changed = MyPlacesOrdering.move(places, "c", -1, 5).associate { it.id to it.order }
        assertEquals(mapOf("a" to 0, "c" to 1, "b" to 2), changed)
    }

    @Test fun moveIgnoresDeletedRows() {
        val places = listOf(lp("a", order = 0), lp("x", order = 1, deleted = true), lp("b", order = 2))
        val changed = MyPlacesOrdering.move(places, "a", +1, 5).associate { it.id to it.order }
        assertEquals(mapOf("b" to 0, "a" to 1), changed)
    }

    @Test fun historyIdsDedupeByQueryOrPlace() {
        assertEquals(SearchHistoryEntry.idFor("インド料理  @ 駅", null), SearchHistoryEntry.idFor(" インド料理 @ 駅 ", null))
        assertEquals("p:abc", SearchHistoryEntry.idFor("何でも", "abc"))
        assertEquals("q:ramen", SearchHistoryEntry.idFor("RAMEN", null))
    }

    @Test fun favoriteIdIsThePlaceIdOrTheCoordinate() {
        assertEquals("abc", FavoritePlace.idFor(PlaceRef("abc", "n", LatLng(1.0, 2.0))))
        assertEquals("pt:1,2", FavoritePlace.idFor(PlaceRef(null, "n", LatLng(1.0, 2.0))))
    }
}

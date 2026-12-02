package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickerFavoritesTest {
    private val near = LatLng(35.0, 139.0)
    private fun f(id: String, lat: Double, address: String? = "横浜市") =
        FavoritePlace(id, id, "店$id", LatLng(lat, 139.0), address, 0L)

    @Test
    fun sortsNearestFirstAndKeepsOrderWithoutOrigin() {
        val list = listOf(f("far", 35.5), f("close", 35.01), f("mid", 35.2))
        assertEquals(listOf("close", "mid", "far"), PickerFavorites.sortNearest(list, near).map { it.id })
        assertEquals(listOf("far", "close", "mid"), PickerFavorites.sortNearest(list, null).map { it.id })
    }

    @Test
    fun matchesNameOrAddressNearestFirst() {
        val list = listOf(f("b", 35.4, "東京都"), f("a", 35.1, "東京都"), f("c", 35.0, "大阪"))
        assertEquals(listOf("a", "b"), PickerFavorites.matching(list, "東京", near).map { it.id })
        assertEquals(listOf("c"), PickerFavorites.matching(list, "店c", near).map { it.id })
        assertEquals(emptyList<FavoritePlace>(), PickerFavorites.matching(list, " ", near))
    }

    @Test
    fun subtitleJoinsDistanceAndAddress() {
        assertEquals("1.1 km · 横浜市", PickerFavorites.subtitle(f("a", 35.01), near))
        assertEquals("横浜市", PickerFavorites.subtitle(f("a", 35.01), null))
        assertNull(PickerFavorites.subtitle(f("a", 35.01, " "), null))
    }
}

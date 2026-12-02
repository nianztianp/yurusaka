package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SuggestionDisplayTest {
    private fun s(id: String, meters: Int?, address: String? = "横浜市中区") =
        PlaceSuggestion(id, "x", "やまもと歯科", address, distanceMeters = meters)

    @Test
    fun distanceFormats() {
        assertEquals("0 m", SuggestionDisplay.distance(0))
        assertEquals("350 m", SuggestionDisplay.distance(352))
        assertEquals("1 km", SuggestionDisplay.distance(1_000))
        assertEquals("1.2 km", SuggestionDisplay.distance(1_240))
        assertEquals("9.9 km", SuggestionDisplay.distance(9_940))
        assertEquals("12 km", SuggestionDisplay.distance(12_400))
    }

    @Test
    fun subtitleJoinsDistanceAndAddress() {
        assertEquals("1.2 km · 横浜市中区", SuggestionDisplay.subtitle(s("a", 1_240)))
        assertEquals("横浜市中区", SuggestionDisplay.subtitle(s("a", null)))
        assertEquals("350 m", SuggestionDisplay.subtitle(s("a", 350, null)))
        assertNull(SuggestionDisplay.subtitle(s("a", null, " ")))
    }

    @Test
    fun nearestNeedsAtLeastTwoDistances() {
        assertNull(SuggestionDisplay.nearestPlaceId(listOf(s("a", 500), s("b", null))))
        assertNull(SuggestionDisplay.nearestPlaceId(emptyList()))
        assertEquals("b", SuggestionDisplay.nearestPlaceId(listOf(s("a", 900), s("b", 300), s("c", null), s("d", 300))))
    }
}

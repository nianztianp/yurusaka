package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnchorsTest {
    private val ref = PlaceRef("p1", "高田馬場駅", LatLng(35.7125, 139.7038))

    @Test fun selectedPlaceBeatsPin() {
        val a = Anchors.implicit(ref, LatLng(1.0, 2.0), "ピン")!!
        assertEquals(AnchorKind.SELECTED_PLACE, a.kind)
        assertEquals("p1", a.placeId)
    }

    @Test fun pinUsedWhenNothingSelected() {
        val a = Anchors.implicit(null, LatLng(1.0, 2.0), "ピン")!!
        assertEquals(AnchorKind.MAP_PIN, a.kind)
        assertEquals("ピン", a.label)
    }

    @Test fun nullWhenNothingToUse() = assertNull(Anchors.implicit(null, null, "ピン"))

    @Test fun searchResultRemembersItsSourceText() {
        assertEquals("高田馬場", Anchors.fromSearchResult(ref, "高田馬場").sourceText)
    }
}

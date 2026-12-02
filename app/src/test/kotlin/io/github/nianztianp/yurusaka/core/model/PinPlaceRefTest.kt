package io.github.nianztianp.yurusaka.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PinPlaceRefTest {
    @Test
    fun pinHasNoPlaceIdAndKeepsItsCoordinatesInTheName() {
        val ref = pinPlaceRef("地図のピン", LatLng(35.7, 139.7))
        assertNull(ref.placeId)
        assertEquals("地図のピン (35.7,139.7)", ref.name)
        assertEquals(LatLng(35.7, 139.7), ref.coord)
    }

    @Test
    fun savedPinEntryKeepsANullPlaceIdThroughTheRef() {
        val labeled = LabeledPlace(
            id = "x", label = "自宅", icon = "home", placeId = null, name = "地図のピン (35.7,139.7)",
            coord = LatLng(35.7, 139.7), address = null, order = 0, pinned = true, updatedAt = 0,
        )
        assertNull(labeled.toRef().placeId)
        assertEquals(LatLng(35.7, 139.7), labeled.toRef().coord)
    }
}

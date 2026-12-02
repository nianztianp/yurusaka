package io.github.nianztianp.yurusaka.core

import io.github.nianztianp.yurusaka.core.model.GeoBounds
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private val tokyo = LatLng(35.681236, 139.767125)

    @Test
    fun queryStringIsLocaleIndependentAndTrimmed() {
        assertEquals("35.681236,139.767125", tokyo.toQueryString())
        assertEquals("35.5,139", LatLng(35.5, 139.0).toQueryString())
    }

    @Test
    fun roundingForPrivacyIsAbout100m() {
        val r = LatLng(35.681236, 139.767125).rounded()
        assertEquals(35.681, r.lat, 1e-9)
        assertEquals(139.767, r.lng, 1e-9)
        assertTrue(tokyo.distanceTo(r) < 150)
    }

    @Test
    fun distanceIsReasonable() {
        val shibuya = LatLng(35.658034, 139.701636)
        val d = tokyo.distanceTo(shibuya)
        assertTrue("distance $d", d in 6_000.0..7_500.0)
        assertEquals(0.0, tokyo.distanceTo(tokyo), 1e-6)
    }

    @Test
    fun boundsAroundContainCenterAndScale() {
        val b = GeoBounds.around(tokyo, 800.0)
        assertTrue(b.southWest.lat < tokyo.lat && tokyo.lat < b.northEast.lat)
        assertTrue(b.southWest.lng < tokyo.lng && tokyo.lng < b.northEast.lng)
        val half = tokyo.distanceTo(LatLng(b.northEast.lat, tokyo.lng))
        assertEquals(800.0, half, 5.0)
    }

    @Test
    fun eateryDetection() {
        fun place(vararg types: String, primary: String? = null) =
            Place("id", "n", null, tokyo, types = types.toList(), primaryType = primary)
        assertTrue(place("indian_restaurant", "food").isEatery)
        assertTrue(place("point_of_interest", primary = "cafe").isEatery)
        assertFalse(place("train_station", "transit_station").isEatery)
    }
}

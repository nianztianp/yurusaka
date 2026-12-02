package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlongCandidatesTest {
    /** 1 km east along latitude 35. */
    private val route = listOf(LatLng(35.0, 139.0), LatLng(35.0, 139.0 + 0.011))

    /** 0.0009 degrees of latitude is about 100 m. */
    private fun place(id: String, eastFrac: Double, northDeg: Double) =
        Place(id, id, null, LatLng(35.0 + northDeg, 139.0 + 0.011 * eastFrac))

    @Test
    fun usesGoogleLegsAndSubtractsTheDirectWalk() {
        val c = AlongCandidates.build("コンビニ", listOf(AlongHit(place("a", 0.5, 0.0009), listOf(400L, 320L))), route, directSec = 600).single()
        assertEquals(120L, c.detourSec)
        assertEquals(400L, c.toPlaceSec)
        assertFalse(c.estimated)
        assertEquals(setOf("コンビニ"), c.keywords)
        assertEquals(500.0, c.alongM, 15.0)
        assertEquals(100.0, c.offsetM, 5.0)
    }

    @Test
    fun withoutTwoLegsItFallsBackToAGeometricEstimateMarkedAsSuch() {
        val hits = listOf(
            AlongHit(place("none", 0.5, 0.0009)),
            AlongHit(place("one", 0.5, 0.0009), listOf(300L)),
            AlongHit(place("three", 0.5, 0.0009), listOf(1L, 2L, 3L)),
        )
        val out = AlongCandidates.build("x", hits, route, directSec = 600)
        assertEquals(3, out.size)
        out.forEach {
            assertTrue(it.estimated)
            assertNull(it.toPlaceSec)
            assertEquals(150.0, it.detourSec.toDouble(), 10.0) // about 100 m out and back at 80 m/min
        }
    }

    @Test
    fun anEstimateFarFromTheRouteIsDropped() {
        val far = AlongHit(place("far", 0.5, 0.01)) // about 1.1 km off the line
        assertTrue(AlongCandidates.build("x", listOf(far), route, 600).isEmpty())
    }
}

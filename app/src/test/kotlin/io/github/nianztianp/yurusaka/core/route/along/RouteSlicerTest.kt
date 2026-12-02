package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSlicerTest {
    /** 1.1 km east, then 1.1 km north. */
    private val line = listOf(LatLng(35.0, 139.0), LatLng(35.0, 139.012), LatLng(35.01, 139.012))
    private val geometry = RouteGeometry(line)

    private fun slice(pos: LatLng): List<LatLng> {
        val snap = geometry.snap(pos)!!
        return RouteSlicer.remaining(line, snap.point, snap.segment)
    }

    @Test fun atTheStartItIsTheWholeRoute() {
        assertEquals(line, slice(LatLng(35.0, 139.0)))
    }

    @Test fun inTheMiddleItStartsAtTheSnappedPointAndKeepsTheRest() {
        val s = slice(LatLng(35.0002, 139.006)) // beside the first leg, 22 m north of it
        assertEquals(3, s.size)
        assertEquals(35.0, s[0].lat, 1e-9)
        assertEquals(139.006, s[0].lng, 1e-6)
        assertEquals(line.drop(1), s.drop(1))
        // Its length is what is left of the route.
        assertEquals(geometry.totalM - geometry.snap(LatLng(35.0, 139.006))!!.alongM, RouteGeometry(s).totalM, 1.0)
    }

    @Test fun onTheSecondLegTheFirstOneIsGone() {
        val s = slice(LatLng(35.005, 139.0121))
        assertEquals(2, s.size)
        assertEquals(line.last(), s.last())
        assertEquals(35.005, s[0].lat, 1e-6)
    }

    @Test fun atAVertexThePointIsNotDuplicated() {
        val s = slice(LatLng(35.0, 139.012))
        assertEquals(2, s.size)
        assertTrue(s[0].distanceTo(line[1]) < 0.5)
        assertEquals(line[2], s[1])
    }

    @Test fun atTheEndItIsStillALine() {
        val s = slice(line.last())
        assertEquals(2, s.size)
        assertEquals(line.last(), s.last())
        assertTrue(s.all { it.distanceTo(line.last()) < 1.0 })
    }

    @Test fun anEmptyRouteGivesNothingAndASegmentOutOfRangeDoesNotCrash() {
        assertEquals(emptyList<LatLng>(), RouteSlicer.remaining(emptyList(), LatLng(35.0, 139.0), 0))
        assertEquals(2, RouteSlicer.remaining(line, LatLng(35.01, 139.012), 99).size)
    }
}

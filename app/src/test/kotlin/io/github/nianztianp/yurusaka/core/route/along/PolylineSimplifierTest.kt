package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class PolylineSimplifierTest {
    /** About 2 km east, with a 30 m zig-zag every 20 m. */
    private val zigzag = (0..100).map { i -> LatLng(35.0 + (if (i % 2 == 0) 0.0 else 0.00027), 139.0 + i * 0.00022) }

    @Test
    fun keepsFirstAndLastAndStaysWithinTheLimit() {
        val out = PolylineSimplifier.simplify(zigzag, toleranceM = 10.0, maxPoints = 30)
        assertEquals(zigzag.first(), out.first())
        assertEquals(zigzag.last(), out.last())
        assertTrue(out.size <= 30)
    }

    @Test
    fun noPointStraysFurtherThanTheToleranceWhenTheLimitIsLoose() {
        val smooth = (0..400).map { i -> LatLng(35.0 + 0.0004 * sin(i / 20.0), 139.0 + i * 0.00005) }
        val out = PolylineSimplifier.simplify(smooth, toleranceM = 10.0, maxPoints = 1000)
        assertTrue(out.size < smooth.size)
        val line = RouteGeometry(out)
        val worst = smooth.maxOf { line.snap(it)!!.offsetM }
        assertTrue("deviation $worst", worst <= 10.5)
    }

    @Test
    fun aLongRouteIsCutToTheLimit() {
        val out = PolylineSimplifier.simplify(zigzag, toleranceM = 1.0, maxPoints = 150)
        assertTrue(out.size <= 150)
        assertEquals(2, PolylineSimplifier.simplify(zigzag, 10.0, 2).size)
    }

    @Test
    fun twoPointsAreUnchanged() {
        val two = listOf(LatLng(35.0, 139.0), LatLng(35.1, 139.1))
        assertEquals(two, PolylineSimplifier.simplify(two))
    }

    @Test
    fun aStraightLineCollapsesToItsEnds() {
        val line = (0..50).map { LatLng(35.0, 139.0 + it * 0.0001) }
        assertEquals(listOf(line.first(), line.last()), PolylineSimplifier.simplify(line))
    }
}

package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.WalkStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkTest {

    // ---- polyline codec --------------------------------------------------------------------------------------

    @Test fun decodesTheDocumentedExample() {
        // From Google's "Encoded Polyline Algorithm Format" documentation.
        val pts = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, pts.size)
        assertEquals(38.5, pts[0].lat, 1e-9)
        assertEquals(-120.2, pts[0].lng, 1e-9)
        assertEquals(40.7, pts[1].lat, 1e-9)
        assertEquals(-120.95, pts[1].lng, 1e-9)
        assertEquals(43.252, pts[2].lat, 1e-9)
        assertEquals(-126.453, pts[2].lng, 1e-9)
    }

    @Test fun encodeDecodeRoundTripAtTokyoCoordinates() {
        val pts = listOf(LatLng(35.65530, 139.69850), LatLng(35.65600, 139.69900), LatLng(35.65599, 139.69801), LatLng(35.6, 139.7))
        assertEquals(pts, PolylineCodec.decode(PolylineCodec.encode(pts)))
    }

    @Test fun emptyAndTruncatedInputDoNotCrash() {
        assertTrue(PolylineCodec.decode("").isEmpty())
        assertTrue(PolylineCodec.decode("_p~iF~ps|U_ulL").size <= 2)
    }

    // ---- geometry ----------------------------------------------------------------------------------------------

    /** A straight 400 m walk going north along lng 139.7, 5 points 100 m apart. */
    private val north = (0..4).map { LatLng(35.0 + it * 0.0009, 139.7) }

    @Test fun snapsToTheLineAndMeasuresAlong() {
        val g = RouteGeometry(north)
        assertEquals(400.0, g.totalM, 2.0)
        val s = g.snap(LatLng(35.0 + 0.00135, 139.7 + 0.0001))!! // 150 m up, ~9 m east
        assertEquals(1, s.segment)
        assertEquals(150.0, s.alongM, 2.0)
        assertEquals(9.0, s.offsetM, 1.5)
        assertEquals(139.7, s.point.lng, 1e-9)
    }

    @Test fun clampsBeforeStartAndAfterEnd() {
        val g = RouteGeometry(north)
        assertEquals(0.0, g.snap(LatLng(34.999, 139.7))!!.alongM, 1e-6)
        assertEquals(g.totalM, g.snap(LatLng(35.01, 139.7))!!.alongM, 1e-6)
    }

    @Test fun hintKeepsTheMarkerOnTheRightPassOfADoublingBackRoute() {
        // 12 segments out along lng 139.7 and back along lng 139.70005 (about 4 m apart)
        val out = (0..12).map { LatLng(35.0 + it * 0.0009, 139.7) }
        val back = (12 downTo 0).map { LatLng(35.0 + it * 0.0009, 139.70005) }
        val g = RouteGeometry(out + back)
        val pos = LatLng(35.0 + 0.0009 * 2.5, 139.700035) // 3.2 m from the way out, 1.4 m from the way back
        assertTrue(g.snap(pos)!!.segment >= 13) // without a hint the nearest line wins
        assertTrue(g.snap(pos, hintSegment = 2)!!.segment <= 3)
        assertTrue(g.snap(pos, hintSegment = 22)!!.segment >= 13)
    }

    @Test fun degenerateGeometry() {
        assertNull(RouteGeometry(emptyList()).snap(LatLng(0.0, 0.0)))
        val one = RouteGeometry(listOf(LatLng(35.0, 139.0))).snap(LatLng(35.0, 139.0))
        assertNotNull(one)
        assertEquals(0.0, one!!.alongM, 0.0)
    }

    // ---- follow progress ---------------------------------------------------------------------------------------

    private val steps = listOf(
        WalkStep("北へ進む", 100, 0, "DEPART"),
        WalkStep("右折", 200, 100, "TURN_RIGHT"),
        WalkStep("左折", 100, 300, "TURN_LEFT"),
    )

    private fun at(m: Double, eastDeg: Double = 0.0) = LatLng(35.0 + m / 111_195.0, 139.7 + eastDeg)

    @Test fun nextInstructionAndRemainingDistance() {
        val f = FollowProgress(north, steps)
        val s = f.update(at(40.0))!!
        assertEquals(40, s.alongM)
        assertEquals(360, s.remainingM)
        assertEquals("北へ進む", s.currentStep!!.instruction)
        assertEquals("右折", s.nextStep!!.instruction)
        assertEquals(60.0, s.distanceToNextM.toDouble(), 1.5)
        assertFalse(s.offRoute)
        assertFalse(s.arrived)
    }

    @Test fun advancesThroughSteps() {
        val f = FollowProgress(north, steps)
        f.update(at(40.0))
        val s2 = f.update(at(120.0))!!
        assertEquals("右折", s2.currentStep!!.instruction)
        assertEquals("左折", s2.nextStep!!.instruction)
        assertEquals(180.0, s2.distanceToNextM.toDouble(), 1.5)
        val s3 = f.update(at(320.0))!!
        assertNull(s3.nextStep)
        assertEquals(s3.remainingM, s3.distanceToNextM) // last stretch: distance to the destination
    }

    @Test fun arrivalAndOffRoute() {
        val f = FollowProgress(north, steps)
        assertTrue(f.update(at(395.0))!!.arrived)
        val off = f.update(at(100.0, eastDeg = 0.001))!! // ~91 m east of the line
        assertTrue(off.offRoute)
        assertFalse(off.arrived)
        assertTrue(off.offsetM in 80..100)
    }

    @Test fun routeWithoutStepsStillGivesRemainingDistance() {
        val s = FollowProgress(north, emptyList()).update(at(100.0))!!
        assertNull(s.nextStep)
        assertEquals(300, s.remainingM)
        assertEquals(300, s.distanceToNextM)
    }
}

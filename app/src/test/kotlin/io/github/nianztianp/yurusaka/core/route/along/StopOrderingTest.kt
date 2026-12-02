package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry
import org.junit.Assert.assertEquals
import org.junit.Test

class StopOrderingTest {
    /** About 1.1 km east, then 1.1 km north: a bent route. */
    private val base = RouteGeometry(listOf(LatLng(35.0, 139.0), LatLng(35.0, 139.012), LatLng(35.01, 139.012)))
    private val a = ViaStop("a", "A", LatLng(35.0002, 139.003)) // early on the first leg
    private val b = ViaStop("b", "B", LatLng(35.0001, 139.009)) // late on the first leg
    private val c = ViaStop("c", "C", LatLng(35.006, 139.0122)) // on the second leg

    @Test fun ordersAShuffledListByPositionAlongTheRoute() {
        assertEquals(listOf(a, b, c), StopOrdering.byAlong(listOf(c, a, b), base))
        assertEquals(listOf(a, b, c), StopOrdering.byAlong(listOf(b, c, a), base))
    }

    @Test fun aStopBesideTheRouteCountsWhereItIsNearest() {
        val far = ViaStop("f", "F", LatLng(35.0005, 139.0002)) // 55 m off, right at the start
        assertEquals(listOf(far, a), StopOrdering.byAlong(listOf(a, far), base))
    }

    @Test fun equalPositionsKeepTheGivenOrder() {
        val x = ViaStop("x", "X", LatLng(35.0003, 139.006))
        val y = ViaStop("y", "Y", LatLng(35.0003, 139.006))
        assertEquals(listOf(y, x), StopOrdering.byAlong(listOf(y, x), base))
    }

    @Test fun nothingToOrderIsReturnedAsIs() {
        assertEquals(emptyList<ViaStop>(), StopOrdering.byAlong(emptyList(), base))
        assertEquals(listOf(c, a), StopOrdering.byAlong(listOf(c, a), RouteGeometry(listOf(LatLng(35.0, 139.0)))))
    }

    @Test fun followAddsTheChosenStopToThoseStillAheadWithoutDuplicates() {
        assertEquals(listOf(a, b), StopOrdering.withStop(listOf(a), b))
        assertEquals(listOf(a), StopOrdering.withStop(listOf(a), a)) // same id
        val sameSpot = ViaStop("other-id", "A2", LatLng(35.0002, 139.00301)) // 1 m from a
        assertEquals(listOf(sameSpot), StopOrdering.withStop(listOf(a), sameSpot))
        assertEquals(listOf(b), StopOrdering.withStop(emptyList(), b))
    }

    @Test fun aWalkStopBecomesAViaStopIdentifiedByItsCoordinate() {
        val v = ViaStop.of(io.github.nianztianp.yurusaka.core.model.WalkStop("まいばす", a.coord, 300))
        assertEquals("まいばす", v.name)
        assertEquals(a.coord, v.coord)
        assertEquals(v, ViaStop.of(io.github.nianztianp.yurusaka.core.model.WalkStop("まいばす", a.coord, 999)))
    }
}

package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlongStalenessTest {
    private val origin = LatLng(35.0, 139.0)
    private fun east(m: Double) = LatLng(35.0, 139.0 + m / 91_100.0) // 1 degree of longitude is about 91.1 km at 35 N
    private val t0 = 1_000_000L

    @Test fun freshResultsAreNotStale() {
        assertFalse(AlongStaleness.isStale(origin, east(10.0), t0, t0 + 10_000))
        assertFalse(AlongStaleness.isStale(origin, origin, t0, t0))
    }

    @Test fun movingWellPastTheOriginMakesThemStale() {
        assertFalse(AlongStaleness.isStale(origin, east(140.0), t0, t0 + 60_000))
        assertTrue(AlongStaleness.isStale(origin, east(155.0), t0, t0 + 60_000))
    }

    @Test fun threeMinutesMakeThemStaleEvenStandingStill() {
        assertFalse(AlongStaleness.isStale(origin, origin, t0, t0 + 179_000))
        assertTrue(AlongStaleness.isStale(origin, origin, t0, t0 + 180_000))
    }

    @Test fun withoutAPositionOnlyTheAgeCounts() {
        assertFalse(AlongStaleness.isStale(origin, null, t0, t0 + 60_000))
        assertTrue(AlongStaleness.isStale(null, null, t0, t0 + 200_000))
        assertFalse(AlongStaleness.isStale(null, east(500.0), t0, t0 + 60_000))
    }
}

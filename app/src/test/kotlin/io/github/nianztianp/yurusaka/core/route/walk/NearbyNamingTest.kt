package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearbyNamingTest {
    private val p = LatLng(35.0, 139.0)
    // about 0.00001 deg lat = 1.11 m
    private fun at(m: Double) = LatLng(35.0 + m / 111_000.0, 139.0)

    @Test fun picksTheNearestWithinTheRadius() {
        val c = listOf(NamedPoint("遠い", at(150.0)), NamedPoint("自宅", at(40.0)))
        assertEquals("自宅", NearbyNaming.nearest(p, c, 200.0))
    }

    @Test fun nullWhenNothingIsClose() {
        assertNull(NearbyNaming.nearest(p, listOf(NamedPoint("自宅", at(250.0))), 200.0))
        assertNull(NearbyNaming.nearest(p, emptyList(), 200.0))
    }

    @Test fun myPlacesWinWithTheirWiderRadiusThenOthers() {
        val mine = listOf(NamedPoint("自宅", at(180.0)))
        val others = listOf(NamedPoint("店", at(20.0)))
        assertEquals("自宅", NearbyNaming.resolve(p, mine, others))
        assertEquals("店", NearbyNaming.resolve(p, emptyList(), others))
        assertNull(NearbyNaming.resolve(p, emptyList(), listOf(NamedPoint("店", at(170.0)))))
    }

    @Test fun blankNamesAreIgnored() {
        assertNull(NearbyNaming.nearest(p, listOf(NamedPoint(" ", at(1.0))), 200.0))
    }
}

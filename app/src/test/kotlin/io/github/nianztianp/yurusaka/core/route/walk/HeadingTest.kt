package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadingTest {
    private val o = LatLng(35.0, 139.0)

    @Test fun cardinalBearings() {
        assertEquals(0f, Heading.bearing(o, LatLng(35.001, 139.0)), 0.5f)
        assertEquals(90f, Heading.bearing(o, LatLng(35.0, 139.001)), 0.5f)
        assertEquals(180f, Heading.bearing(o, LatLng(34.999, 139.0)), 0.5f)
        assertEquals(270f, Heading.bearing(o, LatLng(35.0, 138.999)), 0.5f)
    }

    @Test fun jitterKeepsPreviousHeading() {
        assertEquals(42f, Heading.next(o, LatLng(35.00001, 139.0), 42f))
        assertNull(Heading.next(null, o, null))
        assertEquals(90f, Heading.next(o, LatLng(35.0, 139.001), 42f)!!, 0.5f)
    }
}

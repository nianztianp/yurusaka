package io.github.nianztianp.yurusaka.platform

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.platform.gmaps.toGoogleMapsUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RouteRequestUrlsTest {
    private val home = PlaceRef("h1", "自宅", LatLng(35.5, 139.5))
    private val office = PlaceRef("o1", "職場", LatLng(35.6, 139.6))

    @Test fun incompleteRequestHasNoUrl() {
        assertNull(RouteRequest(RouteEndpoint.AtPlace(home), null).toGoogleMapsUrl())
        assertNull(RouteRequest(null, RouteEndpoint.AtPlace(home)).toGoogleMapsUrl())
    }

    @Test fun myLocationOriginIsOmittedAndPlaceIdIsUsed() {
        val url = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(office)).toGoogleMapsUrl()!!
        assertTrue(url, url.startsWith("https://www.google.com/maps/dir/?api=1&"))
        assertTrue(url, "origin=" !in url)
        assertTrue(url, "destination_place_id=o1" in url)
        assertTrue(url, "travelmode=transit" in url)
    }

    @Test fun fixedTimeUsesTheWebFormWithCoordinates() {
        val at = ZonedDateTime.of(2026, 10, 21, 9, 0, 0, 0, ZoneId.of("Asia/Tokyo"))
        val req = RouteRequest(
            RouteEndpoint.AtPlace(home), RouteEndpoint.AtPlace(office),
            time = RouteTime(RouteTimeMode.ARRIVE_BY, at.toInstant().toEpochMilli()),
        )
        val url = req.toGoogleMapsUrl()!!
        assertTrue(url, url.startsWith("https://www.google.com/maps/dir/35.5,139.5/35.6,139.6/data=!4m6!4m5!2m3!6e1!7e2!8j"))
        assertEquals(at.toLocalDateTime().toEpochSecond(java.time.ZoneOffset.UTC), url.substringAfter("!8j").substringBefore("!").toLong())
    }

    @Test fun fixedTimeFromMyLocationNeedsAPosition() {
        val req = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(office), time = RouteTime(RouteTimeMode.DEPART_AT, 0))
        assertTrue("data=" !in req.toGoogleMapsUrl()!!)
        assertTrue("data=" in req.toGoogleMapsUrl(myLocation = LatLng(35.0, 139.0))!!)
    }
}

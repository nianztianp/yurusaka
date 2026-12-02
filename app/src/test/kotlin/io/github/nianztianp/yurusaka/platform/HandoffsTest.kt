package io.github.nianztianp.yurusaka.platform

import io.github.nianztianp.yurusaka.TestFixtures.at
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.platform.gmaps.MapsHandoffs
import io.github.nianztianp.yurusaka.platform.gmaps.TimeMode
import io.github.nianztianp.yurusaka.platform.gmaps.Waypoint
import io.github.nianztianp.yurusaka.platform.links.YahooHandoffs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoffsTest {
    private val origin = Waypoint(name = "渋谷駅", placeId = "po", coord = LatLng(35.658, 139.7016))
    private val dest = Waypoint(name = "高田馬場駅", placeId = "pd", coord = LatLng(35.7123, 139.7038))
    private fun ms(h: Int, m: Int) = at(h, m).toInstant().toEpochMilli()

    @Test fun noTimeUsesTheAppIntentWithNamesAndPlaceIds() {
        val h = MapsHandoffs.transit(origin, dest, RouteTime(RouteTimeMode.NOW), null)!!
        assertFalse(h.web)
        assertNull(h.time)
        assertTrue(h.url.contains("origin=%E6%B8%8B%E8%B0%B7%E9%A7%85"))
        assertTrue(h.url.contains("destination_place_id=pd"))
        assertTrue(h.url.contains("travelmode=transit"))
        assertFalse(h.url.contains("data="))
    }

    @Test fun timeUsesTheWebDataLinkWithJapaneseHl() {
        val h = MapsHandoffs.transit(origin, dest, RouteTime(RouteTimeMode.ARRIVE_BY, ms(9, 0)), null)!!
        assertTrue(h.web)
        assertTrue(h.url.startsWith("https://www.google.com/maps/dir/35.658,139.7016/35.7123,139.7038/data="))
        assertTrue(h.url.contains("!6e1!7e2!8j"))
        assertTrue(h.url.endsWith("hl=ja"))
        assertEquals(TimeMode.ARRIVE_BY, h.time!!.mode)
        assertEquals(at(9, 0), h.time!!.time)
        // 8j: JST wall clock written as UTC epoch seconds
        val epoch = at(9, 0).toLocalDateTime().toEpochSecond(java.time.ZoneOffset.UTC)
        assertTrue(h.url.contains("!8j$epoch!"))
    }

    @Test fun lastTrainAndDepartCodes() {
        assertTrue(MapsHandoffs.transit(origin, dest, RouteTime(RouteTimeMode.LAST_TRAIN, ms(23, 0)), null)!!.url.contains("!6e2!"))
        assertTrue(MapsHandoffs.transit(origin, dest, RouteTime(RouteTimeMode.DEPART_AT, ms(8, 0)), null)!!.url.contains("!6e0!"))
    }

    @Test fun myLocationNeedsACoordinateToCarryATime() {
        val t = RouteTime(RouteTimeMode.DEPART_AT, ms(8, 0))
        assertNull(MapsHandoffs.transit(null, dest, t, null))
        val h = MapsHandoffs.transit(null, dest, t, LatLng(35.6553, 139.6985))!!
        assertTrue(h.url.startsWith("https://www.google.com/maps/dir/35.6553,139.6985/"))
        // without a time my location needs no coordinate: the app starts from the device position
        val plain = MapsHandoffs.transit(null, dest, RouteTime(), null)!!
        assertFalse(plain.url.contains("origin="))
    }

    @Test fun walkingHandoff() {
        val h = MapsHandoffs.walking(origin, dest)
        assertTrue(h.url.contains("travelmode=walking"))
        assertFalse(h.web)
    }

    @Test fun yahooCarriesSameTimeAndMode() {
        val dep = YahooHandoffs.of("渋谷", "高田馬場", RouteTime(RouteTimeMode.DEPART_AT, ms(8, 7)), 0)
        assertTrue(dep.url.contains("type=1"))
        assertTrue(dep.url.contains("hh=8") && dep.url.contains("m1=0") && dep.url.contains("m2=7"))
        assertTrue(dep.url.contains("y=2026&m=10&d=21"))
        val arr = YahooHandoffs.of("渋谷", "高田馬場", RouteTime(RouteTimeMode.ARRIVE_BY, ms(9, 0)), 0)
        assertTrue(arr.url.contains("type=4"))
        assertEquals(TimeMode.ARRIVE_BY, arr.mode)
        assertTrue(YahooHandoffs.of("a", "b", RouteTime(RouteTimeMode.LAST_TRAIN, ms(23, 0)), 0).url.contains("type=2"))
        val now = YahooHandoffs.of("a", "b", RouteTime(RouteTimeMode.NOW), ms(7, 45))
        assertTrue(now.url.contains("type=1") && now.url.contains("hh=7") && now.url.contains("m1=4") && now.url.contains("m2=5"))
    }

    @Test fun requestLevelHandoffs() {
        val ref = io.github.nianztianp.yurusaka.core.model.PlaceRef("pd", "高田馬場駅", LatLng(35.7123, 139.7038))
        val req = io.github.nianztianp.yurusaka.core.model.RouteRequest(
            io.github.nianztianp.yurusaka.core.model.RouteEndpoint.MyLocation,
            io.github.nianztianp.yurusaka.core.model.RouteEndpoint.AtPlace(ref),
            RouteTime(RouteTimeMode.ARRIVE_BY, ms(9, 0)),
        )
        val h = MapsHandoffs.transit(req, LatLng(35.6553, 139.6985))!!
        assertTrue(h.web)
        assertTrue(h.url.contains("35.6553,139.6985"))
        assertNull(MapsHandoffs.transit(req.copy(to = null), null))
        assertTrue(MapsHandoffs.walking(req)!!.url.contains("travelmode=walking"))
    }

    @Test fun yahooNamesNeedTwoSearchedPlaces() {
        val ref = io.github.nianztianp.yurusaka.core.model.PlaceRef("pd", "高田馬場の店", LatLng(35.7123, 139.7038))
        val from = io.github.nianztianp.yurusaka.core.model.PlaceRef("ps", "渋谷駅", LatLng(35.658, 139.7016))
        val pin = io.github.nianztianp.yurusaka.core.model.PlaceRef(null, "地図のピン", LatLng(35.7, 139.7))
        val req = io.github.nianztianp.yurusaka.core.model.RouteRequest(
            io.github.nianztianp.yurusaka.core.model.RouteEndpoint.AtPlace(from),
            io.github.nianztianp.yurusaka.core.model.RouteEndpoint.AtPlace(ref),
        )
        assertEquals("渋谷駅" to "高田馬場の店", YahooHandoffs.names(req))
        // 現在地 and pins have no name Yahoo understands: no Yahoo button (Google マップ handles them).
        org.junit.Assert.assertNull(YahooHandoffs.names(req.copy(from = io.github.nianztianp.yurusaka.core.model.RouteEndpoint.MyLocation)))
        org.junit.Assert.assertNull(YahooHandoffs.names(req.copy(to = io.github.nianztianp.yurusaka.core.model.RouteEndpoint.AtPlace(pin))))
    }

    @Test fun labelTimeShowsTheDayWhenNotToday() {
        val t = MapsHandoffs.timeOf(RouteTime(RouteTimeMode.ARRIVE_BY, ms(9, 0)))!!
        assertEquals("9:00", t.display(at(0, 0).toLocalDate()))
        assertEquals("10/21 9:00", t.display(at(0, 0).toLocalDate().minusDays(1)))
        assertEquals("8:05", MapsHandoffs.timeOf(RouteTime(RouteTimeMode.DEPART_AT, ms(8, 5)))!!.display(at(0, 0).toLocalDate()))
        assertNull(MapsHandoffs.timeOf(RouteTime(RouteTimeMode.NOW)))
        assertNull(MapsHandoffs.timeOf(RouteTime(RouteTimeMode.ARRIVE_BY, null)))
    }

    @Test fun walkFromAStationIsWalkingDirectionsFromTheStationCoordinateToThePlace() {
        val place = io.github.nianztianp.yurusaka.core.model.Place("ChIJshop", "ローソン 渋谷駅前店", null, LatLng(35.6584, 139.7020))
        val h = MapsHandoffs.walkFromStation(LatLng(35.658, 139.7016), place)
        assertFalse(h.web)
        assertNull(h.time)
        assertTrue(h.url, h.url.startsWith("https://www.google.com/maps/dir/?api=1&"))
        assertTrue(h.url, h.url.contains("travelmode=walking"))
        assertTrue(h.url, h.url.contains("origin=35.658%2C139.7016") || h.url.contains("origin=35.658,139.7016"))
        assertFalse(h.url, h.url.contains("origin_place_id"))
        assertTrue(h.url, h.url.contains("destination_place_id=ChIJshop"))
        assertTrue(h.url, h.url.contains("destination=%E3%83%AD%E3%83%BC%E3%82%BD%E3%83%B3"))
    }
}

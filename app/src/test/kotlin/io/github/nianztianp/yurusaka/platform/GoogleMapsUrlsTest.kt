package io.github.nianztianp.yurusaka.platform

import io.github.nianztianp.yurusaka.core.i18n.FriendLanguage
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsUrls
import io.github.nianztianp.yurusaka.platform.gmaps.TimeMode
import io.github.nianztianp.yurusaka.platform.gmaps.TravelMode
import io.github.nianztianp.yurusaka.platform.gmaps.Waypoint
import io.github.nianztianp.yurusaka.platform.gmaps.toWaypoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class GoogleMapsUrlsTest {

    @Test
    fun placeUrlCarriesNameAndPlaceId() {
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=%E9%AB%98%E7%94%B0%E9%A6%AC%E5%A0%B4%E9%A7%85&query_place_id=ChIJabc",
            GoogleMapsUrls.place("高田馬場駅", "ChIJabc"),
        )
    }

    @Test
    fun placeUrlWithoutPlaceIdOmitsParameter() {
        val url = GoogleMapsUrls.place("Cafe & Bar", null)
        assertEquals("https://www.google.com/maps/search/?api=1&query=Cafe%20%26%20Bar", url)
    }

    @Test
    fun englishPlaceUrlAddsHlEn() {
        val url = GoogleMapsUrls.placeInEnglish("高田馬場駅", "ChIJabc")
        assertEquals(true, url.endsWith("&query_place_id=ChIJabc&hl=en"))
        assertEquals(true, url.startsWith("https://www.google.com/maps/search/?api=1&query="))
    }

    @Test
    fun friendLanguagesUseTheirHlTag() {
        assertEquals(true, GoogleMapsUrls.placeInFriendLanguage("駅", "x", FriendLanguage.CHINESE_SIMPLIFIED).endsWith("&hl=zh-CN"))
        assertEquals(true, GoogleMapsUrls.placeInFriendLanguage("駅", "x", FriendLanguage.CHINESE_TRADITIONAL).endsWith("&hl=zh-TW"))
        assertEquals(true, GoogleMapsUrls.placeInFriendLanguage("駅", "x", FriendLanguage.KOREAN).endsWith("&hl=ko"))
    }

    @Test
    fun directionsPrefersNamesAndPlaceIdsOverCoordinates() {
        val url = GoogleMapsUrls.directions(
            origin = Waypoint(name = "東京駅", placeId = "O1", coord = LatLng(35.68, 139.76)),
            destination = Waypoint(name = "渋谷駅", placeId = "D1"),
            mode = TravelMode.TRANSIT,
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=%E6%9D%B1%E4%BA%AC%E9%A7%85&origin_place_id=O1" +
                "&destination=%E6%B8%8B%E8%B0%B7%E9%A7%85&destination_place_id=D1&travelmode=transit",
            url,
        )
    }

    @Test
    fun directionsFallsBackToCoordinatesAndMyLocation() {
        val url = GoogleMapsUrls.directions(null, Waypoint(coord = LatLng(35.5, 139.25)), TravelMode.WALKING)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=35.5%2C139.25&travelmode=walking", url)
    }

    @Test
    fun waypointNeedsNameOrCoordinate() {
        assertThrows(IllegalArgumentException::class.java) { Waypoint(placeId = "only-id") }
    }

    @Test
    fun transitWithTimeEncodesJstWallClockAsUtcEpoch() {
        val nineAmJst = ZonedDateTime.of(2026, 10, 21, 9, 0, 0, 0, ZoneId.of("Asia/Tokyo"))
        val url = GoogleMapsUrls.transitWithTime(
            origin = LatLng(35.6812, 139.7671),
            destination = LatLng(35.6586, 139.7454),
            timeMode = TimeMode.ARRIVE_BY,
            time = nineAmJst,
        )
        assertEquals(
            "https://www.google.com/maps/dir/35.6812,139.7671/35.6586,139.7454/" +
                "data=!4m6!4m5!2m3!6e1!7e2!8j1792573200!3e3?hl=ja",
            url,
        )
    }

    @Test
    fun transitWithTimeConvertsOtherZonesToJst() {
        // 00:00 UTC == 09:00 JST
        val utc = ZonedDateTime.of(2026, 10, 21, 0, 0, 0, 0, ZoneOffset.UTC)
        val url = GoogleMapsUrls.transitWithTime(LatLng(1.0, 2.0), LatLng(3.0, 4.0), TimeMode.DEPART_AT, utc, hl = "en")
        assertEquals(true, url.contains("!6e0!7e2!8j1792573200!3e3"))
        assertEquals(true, url.endsWith("?hl=en"))
    }

    @Test
    fun lastTrainUsesMode2() {
        val t = ZonedDateTime.of(2026, 10, 21, 0, 30, 0, 0, ZoneId.of("Asia/Tokyo"))
        val url = GoogleMapsUrls.transitWithTime(LatLng(1.0, 2.0), LatLng(3.0, 4.0), TimeMode.LAST_TRAIN, t)
        assertEquals(true, url.contains("!6e2!7e2!8j1792542600!3e3"))
        assertFalse(url.contains("+"))
    }

    @Test
    fun placeRefWithIdOpensThePlace() {
        assertEquals(
            GoogleMapsUrls.place("高田馬場駅", "ChIJabc"),
            GoogleMapsUrls.forPlaceRef(PlaceRef("ChIJabc", "高田馬場駅", LatLng(35.7123, 139.7038))),
        )
    }

    @Test
    fun droppedPinOpensAtItsCoordinatesNotItsLabel() {
        // 「地図のピン」 is only a label; the link must carry the coordinates as the query
        val url = GoogleMapsUrls.forPlaceRef(PlaceRef(null, "地図のピン", LatLng(35.7, 139.7)))
        assertEquals("https://www.google.com/maps/search/?api=1&query=35.7%2C139.7", url)
        assertFalse(url.contains("%E5%9C%B0"))
    }

    @Test
    fun savedPinOpensAtItsCoordinates() {
        val saved = LabeledPlace(
            id = "x", label = "自宅", icon = "home", placeId = null, name = "地図のピン (35.7,139.7)",
            coord = LatLng(35.7, 139.7), address = null, order = 0, pinned = true, updatedAt = 0,
        )
        assertEquals("https://www.google.com/maps/search/?api=1&query=35.7%2C139.7", GoogleMapsUrls.forPlaceRef(saved.toRef()))
    }

    @Test
    fun pinEndIsSentAsCoordinatesInDirections() {
        val pin = PlaceRef(null, "地図のピン", LatLng(35.7, 139.7))
        val url = GoogleMapsUrls.directions(null, pin.toWaypoint(), TravelMode.WALKING)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=35.7%2C139.7&travelmode=walking", url)
    }

    @Test
    fun placeEndKeepsNameAndIdInDirections() {
        val place = PlaceRef("ChIJabc", "高田馬場駅", LatLng(35.7123, 139.7038))
        assertEquals(Waypoint(name = "高田馬場駅", placeId = "ChIJabc", coord = LatLng(35.7123, 139.7038)), place.toWaypoint())
    }

    @Test
    fun streetViewUrlUsesThePanoAction() {
        assertEquals(
            "https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=35.7127%2C139.7038",
            GoogleMapsUrls.streetView(LatLng(35.7127, 139.7038)),
        )
    }
}

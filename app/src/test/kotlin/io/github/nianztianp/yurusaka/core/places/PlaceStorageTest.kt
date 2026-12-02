package io.github.nianztianp.yurusaka.core.places

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.search.Anchor
import io.github.nianztianp.yurusaka.core.search.AnchorKind
import io.github.nianztianp.yurusaka.core.tabs.ResultsSnapshot
import io.github.nianztianp.yurusaka.core.tabs.SearchSpec
import io.github.nianztianp.yurusaka.core.tabs.SnapshotItem
import io.github.nianztianp.yurusaka.core.tabs.TabState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the Google place id may be stored (Google Maps Platform terms); the user's own pins and labels are kept. */
class PlaceStorageTest {
    private val google = PlaceRef("ChIJ123", "カフェ 坂の上", LatLng(35.44, 139.62), "横浜市…", "カフェ")
    private val pin = PlaceRef(null, "地図のピン (35.4,139.6)", LatLng(35.4, 139.6))

    @Test fun aGooglePlaceKeepsOnlyItsId() {
        val s = PlaceStorage.strip(google)
        assertEquals(PlaceRef("ChIJ123", "", PlaceStorage.UNKNOWN), s)
        assertTrue(PlaceStorage.isStub(s))
        assertFalse(PlaceStorage.isStub(google))
    }

    @Test fun aPinIsTheUsersOwnAndStaysAsItIs() {
        assertEquals(pin, PlaceStorage.strip(pin))
        assertFalse(PlaceStorage.isStub(pin))
    }

    @Test fun myPlaceKeepsTheLabelButNotGooglesData() {
        val p = LabeledPlace("1", "自宅", "home", "ChIJ123", "カフェ 坂の上", google.coord, "横浜市…", 0, true, 1)
        val s = PlaceStorage.strip(p)
        assertEquals("自宅", s.label)
        assertEquals("", s.name)
        assertNull(s.address)
        assertEquals(PlaceStorage.UNKNOWN, s.coord)
        assertEquals(p, PlaceStorage.hydrate(s, mapOf("ChIJ123" to google)).copy(name = p.name, address = p.address))
    }

    @Test fun favoritesListsAndRoutesAreStrippedAndHydratedBack() {
        val f = FavoritePlace("ChIJ123", "ChIJ123", google.name, google.coord, google.address, 1)
        assertEquals("", PlaceStorage.strip(f).name)
        val list = PlaceList("l", "行きたい", 0, listOf(google, pin), 1)
        val stored = PlaceStorage.strip(list)
        assertEquals(listOf(PlaceStorage.strip(google), pin), stored.items)
        val back = PlaceStorage.hydrate(stored, mapOf("ChIJ123" to google))
        assertEquals("カフェ 坂の上", back.items[0].name)
        assertEquals(google.coord, back.items[0].coord)
        val req = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(google))
        assertEquals(setOf("ChIJ123"), PlaceStorage.stubIds(listOf((PlaceStorage.strip(req).to as RouteEndpoint.AtPlace).ref)))
    }

    @Test fun aTabDropsResultsAndGoogleAnchorsButKeepsTypedTextAndPin() {
        val tab = TabState(
            id = "t",
            search = SearchSpec(query = "カフェ", whereText = "坂の上", anchor = Anchor(AnchorKind.SEARCH_RESULT, "坂の上", google.coord, "ChIJ9")),
            pin = LatLng(35.0, 139.0),
            selectedPlace = google,
            snapshot = ResultsSnapshot(listOf(SnapshotItem(google)), 1),
        )
        val s = PlaceStorage.strip(tab)
        assertNull(s.snapshot)
        assertNull(s.search.anchor)
        assertEquals("カフェ", s.search.query)
        assertEquals(LatLng(35.0, 139.0), s.pin)
        assertTrue(PlaceStorage.isStub(s.selectedPlace!!))
        // A pin anchor is the user's own and stays.
        val pinAnchor = tab.copy(search = tab.search.copy(anchor = Anchor(AnchorKind.MAP_PIN, "ピン", pin.coord)))
        assertEquals(pinAnchor.search.anchor, PlaceStorage.strip(pinAnchor).search.anchor)
    }

    @Test fun briskKeysUsePlaceIds() {
        assertEquals("gp:ChIJ123", PlaceStorage.placeKey(google))
        assertEquals(pin.name, PlaceStorage.placeKey(pin))
        assertEquals("ChIJ123", PlaceStorage.placeIdOfKey("gp:ChIJ123"))
        assertNull(PlaceStorage.placeIdOfKey("自宅"))
    }
}

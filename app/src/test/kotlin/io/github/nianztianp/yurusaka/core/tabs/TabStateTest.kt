package io.github.nianztianp.yurusaka.core.tabs

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.search.Anchor
import io.github.nianztianp.yurusaka.core.search.AnchorKind
import io.github.nianztianp.yurusaka.core.search.ResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabStateTest {
    private val station = PlaceRef("p1", "高田馬場駅", LatLng(35.7125, 139.7038), "東京都新宿区", "駅")
    private val full = TabState(
        id = "t1",
        camera = CameraSpec(LatLng(35.7, 139.7), 16.5f),
        search = SearchSpec(
            mode = SearchMode.NEARBY, query = "インド料理", whereText = "高田馬場駅",
            anchor = Anchor(AnchorKind.SEARCH_RESULT, "高田馬場駅", station.coord, "p1", "高田馬場駅"), radiusM = 300,
        ),
        pin = LatLng(35.0, 139.0),
        selectedPlace = station,
        route = RouteRequest(
            from = RouteEndpoint.MyLocation, to = RouteEndpoint.AtPlace(station),
            time = RouteTime(RouteTimeMode.ARRIVE_BY, 1_760_000_000_000), chosenPatternKey = "abc", createdAtMs = 5,
        ),
        scroll = ScrollPositions(3, 40, 120),
        snapshot = ResultsSnapshot(listOf(SnapshotItem(station, 120.0)), 99),
        createdAtMs = 7,
    )

    @Test fun roundTripKeepsEverything() = assertEquals(full, TabJson.decode(TabJson.encode(full)))

    @Test fun blankTabRoundTrips() {
        val blank = TabState.blank("x", 1)
        assertEquals(blank, TabJson.decode(TabJson.encode(blank)))
    }

    @Test fun routeEndpointsKeepTheirType() {
        val back = TabJson.decode(TabJson.encode(full))!!
        assertTrue(back.route!!.from is RouteEndpoint.MyLocation)
        assertTrue(back.route!!.to is RouteEndpoint.AtPlace)
    }

    @Test fun unknownKeysAndMissingFieldsAreTolerated() {
        val tab = TabJson.decode("""{"id":"t","future":{"x":1},"search":{"query":"ラーメン","extra":true}}""")
        assertNotNull(tab)
        assertEquals("ラーメン", tab!!.search.query)
        assertEquals(SearchMode.TEXT, tab.search.mode)
        assertEquals(CameraSpec.DEFAULT_ZOOM, tab.camera.zoom, 0f)
    }

    @Test fun customTitleRoundTrips() {
        val named = TabState.blank("x", 1).copy(customTitle = "ランチ候補")
        assertEquals(named, TabJson.decode(TabJson.encode(named)))
    }

    @Test fun oldJsonWithoutCustomTitleDecodesToNull() {
        val tab = TabJson.decode("""{"id":"t","createdAtMs":5}""")
        assertNotNull(tab)
        assertNull(tab!!.customTitle)
    }

    @Test fun corruptRowsBecomeNull() {
        assertNull(TabJson.decode("not json"))
        assertNull(TabJson.decode("""{"no_id":true}"""))
    }

    @Test fun snapshotsRoundTripResults() {
        val items = listOf(ResultItem(Place("p1", "A", "addr", LatLng(1.0, 2.0), primaryTypeLabel = "カフェ"), 160.0, 2))
        val back = Snapshots.toItems(Snapshots.of(items, 10))
        assertEquals("p1", back[0].place.id)
        assertEquals("カフェ", back[0].place.primaryTypeLabel)
        assertEquals(160.0, back[0].distanceM!!, 0.0)
        assertEquals(2, back[0].walkMinutes)
    }

    @Test fun snapshotsDropItemsWithoutPlaceId() {
        val snap = ResultsSnapshot(listOf(SnapshotItem(PlaceRef(null, "ピン", LatLng(1.0, 2.0)))), 1)
        assertTrue(Snapshots.toItems(snap).isEmpty())
    }
}

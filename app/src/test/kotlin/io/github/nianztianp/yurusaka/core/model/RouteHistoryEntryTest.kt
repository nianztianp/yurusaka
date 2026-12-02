package io.github.nianztianp.yurusaka.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RouteHistoryEntryTest {
    private val home = PlaceRef("h", "自宅", LatLng(35.0, 139.0))
    private val office = PlaceRef("o", "職場", LatLng(35.1, 139.1))

    @Test fun theSameTripAndTimeIsOneEntryWhateverPatternIsChosen() {
        val base = RouteRequest(RouteEndpoint.AtPlace(home), RouteEndpoint.AtPlace(office))
        assertEquals(RouteHistoryEntry.idFor(base), RouteHistoryEntry.idFor(base.copy(chosenPatternKey = "k1")))
    }

    @Test fun aDifferentTimeOrModeIsADifferentEntry() {
        val base = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(office))
        val now = RouteHistoryEntry.idFor(base)
        val depart = RouteHistoryEntry.idFor(base.copy(time = RouteTime(RouteTimeMode.DEPART_AT, 1_000L)))
        val departLater = RouteHistoryEntry.idFor(base.copy(time = RouteTime(RouteTimeMode.DEPART_AT, 2_000L)))
        assertNotEquals(now, depart)
        assertNotEquals(depart, departLater)
    }

    @Test fun swappingTheEndsIsADifferentEntry() {
        val r = RouteRequest(RouteEndpoint.AtPlace(home), RouteEndpoint.AtPlace(office))
        assertNotEquals(RouteHistoryEntry.idFor(r), RouteHistoryEntry.idFor(r.swapped()))
    }

    @Test fun aPlaceWithoutGoogleIdIsKeyedByNameAndCoordinate() {
        val pin = RouteRequest(RouteEndpoint.AtPlace(PlaceRef(null, "ピン", LatLng(35.0, 139.0))), RouteEndpoint.MyLocation)
        assertEquals(RouteHistoryEntry.idFor(pin), RouteHistoryEntry.idFor(pin.copy(chosenPatternKey = "x")))
        assertNotEquals(RouteHistoryEntry.idFor(pin), RouteHistoryEntry.idFor(pin.copy(from = RouteEndpoint.AtPlace(home))))
    }
}

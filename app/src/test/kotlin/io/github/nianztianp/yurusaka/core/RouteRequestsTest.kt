package io.github.nianztianp.yurusaka.core

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteRequests
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRequestsTest {
    private val home = PlaceRef("h", "自宅", LatLng(35.0, 139.0))
    private val office = PlaceRef("o", "職場", LatLng(35.1, 139.1))

    @Test fun goToStartsFromMyLocation() {
        val r = RouteRequests.goTo(null, home, 10)
        assertEquals(RouteEndpoint.MyLocation, r.from)
        assertEquals(RouteEndpoint.AtPlace(home), r.to)
        assertTrue(r.isComplete)
        assertEquals(10, r.createdAtMs)
    }

    @Test fun goFromLeavesDestinationOpen() {
        val r = RouteRequests.goFrom(null, home, 10)
        assertEquals(RouteEndpoint.AtPlace(home), r.from)
        assertNull(r.to)
        assertFalse(r.isComplete)
    }

    @Test fun goToCompletesAPendingGoFrom() {
        val pending = RouteRequests.goFrom(null, home, 10)
        val r = RouteRequests.goTo(pending, office, 20)
        assertEquals(RouteEndpoint.AtPlace(home), r.from)
        assertEquals(RouteEndpoint.AtPlace(office), r.to)
        assertEquals(10, r.createdAtMs)
    }

    @Test fun goFromCompletesAPendingGoTo() {
        val pending = RouteRequest(from = null, to = RouteEndpoint.AtPlace(office))
        val r = RouteRequests.goFrom(pending, home, 20)
        assertEquals(RouteEndpoint.AtPlace(home), r.from)
        assertEquals(RouteEndpoint.AtPlace(office), r.to)
    }

    @Test fun goToReplacesACompleteRequest() {
        val complete = RouteRequests.goTo(null, home, 10).copy(chosenPatternKey = "k")
        val r = RouteRequests.goTo(complete, office, 20)
        assertEquals(RouteEndpoint.MyLocation, r.from)
        assertEquals(RouteEndpoint.AtPlace(office), r.to)
        assertNull(r.chosenPatternKey)
    }

    @Test fun goFromOverridesTheDefaultMyLocationStartAndKeepsTheDestination() {
        val toHome = RouteRequests.goTo(null, home, 10)
        val r = RouteRequests.goFrom(toHome, office, 20)
        assertEquals(RouteEndpoint.AtPlace(office), r.from)
        assertEquals(RouteEndpoint.AtPlace(home), r.to)
        assertEquals(10, r.createdAtMs)
    }

    @Test fun goFromOverrideClearsThePatternChoice() {
        val toHome = RouteRequests.goTo(null, home, 10).copy(chosenPatternKey = "k")
        val r = RouteRequests.goFrom(toHome, office, 20)
        assertNull(r.chosenPatternKey)
    }

    @Test fun goToAfterGoFromStillWorks() {
        val pending = RouteRequests.goFrom(null, home, 10)
        val r = RouteRequests.goTo(pending, office, 20)
        assertEquals(RouteEndpoint.AtPlace(home), r.from)
        assertEquals(RouteEndpoint.AtPlace(office), r.to)
        assertEquals(10, r.createdAtMs)
    }

    @Test fun goFromNeverOverridesAnExplicitPlaceStart() {
        val complete = RouteRequest(RouteEndpoint.AtPlace(home), RouteEndpoint.AtPlace(office), createdAtMs = 10)
        val r = RouteRequests.goFrom(complete, PlaceRef("s", "駅", LatLng(35.2, 139.2)), 20)
        assertEquals(RouteEndpoint.AtPlace(PlaceRef("s", "駅", LatLng(35.2, 139.2))), r.from)
        assertNull(r.to)
        assertEquals(20, r.createdAtMs)
    }

    @Test fun goFromWithoutAnyRequestStartsOneWithOnlyTheOrigin() {
        val r = RouteRequests.goFrom(null, home, 30)
        assertEquals(RouteEndpoint.AtPlace(home), r.from)
        assertNull(r.to)
        assertEquals(30, r.createdAtMs)
    }

    @Test fun swapClearsThePatternChoice() {
        val r = RouteRequest(RouteEndpoint.AtPlace(home), RouteEndpoint.AtPlace(office), chosenPatternKey = "k").swapped()
        assertEquals(RouteEndpoint.AtPlace(office), r.from)
        assertNull(r.chosenPatternKey)
    }

    @Test fun emptyRequestHasNoEnds() {
        val r = RouteRequests.empty(30)
        assertNull(r.from)
        assertNull(r.to)
        assertFalse(r.isComplete)
        assertEquals(30, r.createdAtMs)
    }
}

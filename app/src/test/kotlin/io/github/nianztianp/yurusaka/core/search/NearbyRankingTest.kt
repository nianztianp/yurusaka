package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Test

class NearbyRankingTest {
    private val anchor = LatLng(35.7125, 139.7038) // 高田馬場駅

    /** A point [meters] north of the anchor. */
    private fun north(meters: Double) = LatLng(anchor.lat + Math.toDegrees(meters / 6_371_008.8), anchor.lng)

    private fun place(id: String, meters: Double, name: String = id) = Place(id, name, null, north(meters))

    @Test
    fun sortsByStraightLineDistanceAndComputesWalkingTime() {
        val ranked = NearbyRanking.rank(listOf(place("far", 700.0), place("near", 70.0), place("mid", 390.0)), anchor, 800.0)
        assertEquals(listOf("near", "mid", "far"), ranked.map { it.place.id })
        assertEquals(70.0, ranked[0].distanceM!!, 1.0)
        assertEquals(1, ranked[0].walkMinutes)
        assertEquals(5, ranked[1].walkMinutes)   // 390 m / 80 = 4.9 → 5
        assertEquals(9, ranked[2].walkMinutes)   // 700 m / 80 = 8.75 → 9
    }

    @Test
    fun dropsPlacesOutsideTheCircleButKeepsOnesInsideTheBox() {
        val ranked = NearbyRanking.rank(listOf(place("in", 790.0), place("out", 900.0)), anchor, 800.0)
        assertEquals(listOf("in"), ranked.map { it.place.id })
        assertEquals(2, NearbyRanking.rank(listOf(place("in", 790.0), place("out", 900.0)), anchor, 800.0, clipToRadius = false).size)
    }

    @Test
    fun removesDuplicatesAndBreaksTiesByName() {
        val ranked = NearbyRanking.rank(listOf(place("b", 100.0, "べ"), place("a", 100.0, "あ"), place("a", 100.0, "あ")), anchor, 300.0)
        assertEquals(listOf("a", "b"), ranked.map { it.place.id })
    }

    @Test
    fun walkingMinutesNeverBelowOne() {
        assertEquals(1, Walking.minutes(0.0))
        assertEquals(1, Walking.minutes(80.0))
        assertEquals(2, Walking.minutes(81.0))
        assertEquals(2, Walking.minutes(200.0, metersPerMinute = 100.0))
    }

    @Test
    fun distanceFormatting() {
        assertEquals("0 m", NearbyFormat.distance(2.0))
        assertEquals("120 m", NearbyFormat.distance(118.0))
        assertEquals("1 km", NearbyFormat.distance(1_000.0))
        assertEquals("1.2 km", NearbyFormat.distance(1_234.0))
        assertEquals("2 km", NearbyRadius.label(2_000))
        assertEquals("300 m", NearbyRadius.label(300))
    }

    @Test
    fun radiusOptionsMatchTheDesign() {
        assertEquals(listOf(300, 800, 2_000), NearbyRadius.OPTIONS_M)
    }
}

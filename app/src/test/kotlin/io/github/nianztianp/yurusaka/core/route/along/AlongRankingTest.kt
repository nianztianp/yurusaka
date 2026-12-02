package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlongRankingTest {
    private fun cand(
        id: String,
        detourSec: Long,
        keyword: String = "コンビニ",
        alongM: Double = 100.0,
        rating: Double? = null,
        name: String = id,
        estimated: Boolean = false,
    ) = AlongCandidate(
        Place(id, name, null, LatLng(35.0, 139.0), rating = rating), setOf(keyword), detourSec, null, alongM, 10.0, estimated,
    )

    @Test
    fun samePlaceFromTwoKeywordsIsOneItemWithBothKeywordsAndTheLowestDetour() {
        val ranked = AlongRanking.rank(listOf(cand("a", 90, "コンビニ"), cand("a", 60, "スーパー")), DetourLevel.NONE)
        assertEquals(1, ranked.size)
        assertEquals(setOf("コンビニ", "スーパー"), ranked[0].keywords)
        assertEquals(60L, ranked[0].detourSec)
    }

    @Test
    fun sortsByDetourThenAlongThenRatingThenName() {
        val ranked = AlongRanking.rank(
            listOf(
                cand("far", 60, alongM = 900.0),
                cand("near", 60, alongM = 100.0),
                cand("quick", 0, alongM = 2000.0),
                cand("rated", 60, alongM = 500.0, rating = 4.5),
                cand("plain", 60, alongM = 500.0),
                cand("b-name", 60, alongM = 700.0, name = "B"),
                cand("a-name", 60, alongM = 700.0, name = "A"),
            ),
            DetourLevel.NONE,
        )
        assertEquals(listOf("quick", "near", "rated", "plain", "a-name", "b-name", "far"), ranked.map { it.place.id })
    }

    @Test
    fun noRatingSortsLast() {
        val ranked = AlongRanking.rank(listOf(cand("x", 60, rating = null), cand("y", 60, rating = 1.0)), DetourLevel.NONE)
        assertEquals(listOf("y", "x"), ranked.map { it.place.id })
    }

    @Test
    fun neverReturnsItemsAboveTheLevel() {
        val all = listOf(cand("a", 120), cand("b", 121), cand("c", 300), cand("d", 301), cand("e", 720), cand("f", 721))
        assertEquals(listOf("a"), AlongRanking.rank(all, DetourLevel.NONE).map { it.place.id })
        assertEquals(listOf("a", "b", "c"), AlongRanking.rank(all, DetourLevel.SLIGHT).map { it.place.id })
        assertEquals(listOf("a", "b", "c", "d", "e"), AlongRanking.rank(all, DetourLevel.FULL).map { it.place.id })
    }

    @Test
    fun rankingIsDeterministic() {
        val all = listOf(cand("a", 60), cand("b", 60), cand("c", 30)).shuffled(java.util.Random(1))
        assertEquals(AlongRanking.rank(all, DetourLevel.FULL), AlongRanking.rank(all.reversed(), DetourLevel.FULL))
    }

    @Test
    fun offersTheNextLevelOnlyWhenTheChosenOneIsEmpty() {
        val slight = listOf(cand("a", 200), cand("b", 250), cand("c", 290))
        assertEquals(AlongOffer(DetourLevel.SLIGHT, 3), AlongRanking.offer(slight, DetourLevel.NONE))
        assertNull(AlongRanking.offer(slight, DetourLevel.SLIGHT)) // the level has hits
        assertNull(AlongRanking.offer(emptyList(), DetourLevel.NONE))
    }

    @Test
    fun offerSkipsAnEmptyMiddleLevelAndNeverComesFromTheWidestLevel() {
        val full = listOf(cand("a", 600))
        assertEquals(AlongOffer(DetourLevel.FULL, 1), AlongRanking.offer(full, DetourLevel.NONE))
        assertTrue(AlongRanking.rank(full, DetourLevel.FULL).isNotEmpty())
        assertNull(AlongRanking.offer(listOf(cand("z", 5000)), DetourLevel.FULL))
    }
}

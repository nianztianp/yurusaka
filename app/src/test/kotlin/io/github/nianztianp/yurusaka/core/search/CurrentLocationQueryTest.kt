package io.github.nianztianp.yurusaka.core.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrentLocationQueryTest {
    @Test
    fun theWordsForHereMatch() {
        listOf("現在地", "現在位置", "今いる場所", "今の場所", "現在", "gps", "GPS", "ここ").forEach {
            assertTrue(it, CurrentLocationQuery.matches(it))
        }
    }

    @Test
    fun spacesAndFullWidthAreIgnored() {
        assertTrue(CurrentLocationQuery.matches("  現在 位置 "))
        assertTrue(CurrentLocationQuery.matches("ＧＰＳ"))
        assertTrue(CurrentLocationQuery.matches("現在地　"))
    }

    @Test
    fun aWordBeingTypedMatches() {
        assertTrue(CurrentLocationQuery.matches("現在"))
        assertTrue(CurrentLocationQuery.matches("今いる"))
        assertTrue(CurrentLocationQuery.matches("gp"))
    }

    @Test
    fun otherTextDoesNot() {
        assertFalse(CurrentLocationQuery.matches(""))
        assertFalse(CurrentLocationQuery.matches("   "))
        assertFalse(CurrentLocationQuery.matches("現"))
        assertFalse(CurrentLocationQuery.matches("横浜駅"))
        assertFalse(CurrentLocationQuery.matches("ここは寿司"))
        assertFalse(CurrentLocationQuery.matches("現在地の薬局"))
    }
}

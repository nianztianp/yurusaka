package io.github.nianztianp.yurusaka.core.route.along

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordSetTest {
    @Test
    fun splitsOnCommasAndSpacesAndDropsDuplicates() {
        assertEquals(listOf("コンビニ", "まいばすけっと"), KeywordSet.normalize("コンビニ、 まいばすけっと ,コンビニ"))
    }

    @Test
    fun keepsAtMostFour() {
        assertEquals(4, KeywordSet.normalize("a b c d e").size)
        assertEquals(listOf("a", "b", "c", "d"), KeywordSet.normalize(listOf("a", "b", "c", "d", "e")))
    }

    @Test
    fun blankIsEmptyAndStorageRoundTrips() {
        assertTrue(KeywordSet.normalize("  、 ").isEmpty())
        assertTrue(KeywordSet.decode(null).isEmpty())
        val words = listOf("コンビニ", "まいばすけっと")
        assertEquals(words, KeywordSet.decode(KeywordSet.encode(words)))
    }
}

package io.github.nianztianp.yurusaka.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionOrderTest {
    @Test fun `parses stable and dev versions, tolerating a leading v`() {
        assertEquals(VersionOrder.Version(listOf(0, 3, 0), null), VersionOrder.parse("0.3.0"))
        assertEquals(VersionOrder.Version(listOf(0, 3, 0), 7), VersionOrder.parse("v0.3.0-dev.7"))
        assertEquals("0.3.0-dev.42", VersionOrder.parse("V0.3.0-dev.42")!!.toString())
        assertEquals(VersionOrder.Version(listOf(1, 0), null), VersionOrder.parse(" 1.0 "))
    }

    @Test fun `unparseable text is null`() {
        listOf("", "latest", "dev", "0.3.0-beta", "0.3.0-dev", "0.3.0-dev.", "0.3.0-dev.x", "0.3.0-dev.1.2", "1..2", "0.3.0-rc.1")
            .forEach { assertNull(it, VersionOrder.parse(it)) }
    }

    private val newer = listOf(
        // candidate, current
        "0.3.0" to "0.3.0-dev.7",
        "0.3.0-dev.8" to "0.3.0-dev.7",
        "0.3.0-dev.10" to "0.3.0-dev.9", // numeric, not alphabetical
        "0.3.1-dev.1" to "0.3.0",
        "0.3.1-dev.1" to "0.3.0-dev.99",
        "0.3.10" to "0.3.9",
        "v0.2.1" to "0.2.0",
        "1.0" to "0.9.9",
    )

    @Test fun `higher versions are newer`() {
        newer.forEach { (a, b) ->
            assertTrue("$a > $b", VersionOrder.isNewer(a, b))
            assertFalse("$b > $a", VersionOrder.isNewer(b, a))
        }
    }

    @Test fun `equal versions are not newer`() {
        assertFalse(VersionOrder.isNewer("0.3.0", "0.3.0"))
        assertFalse(VersionOrder.isNewer("v0.3.0", "0.3.0.0"))
        assertFalse(VersionOrder.isNewer("0.3.0-dev.7", "v0.3.0-dev.7"))
    }

    @Test fun `unparseable is never offered`() {
        assertFalse(VersionOrder.isNewer("latest", "0.3.0"))
        assertFalse(VersionOrder.isNewer("0.3.1", "dev"))
        assertFalse(VersionOrder.isNewer("0.3.1-beta", "0.3.0"))
    }

    @Test fun `isPreview`() {
        assertTrue(VersionOrder.parse("0.3.0-dev.1")!!.isPreview)
        assertFalse(VersionOrder.parse("0.3.0")!!.isPreview)
    }
}

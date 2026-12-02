package io.github.nianztianp.yurusaka.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionNameTest {
    @Test fun `tags and names parse to numbers`() {
        assertEquals(listOf(0, 3, 6), VersionName.parse("v0.3.6"))
        assertEquals(listOf(0, 3, 5), VersionName.parse("0.3.5"))
        assertEquals(listOf(1, 0), VersionName.parse("V1.0-beta"))
        assertNull(VersionName.parse("latest"))
        assertNull(VersionName.parse(""))
    }

    @Test fun `a higher version is newer`() {
        assertTrue(VersionName.isNewer("v0.3.6", "0.3.5"))
        assertTrue(VersionName.isNewer("0.4.0", "0.3.9"))
        assertTrue(VersionName.isNewer("1.0", "0.9.9"))
        assertTrue(VersionName.isNewer("0.3.10", "0.3.9")) // numeric, not alphabetical
    }

    @Test fun `the same or an older version is not newer`() {
        assertFalse(VersionName.isNewer("0.3.5", "0.3.5"))
        assertFalse(VersionName.isNewer("v0.3.5", "0.3.5.0"))
        assertFalse(VersionName.isNewer("0.3.4", "0.3.5"))
    }

    @Test fun `unreadable versions are never newer`() {
        assertFalse(VersionName.isNewer("latest", "0.3.5"))
        assertFalse(VersionName.isNewer("0.3.6", "dev"))
    }
}

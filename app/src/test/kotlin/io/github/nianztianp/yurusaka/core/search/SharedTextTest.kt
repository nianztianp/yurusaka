package io.github.nianztianp.yurusaka.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
    @Test fun `a plain name is kept`() = assertEquals("東京タワー", SharedText.toQuery("東京タワー"))

    @Test fun `surrounding and inner whitespace is normalised`() =
        assertEquals("ラーメン 二郎", SharedText.toQuery("  ラーメン 　 二郎 \n"))

    @Test fun `title and link keep the title`() =
        assertEquals("ラーメン二郎 横浜関内店", SharedText.toQuery("ラーメン二郎 横浜関内店\nhttps://tabelog.com/kanagawa/A1401/A140101/14000001/"))

    @Test fun `a name followed by an address keeps only the name`() =
        assertEquals("東京タワー", SharedText.toQuery("東京タワー\n〒105-0011 東京都港区芝公園４丁目２−８\nhttps://maps.app.goo.gl/abc123"))

    @Test fun `a link in the same line is dropped`() =
        assertEquals("ここ行こう", SharedText.toQuery("ここ行こう https://example.com/a?b=c"))

    @Test fun `leading blank lines are skipped`() = assertEquals("横浜駅", SharedText.toQuery("\n\n横浜駅\n"))

    @Test fun `a site name suffix is removed`() {
        assertEquals("すし匠", SharedText.toQuery("すし匠 | 食べログ\nhttps://tabelog.com/x"))
        assertEquals("横浜中華街", SharedText.toQuery("横浜中華街 - Google マップ"))
        assertEquals("Yokohama Station", SharedText.toQuery("Yokohama Station - Google Maps"))
    }

    @Test fun `only a link has no query`() {
        assertNull(SharedText.toQuery("https://maps.app.goo.gl/abc123"))
        assertNull(SharedText.toQuery("  \n https://example.com \n"))
    }

    @Test fun `null and empty have no query`() {
        assertNull(SharedText.toQuery(null))
        assertNull(SharedText.toQuery(""))
        assertNull(SharedText.toQuery("   "))
    }

    @Test fun `a very long line is cut`() =
        assertEquals(SharedText.MAX_LENGTH, SharedText.toQuery("あ".repeat(500))!!.length)
}

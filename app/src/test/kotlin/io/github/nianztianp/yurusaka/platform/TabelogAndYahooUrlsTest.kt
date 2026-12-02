package io.github.nianztianp.yurusaka.platform

import io.github.nianztianp.yurusaka.platform.gmaps.TimeMode
import io.github.nianztianp.yurusaka.platform.links.TabelogUrls
import io.github.nianztianp.yurusaka.platform.links.YahooTransitUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TabelogAndYahooUrlsTest {

    @Test
    fun tabelogSearchWithArea() {
        assertEquals(
            "https://tabelog.com/rst/rstsearch/?sw=%E3%82%AB%E3%83%AC%E3%83%BC%E5%B1%8B&sa=%E6%96%B0%E5%AE%BF%E5%8C%BA",
            TabelogUrls.search("カレー屋", "新宿区"),
        )
    }

    @Test
    fun tabelogSearchWithoutAreaOmitsSa() {
        assertEquals("https://tabelog.com/rst/rstsearch/?sw=Cafe%20X", TabelogUrls.search("Cafe X", null))
        assertEquals("https://tabelog.com/rst/rstsearch/?sw=Cafe%20X", TabelogUrls.search("Cafe X", "  "))
    }

    @Test
    fun googleSiteSearchFallback() {
        assertEquals(
            "https://www.google.com/search?q=%E5%BA%97%20%E6%96%B0%E5%AE%BF%E5%8C%BA%20site%3Atabelog.com&hl=ja",
            TabelogUrls.googleSiteSearch("店", "新宿区"),
        )
    }

    @Test
    fun areaFromAddress() {
        assertEquals("新宿区", TabelogUrls.areaFromAddress("日本、〒169-0075 東京都新宿区高田馬場１丁目２６−５"))
        assertEquals("横浜市", TabelogUrls.areaFromAddress("日本、〒220-0012 神奈川県横浜市西区みなとみらい"))
        assertEquals("京都市", TabelogUrls.areaFromAddress("京都府京都市中京区"))
        assertNull(TabelogUrls.areaFromAddress(null))
        assertNull(TabelogUrls.areaFromAddress("somewhere"))
    }

    @Test
    fun yahooArriveBy() {
        val t = ZonedDateTime.of(2026, 10, 21, 9, 5, 0, 0, ZoneId.of("Asia/Tokyo"))
        assertEquals(
            "https://transit.yahoo.co.jp/search/result?from=%E6%9D%B1%E4%BA%AC&to=%E6%B8%8B%E8%B0%B7" +
                "&y=2026&m=10&d=21&hh=9&m1=0&m2=5&type=4",
            YahooTransitUrls.search("東京", "渋谷", YahooTransitUrls.typeFor(TimeMode.ARRIVE_BY), t),
        )
    }

    @Test
    fun yahooTypesMatchDesign() {
        assertEquals(1, YahooTransitUrls.typeFor(TimeMode.DEPART_AT).value)
        assertEquals(4, YahooTransitUrls.typeFor(TimeMode.ARRIVE_BY).value)
        assertEquals(2, YahooTransitUrls.typeFor(TimeMode.LAST_TRAIN).value)
        assertEquals(3, YahooTransitUrls.Type.FIRST_TRAIN.value)
    }

    @Test
    fun yahooConvertsToJstAndPadsMinutes() {
        val utc = ZonedDateTime.of(2026, 1, 2, 15, 47, 0, 0, java.time.ZoneOffset.UTC) // 00:47 JST on Jan 3
        val url = YahooTransitUrls.search("A", "B", YahooTransitUrls.Type.DEPART_AT, utc)
        assertEquals(true, url.contains("&y=2026&m=01&d=03&hh=0&m1=4&m2=7&type=1"))
    }
}

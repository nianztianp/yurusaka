package io.github.nianztianp.yurusaka.data.netlog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestLogDisplayTest {
    private fun record(host: String = "places.googleapis.com", params: String = "", endpoint: String = "/v1/x", error: String? = null) =
        RequestLogRecord(1_760_000_000_000, "GET", host, endpoint, params, null, null, 200, 1536, 42, error)

    @Test
    fun oldRowsWithUnmaskedSecretsAreMaskedAtDisplayTime() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.c2lnbmF0dXJl"
        val old = record(
            params = "select=*&apikey=$jwt&x-rapidapi-key=RAWKEY&q=カレー",
            endpoint = "/rest/AIza${"k".repeat(35)}/y",
            error = "IOException: Bearer $jwt",
        ).copy(body = """{"password":"hunter2","q":"x"}""", fieldMask = "id")
        val shown = RequestLogDisplay.safe(old)
        val all = shown.toString()
        listOf(jwt, "RAWKEY", "AIzak", "hunter2").forEach { assertFalse("$it in $all", all.contains(it)) }
        assertTrue(shown.params.contains("q=カレー"))
        assertEquals("select=*&apikey=***&x-rapidapi-key=***&q=カレー", shown.params)
    }

    @Test
    fun ordinaryRowsAreUnchanged() {
        val r = record(params = "languageCode=ja&regionCode=JP")
        assertEquals(r, RequestLogDisplay.safe(r))
    }

    @Test
    fun timeIsJstAndSizeIsHumanReadable() {
        assertEquals("2025-10-09 17:53:20", RequestLogDisplay.time(1_760_000_000_000))
        assertNull(RequestLogDisplay.size(-1))
        assertEquals("512 B", RequestLogDisplay.size(512))
        assertEquals("1.5 KB", RequestLogDisplay.size(1536))
        assertEquals("2.0 MB", RequestLogDisplay.size(2L * 1024 * 1024))
    }

    @Test
    fun hostsAndFilter() {
        val a = record("a.example"); val b = record("b.example"); val a2 = record("a.example")
        val all = listOf(a, b, a2)
        assertEquals(listOf("a.example", "b.example"), RequestLogDisplay.hosts(all))
        assertEquals(listOf(a, a2), RequestLogDisplay.filter(all, "a.example"))
        assertEquals(all, RequestLogDisplay.filter(all, null))
        assertTrue(RequestLogDisplay.filter(all, "zzz").isEmpty())
    }
}

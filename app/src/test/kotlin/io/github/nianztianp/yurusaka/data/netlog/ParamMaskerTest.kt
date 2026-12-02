package io.github.nianztianp.yurusaka.data.netlog

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParamMaskerTest {

    @Test
    fun masksKnownSecretNamesInAnySpelling() {
        listOf("key", "KEY", "api_key", "apiKey", "X-Goog-Api-Key", "x-rapidapi-key", "sessionToken", "access_token", "Authorization")
            .forEach { assertTrue(it, ParamMasker.isSensitive(it)) }
        listOf("query", "languageCode", "maxWidthPx", "keyword").forEach { assertFalse(it, ParamMasker.isSensitive(it)) }
    }

    @Test
    fun maskQueryHidesKeysButKeepsOtherParams() {
        val url = "https://places.googleapis.com/v1/places/abc?languageCode=ja&regionCode=JP&key=AIzaSECRET&sessionToken=tok".toHttpUrl()
        assertEquals("languageCode=ja&regionCode=JP&key=***&sessionToken=***", ParamMasker.maskQuery(url))
    }

    @Test
    fun maskQueryWithoutQueryIsEmpty() {
        assertEquals("", ParamMasker.maskQuery("https://example.com/a".toHttpUrl()))
    }

    @Test
    fun longValuesAreTruncated() {
        val v = "x".repeat(500)
        val masked = ParamMasker.maskValue("q", v)
        assertEquals(201, masked.length)
        assertTrue(masked.endsWith("…"))
    }

    @Test
    fun maskJsonBodyHidesSecretFields() {
        val body = """{"input":"高田馬場","sessionToken":"abc-123","languageCode":"ja","apiKey":"AIzaSECRET"}"""
        val masked = ParamMasker.maskJsonBody(body)!!
        assertFalse(masked.contains("abc-123"))
        assertFalse(masked.contains("AIzaSECRET"))
        assertTrue(masked.contains("\"sessionToken\":\"***\""))
        assertTrue(masked.contains("\"input\":\"高田馬場\""))
        assertTrue(masked.contains("\"languageCode\":\"ja\""))
    }

    @Test
    fun maskJsonBodyHandlesEscapedQuotesAndSpacing() {
        val masked = ParamMasker.maskJsonBody("""{"token" : "a\"b", "q": "x"}""")!!
        assertEquals("""{"token" : "***", "q": "x"}""", masked)
    }

    @Test
    fun maskJsonBodyTruncatesAndPassesNull() {
        val long = "{\"q\":\"" + "a".repeat(5000) + "\"}"
        assertEquals(ParamMasker.MAX_BODY_LENGTH + 1, ParamMasker.maskJsonBody(long)!!.length)
        assertEquals(null, ParamMasker.maskJsonBody(null))
    }

    @Test
    fun masksMoreSecretNameSpellings() {
        listOf(
            "x-api-key", "apikey", "subscription-key", "client_secret", "refresh_token", "id_token", "Proxy-Authorization",
            "Cookie", "Set-Cookie", "jwt", "anonKey", "X-RapidAPI-Key", "signature",
        ).forEach { assertTrue(it, ParamMasker.isSensitive(it)) }
        listOf("keyword", "textQuery", "start_time", "limit", "fieldMask").forEach { assertFalse(it, ParamMasker.isSensitive(it)) }
    }

    @Test
    fun supabaseAndRapidApiCredentialQueryParamsAreMasked() {
        val url = "https://x.supabase.co/rest/v1/favorites?select=*&apikey=eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.sig123&access_token=abc".toHttpUrl()
        val q = ParamMasker.maskQuery(url)
        assertEquals("select=*&apikey=***&access_token=***", q)
        val rapid = "https://navitime-route-totalnavi.p.rapidapi.com/route_transit?start=35.1,139.2&x-rapidapi-key=SECRETKEY99".toHttpUrl()
        assertEquals("start=35.1,139.2&x-rapidapi-key=***", ParamMasker.maskQuery(rapid))
    }

    @Test
    fun scrubMasksBearerTokensGoogleKeysAndJwtsInFreeText() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.c2lnbmF0dXJl"
        val googleKey = "AIza" + "x".repeat(35)
        val text = "Authorization: Bearer $jwt failed; retry with key=$googleKey or $googleKey; token=abc123&q=カレー"
        val out = ParamMasker.scrub(text)
        assertFalse(out, out.contains(jwt))
        assertFalse(out, out.contains(googleKey))
        assertFalse(out, out.contains("abc123"))
        assertTrue(out, out.contains("q=カレー"))
        assertTrue(out, out.contains("Authorization: ***"))
    }

    @Test
    fun scrubMasksBearerTokenWithoutHeaderName() {
        assertEquals("sent Bearer ***", ParamMasker.scrub("sent Bearer abc.def-ghi"))
        assertEquals("sb ***", ParamMasker.scrub("sb sb_publishable_AbCd_123"))
    }

    @Test
    fun scrubMasksSecretsInJsonText() {
        assertEquals("""{"password":"***","q":"x"}""", ParamMasker.scrub("""{"password":"hunter2","q":"x"}"""))
    }

    @Test
    fun scrubLeavesOrdinaryTextAlone() {
        val text = "languageCode=ja&regionCode=JP&textQuery=インド料理 keyword key"
        assertEquals(text, ParamMasker.scrub(text))
    }

    @Test
    fun redactExactRemovesConfiguredKeysAnywhere() {
        val out = ParamMasker.redactExact("/v1/MYSECRETKEY/x?y=MYSECRETKEY z", listOf("MYSECRETKEY", "", "ab"))
        assertEquals("/v1/***/x?y=*** z", out)
    }

    @Test
    fun maskJsonBodyAlsoScrubsNonStringContexts() {
        val masked = ParamMasker.maskJsonBody("""{"headers":"Authorization: Bearer abc.def","n":1}""")!!
        assertFalse(masked, masked.contains("abc.def"))
    }

    @Test
    fun everyRapidApiKeySlotIsSensitiveAndRedactedWhereItAppears() {
        listOf("rapidapi_key_2", "x-rapidapi-key-3", "X-RapidAPI-Key2").forEach { assertTrue(it, ParamMasker.isSensitive(it)) }
        val text = "path/KEY-SLOT-ONE/x?a=KEY-SLOT-TWO&b=KEY-SLOT-THREE"
        val masked = ParamMasker.redactExact(text, listOf("KEY-SLOT-ONE", "KEY-SLOT-TWO", "KEY-SLOT-THREE"))
        assertFalse(masked.contains("KEY-SLOT"))
        assertEquals("path/***/x?a=***&b=***", masked)
    }
}

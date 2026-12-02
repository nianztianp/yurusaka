package io.github.nianztianp.yurusaka.data

import io.github.nianztianp.yurusaka.data.google.PlaceDto
import org.junit.Assert.assertEquals
import org.junit.Test

/** The production Json must survive `null` where we expect a list. */
class ApiJsonTest {
    private val json = ApiJson.instance

    @Test fun nullListsBecomeEmptyInsteadOfFailingTheResponse() {
        val place = json.decodeFromString<PlaceDto>("""{"id":"P","types":null,"photos":null,"location":{"latitude":35.0,"longitude":139.0}}""")
        assertEquals(emptyList<String>(), place.types)
        assertEquals(0, place.photos.size)
    }

}

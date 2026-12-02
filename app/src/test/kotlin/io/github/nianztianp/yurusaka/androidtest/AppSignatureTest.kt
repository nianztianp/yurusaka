package io.github.nianztianp.yurusaka.androidtest

import io.github.nianztianp.yurusaka.platform.AppSignature
import org.junit.Assert.assertEquals
import org.junit.Test

/** X-Android-Cert: SHA-1 of the signing certificate as 40 upper-case hex characters without delimiters (Google docs). */
class AppSignatureTest {
    @Test fun sha1IsUpperCaseHexWithoutColons() {
        assertEquals("A9993E364706816ABA3E25717850C26C9CD0D89D", AppSignature.sha1Hex("abc".toByteArray()))
        assertEquals(40, AppSignature.sha1Hex(ByteArray(300) { it.toByte() }).length)
    }
}

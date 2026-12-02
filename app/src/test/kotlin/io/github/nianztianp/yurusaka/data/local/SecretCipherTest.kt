package io.github.nianztianp.yurusaka.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator

class SecretCipherTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = AesGcmSecretCipher({ key })

    @Test
    fun roundTripsIncludingJapaneseAndEmpty() {
        listOf("AIzaSyExample-123", "", "日本語のキー🔑", "x".repeat(5000)).forEach {
            assertEquals(it, cipher.decrypt(cipher.encrypt(it)))
        }
    }

    @Test
    fun ciphertextHidesThePlainTextAndIsRandomised() {
        val secret = "AIzaSyExample-123"
        val a = cipher.encrypt(secret)
        val b = cipher.encrypt(secret)
        assertNotEquals(a, b)
        assertFalse(a.contains(secret))
        assertTrue(a.startsWith("v1:"))
    }

    @Test
    fun tamperedOrForeignTokensDecryptToNull() {
        val token = cipher.encrypt("secret")
        // Flip a character in the middle: its base64 bits all carry data. (The last characters can hold only padding bits,
        // so flipping them sometimes changes nothing and made this test flaky.)
        val i = token.length / 2
        val flipped = token.substring(0, i) + (if (token[i] == 'A') 'B' else 'A') + token.substring(i + 1)
        assertNull(cipher.decrypt(flipped))
        assertNull(cipher.decrypt("v1:"))
        assertNull(cipher.decrypt("v1:@@@not base64@@@"))
        assertNull(cipher.decrypt("plain text"))
        assertNull(cipher.decrypt(token.replaceFirst("v1:", "v2:")))
        assertNull(cipher.decrypt(""))
    }

    @Test
    fun aDifferentKeyCannotDecrypt() {
        val other = AesGcmSecretCipher({ KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() })
        assertNull(other.decrypt(cipher.encrypt("secret")))
    }

    @Test
    fun keySourcePrefersOverrideThenBuildConfig() {
        val defaults = ApiKeys(googleMaps = "g")
        val overrides = ApiKeys(valhallaUrl = "https://v.example/route")
        assertEquals(KeySource.BUILD_CONFIG, keySource(ApiKeyField.GOOGLE_MAPS, defaults, overrides))
        assertEquals(KeySource.OVERRIDE, keySource(ApiKeyField.VALHALLA_URL, defaults, overrides))
        assertEquals(KeySource.NOT_SET, keySource(ApiKeyField.VALHALLA_URL, defaults, ApiKeys()))
        assertEquals(KeySource.OVERRIDE, keySource(ApiKeyField.GOOGLE_MAPS, defaults, ApiKeys(googleMaps = "x")))
    }
}

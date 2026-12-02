package io.github.nianztianp.yurusaka.data.local

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the few secrets the app stores (API key overrides, design §9). `androidx.security-crypto`'s
 * EncryptedSharedPreferences is deprecated, so this is the small replacement: AES-256-GCM with a key that
 * lives in the Android Keystore ([KeystoreKey]) and ciphertext kept in DataStore.
 */
interface SecretCipher {
    /** Returns an opaque printable token; the same input gives a different token each time (random IV). */
    fun encrypt(plain: String): String

    /** The plain text, or null when [token] is not ours, was tampered with or the key is gone. Never throws. */
    fun decrypt(token: String): String?
}

/**
 * AES-GCM over any [SecretKey] supplier (the Keystore key in the app, a plain key in tests).
 * Token format: `v1:` + Base64(iv[12] + ciphertext + tag[16]). The version prefix is bound in as AAD so a token
 * cannot be re-labelled.
 */
class AesGcmSecretCipher(
    private val key: () -> SecretKey,
    private val random: SecureRandom = SecureRandom(),
) : SecretCipher {

    override fun encrypt(plain: String): String {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(PREFIX.toByteArray())
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.getEncoder().withoutPadding().encodeToString(iv + encrypted)
    }

    override fun decrypt(token: String): String? {
        if (!token.startsWith(PREFIX)) return null
        return try {
            val raw = Base64.getDecoder().decode(token.removePrefix(PREFIX))
            if (raw.size <= IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, raw.copyOfRange(0, IV_BYTES)))
            cipher.updateAAD(PREFIX.toByteArray())
            String(cipher.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null // wrong key (Keystore entry was reset), tampered or truncated
        } catch (_: IllegalArgumentException) {
            null // not Base64
        } catch (_: RuntimeException) {
            null // e.g. KeyStoreException wrappers from some devices
        }
    }

    private companion object {
        const val PREFIX = "v1:"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

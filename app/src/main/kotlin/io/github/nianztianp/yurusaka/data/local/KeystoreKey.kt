package io.github.nianztianp.yurusaka.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** The AES-256 key for [AesGcmSecretCipher], created on first use inside the Android Keystore (never exportable). */
object KeystoreKey {
    private const val PROVIDER = "AndroidKeyStore"
    const val DEFAULT_ALIAS = "yurusaka_settings_key"

    @Synchronized
    fun getOrCreate(alias: String = DEFAULT_ALIAS): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(false) // we supply our own random IV (also needed for AAD use)
                .build(),
        )
        return generator.generateKey()
    }
}

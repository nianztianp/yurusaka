package io.github.nianztianp.yurusaka.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Persistent user settings (DataStore). API key overrides are stored AES-GCM encrypted (see [SecretCipher]). */
@Singleton
class SettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {

    /** Key overrides entered in Settings (decrypted); blank = use the BuildConfig default. */
    val keyOverrides: Flow<ApiKeys> = safeData(store).map { p ->
        ApiKeys(
            googleMaps = decrypted(p, GOOGLE_KEY),
            valhallaUrl = decrypted(p, VALHALLA_URL),
        )
    }.flowOn(Dispatchers.IO) // Keystore decryption must not run on the main thread (collectors are ViewModels)
        .distinctUntilChanged()

    private fun decrypted(p: Preferences, key: Preferences.Key<String>): String =
        p[key]?.let(cipher::decrypt).orEmpty()

    /**
     * Optional read-only GitHub token for the updater (encrypted like the API key). Not needed for the public repository;
     * useful while it is private, or to lift GitHub's rate limit. Blank = check anonymously.
     */
    val updateToken: Flow<String> = safeData(store).map { decrypted(it, UPDATE_TOKEN) }
        .flowOn(Dispatchers.IO)
        .distinctUntilChanged()

    suspend fun setUpdateToken(value: String) {
        val clean = value.filterNot { it.isWhitespace() || it.isISOControl() || it == '\u00A0' }
        store.edit { p -> if (clean.isEmpty()) p.remove(UPDATE_TOKEN) else p[UPDATE_TOKEN] = cipher.encrypt(clean) }
    }

    /** 設定 → アプリの更新 「テスト版を受け取る」: the updater also offers pre-releases from `develop`. Off by default. */
    val receivePreviews: Flow<Boolean> = safeData(store).map { it[RECEIVE_PREVIEWS] ?: false }.distinctUntilChanged()

    suspend fun setReceivePreviews(enabled: Boolean) {
        store.edit { it[RECEIVE_PREVIEWS] = enabled }
    }

    val trafficEnabled: Flow<Boolean> = safeData(store).map { it[TRAFFIC] ?: false }

    /** The first-run setup was finished (or skipped) once; it is not shown again on start. */
    val setupDone: Flow<Boolean> = safeData(store).map { it[SETUP_DONE] ?: false }

    suspend fun setSetupDone(done: Boolean) {
        store.edit { it[SETUP_DONE] = done }
    }

    suspend fun setTrafficEnabled(enabled: Boolean) {
        store.edit { it[TRAFFIC] = enabled }
    }

    /** Sets (or, when [value] is blank, removes) one override. */
    suspend fun setKeyOverride(field: ApiKeyField, value: String) {
        val key = prefKey(field)
        // Keys and URLs never contain whitespace; a paste often brings a newline or a no-break space along.
        val clean = value.filterNot { it.isWhitespace() || it.isISOControl() || it == '\u00A0' }
        store.edit { p ->
            if (clean.isEmpty()) p.remove(key) else p[key] = cipher.encrypt(clean)
        }
    }

    /** Replaces all overrides at once (blank fields are removed). */
    suspend fun setKeyOverrides(keys: ApiKeys) {
        ApiKeyField.entries.forEach { setKeyOverride(it, keys.get(it)) }
    }

    private fun prefKey(field: ApiKeyField) = when (field) {
        ApiKeyField.GOOGLE_MAPS -> GOOGLE_KEY
        ApiKeyField.VALHALLA_URL -> VALHALLA_URL
    }

    private companion object {
        val GOOGLE_KEY = stringPreferencesKey("enc_override_google_api_key")
        val VALHALLA_URL = stringPreferencesKey("enc_override_valhalla_url")
        val UPDATE_TOKEN = stringPreferencesKey("enc_update_github_token")
        val RECEIVE_PREVIEWS = booleanPreferencesKey("update_receive_previews")
        val SETUP_DONE = booleanPreferencesKey("setup_done")
        val TRAFFIC = booleanPreferencesKey("map_traffic_enabled")
    }
}

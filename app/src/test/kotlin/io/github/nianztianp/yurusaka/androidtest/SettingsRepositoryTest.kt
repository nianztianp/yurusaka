package io.github.nianztianp.yurusaka.androidtest

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.nianztianp.yurusaka.data.local.AesGcmSecretCipher
import io.github.nianztianp.yurusaka.data.local.ApiKeyField
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.ApiKeys
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator

/** API key overrides are stored encrypted (design §9), applied over BuildConfig defaults and removable. */
class SettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = AesGcmSecretCipher({ key })
    private lateinit var file: File

    private fun store() = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
    private fun repo(store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> = store()) =
        SettingsRepository(store, cipher)

    @org.junit.Before
    fun setUp() {
        file = File(tmp.root, "settings.preferences_pb")
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun receivePreviewsIsOffByDefaultAndPersists() = runBlocking {
        val r = repo()
        assertFalse(withTimeout(5_000) { r.receivePreviews.first() })
        r.setReceivePreviews(true)
        assertTrue(withTimeout(5_000) { r.receivePreviews.first() })
        r.setReceivePreviews(false)
        assertFalse(withTimeout(5_000) { r.receivePreviews.first() })
    }

    @Test
    fun overridesRoundTripButAreNeverOnDiskInPlainText() = runBlocking {
        val repo = repo()
        repo.setKeyOverride(ApiKeyField.GOOGLE_MAPS, "AIzaPlainTextKey123")
        repo.setKeyOverride(ApiKeyField.VALHALLA_URL, "https://abc.example.org/route")
        assertEquals("AIzaPlainTextKey123", repo.keyOverrides.first().googleMaps)
        assertEquals("https://abc.example.org/route", repo.keyOverrides.first().valhallaUrl)
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("AIzaPlainTextKey123"))
        assertFalse(raw.contains("abc.example.org"))
    }

    @Test
    fun blankRemovesTheOverrideAndTheDefaultComesBack() = runBlocking {
        val repo = repo()
        val provider = ApiKeyProvider(ApiKeys(googleMaps = "BUILD", valhallaUrl = "https://build.example/route"), repo, scope)
        // DataStore 1.1.7 can lose a write that lands while a collector is still subscribing; wait for the provider's first value.
        withTimeout(5_000) { provider.awaitLoaded() }
        repo.setKeyOverride(ApiKeyField.GOOGLE_MAPS, "  OVERRIDE  ")
        withTimeout(5_000) { while (provider.current.googleMaps != "OVERRIDE") kotlinx.coroutines.delay(10) }
        assertEquals("https://build.example/route", provider.current.valhallaUrl) // untouched keys keep their BuildConfig value
        repo.setKeyOverride(ApiKeyField.GOOGLE_MAPS, "   ")
        withTimeout(5_000) { while (provider.current.googleMaps != "BUILD") kotlinx.coroutines.delay(10) }
        assertEquals("", repo.keyOverrides.first().googleMaps)
    }

    @Test
    fun anOverrideEncryptedWithAnotherKeyIsIgnoredNotACrash() = runBlocking {
        val store = store()
        repo(store).setKeyOverride(ApiKeyField.GOOGLE_MAPS, "secret-google")
        val otherKeyRepo = SettingsRepository(store, AesGcmSecretCipher({ KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }))
        assertEquals("", otherKeyRepo.keyOverrides.first().googleMaps) // e.g. the Keystore entry was reset
    }


    @Test
    fun unreadableStoreFileBehavesLikeNothingStored() = runBlocking {
        file.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 99, 100)) // not a valid preferences proto
        val repo = repo()
        assertEquals(ApiKeys(), repo.keyOverrides.first())
        assertFalse(repo.setupDone.first())
    }

    @Test
    fun awaitLoadedReturnsOnlyOnceTheStoredOverridesAreApplied() = runBlocking {
        val repo = repo()
        repo.setKeyOverride(ApiKeyField.GOOGLE_MAPS, "ONLY-IN-SETTINGS")
        val provider = ApiKeyProvider(ApiKeys(), repo, scope)
        withTimeout(5_000) { provider.awaitLoaded() }
        assertEquals("ONLY-IN-SETTINGS", provider.current.googleMaps)
    }

    @Test
    fun setupDoneIsRemembered() = runBlocking {
        val repo = repo()
        assertFalse(repo.setupDone.first())
        repo.setSetupDone(true)
        assertTrue(repo.setupDone.first())
    }
}

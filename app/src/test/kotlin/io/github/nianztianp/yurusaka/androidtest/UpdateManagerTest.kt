package io.github.nianztianp.yurusaka.androidtest

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.nianztianp.yurusaka.data.ApiJson
import io.github.nianztianp.yurusaka.data.local.AesGcmSecretCipher
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.data.update.AppVersion
import io.github.nianztianp.yurusaka.data.update.GithubReleaseApi
import io.github.nianztianp.yurusaka.data.update.UpdateError
import io.github.nianztianp.yurusaka.data.update.UpdateManager
import io.github.nianztianp.yurusaka.data.update.UpdateState
import io.github.nianztianp.yurusaka.platform.update.ApkInfo
import io.github.nianztianp.yurusaka.platform.update.ApkInstaller
import io.github.nianztianp.yurusaka.platform.update.InstallFailure
import io.github.nianztianp.yurusaka.platform.update.InstallResults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator

/** The update flow end to end with a fake GitHub (MockWebServer) and a fake system installer. */
class UpdateManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var server: MockWebServer
    private lateinit var settings: SettingsRepository
    private lateinit var installer: FakeInstaller
    private lateinit var manager: UpdateManager
    private val app = AppVersion("io.github.nianztianp.yurusaka", "0.3.5", 8)

    private class FakeInstaller(private val dir: File) : ApkInstaller {
        var info: ApkInfo? = ApkInfo("io.github.nianztianp.yurusaka", 9)
        val installed = mutableListOf<File>()
        override fun targetFile() = File(dir, "yurusaka.apk")
        override fun inspect(apk: File) = info
        override fun canInstall() = true
        override fun install(apk: File) { installed += apk }
    }

    @Before
    fun setUp() = runBlocking {
        server = MockWebServer().apply { start() }
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "s.preferences_pb") })
        settings = SettingsRepository(store, AesGcmSecretCipher({ key }))
        installer = FakeInstaller(File(tmp.root, "update"))
        val api = GithubReleaseApi(OkHttpClient(), ApiJson.instance, server.url("/"), "owner/repo")
        manager = UpdateManager(api, settings, installer, app, scope)
        // Listens for install results. Its first (silent, anonymous) check finds the installed version: nothing offered.
        server.enqueue(MockResponse.Builder().body(release("v0.3.5")).build())
        manager.start()
        server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)
        Thread.sleep(200)
    }

    @After
    fun tearDown() {
        server.close()
        scope.cancel()
    }

    private fun release(tag: String) =
        """{"tag_name":"$tag","body":"notes","assets":[{"id":7,"name":"yurusaka.apk","size":3,"state":"uploaded"}]}"""

    private fun enqueueRelease(tag: String) = server.enqueue(MockResponse.Builder().body(release(tag)).build())

    private suspend fun await(predicate: (UpdateState) -> Boolean): UpdateState =
        withTimeout(10_000) { manager.state.first(predicate) }

    @Test
    fun `without a token the check is anonymous`() = runBlocking {
        enqueueRelease("v0.3.6")
        manager.check(manual = true)
        assertTrue(await { it is UpdateState.Available } is UpdateState.Available)
        assertEquals(null, server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)!!.headers["Authorization"])
    }

    @Test
    fun `a newer release is offered`() = runBlocking {
        settings.setUpdateToken("tok")
        enqueueRelease("v0.3.6")
        manager.check(manual = false)
        val state = await { it is UpdateState.Available } as UpdateState.Available
        assertEquals("0.3.6", state.release.versionName)
        assertFalse(manager.promptDismissed.value)
    }

    @Test
    fun `the same version is not offered, and a manual check says up to date`() = runBlocking {
        settings.setUpdateToken("tok")
        enqueueRelease("v0.3.5")
        manager.check(manual = false)
        Thread.sleep(300)
        assertEquals(UpdateState.Idle, manager.state.value)
        enqueueRelease("v0.3.5")
        manager.check(manual = true)
        assertEquals(UpdateState.UpToDate, await { it == UpdateState.UpToDate })
    }

    @Test
    fun `a bad token is reported only for a manual check`() = runBlocking {
        settings.setUpdateToken("bad")
        server.enqueue(MockResponse.Builder().code(401).body("{}").build())
        manager.check(manual = true)
        assertEquals(UpdateState.Failed(UpdateError.UNAUTHORIZED), await { it is UpdateState.Failed })
    }

    @Test
    fun `a preview is offered only when previews are on, and only above the installed version`() = runBlocking {
        // previews off: releases/latest, nothing newer
        enqueueRelease("v0.3.5")
        manager.check(manual = true)
        await { it == UpdateState.UpToDate }
        server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)
        server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)
        settings.setReceivePreviews(true)
        server.enqueue(MockResponse.Builder().body("[" + release("v0.3.6-dev.2") + "," + release("v0.3.5") + "]").build())
        manager.check(manual = true)
        val state = await { it is UpdateState.Available } as UpdateState.Available
        assertEquals("0.3.6-dev.2", state.release.versionName)
        assertEquals("/releases", server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)!!.url.encodedPath.substringAfter("owner/repo"))
    }

    @Test
    fun `a final release is offered to a preview of the same version with an equal version code`() = runBlocking {
        val previewApp = AppVersion("io.github.nianztianp.yurusaka", "0.3.6-dev.2", 9)
        val api = GithubReleaseApi(OkHttpClient(), ApiJson.instance, server.url("/"), "owner/repo")
        val m = UpdateManager(api, settings, installer, previewApp, scope)
        enqueueRelease("v0.3.6")
        m.check(manual = true)
        withTimeout(10_000) { m.state.first { it is UpdateState.Available } }
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(byteArrayOf(1, 2, 3))).build())
        m.downloadAndInstall()
        withTimeout(10_000) { m.state.first { it is UpdateState.Installing } } // installer reports versionCode 9 = installed
        Unit
    }

    private suspend fun offerAndDownload(apkBytes: ByteArray = byteArrayOf(1, 2, 3)) {
        settings.setUpdateToken("tok")
        enqueueRelease("v0.3.6")
        manager.check(manual = false)
        await { it is UpdateState.Available }
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(apkBytes)).build())
        manager.downloadAndInstall()
    }

    @Test
    fun `a downloaded update is handed to the installer`() = runBlocking {
        offerAndDownload()
        assertTrue(await { it is UpdateState.Installing } is UpdateState.Installing)
        assertEquals(1, installer.installed.size)
        assertEquals(listOf<Byte>(1, 2, 3), installer.installed.single().readBytes().toList())
    }

    @Test
    fun `an apk of another app or an older version is refused`() = runBlocking {
        installer.info = ApkInfo("com.example.other", 99)
        offerAndDownload()
        val state = await { it is UpdateState.Failed } as UpdateState.Failed
        assertEquals(UpdateError.BAD_APK, state.error)
        assertTrue(installer.installed.isEmpty())
        assertFalse(installer.targetFile().exists())
    }

    @Test
    fun `closing the system install screen keeps the update on offer`() = runBlocking {
        offerAndDownload()
        await { it is UpdateState.Installing }
        InstallResults.report(InstallFailure.CANCELLED)
        assertTrue(await { it is UpdateState.Available } is UpdateState.Available)
    }

    @Test
    fun `a signature mismatch is reported`() = runBlocking {
        offerAndDownload()
        await { it is UpdateState.Installing }
        InstallResults.report(InstallFailure.INCOMPATIBLE)
        assertEquals(UpdateError.INSTALL_INCOMPATIBLE, (await { it is UpdateState.Failed } as UpdateState.Failed).error)
    }
}

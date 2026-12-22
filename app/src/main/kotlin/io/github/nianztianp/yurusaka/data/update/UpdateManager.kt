package io.github.nianztianp.yurusaka.data.update

import io.github.nianztianp.yurusaka.core.update.VersionOrder
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.di.ApplicationScope
import io.github.nianztianp.yurusaka.platform.update.ApkInstaller
import io.github.nianztianp.yurusaka.platform.update.InstallFailure
import io.github.nianztianp.yurusaka.platform.update.InstallResults
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The running app's identity, for comparing with a release (provided from BuildConfig). */
data class AppVersion(val applicationId: String, val name: String, val code: Long)

enum class UpdateError {
    NO_TOKEN, UNAUTHORIZED, NOT_FOUND, NO_RELEASE, NO_APK, NETWORK, SERVER, BAD_APK,
    INSTALL_INCOMPATIBLE, INSTALL_STORAGE, INSTALL_FAILED,
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val doneBytes: Long, val totalBytes: Long) : UpdateState

    /** The APK was handed to the system installer; the system may now ask for confirmation. */
    data class Installing(val release: ReleaseInfo) : UpdateState

    /** [release] is set when the failure happened while installing it, so that 「もう一度」 can retry. */
    data class Failed(val error: UpdateError, val release: ReleaseInfo? = null) : UpdateState
}

/**
 * Checks GitHub Releases for a newer APK, downloads it and hands it to the system installer. [state] is shared by
 * the Settings section and the dialog on the map. A check at app start is silent: it only ever ends in
 * [UpdateState.Available] (or nothing); errors are shown only for checks the user asked for.
 */
@Singleton
class UpdateManager @Inject constructor(
    private val api: GithubReleaseApi,
    private val settings: SettingsRepository,
    private val installer: ApkInstaller,
    private val app: AppVersion,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _promptDismissed = MutableStateFlow(false)

    /** True after the user chose 「あとで」 for the offer on the map (until the next check finds a release). */
    val promptDismissed: StateFlow<Boolean> = _promptDismissed.asStateFlow()

    private var started = false
    private var job: Job? = null

    /** Listens for failed installs and checks once, silently. Call once at app start. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            InstallResults.failures.collect { failure -> onInstallFailure(failure) }
        }
        check(manual = false)
    }

    /** Looks for a newer release. [manual] checks report errors and "up to date"; the silent one does not. */
    fun check(manual: Boolean) {
        // A manual check takes over from a silent one that is still running (instead of being dropped or overwritten);
        // nothing is cancelled while a download / install is in flight.
        val previous = job
        if (previous?.isActive == true) {
            if (!manual || _state.value is UpdateState.Installing || _state.value is UpdateState.Downloading) return
            previous.cancel()
        } else if (busy()) {
            return
        }
        job = scope.launch {
            val token = settings.updateToken.first().trim()
            if (manual) _state.value = UpdateState.Checking
            try {
                val release = api.latest(token, settings.receivePreviews.first())
                if (VersionOrder.isNewer(release.versionName, app.name)) {
                    _promptDismissed.value = false
                    _state.value = UpdateState.Available(release)
                } else {
                    _state.value = if (manual) UpdateState.UpToDate else UpdateState.Idle
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = if (manual) UpdateState.Failed(errorOf(e)) else UpdateState.Idle
            }
        }
    }

    /** Downloads the offered release and starts the system install. */
    fun downloadAndInstall() {
        val release = when (val s = _state.value) {
            is UpdateState.Available -> s.release
            is UpdateState.Failed -> s.release ?: return
            else -> return
        }
        if (busy()) return
        _promptDismissed.value = false
        job = scope.launch {
            val token = settings.updateToken.first().trim()
            val apk = installer.targetFile()
            try {
                _state.value = UpdateState.Downloading(release, 0, release.sizeBytes)
                var lastPercent = -1
                api.download(release, token, apk) { done, total ->
                    val percent = if (total > 0) (done * 100 / total).toInt() else -1
                    // At most one state change per percent: the UI re-draws on each.
                    if (percent != lastPercent) {
                        lastPercent = percent
                        _state.value = UpdateState.Downloading(release, done, total)
                    }
                }
                val info = installer.inspect(apk)
                // Equal codes are fine: a test build `x.y.z-dev.N` and the final `x.y.z` share a versionCode, and the
                // name comparison at check time already decided that this release is newer.
                if (info == null || info.packageName != app.applicationId || info.versionCode < app.code) {
                    apk.delete()
                    _state.value = UpdateState.Failed(UpdateError.BAD_APK, release)
                    return@launch
                }
                _state.value = UpdateState.Installing(release)
                installer.install(apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                apk.delete()
                _state.value = UpdateState.Failed(errorOf(e), release)
            }
        }
    }

    /** 「あとで」: hides the offer on the map; Settings still shows it. */
    fun dismissPrompt() {
        _promptDismissed.value = true
    }

    /** Closes a failure message on the map. */
    fun clearFailure() {
        _state.update { if (it is UpdateState.Failed) UpdateState.Idle else it }
    }

    private fun busy() = _state.value.let { it is UpdateState.Checking || it is UpdateState.Downloading }

    private fun onInstallFailure(failure: InstallFailure) {
        val release = (_state.value as? UpdateState.Installing)?.release ?: return
        _state.value = when (failure) {
            // The user closed the system's confirmation: the update is still on offer.
            InstallFailure.CANCELLED -> UpdateState.Available(release)
            InstallFailure.INCOMPATIBLE -> UpdateState.Failed(UpdateError.INSTALL_INCOMPATIBLE, release)
            InstallFailure.STORAGE -> UpdateState.Failed(UpdateError.INSTALL_STORAGE, release)
            InstallFailure.OTHER -> UpdateState.Failed(UpdateError.INSTALL_FAILED, release)
        }
    }

    private fun errorOf(e: Exception): UpdateError = when {
        e is UpdateException -> when (e.kind) {
            UpdateException.Kind.UNAUTHORIZED -> UpdateError.UNAUTHORIZED
            UpdateException.Kind.NOT_FOUND -> UpdateError.NOT_FOUND
            UpdateException.Kind.NO_RELEASE -> UpdateError.NO_RELEASE
            UpdateException.Kind.NO_APK -> UpdateError.NO_APK
            UpdateException.Kind.SERVER, UpdateException.Kind.BAD_RESPONSE -> UpdateError.SERVER
        }
        e is IOException -> UpdateError.NETWORK
        else -> UpdateError.SERVER
    }
}

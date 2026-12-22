package io.github.nianztianp.yurusaka.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.data.update.AppVersion
import io.github.nianztianp.yurusaka.data.update.UpdateManager
import io.github.nianztianp.yurusaka.data.update.UpdateState
import io.github.nianztianp.yurusaka.platform.update.ApkInstaller
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Everything the update UI (the dialog on the map and the Settings section) shows. */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val manager: UpdateManager,
    private val settings: SettingsRepository,
    private val installer: ApkInstaller,
    val app: AppVersion,
) : ViewModel() {

    val state: StateFlow<UpdateState> = manager.state
    val promptDismissed: StateFlow<Boolean> = manager.promptDismissed

    val hasToken: StateFlow<Boolean> = settings.updateToken.map { it.isNotBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val receivePreviews: StateFlow<Boolean> = settings.receivePreviews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Whether Android already lets this app install apps; read when the button is pressed, so it is never stale. */
    fun canInstall(): Boolean = installer.canInstall()

    fun check() = manager.check(manual = true)
    fun install() = manager.downloadAndInstall()
    fun dismissPrompt() = manager.dismissPrompt()
    fun clearFailure() = manager.clearFailure()

    fun saveToken(value: String) {
        viewModelScope.launch {
            runCatching { settings.setUpdateToken(value) }
            if (value.isNotBlank()) manager.check(manual = true)
        }
    }

    /** 「テスト版を受け取る」; turning it on checks right away. */
    fun setReceivePreviews(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { settings.setReceivePreviews(enabled) }
            if (enabled) manager.check(manual = true)
        }
    }

    fun removeToken() {
        viewModelScope.launch { runCatching { settings.setUpdateToken("") } }
    }
}

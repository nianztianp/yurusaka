package io.github.nianztianp.yurusaka.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.data.local.ApiKeyField
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.ApiKeys
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The first-run setup: stores the user's Google key (required) and Valhalla URL (optional), then marks setup done. */
@HiltViewModel
class SetupViewModel @Inject constructor(
    private val settings: SettingsRepository,
    keys: ApiKeyProvider,
) : ViewModel() {

    /** The keys in use now (so the screen can say 「設定済み」). */
    val keys: StateFlow<ApiKeys> = keys.flow

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    /** Saves the non-blank values, marks the setup as done and calls [onDone]. */
    fun finish(googleKey: String, valhallaUrl: String, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                if (googleKey.isNotBlank()) settings.setKeyOverride(ApiKeyField.GOOGLE_MAPS, googleKey)
                if (valhallaUrl.isNotBlank()) settings.setKeyOverride(ApiKeyField.VALHALLA_URL, valhallaUrl)
                settings.setSetupDone(true)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _saveFailed.value = true // Keystore or storage unusable
            }
        }
    }
}

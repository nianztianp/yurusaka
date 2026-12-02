package io.github.nianztianp.yurusaka.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.platform.location.LocationProvider
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Map-level state: the traffic layer toggle (persisted) and one-shot location lookups. */
@HiltViewModel
class MapViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val location: LocationProvider,
) : ViewModel() {

    val trafficEnabled: StateFlow<Boolean> = settings.trafficEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleTraffic() {
        viewModelScope.launch { settings.setTrafficEnabled(!trafficEnabled.value) }
    }

    /** Current device position, or null when there's no permission / fix. */
    suspend fun currentLocation(): LatLng? = location.currentLocation()
}

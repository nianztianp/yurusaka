package io.github.nianztianp.yurusaka.ui.myplaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.data.local.UserDataRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Manage screen for my places (design §7.8): rename, reorder, pin and delete. */
@HiltViewModel
class MyPlacesViewModel @Inject constructor(private val userData: UserDataRepository) : ViewModel() {

    val places: StateFlow<List<LabeledPlace>> = userData.myPlaces
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun rename(id: String, label: String, name: String) {
        if (label.isBlank() || name.isBlank()) return
        viewModelScope.launch { userData.renameMyPlace(id, label, name) }
    }

    fun setPinned(id: String, pinned: Boolean) {
        viewModelScope.launch { userData.setMyPlacePinned(id, pinned) }
    }

    fun delete(id: String) {
        viewModelScope.launch { userData.deleteMyPlace(id) }
    }

    fun move(id: String, delta: Int) {
        viewModelScope.launch { userData.moveMyPlace(id, delta) }
    }
}

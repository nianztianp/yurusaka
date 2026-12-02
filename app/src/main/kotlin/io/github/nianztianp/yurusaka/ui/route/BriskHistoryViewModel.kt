package io.github.nianztianp.yurusaka.ui.route

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.core.route.walk.BriskRecord
import io.github.nianztianp.yurusaka.data.local.BriskRecordRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 「快走の記録」: the saved sessions (newest first) and deleting them. */
@HiltViewModel
class BriskHistoryViewModel @Inject constructor(private val repository: BriskRecordRepository) : ViewModel() {

    /** Null until the first read, so that the screen does not flash the empty text. */
    val records: StateFlow<List<BriskRecord>?> = repository.records
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun deleteAll() {
        viewModelScope.launch { repository.deleteAll() }
    }
}

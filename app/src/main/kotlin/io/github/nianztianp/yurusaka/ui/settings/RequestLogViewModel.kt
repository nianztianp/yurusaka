package io.github.nianztianp.yurusaka.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.data.netlog.RequestLogDisplay
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRecord
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the request-log screen shows: the (already masked) entries, the hosts to filter by and the chosen host. */
data class RequestLogUiState(
    val entries: List<RequestLogRecord> = emptyList(),
    val hosts: List<String> = emptyList(),
    val hostFilter: String? = null,
    /** Entries in the log before filtering. */
    val total: Int = 0,
)

@HiltViewModel
class RequestLogViewModel @Inject constructor(private val repository: RequestLogRepository) : ViewModel() {

    private val hostFilter = MutableStateFlow<String?>(null)

    val state: StateFlow<RequestLogUiState> = combine(
        repository.observe().map { rows -> rows.map(RequestLogDisplay::safe) },
        hostFilter,
    ) { rows, host ->
        // A filter on a host that has since disappeared (log cleared) is dropped instead of showing an empty list.
        val hosts = RequestLogDisplay.hosts(rows)
        val effective = host?.takeIf { it in hosts }
        RequestLogUiState(RequestLogDisplay.filter(rows, effective), hosts, effective, rows.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RequestLogUiState())

    fun setHostFilter(host: String?) = hostFilter.update { host }

    fun clear() {
        viewModelScope.launch { repository.clear() }
    }
}

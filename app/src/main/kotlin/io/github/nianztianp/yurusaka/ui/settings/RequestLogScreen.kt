package io.github.nianztianp.yurusaka.ui.settings

import io.github.nianztianp.yurusaka.ui.common.KeyboardAwareBackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.data.netlog.REQUEST_LOG_MAX_ENTRIES
import io.github.nianztianp.yurusaka.data.netlog.RequestLogDisplay
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRecord

/** Request-log screen (design §8): the last 500 outgoing requests with secrets masked, a detail view, a host filter and 消去. */
@Composable
fun RequestLogScreen(onBack: () -> Unit, viewModel: RequestLogViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RequestLogContent(
        state = state,
        onHostFilter = viewModel::setHostFilter,
        onClear = viewModel::clear,
        onBack = onBack,
    )
}

/** Stateless body of the screen (UI tests render it directly). Back closes the detail view first, then the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestLogContent(
    state: RequestLogUiState,
    onHostFilter: (String?) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    var selected by remember { mutableStateOf<RequestLogRecord?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    KeyboardAwareBackHandler(enabled = selected != null) { selected = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (selected == null) R.string.reqlog_title else R.string.reqlog_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = { if (selected != null) selected = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    if (selected == null) {
                        IconButton(onClick = { confirmClear = true }, enabled = state.total > 0) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = stringResource(R.string.reqlog_clear))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val detail = selected
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (detail != null) {
                RequestDetail(detail)
            } else {
                Column(Modifier.fillMaxSize()) {
                    Text(
                        stringResource(R.string.reqlog_note, REQUEST_LOG_MAX_ENTRIES),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (state.hosts.isNotEmpty()) HostFilter(state, onHostFilter)
                    if (state.entries.isEmpty()) {
                        Text(
                            stringResource(if (state.total == 0) R.string.reqlog_empty else R.string.reqlog_empty_filtered),
                            modifier = Modifier.padding(24.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(state.entries) { record ->
                                RequestRow(record, onClick = { selected = record })
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(stringResource(R.string.reqlog_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text(stringResource(R.string.reqlog_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun HostFilter(state: RequestLogUiState, onHostFilter: (String?) -> Unit) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = state.hostFilter == null,
                onClick = { onHostFilter(null) },
                label = { Text(stringResource(R.string.reqlog_filter_all)) },
            )
        }
        items(state.hosts) { host ->
            FilterChip(selected = state.hostFilter == host, onClick = { onHostFilter(host) }, label = { Text(host) })
        }
    }
}

@Composable
private fun RequestRow(record: RequestLogRecord, onClick: () -> Unit) {
    val failed = record.statusCode !in 200..399
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(record.method, style = MaterialTheme.typography.labelLarge)
            Text(record.host, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                if (record.statusCode == 0) stringResource(R.string.reqlog_status_failed) else stringResource(R.string.reqlog_status, record.statusCode),
                style = MaterialTheme.typography.labelLarge,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        Text(record.endpoint, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (record.params.isNotEmpty()) {
            Text(
                record.params,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val size = RequestLogDisplay.size(record.responseBytes) ?: stringResource(R.string.reqlog_size_unknown)
        Text(
            "${RequestLogDisplay.shortTime(record.timestampMs)} · $size · ${stringResource(R.string.reqlog_duration, record.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        record.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RequestDetail(record: RequestLogRecord) {
    val none = stringResource(R.string.reqlog_detail_none)
    SelectionContainer {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailField(R.string.reqlog_detail_time, RequestLogDisplay.time(record.timestampMs))
            DetailField(R.string.reqlog_detail_method, record.method)
            DetailField(R.string.reqlog_detail_host, record.host)
            DetailField(R.string.reqlog_detail_endpoint, record.endpoint, mono = true)
            DetailField(R.string.reqlog_detail_params, record.params.ifEmpty { none }, mono = true)
            DetailField(R.string.reqlog_detail_body, record.body ?: none, mono = true)
            DetailField(R.string.reqlog_detail_fieldmask, record.fieldMask ?: none, mono = true)
            DetailField(R.string.reqlog_detail_status, if (record.statusCode == 0) stringResource(R.string.reqlog_status_failed) else record.statusCode.toString())
            DetailField(R.string.reqlog_detail_size, RequestLogDisplay.size(record.responseBytes) ?: stringResource(R.string.reqlog_size_unknown))
            DetailField(R.string.reqlog_detail_duration, stringResource(R.string.reqlog_duration, record.durationMs))
            DetailField(R.string.reqlog_detail_error, record.error ?: none, mono = true)
        }
    }
}

@Composable
private fun DetailField(label: Int, value: String, mono: Boolean = false) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = if (mono) FontFamily.Monospace else null)
    }
}

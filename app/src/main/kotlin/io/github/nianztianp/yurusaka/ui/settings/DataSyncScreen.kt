package io.github.nianztianp.yurusaka.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** The JSON export / import of the user's own data (a local backup; nothing leaves the phone unless the user shares the file). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataSyncScreen(onBack: () -> Unit, viewModel: DataSyncViewModel = hiltViewModel()) {
    val message by viewModel.message.collectAsStateWithLifecycle()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::export)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::import)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sync_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.my_places_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.data_backup_note), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { exportLauncher.launch("yurusaka-backup.json") }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.data_export))
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.data_import)) }
        }
    }

    message?.let { m ->
        AlertDialog(
            onDismissRequest = viewModel::onMessageShown,
            text = {
                Text(
                    when (m) {
                        TransferMessage.Exported -> stringResource(R.string.data_export_done)
                        is TransferMessage.Imported -> stringResource(R.string.data_import_done, m.rows)
                        is TransferMessage.ImportFailed -> stringResource(R.string.data_import_failed, m.reason)
                        TransferMessage.IoFailed -> stringResource(R.string.data_io_failed)
                    },
                )
            },
            confirmButton = { TextButton(onClick = viewModel::onMessageShown) { Text(stringResource(R.string.dialog_ok)) } },
        )
    }
}

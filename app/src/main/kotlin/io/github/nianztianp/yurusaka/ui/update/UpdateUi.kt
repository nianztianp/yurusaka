package io.github.nianztianp.yurusaka.ui.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.data.update.ReleaseInfo
import io.github.nianztianp.yurusaka.data.update.UpdateError
import io.github.nianztianp.yurusaka.data.update.UpdateState

/** The text for a failed check / download / install. */
fun updateErrorText(error: UpdateError): Int = when (error) {
    UpdateError.NO_TOKEN -> R.string.update_error_no_token
    UpdateError.UNAUTHORIZED -> R.string.update_error_unauthorized
    UpdateError.NOT_FOUND -> R.string.update_error_not_found
    UpdateError.NO_RELEASE -> R.string.update_error_no_release
    UpdateError.NO_APK -> R.string.update_error_no_apk
    UpdateError.NETWORK -> R.string.update_error_network
    UpdateError.SERVER -> R.string.update_error_server
    UpdateError.BAD_APK -> R.string.update_error_bad_apk
    UpdateError.INSTALL_INCOMPATIBLE -> R.string.update_error_incompatible
    UpdateError.INSTALL_STORAGE -> R.string.update_error_storage
    UpdateError.INSTALL_FAILED -> R.string.update_error_install
}

/** Opens Android's 「この提供元のアプリを許可」 page for this app (needed once before the first self-update). */
private fun openInstallPermission(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Percent text of a download, or just 「ダウンロード中」 while the size is unknown. */
@Composable
private fun downloadText(state: UpdateState.Downloading): String =
    if (state.totalBytes > 0) {
        stringResource(R.string.update_downloading_percent, (state.doneBytes * 100 / state.totalBytes).toInt())
    } else {
        stringResource(R.string.update_downloading)
    }

/**
 * The offer on the map: a dialog when a newer version was found at start (or a download / failure is under way).
 * Hidden by 「あとで」; Settings keeps showing the same state.
 */
@Composable
fun UpdatePrompt(viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dismissed by viewModel.promptDismissed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (dismissed) return
    UpdatePromptContent(
        state = state,
        onInstall = { if (viewModel.canInstall()) viewModel.install() else openInstallPermission(context) },
        onLater = viewModel::dismissPrompt,
        onClearFailure = viewModel::clearFailure,
    )
}

@Composable
fun UpdatePromptContent(
    state: UpdateState,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onClearFailure: () -> Unit,
) {
    when (state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = onLater,
            title = { Text(stringResource(R.string.update_available_title, state.release.versionName)) },
            text = { ReleaseNotes(state.release, permissionHint = true) },
            confirmButton = { TextButton(onClick = onInstall) { Text(stringResource(R.string.update_install)) } },
            dismissButton = { TextButton(onClick = onLater) { Text(stringResource(R.string.update_later)) } },
        )
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = onLater,
            title = { Text(stringResource(R.string.update_available_title, state.release.versionName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(downloadText(state))
                    if (state.totalBytes > 0) {
                        LinearProgressIndicator(progress = { state.doneBytes.toFloat() / state.totalBytes }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = { TextButton(onClick = onLater) { Text(stringResource(R.string.update_hide)) } },
        )
        is UpdateState.Installing -> AlertDialog(
            onDismissRequest = onLater,
            title = { Text(stringResource(R.string.update_available_title, state.release.versionName)) },
            text = { Text(stringResource(R.string.update_installing)) },
            confirmButton = { TextButton(onClick = onLater) { Text(stringResource(R.string.update_hide)) } },
        )
        is UpdateState.Failed -> if (state.release != null) {
            AlertDialog(
                onDismissRequest = onClearFailure,
                title = { Text(stringResource(R.string.update_failed_title)) },
                text = { Text(stringResource(updateErrorText(state.error))) },
                confirmButton = { TextButton(onClick = onInstall) { Text(stringResource(R.string.update_retry)) } },
                dismissButton = { TextButton(onClick = onClearFailure) { Text(stringResource(R.string.dialog_ok)) } },
            )
        }
        else -> Unit
    }
}

@Composable
private fun ReleaseNotes(release: ReleaseInfo, permissionHint: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (release.notes.isNotBlank()) Text(release.notes.take(NOTES_MAX), style = MaterialTheme.typography.bodyMedium)
        if (permissionHint) {
            Text(
                stringResource(R.string.update_permission_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val NOTES_MAX = 600

/** 設定 → アプリの更新: the GitHub token, 更新を確認 and the state of the last check. */
@Composable
fun UpdateSection(viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hasToken by viewModel.hasToken.collectAsStateWithLifecycle()
    val receivePreviews by viewModel.receivePreviews.collectAsStateWithLifecycle()
    val context = LocalContext.current
    UpdateSectionContent(
        state = state,
        hasToken = hasToken,
        receivePreviews = receivePreviews,
        onReceivePreviewsChange = viewModel::setReceivePreviews,
        onSaveToken = viewModel::saveToken,
        onRemoveToken = viewModel::removeToken,
        onCheck = viewModel::check,
        onInstall = { if (viewModel.canInstall()) viewModel.install() else openInstallPermission(context) },
    )
}

@Composable
fun UpdateSectionContent(
    state: UpdateState,
    hasToken: Boolean,
    receivePreviews: Boolean = false,
    onReceivePreviewsChange: (Boolean) -> Unit = {},
    onSaveToken: (String) -> Unit,
    onRemoveToken: () -> Unit,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.update_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.update_note), style = MaterialTheme.typography.bodySmall)

        Text(stringResource(R.string.update_token_label), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(if (hasToken) R.string.update_token_set else R.string.update_token_not_set),
            style = MaterialTheme.typography.bodySmall,
            color = if (hasToken) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text(stringResource(R.string.settings_key_input_hint)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { onSaveToken(input); input = "" }, enabled = input.isNotBlank()) {
                Text(stringResource(R.string.settings_key_save))
            }
            OutlinedButton(onClick = onRemoveToken, enabled = hasToken) { Text(stringResource(R.string.update_token_remove)) }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.update_previews))
                Text(stringResource(R.string.update_previews_note), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = receivePreviews, onCheckedChange = onReceivePreviewsChange, modifier = Modifier.testTag("update_previews"))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCheck, enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading) {
                Text(stringResource(R.string.update_check))
            }
            if (state is UpdateState.Available || (state is UpdateState.Failed && state.release != null)) {
                Button(onClick = onInstall) { Text(stringResource(R.string.update_install)) }
            }
        }
        UpdateStatusText(state)
    }
}

@Composable
private fun UpdateStatusText(state: UpdateState) {
    when (state) {
        UpdateState.Idle -> Unit
        UpdateState.Checking -> Text(stringResource(R.string.update_checking), style = MaterialTheme.typography.bodyMedium)
        UpdateState.UpToDate -> Text(stringResource(R.string.update_up_to_date), style = MaterialTheme.typography.bodyMedium)
        is UpdateState.Available -> Text(
            stringResource(R.string.update_available_title, state.release.versionName),
            style = MaterialTheme.typography.bodyMedium,
        )
        is UpdateState.Downloading -> Text(downloadText(state), style = MaterialTheme.typography.bodyMedium)
        is UpdateState.Installing -> Text(stringResource(R.string.update_installing), style = MaterialTheme.typography.bodyMedium)
        is UpdateState.Failed -> Text(
            stringResource(updateErrorText(state.error)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

package io.github.nianztianp.yurusaka.ui.setup

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.platform.AppSignature
import io.github.nianztianp.yurusaka.platform.links.AppLinks
import io.github.nianztianp.yurusaka.ui.settings.openLink

/** 「はじめに」: shown on the first start (and from 設定 → キーの取り方). */
@Composable
fun SetupScreen(onDone: () -> Unit, viewModel: SetupViewModel = hiltViewModel()) {
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val failed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SetupContent(
        googleSet = keys.hasGoogle,
        valhallaSet = keys.valhallaUrl.isNotBlank(),
        saveFailed = failed,
        packageName = context.packageName,
        certSha1 = remember(context) { AppSignature.certSha1(context)?.chunked(2)?.joinToString(":") },
        onOpenLink = { openLink(context, it) },
        onCopy = { copy(context, it) },
        onFinish = { google, valhalla -> viewModel.finish(google, valhalla, onDone) },
    )
}

private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("yurusaka", text))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupContent(
    googleSet: Boolean,
    valhallaSet: Boolean,
    saveFailed: Boolean,
    packageName: String,
    certSha1: String?,
    onOpenLink: (String) -> Unit,
    onCopy: (String) -> Unit,
    onFinish: (google: String, valhalla: String) -> Unit,
) {
    var google by rememberSaveable { mutableStateOf("") }
    var valhalla by rememberSaveable { mutableStateOf("") }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.setup_title)) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyMedium)

            // ---- required ----------------------------------------------------------------------------------
            Badge(stringResource(R.string.setup_required))
            Text(stringResource(R.string.setup_google_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.setup_google_body), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.setup_google_steps), style = MaterialTheme.typography.bodySmall)
            SelectionContainer {
                Column {
                    Text(stringResource(R.string.setup_package, packageName), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    certSha1?.let { Text(stringResource(R.string.setup_sha1, it), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onCopy(packageName) }) { Text(stringResource(R.string.setup_copy_package)) }
                certSha1?.let { sha -> TextButton(onClick = { onCopy(sha) }) { Text(stringResource(R.string.setup_copy_sha1)) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onOpenLink(AppLinks.SETUP_GUIDE) }) { Text(stringResource(R.string.setup_open_guide)) }
                TextButton(onClick = { onOpenLink(AppLinks.GOOGLE_CONSOLE_CREDENTIALS) }) { Text(stringResource(R.string.setup_open_console)) }
            }
            if (googleSet) Text(stringResource(R.string.setup_already_set), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = google,
                onValueChange = { google = it },
                label = { Text(stringResource(R.string.setup_google_field)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().testTag("setup_google"),
            )
            Text(stringResource(R.string.setup_cost_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            HorizontalDivider()

            // ---- optional ----------------------------------------------------------------------------------
            Badge(stringResource(R.string.setup_optional))
            Text(stringResource(R.string.setup_valhalla_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.setup_valhalla_body), style = MaterialTheme.typography.bodySmall)
            if (valhallaSet) Text(stringResource(R.string.setup_already_set), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = valhalla,
                onValueChange = { valhalla = it },
                label = { Text(stringResource(R.string.setup_valhalla_field)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("setup_valhalla"),
            )

            HorizontalDivider()

            Text(stringResource(R.string.setup_transit_note), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.setup_hill_note), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.setup_terms_note), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onOpenLink(AppLinks.TERMS) }) { Text(stringResource(R.string.about_terms)) }
                TextButton(onClick = { onOpenLink(AppLinks.PRIVACY) }) { Text(stringResource(R.string.about_privacy)) }
                TextButton(onClick = { onOpenLink(AppLinks.GOOGLE_TERMS) }) { Text(stringResource(R.string.about_google_terms_short)) }
            }
            if (saveFailed) {
                Text(stringResource(R.string.settings_key_save_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            val ready = googleSet || google.isNotBlank()
            Button(
                onClick = { onFinish(google, valhalla) },
                modifier = Modifier.fillMaxWidth().testTag("setup_finish"),
            ) { Text(stringResource(if (ready) R.string.setup_start else R.string.setup_start_without_key)) }
            if (!ready) {
                Text(stringResource(R.string.setup_without_key_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Badge(text: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
    }
}

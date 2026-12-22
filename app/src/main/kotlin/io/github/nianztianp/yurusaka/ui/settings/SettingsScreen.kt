package io.github.nianztianp.yurusaka.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.platform.links.AppLinks
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
import io.github.nianztianp.yurusaka.core.route.walk.ProfileSex
import io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile
import io.github.nianztianp.yurusaka.core.route.walk.WalkingTargets
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid
import io.github.nianztianp.yurusaka.data.local.ApiKeyField
import io.github.nianztianp.yurusaka.data.local.KeySource
import io.github.nianztianp.yurusaka.ui.update.UpdateSection
import kotlinx.coroutines.launch

/** Settings: API keys, walking settings, 快走, backup, request log, crash log, updates, terms and credits. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDataSync: () -> Unit,
    onOpenRequestLog: () -> Unit,
    onOpenBriskHistory: () -> Unit = {},
    /** 「キーの取り方」: the first-run setup screen again. */
    onOpenSetupGuide: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsContent(
        state = state,
        actions = viewModel.actions,
        onBack = onBack,
        onOpenDataSync = onOpenDataSync,
        onOpenRequestLog = onOpenRequestLog,
        onOpenBriskHistory = onOpenBriskHistory,
        onOpenSetupGuide = onOpenSetupGuide,
        onOpenLicenses = onOpenLicenses,
        onOpenLink = { url -> openLink(context, url) },
        onShareCrashLog = { shareText(context, context.getString(R.string.settings_crash_share_title), it) },
        updateSection = { UpdateSection() },
    )
}

/** Opens [url] in the browser (or the app that handles it). */
internal fun openLink(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Hands [text] to the system share sheet (a manual action; nothing is ever sent automatically, design §8). */
private fun shareText(context: Context, title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    state: SettingsUiState,
    actions: SettingsActions,
    onBack: () -> Unit,
    onOpenDataSync: () -> Unit,
    onOpenRequestLog: () -> Unit,
    onShareCrashLog: (String) -> Unit,
    onOpenBriskHistory: () -> Unit = {},
    /** 「キーの取り方」: the first-run setup screen again. */
    onOpenSetupGuide: () -> Unit = {},
    /** Opens a web page (terms, privacy, source) in the browser. */
    onOpenLink: (String) -> Unit = {},
    /** 「オープンソースライセンス」: the third-party licence notices. */
    onOpenLicenses: () -> Unit = {},
    /** 「アプリの更新」; a slot so that the screen tests need no Hilt. */
    updateSection: @Composable () -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.settings_key_saved)
    var crashText by remember { mutableStateOf<String?>(null) }
    val failedMessage = stringResource(R.string.settings_key_save_failed)
    LaunchedEffect(state.keySaveFailed) {
        if (state.keySaveFailed) {
            snackbar.showSnackbar(failedMessage)
            actions.keySaveFailureShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        // Edge-to-edge: include the keyboard so the key fields stay visible while typing.
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- API keys ------------------------------------------------------------------------------
            SectionTitle(R.string.settings_keys_title)
            Text(stringResource(R.string.settings_keys_note), style = MaterialTheme.typography.bodySmall)
            KeyEditor(R.string.settings_key_google, ApiKeyField.GOOGLE_MAPS, state, secret = true, actions) {
                scope.launch { snackbar.showSnackbar(savedMessage) }
            }
            Text(stringResource(R.string.settings_maps_sdk_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onOpenSetupGuide) { Text(stringResource(R.string.settings_key_how)) }
            KeyEditor(R.string.settings_key_valhalla, ApiKeyField.VALHALLA_URL, state, secret = false, actions) {
                scope.launch { snackbar.showSnackbar(savedMessage) }
            }
            Text(stringResource(R.string.settings_valhalla_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            HorizontalDivider()

            // ---- routes --------------------------------------------------------------------------------
            SectionTitle(R.string.settings_route_title)
            Text(stringResource(R.string.settings_walk_avoid), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WalkAvoid.entries.forEach { a ->
                    FilterChip(
                        selected = state.walkAvoid == a,
                        onClick = { actions.setWalkAvoid(a) },
                        label = {
                            Text(
                                stringResource(
                                    when (a) {
                                        WalkAvoid.DEFAULT -> R.string.walk_avoid_default
                                        WalkAvoid.STEEP -> R.string.walk_avoid_steep
                                        WalkAvoid.ALL -> R.string.walk_avoid_all
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Text(stringResource(R.string.settings_walk_avoid_note), style = MaterialTheme.typography.bodySmall)

            // 「この坂を迂回」 card: how much extra walking the owner accepts to avoid a red slope.
            MinutesStepper(
                title = R.string.settings_detour_limit, value = state.detourLimitMin,
                min = HillDetour.MIN_DETOUR_LIMIT_MIN, max = HillDetour.MAX_DETOUR_LIMIT_MIN,
                tag = "detour_limit", onChange = actions.setDetourLimit,
            )
            MinutesStepper(
                title = R.string.settings_long_climb, value = state.longClimbMin,
                min = HillDetour.MIN_LONG_CLIMB_MIN, max = HillDetour.MAX_LONG_CLIMB_MIN,
                tag = "long_climb", onChange = actions.setLongClimb,
            )
            Text(stringResource(R.string.settings_detour_note), style = MaterialTheme.typography.bodySmall)

            // 電車・バスで行く: this app has no transit routing; long walks get a handoff card.
            MinutesStepper(
                title = R.string.settings_transit_suggest, value = state.transitSuggestMin,
                min = io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest.MIN_MIN,
                max = io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest.MAX_MIN,
                tag = "transit_suggest", onChange = actions.setTransitSuggest,
                step = io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest.STEP_MIN,
            )
            Text(stringResource(R.string.settings_transit_suggest_note), style = MaterialTheme.typography.bodySmall)

            HorizontalDivider()

            // ---- 快走 (docs/BRISK_WALK.md) --------------------------------------------------------------
            SectionTitle(R.string.settings_brisk_title)
            Text(stringResource(R.string.settings_brisk_mode), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BriskMode.entries.forEach { m ->
                    FilterChip(
                        selected = state.brisk.mode == m,
                        onClick = { actions.setBriskMode(m) },
                        label = { Text(stringResource(if (m == BriskMode.INTERVAL) R.string.brisk_mode_interval else R.string.brisk_mode_time)) },
                        modifier = Modifier.testTag("brisk_mode_${m.name}"),
                    )
                }
            }
            MinutesStepper(
                title = R.string.settings_brisk_fast, value = state.brisk.fastMin,
                min = BriskSettings.MIN_PHASE_MIN, max = BriskSettings.MAX_PHASE_MIN,
                tag = "brisk_fast", onChange = actions.setBriskFastMin,
            )
            MinutesStepper(
                title = R.string.settings_brisk_slow, value = state.brisk.slowMin,
                min = BriskSettings.MIN_PHASE_MIN, max = BriskSettings.MAX_PHASE_MIN,
                tag = "brisk_slow", onChange = actions.setBriskSlowMin,
            )
            MinutesStepper(
                title = R.string.settings_brisk_goal, value = state.brisk.goalPercent,
                min = BriskSettings.MIN_GOAL_PERCENT, max = BriskSettings.MAX_GOAL_PERCENT,
                tag = "brisk_goal", onChange = actions.setBriskGoal, step = 5, valueRes = R.string.settings_brisk_goal_value,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_brisk_vibrate), Modifier.weight(1f))
                Switch(checked = state.brisk.vibrate, onCheckedChange = actions.setBriskVibrate, modifier = Modifier.testTag("brisk_vibrate"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_brisk_voice))
                    Text(stringResource(R.string.settings_brisk_voice_note), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = state.brisk.voice, onCheckedChange = actions.setBriskVoice, modifier = Modifier.testTag("brisk_voice"))
            }
            Text(stringResource(R.string.settings_brisk_note), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onOpenBriskHistory, modifier = Modifier.fillMaxWidth().testTag("brisk_history_open")) {
                Text(stringResource(R.string.settings_brisk_history))
            }

            ProfileSection(state, actions)

            HorizontalDivider()

            // ---- data ----------------------------------------------------------------------------------
            SectionTitle(R.string.settings_data_title)
            OutlinedButton(onClick = onOpenDataSync, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_open_data_sync)) }
            OutlinedButton(onClick = onOpenRequestLog, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_open_request_log)) }

            HorizontalDivider()

            // ---- crash log -----------------------------------------------------------------------------
            SectionTitle(R.string.settings_crash_title)
            Text(stringResource(R.string.settings_crash_note), style = MaterialTheme.typography.bodySmall)
            if (!state.hasCrashLog) {
                Text(stringResource(R.string.settings_crash_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { crashText = actions.loadCrashLog() } }) { Text(stringResource(R.string.settings_crash_view)) }
                    OutlinedButton(onClick = { scope.launch { onShareCrashLog(actions.loadCrashLog()) } }) { Text(stringResource(R.string.settings_crash_share)) }
                    OutlinedButton(onClick = actions.clearCrashLog) { Text(stringResource(R.string.settings_crash_clear)) }
                }
            }

            HorizontalDivider()

            updateSection()

            HorizontalDivider()

            SectionTitle(R.string.settings_about_title)
            Text(stringResource(R.string.settings_version, state.versionName), style = MaterialTheme.typography.bodyMedium)
            AboutLinks(onOpenLink)
            TextButton(onClick = onOpenLicenses) { Text(stringResource(R.string.licenses_title)) }
        }
    }

    crashText?.let { text ->
        AlertDialog(
            onDismissRequest = { crashText = null },
            title = { Text(stringResource(R.string.settings_crash_dialog_title)) },
            text = {
                SelectionContainer {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { crashText = null }) { Text(stringResource(R.string.dialog_ok)) } },
            dismissButton = {
                TextButton(onClick = {
                    onShareCrashLog(text)
                }) { Text(stringResource(R.string.settings_crash_share)) }
            },
        )
    }
}

@Composable
private fun SectionTitle(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

/** One overridable key: where the value in use comes from, a (masked) input, 保存 and 上書きを削除. */
@Composable
private fun KeyEditor(
    label: Int,
    field: ApiKeyField,
    state: SettingsUiState,
    secret: Boolean,
    actions: SettingsActions,
    onSaved: () -> Unit,
) {
    var input by remember(field) { mutableStateOf("") }
    var visible by remember(field) { mutableStateOf(false) }
    val source = state.keySources[field] ?: KeySource.NOT_SET
    val sourceText = stringResource(
        when (source) {
            KeySource.OVERRIDE -> R.string.settings_key_source_override
            KeySource.BUILD_CONFIG -> R.string.settings_key_source_build
            KeySource.NOT_SET -> R.string.settings_key_source_none
        },
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.settings_key_source_label, sourceText),
            style = MaterialTheme.typography.bodySmall,
            color = if (source == KeySource.NOT_SET) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text(stringResource(R.string.settings_key_input_hint)) },
            singleLine = true,
            visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    actions.saveKey(field, input)
                    input = ""
                    onSaved()
                },
                enabled = input.isNotBlank(),
            ) { Text(stringResource(R.string.settings_key_save)) }
            OutlinedButton(onClick = { actions.removeKey(field) }, enabled = source == KeySource.OVERRIDE) {
                Text(stringResource(R.string.settings_key_remove))
            }
            if (secret) {
                TextButton(onClick = { visible = !visible }) {
                    Text(stringResource(if (visible) R.string.settings_key_hide else R.string.settings_key_show))
                }
            }
        }
    }
}

/**
 * 規約・クレジット: the app's terms and privacy policy (required by the Google Maps Platform terms), the source code and
 * licence, and the data credits (Google, 国土地理院, OpenStreetMap).
 */
@Composable
private fun AboutLinks(onOpenLink: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        TextButton(onClick = { onOpenLink(AppLinks.TERMS) }) { Text(stringResource(R.string.about_terms)) }
        TextButton(onClick = { onOpenLink(AppLinks.PRIVACY) }) { Text(stringResource(R.string.about_privacy)) }
        TextButton(onClick = { onOpenLink(AppLinks.GOOGLE_TERMS) }) { Text(stringResource(R.string.about_google_terms)) }
        TextButton(onClick = { onOpenLink(AppLinks.GOOGLE_PRIVACY) }) { Text(stringResource(R.string.about_google_privacy)) }
        TextButton(onClick = { onOpenLink(AppLinks.SOURCE) }) { Text(stringResource(R.string.about_source)) }
        Text(stringResource(R.string.about_credits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A titled −/+ stepper showing 「10分」 (`min`..`max`); the buttons stop at the ends. */
@Composable
private fun MinutesStepper(
    @androidx.annotation.StringRes title: Int, value: Int, min: Int, max: Int, tag: String, onChange: (Int) -> Unit,
    step: Int = 1, @androidx.annotation.StringRes valueRes: Int = R.string.settings_minutes_value,
) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { onChange(value - step) }, enabled = value > min, modifier = Modifier.testTag("${tag}_minus")) { Text("−") }
        Text(stringResource(valueRes, value), style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("${tag}_value"))
        OutlinedButton(onClick = { onChange(value + step) }, enabled = value < max, modifier = Modifier.testTag("${tag}_plus")) { Text("+") }
    }
}


private const val DEFAULT_PROFILE_AGE = 45
private const val DEFAULT_PROFILE_HEIGHT_CM = 165

/** 「あなたについて」 (issue #8): optional age / sex / height that only seed the 快走 defaults; 削除 forgets them. */
@Composable
private fun ProfileSection(state: SettingsUiState, actions: SettingsActions) {
    val p = state.profile
    Text(stringResource(R.string.settings_profile_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
    Text(stringResource(R.string.settings_profile_privacy), style = MaterialTheme.typography.bodySmall)
    OptionalStepper(
        title = R.string.settings_profile_age, value = p.age, default = DEFAULT_PROFILE_AGE,
        min = WalkingProfile.MIN_AGE, max = WalkingProfile.MAX_AGE, step = 1, tag = "profile_age",
        valueRes = R.string.settings_profile_age_value, onChange = actions.setProfileAge,
    )
    Text(stringResource(R.string.settings_profile_sex), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(ProfileSex.MALE, R.string.settings_profile_sex_male, "profile_sex_male"),
            Triple(ProfileSex.FEMALE, R.string.settings_profile_sex_female, "profile_sex_female"),
            Triple(null, R.string.settings_profile_sex_skip, "profile_sex_skip"),
        ).forEach { (sex, label, tag) ->
            FilterChip(
                selected = p.sex == sex,
                onClick = { actions.setProfileSex(sex) },
                label = { Text(stringResource(label)) },
                modifier = Modifier.testTag(tag),
            )
        }
    }
    OptionalStepper(
        title = R.string.settings_profile_height, value = p.heightCm, default = DEFAULT_PROFILE_HEIGHT_CM,
        min = WalkingProfile.MIN_HEIGHT_CM, max = WalkingProfile.MAX_HEIGHT_CM, step = 1, tag = "profile_height",
        valueRes = R.string.settings_profile_height_value, onChange = actions.setProfileHeight,
    )
    val age = p.age
    if (age != null) {
        val fast = state.adaptedFastMps ?: WalkingTargets.fastMps(age, p.sex)
        Text(
            stringResource(R.string.settings_profile_fast, "%.1f".format(java.util.Locale.US, WalkingTargets.kmh(fast))),
            modifier = Modifier.testTag("profile_fast"),
        )
        Text(
            stringResource(R.string.settings_profile_slow, "%.1f".format(java.util.Locale.US, WalkingTargets.kmh(WalkingTargets.slowMps(age, p.sex)))),
            modifier = Modifier.testTag("profile_slow"),
        )
        Text(
            stringResource(R.string.settings_profile_goal, WalkingTargets.defaultGoalPercent(age, p.sex)),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("profile_goal"),
        )
        if (state.adaptedFastMps != null) {
            Text(
                stringResource(R.string.settings_profile_history, "%.1f".format(java.util.Locale.US, WalkingTargets.kmh(state.adaptedFastMps))),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("profile_history"),
            )
        }
    }
    Text(stringResource(R.string.settings_profile_estimate), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.settings_profile_talk_test), style = MaterialTheme.typography.bodySmall)
    if (!p.isEmpty) {
        OutlinedButton(onClick = actions.clearProfile, modifier = Modifier.fillMaxWidth().testTag("profile_delete")) {
            Text(stringResource(R.string.settings_profile_delete))
        }
    }
}

/** A stepper whose value may be unset ([value] null shows 未設定; the first tap of either button sets [default]). */
@Composable
private fun OptionalStepper(
    @androidx.annotation.StringRes title: Int, value: Int?, default: Int, min: Int, max: Int, step: Int, tag: String,
    @androidx.annotation.StringRes valueRes: Int, onChange: (Int?) -> Unit,
) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = { onChange(if (value == null) default else value - step) },
            enabled = value == null || value > min, modifier = Modifier.testTag("${tag}_minus"),
        ) { Text("−") }
        Text(
            if (value == null) stringResource(R.string.settings_profile_unset) else stringResource(valueRes, value),
            style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("${tag}_value"),
        )
        OutlinedButton(
            onClick = { onChange(if (value == null) default else value + step) },
            enabled = value == null || value < max, modifier = Modifier.testTag("${tag}_plus"),
        ) { Text("+") }
    }
}

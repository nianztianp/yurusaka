package io.github.nianztianp.yurusaka.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nianztianp.yurusaka.BuildConfig
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.core.route.walk.ProfileSex
import io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile
import io.github.nianztianp.yurusaka.core.route.walk.WalkingTargets
import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid
import io.github.nianztianp.yurusaka.data.local.ApiKeyField
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.BriskRecordRepository
import io.github.nianztianp.yurusaka.data.local.KeySource
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import io.github.nianztianp.yurusaka.data.local.SettingsRepository
import io.github.nianztianp.yurusaka.data.local.keySource
import io.github.nianztianp.yurusaka.platform.crash.CrashLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Everything the settings screen shows (design §9, §5 R1 「settings (API keys)」). */
data class SettingsUiState(
    /** Where each key in use comes from: a Settings override, BuildConfig (`local.properties`) or nowhere. */
    val keySources: Map<ApiKeyField, KeySource> = ApiKeyField.entries.associateWith { KeySource.NOT_SET },
    val walkAvoid: WalkAvoid = WalkAvoid.DEFAULT,
    /** 迂回してよい時間 / 長い坂とみなす時間 (分) of the 「この坂を迂回」 card. */
    val detourLimitMin: Int = HillDetour.DEFAULT_DETOUR_LIMIT_MIN,
    val longClimbMin: Int = HillDetour.DEFAULT_LONG_CLIMB_MIN,
    /** 快走 section. */
    val brisk: BriskSettings = BriskSettings(),
    /** 「あなたについて」 (issue #8). Empty = no profile: nothing is seeded. */
    val profile: WalkingProfile = WalkingProfile(),
    /** 速く歩く目安 from the user's own タイム挑戦 history (5 or more reached), else null (the table is used). */
    val adaptedFastMps: Double? = null,
    /** 電車・バスの提案: walks longer than this many minutes get the transit card. */
    val transitSuggestMin: Int = io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest.DEFAULT_MIN,
    val versionName: String = "",
    val hasCrashLog: Boolean = false,
    /** Saving a key failed (the device's Keystore or storage is unusable); shown once. */
    val keySaveFailed: Boolean = false,
)

/** Callbacks of the settings screen. */
class SettingsActions(
    val saveKey: (ApiKeyField, String) -> Unit,
    val removeKey: (ApiKeyField) -> Unit,
    val setWalkAvoid: (WalkAvoid) -> Unit = {},
    val setDetourLimit: (Int) -> Unit = {},
    val setLongClimb: (Int) -> Unit = {},
    val setBriskMode: (BriskMode) -> Unit = {},
    val setBriskFastMin: (Int) -> Unit = {},
    val setBriskSlowMin: (Int) -> Unit = {},
    val setBriskGoal: (Int) -> Unit = {},
    val setBriskVibrate: (Boolean) -> Unit = {},
    val setBriskVoice: (Boolean) -> Unit = {},
    val setProfileAge: (Int?) -> Unit = {},
    val setProfileSex: (ProfileSex?) -> Unit = {},
    val setProfileHeight: (Int?) -> Unit = {},
    val clearProfile: () -> Unit = {},
    val setTransitSuggest: (Int) -> Unit = {},
    val loadCrashLog: suspend () -> String,
    val clearCrashLog: () -> Unit,
    val keySaveFailureShown: () -> Unit = {},
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val route: RouteSettingsRepository,
    private val keys: ApiKeyProvider,
    private val crashLog: CrashLog,
    private val briskRecords: BriskRecordRepository,
) : ViewModel() {

    private val hasCrashLog = MutableStateFlow(false)
    private val keySaveFailed = MutableStateFlow(false)

    val state: StateFlow<SettingsUiState> = settings.keyOverrides.combine(route.transitSuggestMin) { overrides, transit ->
        SettingsUiState(
            keySources = ApiKeyField.entries.associateWith { keySource(it, keys.buildDefaults, overrides) },
            transitSuggestMin = transit,
            versionName = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        )
    }.combine(route.walkAvoid) { s, a -> s.copy(walkAvoid = a) }
        .combine(route.detourLimitMin) { s, v -> s.copy(detourLimitMin = v) }
        .combine(route.longClimbMin) { s, v -> s.copy(longClimbMin = v) }
        .combine(route.brisk) { s, v -> s.copy(brisk = v) }
        .combine(route.walkingProfile) { s, p -> s.copy(profile = p) }
        .combine(briskRecords.rawRecords) { s, r -> s.copy(adaptedFastMps = WalkingTargets.adaptedFastMps(s.profile, r)) }
        .combine(hasCrashLog) { s, crash -> s.copy(hasCrashLog = crash) }
        .combine(keySaveFailed) { s, failed -> s.copy(keySaveFailed = failed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        refreshCrashLog()
    }

    val actions = SettingsActions(
        saveKey = { field, value ->
            viewModelScope.launch {
                try {
                    settings.setKeyOverride(field, value)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Keystore unavailable (GeneralSecurityException, ProviderException) or storage failure (IOException).
                    keySaveFailed.value = true
                }
            }
        },
        removeKey = { field ->
            viewModelScope.launch {
                runCatching { settings.setKeyOverride(field, "") }
            }
        },
        keySaveFailureShown = { keySaveFailed.value = false },
        setWalkAvoid = { a -> viewModelScope.launch { route.setWalkAvoid(a) } },
        setDetourLimit = { v -> viewModelScope.launch { route.setDetourLimitMin(v) } },
        setLongClimb = { v -> viewModelScope.launch { route.setLongClimbMin(v) } },
        setBriskMode = { m -> viewModelScope.launch { route.setBriskMode(m) } },
        setBriskFastMin = { v -> viewModelScope.launch { route.setBriskFastMin(v) } },
        setBriskSlowMin = { v -> viewModelScope.launch { route.setBriskSlowMin(v) } },
        setBriskGoal = { v -> viewModelScope.launch { route.setBriskGoalPercent(v) } },
        setBriskVibrate = { on -> viewModelScope.launch { route.setBriskVibrate(on) } },
        setBriskVoice = { on -> viewModelScope.launch { route.setBriskVoice(on) } },
        setProfileAge = { v -> viewModelScope.launch { route.setProfileAge(v) } },
        setProfileSex = { v -> viewModelScope.launch { route.setProfileSex(v) } },
        setProfileHeight = { v -> viewModelScope.launch { route.setProfileHeight(v) } },
        clearProfile = { viewModelScope.launch { route.clearWalkingProfile() } },
        setTransitSuggest = { v -> viewModelScope.launch { route.setTransitSuggestMin(v) } },
        loadCrashLog = { withContext(Dispatchers.IO) { crashLog.tail() } },
        clearCrashLog = {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { crashLog.clear() }
                refreshCrashLog()
            }
        },
    )

    private fun refreshCrashLog() {
        viewModelScope.launch { hasCrashLog.value = withContext(Dispatchers.IO) { !crashLog.isEmpty() } }
    }
}

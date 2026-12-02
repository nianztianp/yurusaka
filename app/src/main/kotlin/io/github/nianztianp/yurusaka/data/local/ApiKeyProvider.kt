package io.github.nianztianp.yurusaka.data.local

import io.github.nianztianp.yurusaka.di.ApplicationScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for the current API keys: BuildConfig defaults overlaid with Settings overrides.
 * OkHttp interceptors call [current] on every request, so it is a plain volatile read (no suspension);
 * collectors that must react to a change use [flow].
 *
 * Note: the Maps SDK key lives in the manifest (built in, Maps SDK only); the user's key applies to the REST clients
 * (Places, Routes).
 */
@Singleton
class ApiKeyProvider @Inject constructor(
    private val defaults: ApiKeys,
    private val settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    private val state = MutableStateFlow(defaults)
    private val overridesRead = CompletableDeferred<Unit>()

    /** The keys in use now (defaults until the stored overrides have been read, a few ms after start). */
    val current: ApiKeys get() = state.value

    /** Same value as [current], as a flow. */
    val flow: StateFlow<ApiKeys> = state.asStateFlow()

    /**
     * Suspends until the stored Settings overrides were applied to [current] (or reading them failed). Callers that
     * fire a request right at start-up (a restored tab re-running its search) wait for it, otherwise a key that was
     * only entered in Settings would still look "missing" for the first few milliseconds.
     */
    suspend fun awaitLoaded() = overridesRead.await()

    /** The BuildConfig defaults, for the Settings screen's 「ビルド設定 / 上書き」 label. */
    val buildDefaults: ApiKeys get() = defaults

    init {
        settings.keyOverrides
            .onEach {
                state.value = defaults.withOverrides(it)
                overridesRead.complete(Unit)
            }
            .onCompletion { overridesRead.complete(Unit) }
            .launchIn(scope)
    }
}

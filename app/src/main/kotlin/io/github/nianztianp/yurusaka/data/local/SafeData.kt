package io.github.nianztianp.yurusaka.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import java.io.IOException

/**
 * The preferences of [store] with read failures turned into "nothing stored". DataStore reports an unreadable or
 * corrupt file as an IOException in the flow; without this the collector (a ViewModel, [ApiKeyProvider]) would crash the app.
 */
internal fun safeData(store: DataStore<Preferences>): Flow<Preferences> =
    store.data.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }

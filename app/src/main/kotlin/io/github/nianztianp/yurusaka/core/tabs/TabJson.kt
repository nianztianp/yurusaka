package io.github.nianztianp.yurusaka.core.tabs

import kotlinx.serialization.json.Json

/** (De)serialization of [TabState] for Room. Unknown keys are ignored so older builds can read newer rows. */
object TabJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(tab: TabState): String = json.encodeToString(TabState.serializer(), tab)

    /** Null for corrupt rows: one broken tab must not take the app down. */
    fun decode(text: String): TabState? =
        runCatching { json.decodeFromString(TabState.serializer(), text) }.getOrNull()
}

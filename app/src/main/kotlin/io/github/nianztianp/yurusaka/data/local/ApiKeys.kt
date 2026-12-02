package io.github.nianztianp.yurusaka.data.local

/**
 * The user's own settings for outside services. Blank means "not configured".
 *
 * - [googleMaps]: **required**. The user's own Google Maps Platform key, used for the REST APIs (Places API (New) and
 *   Routes API). The map itself is drawn by the Maps SDK with the key built into the APK (manifest), which only
 *   enables the Maps SDK for Android (free, unlimited); the user's key is never put in the manifest.
 * - [valhallaUrl]: optional. A Valhalla routing server (`https://…/route`) for the extra OpenStreetMap walking candidate.
 *   Empty by default: public demo servers ask apps not to hard-code their URL.
 *
 * Defaults come from `local.properties` via BuildConfig (developer builds only; CI release builds leave them blank);
 * the first-run setup and Settings store the user's values (encrypted, see [SettingsRepository]).
 */
data class ApiKeys(
    val googleMaps: String = "",
    val valhallaUrl: String = "",
) {
    /** Applies non-blank [overrides] on top of these defaults. */
    fun withOverrides(overrides: ApiKeys) = ApiKeys(
        googleMaps = overrides.googleMaps.ifBlank { googleMaps },
        valhallaUrl = overrides.valhallaUrl.ifBlank { valhallaUrl },
    )

    /** Search, place details and walking routes need the user's Google key. */
    val hasGoogle: Boolean get() = googleMaps.isNotBlank()
}

/** The user-editable values. */
enum class ApiKeyField {
    GOOGLE_MAPS,
    VALHALLA_URL,
}

/** Reads one [field] of the keys. */
fun ApiKeys.get(field: ApiKeyField): String = when (field) {
    ApiKeyField.GOOGLE_MAPS -> googleMaps
    ApiKeyField.VALHALLA_URL -> valhallaUrl
}

/** Where the value in use comes from, shown in Settings. */
enum class KeySource { OVERRIDE, BUILD_CONFIG, NOT_SET }

/** Which source supplies [field]: a Settings override, the BuildConfig default, or nothing. */
fun keySource(field: ApiKeyField, defaults: ApiKeys, overrides: ApiKeys): KeySource = when {
    overrides.get(field).isNotBlank() -> KeySource.OVERRIDE
    defaults.get(field).isNotBlank() -> KeySource.BUILD_CONFIG
    else -> KeySource.NOT_SET
}

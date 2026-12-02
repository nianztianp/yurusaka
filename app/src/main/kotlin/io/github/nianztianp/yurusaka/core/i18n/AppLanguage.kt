package io.github.nianztianp.yurusaka.core.i18n

/**
 * Language policy of the app (design G2 / §7.3): the app is *always* Japanese.
 * Every API client takes its language from here so there is exactly one place to look.
 */
object AppLanguage {
    /** BCP-47 tag of the app UI language. */
    const val TAG = "ja"

    /** `languageCode` for Google APIs (Places, Routes). */
    const val GOOGLE_LANGUAGE_CODE = "ja"

    /** CLDR region for Google APIs; keeps results Japan-centric. */
    const val GOOGLE_REGION_CODE = "JP"

    /** Value for `hl=` on Google web URLs. */
    const val GOOGLE_HL = "ja"
}

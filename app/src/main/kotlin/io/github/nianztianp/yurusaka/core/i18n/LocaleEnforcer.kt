package io.github.nianztianp.yurusaka.core.i18n

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

/**
 * Pins the app's per-app locale to Japanese (design §7.3, G2). `locales_config.xml` only lists `ja`; this sets it
 * through the platform [LocaleManager] (minSdk is 33), which makes the system "App languages" setting show Japanese
 * and makes Maps SDK labels, resources and `Locale.getDefault()` Japanese whatever the device language is.
 *
 * `AppCompatDelegate.setApplicationLocales` is deliberately not used: on API 33+ it forwards to the LocaleManager only
 * while an AppCompatActivity exists, and this app's activity is a plain ComponentActivity, so it silently did nothing.
 */
object LocaleEnforcer {
    fun ensureJapanese(context: Context) {
        val manager = context.getSystemService(LocaleManager::class.java) ?: return
        val current = manager.applicationLocales
        if (current.size() == 1 && current[0]?.language == AppLanguage.TAG) return
        manager.applicationLocales = LocaleList.forLanguageTags(AppLanguage.TAG)
    }
}

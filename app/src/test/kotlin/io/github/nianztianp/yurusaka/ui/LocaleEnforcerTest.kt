package io.github.nianztianp.yurusaka.ui

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.core.i18n.LocaleEnforcer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** G2 / design §7.3: the per-app locale really is set to Japanese on the platform LocaleManager (API 33+). */
@RunWith(RobolectricTestRunner::class)
class LocaleEnforcerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val manager: LocaleManager get() = context.getSystemService(LocaleManager::class.java)

    @Test
    fun setsJapaneseWhenNothingIsSet() {
        manager.applicationLocales = LocaleList.getEmptyLocaleList()
        LocaleEnforcer.ensureJapanese(context)
        assertEquals("ja", manager.applicationLocales.toLanguageTags())
    }

    @Test
    fun replacesAnotherLanguage() {
        manager.applicationLocales = LocaleList.forLanguageTags("en-US")
        LocaleEnforcer.ensureJapanese(context)
        assertEquals("ja", manager.applicationLocales.toLanguageTags())
    }

    @Test
    fun keepsJapaneseAsIs() {
        manager.applicationLocales = LocaleList.forLanguageTags("ja-JP")
        LocaleEnforcer.ensureJapanese(context)
        assertEquals("ja-JP", manager.applicationLocales.toLanguageTags())
    }
}

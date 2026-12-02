package io.github.nianztianp.yurusaka.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Whatever the device language is, the app's strings stay Japanese (design G2): there is only one strings file. */
@RunWith(RobolectricTestRunner::class)
class JapaneseOnlyRuntimeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    @Config(qualifiers = "en-rUS")
    fun englishDeviceStillGetsJapaneseStrings() {
        assertEquals("ゆる坂マップ", context.getString(R.string.app_name))
        assertEquals("設定", context.getString(R.string.menu_settings))
    }

    @Test
    @Config(qualifiers = "zh-rCN")
    fun chineseDeviceStillGetsJapaneseStrings() {
        assertEquals("リクエストログ", context.getString(R.string.menu_request_log))
    }

    @Test
    @Config(qualifiers = "ja")
    fun japaneseDeviceGetsTheSameStrings() {
        assertEquals("設定", context.getString(R.string.menu_settings))
    }
}

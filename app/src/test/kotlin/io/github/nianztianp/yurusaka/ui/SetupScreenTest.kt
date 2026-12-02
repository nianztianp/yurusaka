package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.nianztianp.yurusaka.ui.setup.SetupContent
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 「はじめに」: says what is required and what is optional, shows package + SHA-1 for the key restriction, saves both values. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class SetupScreenTest {
    @get:Rule val rule = createComposeRule()

    private var finished: Pair<String, String>? = null
    private val links = mutableListOf<String>()

    private fun show(googleSet: Boolean = false) {
        rule.setContent {
            YurusakaTheme {
                SetupContent(
                    googleSet = googleSet, valhallaSet = false, saveFailed = false,
                    packageName = "io.github.nianztianp.yurusaka", certSha1 = "E8:EF:DC",
                    onOpenLink = { links += it }, onCopy = {}, onFinish = { g, v -> finished = g to v },
                )
            }
        }
    }

    @Test
    fun requiredAndOptionalAreMarkedAndTheRestrictionValuesAreShown() {
        show()
        rule.onNodeWithText("必須").assertExists()
        rule.onNodeWithText("任意").assertExists()
        rule.onNodeWithText("パッケージ名: io.github.nianztianp.yurusaka").assertExists()
        rule.onNodeWithText("署名の SHA-1: E8:EF:DC").assertExists()
        rule.onNodeWithText("電車・バスのルート検索はこのアプリにはありません", substring = true).performScrollTo().assertExists()
    }

    @Test
    fun withoutAKeyTheButtonSaysMapOnlyAndWithOneItStarts() {
        show()
        rule.onNodeWithText("キーなしで地図だけ見る").performScrollTo().assertExists()
        rule.onNodeWithTag("setup_google").performTextInput("AIzaTest")
        rule.onNodeWithTag("setup_valhalla").performScrollTo().performTextInput("https://v.example/route")
        rule.onNodeWithText("はじめる").performScrollTo().performClick()
        assertEquals("AIzaTest" to "https://v.example/route", finished)
    }

    @Test
    fun termsAreLinked() {
        show(googleSet = true)
        rule.onNodeWithText("利用規約").performScrollTo().performClick()
        rule.onNodeWithText("Google の規約").performScrollTo().performClick()
        assertEquals(2, links.size)
    }
}

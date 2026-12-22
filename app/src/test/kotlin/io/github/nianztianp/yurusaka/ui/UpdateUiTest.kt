package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nianztianp.yurusaka.data.update.ReleaseInfo
import io.github.nianztianp.yurusaka.data.update.UpdateError
import io.github.nianztianp.yurusaka.data.update.UpdateState
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import io.github.nianztianp.yurusaka.ui.update.UpdatePromptContent
import io.github.nianztianp.yurusaka.ui.update.UpdateSectionContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateUiTest {
    @get:Rule val rule = createComposeRule()

    private val release = ReleaseInfo("v0.3.6", "0.3.6", 1, "a.apk", 1000, "・共有先に追加")
    private val events = mutableListOf<String>()

    private fun prompt(state: UpdateState) = rule.setContent {
        YurusakaTheme {
            UpdatePromptContent(
                state = state,
                onInstall = { events += "install" },
                onLater = { events += "later" },
                onClearFailure = { events += "clear" },
            )
        }
    }

    @Test fun `an available update shows the version and notes, 更新する installs`() {
        prompt(UpdateState.Available(release))
        rule.onNodeWithText("新しい版 0.3.6 があります").assertExists()
        rule.onNodeWithText("・共有先に追加").assertExists()
        rule.onNodeWithText("更新する").performClick()
        assertEquals(listOf("install"), events)
    }

    @Test fun `あとで hides the offer`() {
        prompt(UpdateState.Available(release))
        rule.onNodeWithText("あとで").performClick()
        assertEquals(listOf("later"), events)
    }

    @Test fun `a download shows its percentage`() {
        prompt(UpdateState.Downloading(release, 500, 1000))
        rule.onNodeWithText("ダウンロード中 50%").assertExists()
    }

    @Test fun `a failed install can be retried or closed`() {
        prompt(UpdateState.Failed(UpdateError.INSTALL_INCOMPATIBLE, release))
        rule.onNodeWithText("今入っているアプリと署名が違うため入れ替えられません").assertExists()
        rule.onNodeWithText("もう一度").performClick()
        rule.onNodeWithText("OK").performClick()
        assertEquals(listOf("install", "clear"), events)
    }

    @Test fun `nothing is shown for a failed check without a release`() {
        prompt(UpdateState.Failed(UpdateError.NETWORK))
        rule.onNodeWithText("更新できませんでした").assertDoesNotExist()
    }

    @Test fun `the settings section shows the state and the buttons`() {
        rule.setContent {
            YurusakaTheme {
                UpdateSectionContent(
                    state = UpdateState.Available(release),
                    hasToken = false,
                    onSaveToken = { events += "save:$it" },
                    onRemoveToken = { events += "remove" },
                    onCheck = { events += "check" },
                    onInstall = { events += "install" },
                )
            }
        }
        rule.onNodeWithText("未設定（なしで確認します）").assertExists()
        rule.onNodeWithText("更新を確認").performClick()
        rule.onNodeWithText("更新する").performClick()
        assertEquals(listOf("check", "install"), events)
    }

    @Test fun `the previews switch shows its note and reports changes`() {
        var on = false
        rule.setContent {
            YurusakaTheme {
                UpdateSectionContent(
                    state = UpdateState.Idle, hasToken = false, receivePreviews = on,
                    onReceivePreviewsChange = { on = it; events += "previews:$it" },
                    onSaveToken = {}, onRemoveToken = {}, onCheck = {}, onInstall = {},
                )
            }
        }
        rule.onNodeWithText("テスト版を受け取る").assertExists()
        rule.onNodeWithText("開発中の版を受け取ります。不安定なことがあります（開発者向け）").assertExists()
        rule.onNodeWithTag("update_previews").performClick()
        assertEquals(listOf("previews:true"), events)
    }
}

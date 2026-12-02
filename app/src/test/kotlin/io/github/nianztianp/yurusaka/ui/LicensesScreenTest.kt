package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.nianztianp.yurusaka.ui.settings.LicensesScreen
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The third-party licence notices ship with the app (generated at build time). */
@RunWith(RobolectricTestRunner::class)
class LicensesScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun listsTheLibrariesWithTheirLicences() {
        rule.setContent { YurusakaTheme { LicensesScreen(onBack = {}) } }
        rule.onNodeWithText("オープンソースライセンス").assertExists()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Apache", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }
}

package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import io.github.nianztianp.yurusaka.core.tabs.SearchSpec
import io.github.nianztianp.yurusaka.core.tabs.TabState
import io.github.nianztianp.yurusaka.ui.search.NearbyPanel
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class NearbyPanelTest {
    @get:Rule val rule = createComposeRule()

    /** The panel has a たたむ button that folds it into the search box. */
    @Test
    fun theCollapseButtonFoldsThePanel() {
        var collapsed = 0
        rule.setContent {
            YurusakaTheme {
                NearbyPanel(
                    tab = TabState(id = "t"),
                    anchorCandidates = emptyList(),
                    searching = false,
                    myPlaces = emptyList(),
                    onWhatChange = {},
                    onWhereChange = {},
                    onSubmit = {},
                    onRadius = {},
                    onUseSelected = {},
                    onUsePin = {},
                    onUseMyLocation = {},
                    onUseMyPlace = {},
                    onPickCandidate = {},
                    onClose = { collapsed++ },
                )
            }
        }
        rule.onNodeWithContentDescription("たたむ").performClick()
        assertEquals(1, collapsed)
    }

    /** 「この近くで探す」 submits, hides the soft keyboard and drops the text focus. */
    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun theSearchButtonSubmitsAndHidesTheKeyboard() {
        var submitted = 0
        var hidden = 0
        var cleared = 0
        val focus = object : FocusManager {
            override fun clearFocus(force: Boolean) { cleared++ }
            override fun moveFocus(focusDirection: FocusDirection) = false
        }
        val keyboard = object : SoftwareKeyboardController {
            override fun hide() { hidden++ }
            override fun show() {}
        }
        rule.setContent {
            CompositionLocalProvider(LocalFocusManager provides focus, LocalSoftwareKeyboardController provides keyboard) {
                YurusakaTheme {
                    NearbyPanel(
                        tab = TabState(id = "t", search = SearchSpec(query = "まいばすけっと")),
                        anchorCandidates = emptyList(),
                        searching = false,
                        myPlaces = emptyList(),
                        onWhatChange = {},
                        onWhereChange = {},
                        onSubmit = { submitted++ },
                        onRadius = {},
                        onUseSelected = {},
                        onUsePin = {},
                        onUseMyLocation = {},
                        onUseMyPlace = {},
                        onPickCandidate = {},
                        onClose = {},
                    )
                }
            }
        }
        rule.onNodeWithText("この近くで探す").performClick()
        assertEquals(1, submitted)
        assertEquals(1, hidden)
        assertEquals(1, cleared)
        rule.onNodeWithText("2 km").performClick()
        assertEquals(2, hidden)
    }
}

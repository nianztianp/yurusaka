package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nianztianp.yurusaka.ui.map.ResultsBackChip
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ResultsBackChipTest {
    @get:Rule val rule = createComposeRule()

    /** The chip names the search and its result count, and a tap goes back to the result tiles. */
    @Test
    fun chipShowsQueryAndCountAndReturnsToResults() {
        var taps = 0
        rule.setContent { YurusakaTheme { ResultsBackChip(label = "まいばすけっと", count = 12, onClick = { taps++ }) } }
        rule.onNodeWithText("◀ まいばすけっと 12件").assertExists()
        rule.onNodeWithTag("results_back_chip").performClick()
        assertEquals(1, taps)
    }
}

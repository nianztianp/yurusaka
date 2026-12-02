package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.nianztianp.yurusaka.ui.search.PlaceSheet
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class PlaceSheetTest {
    @get:Rule val rule = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(eatery: Boolean = true, favorite: Boolean = false, loading: Boolean = false) {
        rule.setContent {
            YurusakaTheme {
                PlaceSheet(
                    place = UiFixtures.place(eatery),
                    loading = loading,
                    isFavorite = favorite,
                    initialScrollPx = 0,
                    photoUrl = { "" },
                    onClose = { calls += "close" },
                    onToggleFavorite = { calls += "favorite" },
                    onSearchNear = { calls += "near" },
                    onAddToMyPlaces = { calls += "myplace" },
                    onAddToList = { calls += "list" },
                    onGoTo = { calls += "goto" },
                    onGoFrom = { calls += "gofrom" },
                    onScrolled = {},
                )
            }
        }
    }

    @Test
    fun showsDetailsAndAllJapaneseActionButtons() {
        show()
        rule.onNodeWithText("スパイスカレー 高田馬場店").assertExists()
        rule.onNodeWithText("東京都新宿区高田馬場1-1-1").assertExists()
        rule.onNodeWithText("インド料理店  ·  ★ 4.3 (120件)").assertExists()
        rule.onNodeWithText("営業中").assertExists()
        rule.onNodeWithText("03-1234-5678").assertExists()
        listOf(
            "Google マップで開く", "食べログで見る", "英語の Google マップで開く", "ストリートビュー", "この近くで探す",
            "ここへ行く", "ここから", "マイプレイスに追加", "リストに追加",
        ).forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithContentDescription("お気に入りに追加").assertExists()
        rule.onNodeWithContentDescription("閉じる").assertExists()
    }

    @Test
    fun tabelogButtonOnlyForEateries() {
        show(eatery = false)
        rule.onNodeWithText("食べログで見る").assertDoesNotExist()
        rule.onNodeWithText("Google マップで開く").assertExists()
    }

    @Test
    fun buttonsInvokeTheirCallbacks() {
        show(favorite = true)
        rule.onNodeWithText("リストに追加").performScrollTo().performClick()
        rule.onNodeWithText("マイプレイスに追加").performScrollTo().performClick()
        rule.onNodeWithText("この近くで探す").performScrollTo().performClick()
        rule.onNodeWithText("ここへ行く").performScrollTo().performClick()
        rule.onNodeWithText("ここから").performScrollTo().performClick()
        rule.onNodeWithContentDescription("お気に入りから外す").performClick()
        rule.onNodeWithContentDescription("閉じる").performClick()
        assertEquals(listOf("list", "myplace", "near", "goto", "gofrom", "favorite", "close"), calls)
    }
}

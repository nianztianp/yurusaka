package io.github.nianztianp.yurusaka.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.nianztianp.yurusaka.ui.common.LocalInlineDialogs
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.hasSetTextAction
import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.ui.saved.AddToListDialog
import io.github.nianztianp.yurusaka.ui.saved.SavedActions
import io.github.nianztianp.yurusaka.ui.saved.SavedContent
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class SavedScreenTest {
    @get:Rule val rule = createComposeRule()

    private val log = mutableListOf<String>()

    private val fav = FavoritePlace("ChIJ1", "ChIJ1", "スパイスカレー 高田馬場店", LatLng(35.7, 139.7), "東京都新宿区", 1)
    private val placeHistory = SearchHistoryEntry("p:ChIJ1", "スパイスカレー 高田馬場店", "ChIJ1", 3)
    private val queryHistory = SearchHistoryEntry("q:インド料理", "インド料理", null, 2)
    private val ref = PlaceRef("ChIJ2", "カレー屋", LatLng(35.6, 139.7), "渋谷区")
    private val list = PlaceList("l1", "カレー巡り", 0, listOf(ref), 1)

    /** Sets the text through the semantics action: `performTextInput` loops forever on a Robolectric dialog window (no window focus). */
    private fun typeIntoDialog(text: String, replace: Boolean = false) {
        rule.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
    }

    private val actions = SavedActions(
        openFavorite = { log += "open-fav:" + it.name },
        deleteFavorite = { log += "del-fav:" + it.name },
        openHistory = { log += "open-hist:" + it.text },
        deleteHistory = { log += "del-hist:" + it.text },
        clearHistory = { log += "clear-hist" },
        createList = { log += "create:$it" },
        renameList = { l, n -> log += "rename:${l.name}->$n" },
        deleteList = { log += "del-list:" + it.name },
        openListItem = { log += "open-item:" + it.name },
        removeFromList = { l, r -> log += "remove:${l.name}/${r.name}" },
    )

    private fun show(
        favorites: List<FavoritePlace> = listOf(fav),
        history: List<SearchHistoryEntry> = listOf(placeHistory, queryHistory),
        lists: List<PlaceList> = listOf(list),
    ) {
        rule.setContent {
            YurusakaTheme {
                CompositionLocalProvider(LocalInlineDialogs provides true) {
                SavedContent(
                    favorites = favorites, history = history, lists = lists, actions = actions,
                    csvResult = null, onCsvResultShown = {},
                    onBack = { log += "back" }, onShowOnMap = { log += "map" },
                    onExportCsv = { log += "csv:" + (it?.name ?: "all") },
                )
                }
            }
        }
    }

    @Test
    fun favoritesCanBeOpenedAndDeletedWithConfirmation() {
        show()
        rule.onNodeWithText("お気に入り・履歴・リスト").assertExists()
        rule.onNodeWithText("スパイスカレー 高田馬場店").performClick()
        rule.onNodeWithContentDescription("削除").performClick()
        rule.onNodeWithText("「スパイスカレー 高田馬場店」をお気に入りから外しますか?").assertExists()
        rule.onNodeWithText("削除").performClick()
        assertEquals(listOf("open-fav:スパイスカレー 高田馬場店", "map", "del-fav:スパイスカレー 高田馬場店"), log)
    }

    @Test
    fun emptyStatesAreExplainedInJapanese() {
        show(emptyList(), emptyList(), emptyList())
        rule.onNodeWithText("お気に入りはまだありません。場所の詳細の ☆ から追加できます。").assertExists()
        rule.onNodeWithText("履歴").performClick()
        rule.onNodeWithText("検索履歴はありません").assertExists()
        rule.onNodeWithText("リスト").performClick()
        rule.onNodeWithText("リストはまだありません").assertExists()
    }

    @Test
    fun historyOpensDeletesAndClearsAll() {
        show()
        rule.onNodeWithText("履歴").performClick()
        rule.onNodeWithText("インド料理").performClick()
        rule.onNodeWithText("検索").assertExists() // the kind label of the query entry
        rule.onAllNodesWithContentDescription("削除")[1].performClick()
        rule.onNodeWithContentDescription("履歴をすべて消去").performClick()
        rule.onNodeWithText("検索履歴をすべて消去しますか?").assertExists()
        rule.onNodeWithText("履歴をすべて消去").performClick()
        assertEquals(listOf("open-hist:インド料理", "map", "del-hist:インド料理", "clear-hist"), log)
    }

    @Test
    fun listsAreCreatedRenamedDeletedAndOpened() {
        show()
        rule.onNodeWithText("リスト").performClick()
        rule.onNodeWithText("カレー巡り").assertExists()
        rule.onNodeWithText("1 件").assertExists()

        rule.onNodeWithText("新しいリスト").performClick()
        typeIntoDialog("ラーメン")
        rule.onNodeWithText("作成").performClick()

        rule.onNodeWithContentDescription("名前を変更").performClick()
        typeIntoDialog("カレー巡り改", replace = true)
        rule.onNodeWithText("保存").performClick()

        rule.onNodeWithContentDescription("リストを削除").performClick()
        rule.onNodeWithText("リスト「カレー巡り」を削除しますか?").assertExists()
        rule.onNodeWithText("リストを削除").performClick()

        assertEquals(listOf("create:ラーメン", "rename:カレー巡り->カレー巡り改", "del-list:カレー巡り"), log)
    }

    @Test
    fun listDetailOpensPlacesRemovesThemAndExportsCsv() {
        show()
        rule.onNodeWithText("リスト").performClick()
        rule.onNodeWithText("カレー巡り").performClick()
        rule.onNodeWithText("カレー屋").assertExists()
        rule.onNodeWithText("渋谷区").assertExists()
        rule.onNodeWithText("カレー屋").performClick()
        rule.onNodeWithContentDescription("リストから外す").performClick()
        rule.onNodeWithContentDescription("CSV に書き出す").performClick()
        assertEquals(listOf("open-item:カレー屋", "map", "remove:カレー巡り/カレー屋", "csv:カレー巡り"), log)
    }

    @Test
    fun exportAllListsButtonIsOnTheListsTab() {
        show()
        rule.onNodeWithText("リスト").performClick()
        rule.onNodeWithText("すべてのリストを CSV に書き出す").performClick()
        assertEquals(listOf("csv:all"), log)
    }

    @Test
    fun addToListDialogMarksListsThatAlreadyHoldThePlaceAndCreatesNewOnes() {
        val place = UiFixtures.place().copy(id = "ChIJ2")
        val other = PlaceList("l2", "ラーメン", 1, emptyList(), 1)
        rule.setContent {
            YurusakaTheme {
                CompositionLocalProvider(LocalInlineDialogs provides true) {
                AddToListDialog(
                    place = place,
                    lists = listOf(list, other),
                    onPick = { log += "pick:" + it.name },
                    onCreate = { log += "new:$it" },
                    onDismiss = { log += "dismiss" },
                )
                }
            }
        }
        rule.onNodeWithText("リストに追加").assertExists()
        rule.onNodeWithText("追加済み").assertExists() // カレー巡り already has ChIJ2
        rule.onNodeWithText("カレー巡り").performClick() // disabled: no event
        rule.onNodeWithText("ラーメン").performClick()
        typeIntoDialog("新しい旅")
        rule.onNodeWithText("作成").performClick()
        assertEquals(listOf("pick:ラーメン", "new:新しい旅"), log)
    }
}

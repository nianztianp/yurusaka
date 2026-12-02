package io.github.nianztianp.yurusaka.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performImeAction
import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.search.PickerHistoryItem
import io.github.nianztianp.yurusaka.ui.route.EndpointPickerPanel
import io.github.nianztianp.yurusaka.ui.route.EndpointSlot
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class EndpointPickerPanelTest {
    @get:Rule val rule = createComposeRule()

    private val history = listOf(
        PickerHistoryItem("h1", "高田馬場駅"),
        PickerHistoryItem("h2", "新宿駅"),
    )
    private val kafe = PlaceSuggestion("p1", "高田馬場カフェ, 東京都", "高田馬場カフェ", "東京都")
    private val picked = mutableListOf<RouteEndpoint>()
    private val details = mutableListOf<String>()

    private fun show(slot: EndpointSlot = EndpointSlot.TO, myPlaces: List<io.github.nianztianp.yurusaka.core.model.LabeledPlace> = emptyList(),
        favorites: List<FavoritePlace> = emptyList(),
    ) {
        rule.setContent {
            YurusakaTheme {
                EndpointPickerPanel(
                    slot = slot,
                    myPlaces = myPlaces,
                    favorites = favorites,
                    selectedPlace = null,
                    pin = null,
                    history = history,
                    near = LatLng(35.71, 139.70),
                    suggest = { q, _ -> if (q.contains("高田")) listOf(kafe) else emptyList() },
                    resolve = { PlaceRef(it, "解決済み", LatLng(35.7, 139.7)) },
                    onShowDetails = { details += it },
                    onPick = { picked += it },
                    onDismiss = {},
                )
            }
        }
    }

    private fun copyButtons() = rule.onAllNodesWithContentDescription("入力欄にコピー").fetchSemanticsNodes().size

    @Test
    fun withNothingTypedTheHistoryIsTheList() {
        show()
        assertEquals(2, copyButtons())
    }

    @Test
    fun typingMergesMatchingHistoryAndSuggestions() {
        show()
        rule.onNodeWithTag("picker_query").performTextInput("高田")
        rule.waitUntil(5_000) { copyButtons() == 3 } // 高田馬場駅 (history), 高田馬場カフェ (suggestion), 新宿駅 (other history)
    }

    @Test
    fun theTrailingArrowCopiesTheTextIntoTheField() {
        show()
        rule.onAllNodesWithContentDescription("入力欄にコピー")[0].performClick()
        rule.onNodeWithTag("picker_query").assertTextEquals("高田馬場駅")
    }

    @Test
    fun tappingASuggestionPicksItsPlace() {
        show()
        rule.onNodeWithTag("picker_query").performTextInput("高田")
        rule.waitUntil(5_000) { copyButtons() == 3 }
        rule.onNodeWithText("高田馬場カフェ").performClick()
        rule.waitUntil(5_000) { picked.isNotEmpty() }
        assertEquals(RouteEndpoint.AtPlace(PlaceRef("p1", "解決済み", LatLng(35.7, 139.7))), picked.single())
    }

    @Test
    fun currentLocationIsTheFirstRowAndPicksMyLocation() {
        show()
        rule.onNodeWithTag("picker_my_location").assertExists().performClick()
        assertEquals(listOf<RouteEndpoint>(RouteEndpoint.MyLocation), picked)
    }

    @Test
    fun askingForTheCurrentPositionKeepsTheRowAndTheKeyboardKeyPicksIt() {
        show()
        rule.onNodeWithTag("picker_query").performTextInput("現在位置")
        rule.onNodeWithTag("picker_my_location").assertExists()
        rule.onNodeWithTag("picker_query").performImeAction()
        assertEquals(listOf<RouteEndpoint>(RouteEndpoint.MyLocation), picked)
    }

    @Test
    fun otherTextHidesTheCurrentLocationRow() {
        show()
        rule.onNodeWithTag("picker_query").performTextInput("高田")
        rule.waitUntil(5_000) { copyButtons() == 3 }
        rule.onNodeWithTag("picker_my_location").assertDoesNotExist()
    }

    @Test
    fun theInfoButtonOfASuggestionOpensItsDetails() {
        show()
        rule.onNodeWithTag("picker_query").performTextInput("高田")
        rule.waitUntil(5_000) { copyButtons() == 3 }
        rule.onAllNodesWithContentDescription("詳細を見る").assertCountEquals(1) // history rows here have no place id
        rule.onNodeWithContentDescription("詳細を見る").performClick()
        assertEquals(listOf("p1"), details)
    }

    private val home = io.github.nianztianp.yurusaka.core.model.LabeledPlace("m1", "自宅", "home", null, "自宅マンション", LatLng(35.4, 139.6), "横浜市", 0, true, 0L)
    private val work = io.github.nianztianp.yurusaka.core.model.LabeledPlace("m2", "職場", "work", null, "本社ビル", LatLng(35.6, 139.7), "東京都千代田区", 1, true, 0L)

    @Test
    fun myPlacesAreACollapsedRowByDefault() {
        show(myPlaces = listOf(home, work))
        rule.onNodeWithTag("picker_my_places").assertExists()
        rule.onNodeWithText("2件").assertExists()
        rule.onNodeWithText("自宅").assertDoesNotExist()
    }

    @Test
    fun tappingTheRowExpandsThePlacesAndPickingOneWorks() {
        show(myPlaces = listOf(home, work))
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithText("自宅").assertExists()
        rule.onNodeWithText("職場").assertExists()
        rule.onNodeWithText("横浜市").assertExists()
        rule.onNodeWithText("自宅").performClick()
        assertEquals(1, picked.size)
        assertEquals("自宅マンション", (picked.single() as RouteEndpoint.AtPlace).ref.name)
        rule.onNodeWithTag("picker_my_places").performClick()
    }

    @Test
    fun tappingTheRowAgainCollapsesIt() {
        show(myPlaces = listOf(home))
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithText("自宅").assertDoesNotExist()
    }

    @Test
    fun noMyPlacesNoRow() {
        show()
        rule.onNodeWithTag("picker_my_places").assertDoesNotExist()
    }

    @Test
    fun typingShowsMatchingMyPlacesAndHidesTheRow() {
        show(myPlaces = listOf(home, work))
        rule.onNodeWithTag("picker_query").performTextInput("自宅")
        rule.onNodeWithTag("picker_my_places").assertDoesNotExist()
        rule.onNodeWithText("横浜市").assertExists() // the matching place shows (its address)
        rule.onNodeWithText("職場").assertDoesNotExist()
    }

    @Test
    fun viaModeHasNoCurrentLocationAndKeepsTheMyPlacesRow() {
        show(EndpointSlot.VIA, listOf(home))
        rule.onNodeWithText("経由地を選ぶ").assertExists()
        rule.onNodeWithTag("picker_my_location").assertDoesNotExist()
        rule.onNodeWithTag("picker_my_places").assertExists()
    }

    // near = (35.71, 139.70): "近" is closest, "遠" farthest.
    private fun fav(id: String, name: String, lat: Double, placeId: String? = id) =
        FavoritePlace(id, placeId, name, LatLng(lat, 139.70), "住所$name", 0L)

    private val faraway = fav("f1", "遠い店", 35.0)
    private val close = fav("f2", "近い店", 35.711)

    @Test
    fun rowIsCalledSavedPlacesAndCountsBothKinds() {
        show(myPlaces = listOf(home), favorites = listOf(faraway, close))
        rule.onNodeWithText("保存した場所").assertExists()
        rule.onNodeWithText("3件").assertExists()
    }

    @Test
    fun onlyFavoritesStillShowTheRow() {
        show(favorites = listOf(close))
        rule.onNodeWithTag("picker_my_places").assertExists()
        rule.onNodeWithText("近い店").assertDoesNotExist()
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithText("マイプレイス").assertDoesNotExist() // empty section: no subheader
        rule.onNodeWithText("お気に入り").assertExists()
    }

    @Test
    fun expandedShowsBothSectionsWithDistanceSortedFavorites() {
        show(myPlaces = listOf(home), favorites = listOf(faraway, close))
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithText("マイプレイス").assertExists()
        rule.onNodeWithText("お気に入り").assertExists()
        rule.onNodeWithText("110 m · 住所近い店").assertExists()
        val y = { t: String -> rule.onNodeWithText(t).fetchSemanticsNode().boundsInRoot.top }
        assert(y("近い店") < y("遠い店"))
    }

    @Test
    fun pickingAFavoriteKeepsItsPlaceId() {
        show(favorites = listOf(close))
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithText("近い店").performClick()
        assertEquals(PlaceRef("f2", "近い店", LatLng(35.711, 139.70), "住所近い店"), (picked.single() as RouteEndpoint.AtPlace).ref)
    }

    @Test
    fun moreThanEightFavoritesShowEightAndAMoreRow() {
        show(favorites = (1..10).map { fav("n$it", "店$it", 35.0 + it / 100.0) })
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("picker_favorites_more")) // the list is capped
        rule.onNodeWithText("もっと見る（あと2件）").assertExists()
        rule.onNodeWithTag("picker_favorites_more").performClick()
        rule.onNodeWithTag("picker_favorites_more").assertDoesNotExist()
    }

    @Test
    fun typingShowsMatchingFavoritesAsPlainRows() {
        show(favorites = listOf(faraway, close))
        rule.onNodeWithTag("picker_query").performTextInput("近い")
        rule.onNodeWithText("近い店").assertExists()
        rule.onNodeWithText("遠い店").assertDoesNotExist()
        rule.onNodeWithTag("picker_my_places").assertDoesNotExist()
        rule.onNodeWithText("近い店").performClick()
        assertEquals("f2", (picked.single() as RouteEndpoint.AtPlace).ref.placeId)
    }

    @Test
    fun viaModeListsFavoritesToo() {
        show(EndpointSlot.VIA, favorites = listOf(close))
        rule.onNodeWithTag("picker_my_places").performClick()
        rule.onNodeWithText("近い店").assertExists()
    }
}

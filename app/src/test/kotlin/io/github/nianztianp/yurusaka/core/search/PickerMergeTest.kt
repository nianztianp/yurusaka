package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import org.junit.Assert.assertEquals
import org.junit.Test

class PickerMergeTest {
    private fun h(key: String, text: String, placeId: String? = null) = PickerHistoryItem(key, text, placeId)
    private fun s(placeId: String, main: String) = PlaceSuggestion(placeId, "$main, 東京都", main, "東京都")

    private fun labels(rows: List<PickerRow>): List<String> = rows.map {
        when (it) {
            is PickerRow.History -> "H:" + it.item.text
            is PickerRow.Suggestion -> "S:" + it.suggestion.mainText
        }
    }

    @Test
    fun blankQueryShowsTheHistoryInOrder() {
        val rows = PickerMerge.merge("", emptyList(), listOf(h("1", "新宿駅"), h("2", "高田馬場駅")))
        assertEquals(listOf("H:新宿駅", "H:高田馬場駅"), labels(rows))
    }

    @Test
    fun typedTextPutsMatchingHistoryFirstThenNewSuggestionsThenOtherHistory() {
        val history = listOf(h("1", "新宿駅"), h("2", "高田馬場の店"), h("3", "高田馬場駅"))
        val suggestions = listOf(s("p1", "高田馬場カフェ"), s("p2", "高田馬場駅前薬局"))
        val rows = PickerMerge.merge("高田馬場", suggestions, history)
        assertEquals(
            listOf("H:高田馬場の店", "H:高田馬場駅", "S:高田馬場カフェ", "S:高田馬場駅前薬局", "H:新宿駅"),
            labels(rows),
        )
    }

    @Test
    fun aSuggestionAlsoInHistoryIsShownOnceHigherUp() {
        val history = listOf(h("1", "新宿駅", placeId = "p-shinjuku"), h("2", "高田馬場駅"))
        val suggestions = listOf(s("p-takadanobaba", "高田馬場駅"), s("p-shinjuku", "新宿駅 西口"), s("p9", "新宿御苑"))
        val rows = PickerMerge.merge("新宿", suggestions, history)
        // 新宿駅 has the same place id as 新宿駅 西口: one history row up top. Same text alone (高田馬場駅) hides nothing.
        assertEquals(listOf("H:新宿駅", "S:高田馬場駅", "S:新宿御苑", "H:高田馬場駅"), labels(rows))
    }

    @Test
    fun duplicateSuggestionsAreDroppedAndHistoryKeysAreUnique() {
        val rows = PickerMerge.merge("カ", listOf(s("p1", "カフェA"), s("p1", "カフェA")), listOf(h("1", "カフェB"), h("1", "カフェB")))
        assertEquals(listOf("H:カフェB", "S:カフェA"), labels(rows))
    }

    @Test
    fun sameNameDifferentPlaceIdSuggestionsAreAllShown() {
        val history = listOf(h("1", "やまもと歯科"), h("2", "やまもと歯科", placeId = "a"))
        val rows = PickerMerge.merge("やまもと歯科", listOf(s("a", "やまもと歯科"), s("b", "やまもと歯科"), s("c", "やまもと歯科")), history)
        assertEquals(listOf("H:やまもと歯科", "H:やまもと歯科", "S:やまもと歯科", "S:やまもと歯科"), labels(rows))
        assertEquals(listOf("b", "c"), rows.filterIsInstance<PickerRow.Suggestion>().map { it.suggestion.placeId })
    }

    @Test
    fun theSamePlaceIdIsDedupedEvenWithADifferentText() {
        val rows = PickerMerge.merge("x", listOf(s("a", "別名")), listOf(h("1", "旧名", placeId = "a")))
        assertEquals(listOf("H:旧名"), labels(rows))
    }

    @Test
    fun matchingHistoryIsCappedAtThreeAndTheRestFollowsTheSuggestions() {
        val history = (1..5).map { h("$it", "やまもと歯科$it") }
        val rows = PickerMerge.merge("やまもと", listOf(s("p1", "やまもと歯科X")), history)
        assertEquals(
            listOf("H:やまもと歯科1", "H:やまもと歯科2", "H:やまもと歯科3", "S:やまもと歯科X", "H:やまもと歯科4", "H:やまもと歯科5"),
            labels(rows),
        )
    }

    @Test
    fun aPlaceHistoryRowGetsDistanceAndAddress() {
        val ref = io.github.nianztianp.yurusaka.core.model.PlaceRef("a", "歯科", io.github.nianztianp.yurusaka.core.model.LatLng(35.0, 139.0), "横浜市")
        val near = io.github.nianztianp.yurusaka.core.model.LatLng(35.0, 139.0)
        assertEquals("0 m · 横浜市", SuggestionDisplay.historySubtitle(PickerHistoryItem("1", "歯科", ref = ref), near))
        assertEquals("横浜市", SuggestionDisplay.historySubtitle(PickerHistoryItem("1", "歯科", ref = ref), null))
        assertEquals(null, SuggestionDisplay.historySubtitle(h("2", "歯科"), near))
    }
}

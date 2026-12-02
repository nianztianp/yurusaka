package io.github.nianztianp.yurusaka.core.tabs

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabTitleTest {
    private val ref = PlaceRef("p", "渋谷駅", LatLng(0.0, 0.0))
    private val blank = TabState.blank("t", 0)

    @Test fun emptyTabHasNoTitle() = assertNull(TabTitle.of(blank))

    @Test fun searchQueryIsTheTitle() =
        assertEquals("ラーメン", TabTitle.of(blank.copy(search = SearchSpec(query = " ラーメン "))))

    @Test fun nearbyShowsWhat_At_Where() {
        val t = blank.copy(search = SearchSpec(SearchMode.NEARBY, "カフェ", "渋谷駅"))
        assertEquals("カフェ @ 渋谷駅", TabTitle.of(t))
    }

    @Test fun selectedPlaceBeatsSearch() =
        assertEquals("渋谷駅", TabTitle.of(blank.copy(selectedPlace = ref, search = SearchSpec(query = "x"))))

    @Test fun routeBeatsEverything() {
        val t = blank.copy(selectedPlace = ref, route = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(ref)))
        assertEquals("→ 渋谷駅", TabTitle.of(t))
        assertEquals("渋谷駅 →", TabTitle.of(blank.copy(route = RouteRequest(RouteEndpoint.AtPlace(ref), null))))
    }

    @Test fun longTitlesAreEllipsized() {
        val title = TabTitle.of(blank.copy(search = SearchSpec(query = "あ".repeat(30))))!!
        assertEquals(TabTitle.MAX_CHARS, title.length)
        assertEquals('…', title.last())
    }

    @Test fun customTitleWinsOverRouteTitle() {
        val t = blank.copy(
            route = RouteRequest(RouteEndpoint.MyLocation, RouteEndpoint.AtPlace(ref)),
            customTitle = " 帰り道 ",
        )
        assertEquals("帰り道", TabTitle.of(t))
    }

    @Test fun blankCustomTitleFallsBackToAutomatic() {
        assertEquals("渋谷駅", TabTitle.of(blank.copy(selectedPlace = ref, customTitle = "   ")))
        assertNull(TabTitle.of(blank.copy(customTitle = "")))
    }

    @Test fun longCustomTitleIsEllipsized() {
        val title = TabTitle.of(blank.copy(customTitle = "あ".repeat(TabTitle.MAX_CUSTOM_CHARS)))!!
        assertEquals(TabTitle.MAX_CHARS, title.length)
        assertEquals('…', title.last())
    }

    @Test fun customNameIsTrimmedCappedAndBlankBecomesNull() {
        assertEquals("ランチ", TabTitle.customName("  ランチ  "))
        assertNull(TabTitle.customName("  　 "))
        assertEquals(TabTitle.MAX_CUSTOM_CHARS, TabTitle.customName("い".repeat(40))!!.length)
        assertEquals("ab", TabTitle.customName("ab" + " ".repeat(40)))
    }
}

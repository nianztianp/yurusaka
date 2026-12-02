package io.github.nianztianp.yurusaka.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsNotEnabled
import io.github.nianztianp.yurusaka.data.netlog.RequestLogDisplay
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRecord
import io.github.nianztianp.yurusaka.ui.settings.RequestLogContent
import io.github.nianztianp.yurusaka.ui.settings.RequestLogUiState
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class RequestLogScreenTest {
    @get:Rule val rule = createComposeRule()

    private val places = RequestLogRecord(
        timestampMs = 1_760_000_000_000, method = "POST", host = "places.googleapis.com", endpoint = "/v1/places:searchText",
        params = "languageCode=ja&key=***", body = """{"textQuery":"インド料理"}""", fieldMask = "places.id,places.displayName",
        statusCode = 200, responseBytes = 2048, durationMs = 180, error = null,
    )
    private val navitime = RequestLogRecord(
        timestampMs = 1_760_000_100_000, method = "GET", host = "navitime-route-totalnavi.p.rapidapi.com", endpoint = "/route_transit",
        params = "start=35.65,139.70&goal=35.71,139.70", body = null, fieldMask = null,
        statusCode = 429, responseBytes = -1, durationMs = 95, error = null,
    )
    private val failed = places.copy(timestampMs = 1_760_000_200_000, statusCode = 0, responseBytes = -1, error = "UnknownHostException: places.googleapis.com")

    private var cleared = 0
    private var backs = 0

    /** Mimics the ViewModel: the host filter lives outside the stateless content. */
    private fun show(all: List<RequestLogRecord>) {
        rule.setContent {
            YurusakaTheme {
                var host by remember { mutableStateOf<String?>(null) }
                val shown = RequestLogDisplay.filter(all, host)
                RequestLogContent(
                    state = RequestLogUiState(shown, RequestLogDisplay.hosts(all), host, all.size),
                    onHostFilter = { host = it },
                    onClear = { cleared++ },
                    onBack = { backs++ },
                )
            }
        }
    }

    @Test
    fun listShowsMethodHostEndpointMaskedParamsStatusSizeAndError() {
        show(listOf(failed, navitime, places))
        rule.onNodeWithText("リクエストログ").assertExists()
        rule.onAllNodesWithText("places.googleapis.com").assertCountEquals(3) // filter chip + two rows
        rule.onAllNodesWithText("/v1/places:searchText").assertCountEquals(2)
        rule.onAllNodesWithText("languageCode=ja&key=***").assertCountEquals(2)
        rule.onAllNodesWithText("429").assertCountEquals(1)
        rule.onAllNodesWithText("200").assertCountEquals(1)
        rule.onAllNodesWithText("失敗").assertCountEquals(1)
        rule.onNodeWithText("UnknownHostException: places.googleapis.com").assertExists()
        rule.onAllNodesWithText("サイズ不明", substring = true).assertCountEquals(2)
        rule.onAllNodesWithText("2.0 KB", substring = true).assertCountEquals(1)
        rule.onAllNodesWithText("180 ms", substring = true).assertCountEquals(2)
        rule.onNodeWithText("最新 500 件", substring = true).assertExists()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals(n: Int) {
        assertEquals(n, fetchSemanticsNodes().size)
    }

    @Test
    fun hostFilterNarrowsTheList() {
        show(listOf(navitime, places))
        rule.onNodeWithText("すべてのホスト").assertExists()
        rule.onAllNodesWithText("navitime-route-totalnavi.p.rapidapi.com")[0].performClick() // the filter chip comes before the rows
        rule.onNodeWithText("/v1/places:searchText").assertDoesNotExist()
        rule.onNodeWithText("/route_transit").assertExists()
        rule.onNodeWithText("すべてのホスト").performClick()
        rule.onNodeWithText("/v1/places:searchText").assertExists()
    }

    @Test
    fun tappingARowOpensTheDetailAndBackClosesItBeforeLeaving() {
        show(listOf(places))
        rule.onNodeWithText("/v1/places:searchText").performClick()
        rule.onNodeWithText("リクエストの詳細").assertExists()
        rule.onNodeWithText("2025-10-09 17:53:20").assertExists()
        rule.onNodeWithText("""{"textQuery":"インド料理"}""").assertExists()
        rule.onNodeWithText("places.id,places.displayName").assertExists()
        rule.onNodeWithText("2.0 KB").assertExists()
        rule.onNodeWithContentDescription("戻る").performClick() // back arrow: detail -> list
        rule.onNodeWithText("リクエストログ").assertExists()
        assertEquals(0, backs)
        rule.onNodeWithContentDescription("戻る").performClick() // list -> leave screen
        assertEquals(1, backs)
    }

    @Test
    fun clearAsksForConfirmation() {
        show(listOf(places))
        rule.onNodeWithContentDescription("ログを消去").performClick()
        rule.onNodeWithText("リクエストログをすべて消去しますか?").assertExists()
        assertEquals(0, cleared)
        rule.onAllNodesWithText("ログを消去").onFirst().performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun emptyLogShowsMessageAndDisablesClear() {
        show(emptyList())
        rule.onNodeWithText("まだ記録がありません").assertExists()
        rule.onNodeWithContentDescription("ログを消去").assertIsNotEnabled()
    }
}

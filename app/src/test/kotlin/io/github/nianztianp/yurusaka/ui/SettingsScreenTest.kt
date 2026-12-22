package io.github.nianztianp.yurusaka.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.nianztianp.yurusaka.data.local.ApiKeyField
import io.github.nianztianp.yurusaka.data.local.KeySource
import io.github.nianztianp.yurusaka.ui.settings.SettingsActions
import io.github.nianztianp.yurusaka.ui.settings.SettingsContent
import io.github.nianztianp.yurusaka.ui.settings.SettingsUiState
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp-xhdpi")
class SettingsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val saved = mutableListOf<Pair<ApiKeyField, String>>()
    private val removed = mutableListOf<ApiKeyField>()
    private val events = mutableListOf<String>()
    private var transit: Int? = null
    private val links = mutableListOf<String>()

    private val state = SettingsUiState(
        keySources = mapOf(
            ApiKeyField.GOOGLE_MAPS to KeySource.BUILD_CONFIG,
            ApiKeyField.VALHALLA_URL to KeySource.OVERRIDE,
        ),
        transitSuggestMin = 20,
        versionName = "0.1.0 (1)",
        hasCrashLog = true,
    )

    private val actions = SettingsActions(
        saveKey = { f, v -> saved += f to v },
        removeKey = { removed += it },
        setTransitSuggest = { transit = it },
        loadCrashLog = { "==== CRASH 2026-10-20\njava.lang.IllegalStateException: boom" },
        clearCrashLog = { events += "clear-crash" },
    )

    private fun show(s: SettingsUiState = state) {
        rule.setContent {
            YurusakaTheme {
                SettingsContent(
                    state = s,
                    actions = actions,
                    onBack = { events += "back" },
                    onOpenDataSync = { events += "sync" },
                    onOpenRequestLog = { events += "log" },
                    onShareCrashLog = { events += "share:" + it.lines().first() },
                    onOpenSetupGuide = { events += "setup" },
                    onOpenLink = { links += it },
                )
            }
        }
    }

    @Test
    fun showsKeySourcesVersionAndLinks() {
        show()
        rule.onNodeWithText("設定").assertExists()
        rule.onNodeWithText("API キー").assertExists()
        rule.onNodeWithText("Google API キー (Places / Routes)").assertExists()
        rule.onNodeWithText("使用中: ビルド設定 (local.properties)").assertExists()
        rule.onNodeWithText("OpenStreetMap 経路サーバー（任意）").assertExists()
        rule.onNodeWithText("使用中: 上書き中").assertExists()
        rule.onNodeWithText("バージョン 0.1.0 (1)").performScrollTo().assertExists()
        rule.onNodeWithText("バックアップ（書き出し・読み込み）").performScrollTo().assertExists()
        rule.onNodeWithText("リクエストログ").performScrollTo().assertExists()
        // Nothing of NAVITIME, quotas or sync is left.
        rule.onNodeWithText("乗換少ない").assertDoesNotExist()
        rule.onNodeWithText("検索履歴も同期する").assertDoesNotExist()
    }

    @Test
    fun termsPrivacyAndCreditsAreLinked() {
        show()
        rule.onNodeWithText("利用規約").performScrollTo().performClick()
        rule.onNodeWithText("プライバシーポリシー").performScrollTo().performClick()
        rule.onNodeWithText("Google マップ / Google Earth 追加利用規約").performScrollTo().performClick()
        rule.onNodeWithText("国土地理院", substring = true).performScrollTo().assertExists()
        rule.onNodeWithText("© OpenStreetMap contributors", substring = true).assertExists()
        assertEquals(3, links.size)
        org.junit.Assert.assertTrue(links[0].endsWith("TERMS.md"))
        org.junit.Assert.assertTrue(links[1].endsWith("PRIVACY.md"))
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals2(n: Int) {
        assertEquals(n, fetchSemanticsNodes().size)
    }

    @Test
    fun linksAndBackNavigate() {
        show()
        rule.onNodeWithText("キーの取り方（はじめに を開く）").performScrollTo().performClick()
        rule.onNodeWithText("バックアップ（書き出し・読み込み）").performScrollTo().performClick()
        rule.onNodeWithText("リクエストログ").performScrollTo().performClick()
        assertEquals(listOf("setup", "sync", "log"), events)
    }

    @Test
    fun transitSuggestionMinutesStepByFive() {
        show()
        rule.onNodeWithTag("transit_suggest_plus").performScrollTo().performClick()
        assertEquals(25, transit)
        rule.onNodeWithTag("transit_suggest_minus").performScrollTo().performClick()
        assertEquals(15, transit)
    }

    @Test
    fun keyOverrideIsSavedMaskedAndRemovable() {
        show()
        // Save is disabled until something is typed.
        rule.onAllNodesWithText("保存")[0].assertIsNotEnabled()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("AIzaSecretTypedValue123")
        // The input is a password field: the typed key must not be readable on screen.
        rule.onAllNodes(hasSetTextAction())[0]
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            .assert(SemanticsMatcher("shown text hides the key") { node ->
                val shown = node.config[SemanticsProperties.EditableText].text
                shown.isNotEmpty() && !shown.contains("AIza")
            })
        rule.onAllNodesWithText("保存")[0].assertIsEnabled().performClick()
        assertEquals(listOf(ApiKeyField.GOOGLE_MAPS to "AIzaSecretTypedValue123"), saved)
        // 上書きを削除 is only enabled for the value that is overridden (the Valhalla URL).
        rule.onAllNodesWithText("上書きを削除")[0].assertIsNotEnabled()
        rule.onAllNodesWithText("上書きを削除")[1].assertIsEnabled().performClick()
        assertEquals(listOf(ApiKeyField.VALHALLA_URL), removed)
    }

    @Test
    fun crashLogCanBeViewedSharedAndCleared() {
        show()
        rule.onNodeWithText("表示").performScrollTo().performClick()
        assertEquals(2, rule.onAllNodesWithText("クラッシュログ").fetchSemanticsNodes().size) // section title + dialog title
        rule.onNodeWithText("java.lang.IllegalStateException: boom", substring = true).assertExists()
        rule.onAllNodesWithText("共有")[1].performClick() // the dialog's own share button
        rule.onNodeWithText("OK").performClick()
        rule.onNodeWithText("消去").performScrollTo().performClick()
        assertEquals(listOf("share:==== CRASH 2026-10-20", "clear-crash"), events)
    }

    @Test
    fun noCrashLogShowsAnEmptyMessageWithoutButtons() {
        show(state.copy(hasCrashLog = false))
        rule.onNodeWithText("クラッシュの記録はありません").performScrollTo().assertExists()
        rule.onNodeWithText("共有").assertDoesNotExist()
    }

    @Test
    fun hillDetourSettingsShowMinutesAndStepWithinTheirRange() {
        val changes = mutableListOf<String>()
        val a = SettingsActions(
            saveKey = { _, _ -> }, removeKey = {},
            loadCrashLog = { "" }, clearCrashLog = {},
            setDetourLimit = { changes += "limit$it" }, setLongClimb = { changes += "long$it" },
        )
        rule.setContent {
            YurusakaTheme {
                SettingsContent(
                    state = state.copy(detourLimitMin = 10, longClimbMin = 1), actions = a, onBack = {}, onOpenDataSync = {},
                    onOpenRequestLog = {}, onShareCrashLog = {},
                )
            }
        }
        rule.onNodeWithText("迂回してよい時間").performScrollTo().assertExists()
        rule.onNodeWithText("長い坂とみなす時間").performScrollTo().assertExists()
        rule.onNodeWithText("長い坂なら、登る時間の2倍まで迂回をすすめます").performScrollTo().assertExists()
        rule.onNodeWithTag("detour_limit_value").performScrollTo().assertTextEquals("10分")
        rule.onNodeWithTag("long_climb_value").performScrollTo().assertTextEquals("1分")
        rule.onNodeWithTag("detour_limit_plus").performScrollTo().performClick()
        rule.onNodeWithTag("detour_limit_minus").performScrollTo().performClick()
        rule.onNodeWithTag("long_climb_plus").performScrollTo().performClick()
        rule.onNodeWithTag("long_climb_minus").performScrollTo().assertIsNotEnabled() // 1 is the lowest
        assertEquals(listOf("limit11", "limit9", "long2"), changes)
    }

    @Test
    fun briskSectionShowsStepsAndChangesTheSettings() {
        val changes = mutableListOf<String>()
        val a = SettingsActions(
            saveKey = { _, _ -> }, removeKey = {},
            loadCrashLog = { "" }, clearCrashLog = {},
            setBriskMode = { changes += it.name }, setBriskFastMin = { changes += "fast$it" }, setBriskSlowMin = { changes += "slow$it" },
            setBriskGoal = { changes += "goal$it" }, setBriskVibrate = { changes += "vib$it" }, setBriskVoice = { changes += "voice$it" },
        )
        rule.setContent {
            YurusakaTheme {
                SettingsContent(
                    state = state.copy(brisk = io.github.nianztianp.yurusaka.core.route.walk.BriskSettings(fastMin = 5, slowMin = 3, goalPercent = 50)),
                    actions = a, onBack = {}, onOpenDataSync = {}, onOpenRequestLog = {}, onShareCrashLog = {},
                )
            }
        }
        rule.onNodeWithText("快走").performScrollTo().assertExists()
        rule.onNodeWithTag("brisk_fast_value").performScrollTo().assertTextEquals("5分")
        rule.onNodeWithTag("brisk_slow_value").performScrollTo().assertTextEquals("3分")
        rule.onNodeWithTag("brisk_goal_value").performScrollTo().assertTextEquals("50%")
        rule.onNodeWithTag("brisk_fast_plus").performScrollTo().assertIsNotEnabled() // 5 is the highest
        rule.onNodeWithTag("brisk_goal_plus").performScrollTo().assertIsNotEnabled() // 50 % is the highest
        rule.onNodeWithTag("brisk_fast_minus").performScrollTo().performClick()
        rule.onNodeWithTag("brisk_slow_plus").performScrollTo().performClick()
        rule.onNodeWithTag("brisk_goal_minus").performScrollTo().performClick() // steps of 5
        rule.onNodeWithTag("brisk_mode_TIME_ATTACK").performScrollTo().performClick()
        rule.onNodeWithTag("brisk_vibrate").performScrollTo().performClick()
        rule.onNodeWithTag("brisk_voice").performScrollTo().assertIsOff().performClick()
        assertEquals(listOf("fast4", "slow4", "goal45", "TIME_ATTACK", "vibfalse", "voicetrue"), changes)
    }

    @Test
    fun profileSectionIsOptionalShowsTargetsAndCanBeDeleted() {
        val changes = mutableListOf<String>()
        val a = SettingsActions(
            saveKey = { _, _ -> }, removeKey = {}, loadCrashLog = { "" }, clearCrashLog = {},
            setProfileAge = { changes += "age$it" }, setProfileSex = { changes += "sex$it" }, setProfileHeight = { changes += "h$it" },
            clearProfile = { changes += "clear" },
        )
        var profile by mutableStateOf(io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile())
        rule.setContent {
            YurusakaTheme {
                SettingsContent(
                    state = state.copy(profile = profile), actions = a, onBack = {}, onOpenDataSync = {}, onOpenRequestLog = {}, onShareCrashLog = {},
                )
            }
        }
        // Nothing entered: 未設定, no targets, no delete button.
        rule.onNodeWithTag("profile_age_value").performScrollTo().assertTextEquals("未設定")
        rule.onNodeWithTag("profile_height_value").performScrollTo().assertTextEquals("未設定")
        rule.onNodeWithTag("profile_fast").assertDoesNotExist()
        rule.onNodeWithTag("profile_delete").assertDoesNotExist()
        rule.onNodeWithText("目安の速さを決めるだけに使います。端末の外には出ません").performScrollTo().assertExists()
        rule.onNodeWithTag("profile_age_plus").performScrollTo().performClick() // first tap sets 45
        rule.onNodeWithTag("profile_sex_female").performScrollTo().performClick()
        rule.onNodeWithTag("profile_sex_skip").performScrollTo().performClick()
        rule.onNodeWithTag("profile_height_minus").performScrollTo().performClick()
        assertEquals(listOf("age45", "sexFEMALE", "sexnull", "h165"), changes)
        // With an age: pace targets (45, skipped sex: 1.25 x 1.41 m/s = 6.3 km/h; 0.7 x 1.41 = 3.6 km/h) and 削除.
        profile = io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile(age = 45, heightCm = 170)
        rule.onNodeWithTag("profile_age_value").performScrollTo().assertTextEquals("45歳")
        rule.onNodeWithTag("profile_fast").performScrollTo().assertTextEquals("速く歩く目安: 約 6.3 km/h")
        rule.onNodeWithTag("profile_slow").performScrollTo().assertTextEquals("ゆっくり歩く目安: 約 3.6 km/h")
        rule.onNodeWithTag("profile_delete").performScrollTo().performClick()
        assertEquals("clear", changes.last())
    }
}

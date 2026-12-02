package io.github.nianztianp.yurusaka.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.nianztianp.yurusaka.ui.common.KeyboardAwareBackHandler
import io.github.nianztianp.yurusaka.ui.common.KeyboardBackGuard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Back with the soft keyboard up only hides the keyboard; the next Back runs the screen's own handler. */
@RunWith(RobolectricTestRunner::class)
class KeyboardBackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var backs = 0
    private val keyboard = object : SoftwareKeyboardController {
        var hides = 0
        override fun show() = Unit
        override fun hide() {
            hides++
        }
    }

    private fun pressBack() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun backWithTheKeyboardUpOnlyHidesIt() {
        rule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                KeyboardAwareBackHandler(enabled = true, imeVisible = true) { backs++ }
            }
        }
        pressBack()
        assertEquals(0, backs)
        assertEquals(1, keyboard.hides)
    }

    @Test
    fun backWithoutTheKeyboardRunsTheScreensHandler() {
        rule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                KeyboardAwareBackHandler(enabled = true, imeVisible = false) { backs++ }
            }
        }
        pressBack()
        assertEquals(1, backs)
        assertEquals(0, keyboard.hides)
    }

    /** The root guard is registered after a screen's own handler, so it wins while the keyboard is up. */
    @Test
    fun theRootGuardTakesBackFromAScreenThatHasItsOwnHandler() {
        rule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                KeyboardAwareBackHandler(enabled = true, imeVisible = true) { backs++ }
                KeyboardBackGuard(imeVisible = true)
            }
        }
        pressBack()
        assertEquals(0, backs)
        assertEquals(1, keyboard.hides)
    }
}

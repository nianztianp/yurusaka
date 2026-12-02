package io.github.nianztianp.yurusaka.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/**
 * What Back does: while the soft keyboard is up it only hides the keyboard (and drops focus), and the event is
 * consumed. Only the next Back runs [onBack] (close the innermost panel, pop the screen). [imeVisible] defaults to
 * the real keyboard state; tests pass it explicitly.
 *
 * Every `BackHandler` in the app goes through this, and [KeyboardBackGuard] adds one more at the root so that a
 * screen without its own handler still hides the keyboard first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardAwareBackHandler(
    enabled: Boolean,
    imeVisible: Boolean = WindowInsets.isImeVisible,
    onBack: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = enabled || imeVisible) {
        if (imeVisible) {
            focus.clearFocus(force = true)
            keyboard?.hide()
        } else {
            onBack()
        }
    }
}

/**
 * App-wide default: placed after the navigation host, so it is registered after the screens' own handlers and
 * takes Back while the keyboard is up. It is enabled only while the keyboard is visible.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardBackGuard(imeVisible: Boolean = WindowInsets.isImeVisible) {
    KeyboardAwareBackHandler(enabled = false, imeVisible = imeVisible) {}
}

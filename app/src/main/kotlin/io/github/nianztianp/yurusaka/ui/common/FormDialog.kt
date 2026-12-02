package io.github.nianztianp.yurusaka.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * When true, [FormDialog] draws its content inline instead of in a dialog window. Only UI tests set it: a text
 * field inside a dialog window never goes idle under Robolectric (the window has no focus), which hangs the test.
 */
val LocalInlineDialogs = staticCompositionLocalOf { false }

/** An [AlertDialog] for forms (dialogs containing text fields); see [LocalInlineDialogs]. */
@Composable
fun FormDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
) {
    if (LocalInlineDialogs.current) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(tonalElevation = 6.dp, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    title()
                    text()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = title,
            text = {
                KeyboardBackGuard()
                text()
            },
            confirmButton = confirmButton,
            dismissButton = dismissButton,
        )
    }
}

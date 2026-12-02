package io.github.nianztianp.yurusaka.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** The sheet can be dragged no shorter than 15% of the screen height... */
private const val MIN_SHEET_FRACTION = 0.15f

/** ...and no taller than 90% of it. */
private const val MAX_SHEET_FRACTION = 0.9f

/** The strip at the top edge that the user drags. */
private val HANDLE_HEIGHT = 28.dp

/**
 * Remembers how tall a [ResizableSheet] has been dragged. Create it with [rememberResizableSheetState] and keep it
 * above any `if` that can remove the sheet from the screen, otherwise the height is forgotten.
 */
@Stable
class ResizableSheetState(initialFraction: Float = Float.NaN) {
    /**
     * The height the user dragged to, as a fraction of the screen height. NaN means "no drag yet": the sheet is as
     * tall as its content, up to the default cap.
     */
    var heightFraction: Float by mutableFloatStateOf(initialFraction)

    /** Height of the body in pixels the last time it was measured. Used as the start point of the first drag. */
    internal var measuredBodyPx: Int by mutableIntStateOf(0)
}

/** Saves only the fraction; the measured size is re-measured after a restore. */
internal val ResizableSheetSaver: Saver<ResizableSheetState, Float> = Saver(
    save = { it.heightFraction },
    restore = { ResizableSheetState(it) },
)

/** Remembers a [ResizableSheetState] across recompositions and screen rotations. */
@Composable
fun rememberResizableSheetState(): ResizableSheetState =
    rememberSaveable(saver = ResizableSheetSaver) { ResizableSheetState() }

/**
 * A bottom sheet whose top edge can be dragged to make it taller or shorter. It stays anchored to the bottom of the
 * screen. Use it for every new bottom panel that shows a list (see `references/ui-and-navigation.md`).
 *
 * How it is laid out, from top to bottom:
 * 1. the drag handle (a short grey bar; drag it up or down),
 * 2. [header], an optional part that does not scroll and does not resize (for example a title or tabs),
 * 3. the body, which [content] draws. The body is given a [Modifier] (`bodyModifier`) that sets its height. Apply it
 *    to the scrolling part of your body, for example the `LazyColumn`, and add your own padding after it.
 *
 * Example:
 * ```
 * ResizableSheet(defaultMaxFraction = 0.5f) { bodyModifier ->
 *     LazyColumn(bodyModifier.padding(horizontal = 12.dp)) { ... }
 * }
 * ```
 *
 * @param state remembers the dragged height. Pass your own one only if you need to share it; the default keeps it.
 * @param defaultMaxFraction the tallest the sheet gets before the user drags it, as a fraction of the screen height.
 */
@Composable
fun ResizableSheet(
    modifier: Modifier = Modifier,
    state: ResizableSheetState = rememberResizableSheetState(),
    defaultMaxFraction: Float = 0.55f,
    header: (@Composable () -> Unit)? = null,
    content: @Composable (bodyModifier: Modifier) -> Unit,
) {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val density = LocalDensity.current
    val screenHeightPx = with(density) { screenHeightDp.dp.toPx() }
    val defaultMaxHeight = (screenHeightDp * defaultMaxFraction).dp

    // Dragging up (a negative delta) makes the sheet taller, so we subtract the delta.
    val dragState = rememberDraggableState { delta ->
        // The first drag starts from the height the content already has; later drags start from the dragged height.
        val base = if (state.heightFraction.isNaN()) state.measuredBodyPx / screenHeightPx else state.heightFraction
        state.heightFraction = (base - delta / screenHeightPx).coerceIn(MIN_SHEET_FRACTION, MAX_SHEET_FRACTION)
    }

    SheetSurface(modifier) {
        Column(Modifier.fillMaxWidth()) {
            // The handle is the only place that starts a drag, so scrolling the list never resizes the sheet.
            Box(
                Modifier.fillMaxWidth().height(HANDLE_HEIGHT).draggable(dragState, Orientation.Vertical),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(40.dp).height(4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
            }
            header?.invoke()
            // Before any drag: as tall as the content, but no taller than the default cap. After a drag: the dragged height.
            val heightModifier = if (state.heightFraction.isNaN()) {
                Modifier.heightIn(max = defaultMaxHeight)
            } else {
                Modifier.height((state.heightFraction * screenHeightDp).dp)
            }
            content(heightModifier.onSizeChanged { state.measuredBodyPx = it.height })
        }
    }
}

/**
 * The rounded, elevated surface every bottom sheet uses. Shared with the collapsed bar of the route results, which has
 * no handle, so the two look the same.
 */
@Composable
internal fun SheetSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        content = content,
    )
}

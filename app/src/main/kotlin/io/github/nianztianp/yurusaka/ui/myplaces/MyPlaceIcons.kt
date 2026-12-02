package io.github.nianztianp.yurusaka.ui.myplaces

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nianztianp.yurusaka.core.model.MyPlaceLabels

/** Maps the stored icon key (see [MyPlaceLabels]) to a Material icon. */
fun myPlaceIcon(key: String): ImageVector = when (key) {
    MyPlaceLabels.ICON_HOME -> Icons.Default.Home
    MyPlaceLabels.ICON_FAMILY -> Icons.Default.Favorite
    MyPlaceLabels.ICON_SECOND_HOME -> Icons.Default.Bookmark
    MyPlaceLabels.ICON_WORK -> Icons.Default.Work
    else -> Icons.Default.Star
}

package io.github.nianztianp.yurusaka.ui.map

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.nianztianp.yurusaka.R

/**
 * ◎ 現在地へ移動. In walking follow mode a tap also turns the map so that the walking direction is up (進行方向モード); while that
 * lasts the icon is a navigation arrow ([headingUp]) and the next tap returns to north-up (`references/ui-and-navigation.md`).
 */
@Composable
fun MyLocationButton(headingUp: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SmallFloatingActionButton(onClick = onClick, modifier = modifier.testTag("map_my_location")) {
        if (headingUp) {
            Icon(Icons.Default.Navigation, contentDescription = stringResource(R.string.map_my_location_heading), modifier = Modifier.testTag("my_location_icon_heading"))
        } else {
            Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.map_my_location), modifier = Modifier.testTag("my_location_icon_plain"))
        }
    }
}

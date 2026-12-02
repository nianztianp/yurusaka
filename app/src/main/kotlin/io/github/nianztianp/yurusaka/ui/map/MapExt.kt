package io.github.nianztianp.yurusaka.ui.map

import io.github.nianztianp.yurusaka.core.model.LatLng
import com.google.android.gms.maps.model.LatLng as GmsLatLng

/** The Maps SDK's LatLng is confined to `ui/map`; everything else uses [LatLng]. */
fun LatLng.toGms(): GmsLatLng = GmsLatLng(lat, lng)

fun GmsLatLng.toModel(): LatLng = LatLng(latitude, longitude)

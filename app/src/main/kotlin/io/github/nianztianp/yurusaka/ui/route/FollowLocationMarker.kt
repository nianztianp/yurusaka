package io.github.nianztianp.yurusaka.ui.route

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberMarkerState
import io.github.nianztianp.yurusaka.ui.map.toGms

/**
 * Our own, bigger current-location dot for follow mode (Google's built-in dot cannot be resized, so the map turns it
 * off while following). A blue dot of Google's size with a white ring and a soft shadow; with a
 * [bearing] a solid direction arrow is drawn and the marker is flat, so it turns with the map. Use inside the `GoogleMap { }`
 * content. It only draws: it never moves the camera.
 */
@Composable
fun FollowLocationMarker(follow: FollowUi?) {
    val position = follow?.position ?: follow?.progress?.snapped ?: return
    val density = LocalDensity.current.density
    val bearing = follow?.bearing
    // Drawn once per density and cached; the icons are square with the dot at the centre, so the anchor is the centre.
    val plain = remember(density) { dotBitmap(density, withCone = false) }
    val cone = remember(density) { dotBitmap(density, withCone = true) }
    Marker(
        state = rememberMarkerState(key = "follow-location", position = position.toGms()).also { it.position = position.toGms() },
        icon = if (bearing != null) cone else plain,
        anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
        flat = bearing != null,
        rotation = bearing ?: 0f,
        zIndex = 10f,
    )
}

// Owner, 2026-10-23: the first big dot (36 dp) hid the route; half that size, still with the ring and the cone.
// Owner, 2026-11-12: the pale cone was too hard to see while walking; now a solid arrow with a white outline that sticks
// well out of the ring (the dot itself keeps its size). The box grew so the arrow fits.
private const val BOX_DP = 72f
private const val DOT_DP = 18f // Google's built-in dot is about 18dp
private const val RING_DP = 3f
private const val ARROW_TIP_DP = 31f // centre → arrow tip
private const val ARROW_BASE_DP = 7f // centre → arrow base (hidden under the ring)
private const val ARROW_HALF_WIDTH_DP = 12f
private const val ARROW_OUTLINE_DP = 3f

private fun dotBitmap(density: Float, withCone: Boolean): BitmapDescriptor {
    val size = (BOX_DP * density).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val r = DOT_DP * density / 2f
    val ring = RING_DP * density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (withCone) {
        val tip = cy - ARROW_TIP_DP * density
        val baseY = cy - ARROW_BASE_DP * density
        val half = ARROW_HALF_WIDTH_DP * density
        val arrow = Path().apply {
            moveTo(cx, tip)
            lineTo(cx - half, baseY)
            lineTo(cx + half, baseY)
            close()
        }
        // Shadow, then a white outline, then the solid blue fill: readable on water, roads and the blue route dots.
        paint.style = Paint.Style.FILL
        paint.color = 0x40000000
        c.save(); c.translate(0f, 2 * density); c.drawPath(arrow, paint); c.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = ARROW_OUTLINE_DP * density * 2 // half of the stroke lies inside the fill
        paint.color = 0xFFFFFFFF.toInt()
        c.drawPath(arrow, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF0B57D0.toInt()
        c.drawPath(arrow, paint)
    }
    paint.style = Paint.Style.FILL
    paint.color = 0x33000000
    c.drawCircle(cx, cy + 2 * density, r + ring + 2 * density, paint) // soft shadow
    paint.color = 0xFFFFFFFF.toInt()
    c.drawCircle(cx, cy, r + ring, paint) // thick white ring
    paint.color = 0xFF1A73E8.toInt()
    c.drawCircle(cx, cy, r, paint)
    return BitmapDescriptorFactory.fromBitmap(bmp)
}

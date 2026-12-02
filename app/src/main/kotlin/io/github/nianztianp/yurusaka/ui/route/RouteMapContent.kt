package io.github.nianztianp.yurusaka.ui.route

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.google.android.gms.maps.model.Dot
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.Polyline
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeLevel
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.route.walk.Slope
import io.github.nianztianp.yurusaka.core.route.walk.WalkChoice
import io.github.nianztianp.yurusaka.core.route.walk.walkLeg
import io.github.nianztianp.yurusaka.ui.map.toGms

/** Google Maps' walking style: bright blue round dots with a thin white outline (readable on the light map). */
private val WalkLine = Color(0xFF4A90F5)
private val WalkOutline = Color.White
// Owner, 2026-10-23: the dots were too thin to see while walking; about 1.7× wider now.
private val WalkPattern = listOf(Dot(), Gap(14f))
private const val WALK_WIDTH = 20f
private const val WALK_OUTLINE_WIDTH = 27f
/** Tap target of a red stretch (px): about 4x the drawn line, so a finger on the line or next to it hits. */
private const val STEEP_TAP_WIDTH = 80f

/** Uphill stretches of a walk, drawn solid over the dots: orange from 4 %, red from 8 % (in the walking direction). */
internal val UphillColor = Color(0xFFFF8F00)
internal val SteepUphillColor = Color(0xFFE53935)

/** Steep downhill stretches (grade ≤ −8 % in the walking direction): purple, distinct from the red / orange uphills. */
internal val SteepDownhillColor = Color(0xFF7B1FA2)

/** The walking routes not shown, so they can be picked on the map (like Google Maps' grey alternatives). */
private val AlternativeLine = Color(0xFF9AA7B8)

/**
 * Draws the chosen route: rides in their line colour, walks dotted (use inside the `GoogleMap { }` content). With [onSteepClick]
 * the red (急坂) stretches are tappable (the 「この坂を迂回」 card): each gets an invisible, wider line on top as its tap target;
 * orange and purple stretches and everything else are not clickable, so taps on them reach the map as before.
 */
@Composable
fun RoutePolylines(route: Route?, onSteepClick: ((SlopeSpan) -> Unit)? = null) {
    if (route == null) return
    route.legs.forEach { leg ->
        when (leg) {
            is Leg.Walk -> if (leg.polyline.size >= 2) {
                val pts = leg.polyline.map { it.toGms() }
                Polyline(
                    points = pts, color = WalkOutline, width = WALK_OUTLINE_WIDTH, pattern = WalkPattern,
                    jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 2.5f,
                )
                Polyline(
                    points = pts, color = WalkLine, width = WALK_WIDTH, pattern = WalkPattern,
                    jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 3f,
                )
                leg.slope?.spans?.forEach { span ->
                    val part = Slope.slice(leg.polyline, span.fromM, span.toM)
                    if (part.size >= 2) {
                        val steep = span.level == SlopeLevel.STEEP_UP
                        Polyline(
                            points = part.map { it.toGms() }, color = if (steep) SteepUphillColor else UphillColor,
                            width = if (steep) WALK_WIDTH + 2f else WALK_WIDTH, jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(),
                            zIndex = if (steep) 3.2f else 3.1f,
                        )
                        if (steep && onSteepClick != null) {
                            Polyline(
                                points = part.map { it.toGms() }, color = Color.Transparent, width = STEEP_TAP_WIDTH,
                                jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 3.3f,
                                clickable = true, onClick = { onSteepClick(span) },
                            )
                        }
                    }
                }
                leg.slope?.downSpans?.forEach { span ->
                    val part = Slope.slice(leg.polyline, span.fromM, span.toM)
                    if (part.size >= 2) {
                        Polyline(
                            points = part.map { it.toGms() }, color = SteepDownhillColor, width = WALK_WIDTH,
                            jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 3.15f,
                        )
                    }
                }
            }
        }
    }
}

/** The walking routes of [options] other than [shownIndex], grey and tappable; a tap shows that route. */
@Composable
fun WalkAlternativeLines(options: List<Route>, shownIndex: Int, onSelect: (Int) -> Unit) {
    options.forEachIndexed { i, route ->
        if (i == shownIndex) return@forEachIndexed
        val line = route.walkLeg()?.polyline ?: return@forEachIndexed
        if (line.size < 2) return@forEachIndexed
        Polyline(
            points = line.map { it.toGms() }, color = AlternativeLine, width = WALK_WIDTH - 4f, pattern = WalkPattern,
            jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 2f,
            clickable = true, onClick = { onSelect(i) },
        )
    }
}

/**
 * Google Maps-style time bubbles, one per walking route: 「13分 ↑4 m」 at the spot where that route parts from the
 * others. The shown route's bubble is blue, the others white; a tap on one shows that route. Only with 2+ routes.
 */
@Composable
fun WalkTimeBubbles(options: List<Route>, shownIndex: Int, onSelect: (Int) -> Unit) {
    if (options.size < 2) return
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val lines = options.map { it.walkLeg()?.polyline.orEmpty() }
    options.forEachIndexed { i, route ->
        val at = androidx.compose.runtime.remember(lines, i) { WalkChoice.labelPoint(lines[i], lines.filterIndexed { j, _ -> j != i }) } ?: return@forEachIndexed
        val climb = route.walkLeg()?.slope?.ascentM
        val text = androidx.compose.ui.res.stringResource(io.github.nianztianp.yurusaka.R.string.pattern_duration, route.durationMin) +
            (climb?.let { " " + androidx.compose.ui.res.stringResource(io.github.nianztianp.yurusaka.R.string.walk_bubble_climb, it) } ?: "")
        val shown = i == shownIndex
        val icon = androidx.compose.runtime.remember(text, shown, density) { bubbleBitmap(text, shown, density) }
        com.google.maps.android.compose.Marker(
            state = com.google.maps.android.compose.rememberMarkerState(key = "walk-bubble-$i-${at.lat},${at.lng}", position = at.toGms()),
            icon = icon,
            anchor = androidx.compose.ui.geometry.Offset(0.5f, 1f),
            zIndex = if (shown) 6f else 5f,
            onClick = { onSelect(i); true },
        )
    }
}

private fun bubbleBitmap(text: String, filled: Boolean, density: Float): com.google.android.gms.maps.model.BitmapDescriptor {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 15f * density
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val padH = 10f * density
    val padV = 6f * density
    val tail = 6f * density
    val w = (paint.measureText(text) + 2 * padH).toInt()
    val textH = paint.fontMetrics.let { it.descent - it.ascent }
    val h = (textH + 2 * padV).toInt()
    val bmp = android.graphics.Bitmap.createBitmap(w + 2, h + tail.toInt() + 2, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val body = android.graphics.RectF(1f, 1f, w.toFloat() + 1, h.toFloat() + 1)
    val path = android.graphics.Path().apply {
        addRoundRect(body, 8f * density, 8f * density, android.graphics.Path.Direction.CW)
        moveTo(body.centerX() - tail, body.bottom - 1)
        lineTo(body.centerX(), body.bottom + tail)
        lineTo(body.centerX() + tail, body.bottom - 1)
        close()
    }
    paint.style = android.graphics.Paint.Style.FILL
    paint.color = if (filled) 0xFF1A73E8.toInt() else 0xFFFFFFFF.toInt()
    c.drawPath(path, paint)
    if (!filled) {
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 1f * density
        paint.color = 0x55000000
        c.drawRoundRect(body, 8f * density, 8f * density, paint)
        paint.style = android.graphics.Paint.Style.FILL
    }
    paint.color = if (filled) 0xFFFFFFFF.toInt() else 0xFF202124.toInt()
    c.drawText(text, body.left + padH, body.top + padV - paint.fontMetrics.ascent, paint)
    return com.google.android.gms.maps.model.BitmapDescriptorFactory.fromBitmap(bmp)
}

/** All points of the route, to fit the camera to it. */
fun Route.allPoints(): List<LatLng> = legs.flatMap { leg ->
    when (leg) {
        is Leg.Walk -> leg.polyline
    }
}

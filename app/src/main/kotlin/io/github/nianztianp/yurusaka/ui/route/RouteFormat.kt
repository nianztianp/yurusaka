package io.github.nianztianp.yurusaka.ui.route

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.core.route.RouteClock
import io.github.nianztianp.yurusaka.platform.gmaps.HandoffTime
import io.github.nianztianp.yurusaka.platform.gmaps.TimeMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale

internal object RouteFormat {
    fun clock(t: ZonedDateTime): String {
        val z = t.withZoneSameInstant(RouteClock.JST)
        return "${z.hour}:${z.minute.toString().padStart(2, '0')}"
    }

    fun today(nowMs: Long): LocalDate = Instant.ofEpochMilli(nowMs).atZone(RouteClock.JST).toLocalDate()

    /** `10/21 (水) 8:05` style value shown on the time button. */
    fun dateTime(epochMs: Long): String {
        val z = Instant.ofEpochMilli(epochMs).atZone(RouteClock.JST)
        val dow = "月火水木金土日"[z.dayOfWeek.value - 1]
        return "${z.monthValue}/${z.dayOfMonth} ($dow) ${clock(z)}"
    }

    fun yen(value: Int): String = NumberFormat.getIntegerInstance(Locale.JAPAN).format(value)

    fun meters(context: Context, m: Int): String =
        if (m >= 1000) context.getString(R.string.distance_km, String.format(Locale.JAPAN, "%.1f", m / 1000.0))
        else context.getString(R.string.distance_m, m)

    /** `#RRGGBB` → Color, or [fallback]. */
    fun color(hex: String?, fallback: Color): Color = try {
        if (hex.isNullOrBlank()) fallback else Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
    } catch (_: IllegalArgumentException) {
        fallback
    }

    /** Readable text colour on a line-colour badge. */
    fun onColor(bg: Color): Color = if (bg.luminance() > 0.55f) Color.Black else Color.White

    private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

    fun modeLabelRes(mode: RouteTimeMode): Int = when (mode) {
        RouteTimeMode.NOW -> R.string.route_mode_now
        RouteTimeMode.DEPART_AT -> R.string.route_mode_depart
        RouteTimeMode.ARRIVE_BY -> R.string.route_mode_arrive
        RouteTimeMode.LAST_TRAIN -> R.string.route_mode_last
    }

    fun withTime(time: RouteTime, epochMs: Long): RouteTime = time.copy(epochMs = epochMs)
}

/** The Google マップ button label: always the time it carries (design §7.7). */
@Composable
internal fun mapsButtonLabel(time: HandoffTime?, today: LocalDate): String = when (time?.mode) {
    null -> stringResource(R.string.handoff_maps_now)
    TimeMode.DEPART_AT -> stringResource(R.string.handoff_maps_depart, time.display(today))
    TimeMode.ARRIVE_BY -> stringResource(R.string.handoff_maps_arrive, time.display(today))
    TimeMode.LAST_TRAIN -> stringResource(R.string.handoff_maps_last, time.display(today))
}

@Composable
internal fun handoffTimeText(time: HandoffTime, today: LocalDate): String = when (time.mode) {
    TimeMode.DEPART_AT -> stringResource(R.string.handoff_mode_depart, time.display(today))
    TimeMode.ARRIVE_BY -> stringResource(R.string.handoff_mode_arrive, time.display(today))
    TimeMode.LAST_TRAIN -> stringResource(R.string.handoff_mode_last, time.display(today))
}

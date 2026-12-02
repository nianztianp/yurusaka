package io.github.nianztianp.yurusaka.core.route

import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode

/** Pure rules for switching the 今すぐ / 出発 / 到着 / 終電 mode of the search panel. */
object RouteTimes {
    private const val STEP_MS = 5 * 60_000L
    private const val HOUR_MS = 60 * 60_000L

    /**
     * Switches to [mode], keeping a time the user already chose. Without one, a sensible default is picked:
     * 出発 the next 5 minutes, 到着 an hour from then, 終電 now (only the date matters for it).
     */
    fun withMode(current: RouteTime, mode: RouteTimeMode, nowMs: Long): RouteTime {
        if (mode == RouteTimeMode.NOW) return RouteTime(RouteTimeMode.NOW, null)
        val existing = current.epochMs?.takeIf { current.mode != RouteTimeMode.NOW }
        val next5 = (nowMs / STEP_MS + 1) * STEP_MS
        val epoch = existing ?: when (mode) {
            RouteTimeMode.ARRIVE_BY -> next5 + HOUR_MS
            else -> next5
        }
        return RouteTime(mode, epoch)
    }

    fun withEpoch(current: RouteTime, epochMs: Long): RouteTime =
        RouteTime(if (current.mode == RouteTimeMode.NOW) RouteTimeMode.DEPART_AT else current.mode, epochMs)
}

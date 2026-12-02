package io.github.nianztianp.yurusaka.core.route

import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Route
import java.time.ZoneId
import java.time.ZonedDateTime

/** Japan time for every clock the app shows. */
object RouteClock {
    val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    /** Start of [leg] on [route] (leg offsets are relative to the departure). */
    fun legStart(route: Route, leg: Leg): ZonedDateTime = route.departAt.plusMinutes(leg.offsetMin.toLong())
}

/** Keys of the chosen result row; the walk is the only kind of row. */
object PatternKeys {
    const val WALK = "walk"
}

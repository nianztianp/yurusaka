package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.model.WalkStep
import io.github.nianztianp.yurusaka.core.model.WalkStop
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import java.time.ZonedDateTime
import kotlin.math.ceil

/** Routes API walking response → [Route] with provider GOOGLE_WALK and one [Leg.Walk] carrying the steps. */
object WalkRouteMapper {

    /** The first (default) route. */
    fun map(response: ComputeRoutesResponse, from: LatLng, to: LatLng, departAt: ZonedDateTime, stops: List<Stop> = emptyList()): Route? =
        response.routes.firstOrNull()?.let { map(it, from, to, departAt, stops) }

    /** Every route of the response, Google's default first. */
    fun mapAll(response: ComputeRoutesResponse, from: LatLng, to: LatLng, departAt: ZonedDateTime, stops: List<Stop> = emptyList()): List<Route> =
        response.routes.map { map(it, from, to, departAt, stops) }

    private fun map(r: GRoute, from: LatLng, to: LatLng, departAt: ZonedDateTime, stops: List<Stop>): Route {
        val steps = r.legs.flatMap { it.steps }
        val line = r.polyline?.encodedPolyline?.let(PolylineCodec::decode).orEmpty().ifEmpty {
            steps.flatMap { s -> s.polyline?.encodedPolyline?.let(PolylineCodec::decode).orEmpty() }
        }.ifEmpty { listOf(from, to) }

        val seconds = parseSeconds(r.duration) ?: steps.sumOf { parseSeconds(it.staticDuration) ?: 0L }
        val minutes = ceil(seconds / 60.0).toInt().coerceAtLeast(1)
        val meters = r.distanceMeters ?: steps.sumOf { it.distanceMeters ?: 0 }

        var along = 0
        val walkSteps = ArrayList<WalkStep>()
        for (s in steps) {
            val text = s.navigationInstruction?.instructions?.let(::plain)?.takeIf { it.isNotBlank() }
            val len = s.distanceMeters ?: 0
            if (text != null) walkSteps += WalkStep(text, len, along, s.navigationInstruction?.maneuver)
            along += len
        }

        // Leg i ends at stop i: a stop sits where the legs before it end.
        var legEnd = 0
        val walkStops = stops.mapIndexed { i, stop ->
            legEnd += r.legs.getOrNull(i)?.steps.orEmpty().sumOf { it.distanceMeters ?: 0 }
            WalkStop(stop.name, stop.coord, legEnd)
        }

        val leg = Leg.Walk(
            from = Stop(name = "出発地", coord = from),
            to = Stop(name = "目的地", coord = to),
            minutes = minutes,
            meters = meters,
            polyline = line,
            exit = null,
            offsetMin = 0,
            steps = walkSteps,
            stops = walkStops,
        )
        return Route(
            provider = Provider.GOOGLE_WALK,
            departAt = departAt,
            arriveAt = departAt.plusMinutes(minutes.toLong()),
            durationMin = minutes,
            fareYen = null,
            transfers = 0,
            legs = listOf(leg),
            durationSec = seconds.toInt(),
        )
    }

    /** `"957s"` / `"957.5s"` → whole seconds. */
    fun parseSeconds(text: String?): Long? =
        text?.trim()?.removeSuffix("s")?.toDoubleOrNull()?.let { Math.round(it) }

    /** Instructions are display text; drop any markup defensively. */
    private fun plain(text: String): String =
        text.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()
}

package io.github.nianztianp.yurusaka.platform.links

import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.RouteTime
import io.github.nianztianp.yurusaka.core.model.RouteTimeMode
import io.github.nianztianp.yurusaka.platform.gmaps.TimeMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** A Yahoo!乗換案内 link with the time and mode it carries (type 1 depart, 4 arrive, 2 last train). */
data class YahooHandoff(val url: String, val mode: TimeMode, val time: ZonedDateTime)

object YahooHandoffs {
    private val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    /**
     * Same time and mode as the route search (design §7.7, §7.10). 今すぐ becomes 出発 at [nowMs].
     * Yahoo takes names, so [from] / [to] are place or station names.
     */
    fun of(from: String, to: String, time: RouteTime, nowMs: Long): YahooHandoff {
        val at = Instant.ofEpochMilli(time.epochMs ?: nowMs).atZone(JST)
        val mode = when (time.mode) {
            RouteTimeMode.NOW, RouteTimeMode.DEPART_AT -> TimeMode.DEPART_AT
            RouteTimeMode.ARRIVE_BY -> TimeMode.ARRIVE_BY
            RouteTimeMode.LAST_TRAIN -> TimeMode.LAST_TRAIN
        }
        return YahooHandoff(YahooTransitUrls.search(from, to, YahooTransitUrls.typeFor(mode), at), mode, at)
    }

    /**
     * Names for Yahoo's 出発 / 到着 boxes: both ends must be places with a name. 現在地 and bare map pins have no name
     * Yahoo understands, so there is no Yahoo button for them (Google マップ handles those).
     */
    fun names(request: RouteRequest): Pair<String, String>? {
        fun name(e: RouteEndpoint?): String? = (e as? RouteEndpoint.AtPlace)?.ref?.takeIf { it.placeId != null }?.name?.takeIf { it.isNotBlank() }
        val from = name(request.from) ?: return null
        val to = name(request.to) ?: return null
        return from to to
    }
}

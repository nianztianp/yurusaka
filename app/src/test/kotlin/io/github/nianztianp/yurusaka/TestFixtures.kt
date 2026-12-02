package io.github.nianztianp.yurusaka

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Stop
import java.time.ZoneId
import java.time.ZonedDateTime

/** Shared helpers for route tests. */
object TestFixtures {
    val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    fun resource(path: String): String =
        checkNotNull(TestFixtures::class.java.classLoader.getResourceAsStream(path)) { "missing test resource $path" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun at(h: Int, m: Int, day: Int = 21): ZonedDateTime = ZonedDateTime.of(2026, 10, day, h, m, 0, 0, JST)

    fun stop(name: String) = Stop(name = name, coord = LatLng(35.0, 139.0))

    fun walk(minutes: Int = 5, offset: Int = 0) = Leg.Walk(
        from = stop("a"), to = stop("b"), minutes = minutes, meters = minutes * 80, polyline = emptyList(), exit = null, offsetMin = offset,
    )

}

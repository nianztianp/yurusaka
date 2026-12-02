package io.github.nianztianp.yurusaka.platform.links

import io.github.nianztianp.yurusaka.platform.gmaps.TimeMode
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Yahoo!乗換案内 handoff (design §7.7, §10.1). The web UI honours the time reliably:
 * `type=1` depart at, `4` arrive by, `2` last train, `3` first train.
 */
object YahooTransitUrls {
    private const val BASE = "https://transit.yahoo.co.jp/search/result"
    private val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    /** Yahoo's `type` parameter. */
    enum class Type(val value: Int) { DEPART_AT(1), LAST_TRAIN(2), FIRST_TRAIN(3), ARRIVE_BY(4) }

    fun typeFor(mode: TimeMode): Type = when (mode) {
        TimeMode.DEPART_AT -> Type.DEPART_AT
        TimeMode.ARRIVE_BY -> Type.ARRIVE_BY
        TimeMode.LAST_TRAIN -> Type.LAST_TRAIN
    }

    /**
     * @param from  station or place name typed into the "出発" box
     * @param to    "到着"
     * @param time  converted to JST; for first/last train only the date matters
     */
    fun search(from: String, to: String, type: Type, time: ZonedDateTime): String {
        val t = time.withZoneSameInstant(JST)
        return "$BASE?" + UrlParts.query(
            "from" to from,
            "to" to to,
            "y" to t.year.toString(),
            "m" to String.format(Locale.ROOT, "%02d", t.monthValue),
            "d" to String.format(Locale.ROOT, "%02d", t.dayOfMonth),
            "hh" to t.hour.toString(),
            "m1" to (t.minute / 10).toString(),
            "m2" to (t.minute % 10).toString(),
            "type" to type.value.toString(),
        )
    }
}

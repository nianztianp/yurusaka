package io.github.nianztianp.yurusaka.platform.gmaps

import io.github.nianztianp.yurusaka.core.i18n.AppLanguage
import io.github.nianztianp.yurusaka.core.i18n.FriendLanguage
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.platform.links.UrlParts
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Package name of the Google Maps Android app. */
const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

/** Which time the user fixed for a transit search (design §7.7). */
enum class TimeMode(internal val googleCode: Int) {
    /** 出発 (`6e0`) */
    DEPART_AT(0),

    /** 到着 (`6e1`) */
    ARRIVE_BY(1),

    /** 終電 (`6e2`) */
    LAST_TRAIN(2),
}

enum class TravelMode(internal val apiValue: String) { WALKING("walking"), TRANSIT("transit"), DRIVING("driving") }

/**
 * One end of a directions request. Per design §7.7, prefer [name]/[placeId] over raw coordinates:
 * the Maps app reverse-geocodes raw coordinates to the nearest POI (a 大手町 coordinate became
 * 「自動販売機」).
 */
data class Waypoint(val name: String? = null, val placeId: String? = null, val coord: LatLng? = null) {
    init {
        require(name != null || coord != null) { "Waypoint needs a name or a coordinate" }
    }

    internal val queryValue: String get() = name ?: coord!!.toQueryString()
}

/**
 * A stored reference as a directions end. A free point (`placeId == null`, e.g. a dropped pin) is sent by its
 * coordinates only: its name is a UI label such as 「地図のピン」, which Maps would search for as text.
 */
internal fun PlaceRef.toWaypoint(): Waypoint =
    if (placeId == null) Waypoint(coord = coord) else Waypoint(name = name, placeId = placeId, coord = coord)

/**
 * Builders for the Google Maps URLs used by the 「Google マップで開く」 fallback (design §7.7) and the
 * friend view (§7.3). Pure functions; the Android side ([GoogleMapsLauncher]) only decides *how* to open them.
 */
object GoogleMapsUrls {
    private const val BASE = "https://www.google.com/maps"
    private val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    /**
     * Maps URLs API "search" link for one place. [placeId] makes Maps open that exact place and
     * [name] is required by the API as the visible query.
     */
    fun place(name: String, placeId: String?, hl: String? = null): String =
        "$BASE/search/?api=1&" + UrlParts.query(
            "query" to name,
            "query_place_id" to placeId,
            "hl" to hl,
        )

    /**
     * Maps link for a stored reference: a place opens by its id, while a free point (`placeId == null`, e.g. a
     * dropped pin) opens at its coordinates instead of searching for its label.
     */
    fun forPlaceRef(ref: PlaceRef, hl: String? = null): String =
        if (ref.placeId != null) place(ref.name, ref.placeId, hl) else search(ref.coord.toQueryString(), hl)

    /**
     * Street View panorama at [location] (Maps URLs API `map_action=pano`; design §5 R1 「Street View link」). The Maps
     * app opens it directly; without the app the same link works on the web.
     */
    fun streetView(location: LatLng, hl: String? = null): String =
        "$BASE/@?api=1&" + UrlParts.query("map_action" to "pano", "viewpoint" to location.toQueryString(), "hl" to hl)

    /** Plain keyword search (used as a fallback when we have no place). */
    fun search(query: String, hl: String? = null): String =
        "$BASE/search/?api=1&" + UrlParts.query("query" to query, "hl" to hl)

    /** Web version of a place in a friend language (never touches the Maps app's setting; design §7.3). */
    fun placeInFriendLanguage(name: String, placeId: String?, language: FriendLanguage): String =
        place(name, placeId, hl = language.googleHl)

    /** Convenience for the R1 button 「英語の Google マップで開く」. */
    fun placeInEnglish(name: String, placeId: String?): String =
        placeInFriendLanguage(name, placeId, FriendLanguage.ENGLISH)

    /**
     * Directions link *without* a time, meant for the Maps **app** (the app ignores times anyway).
     */
    fun directions(
        origin: Waypoint?,
        destination: Waypoint,
        mode: TravelMode,
        hl: String? = null,
    ): String = "$BASE/dir/?api=1&" + UrlParts.query(
        "origin" to origin?.queryValue,
        "origin_place_id" to origin?.placeId,
        "destination" to destination.queryValue,
        "destination_place_id" to destination.placeId,
        "travelmode" to mode.apiValue,
        "hl" to hl,
    )

    /**
     * Directions link that carries a departure / arrival time (design §7.7). This is the undocumented
     * `data=` form honoured by the Maps **web** UI, so it must be opened in a Custom Tab / WebView:
     * `/maps/dir/<o_lat>,<o_lon>/<d_lat>,<d_lon>/data=!4m6!4m5!2m3!6e<mode>!7e2!8j<epoch>!3e3`.
     *
     * `8j` is the JST wall-clock time written as if it were UTC epoch seconds. `3e3` selects transit.
     * [hl] defaults to Japanese (use [FriendLanguage.googleHl] for the friend view).
     */
    fun transitWithTime(
        origin: LatLng,
        destination: LatLng,
        timeMode: TimeMode,
        time: ZonedDateTime,
        hl: String = AppLanguage.GOOGLE_HL,
    ): String {
        val jstAsUtcEpoch = time.withZoneSameInstant(JST).toLocalDateTime().toEpochSecond(ZoneOffset.UTC)
        return "$BASE/dir/${origin.toQueryString()}/${destination.toQueryString()}/" +
            "data=!4m6!4m5!2m3!6e${timeMode.googleCode}!7e2!8j$jstAsUtcEpoch!3e3" +
            "?hl=${UrlParts.encode(hl)}"
    }
}

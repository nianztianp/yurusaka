package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.route.walk.WalkWaypoint
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * Routes API `computeRoutes` for walking (design §7.2), with alternatives (flatter walks, `docs/HILLS.md`). Same rules as [PlacesApi]: `languageCode=ja`,
 * `regionCode=JP`, a tight `X-Goog-FieldMask`; key and `X-Android-*` headers come from [GoogleApiHeadersInterceptor]
 * (routes.googleapis.com is one of its hosts) on the shared OkHttp client, so the request log sees the call.
 */
class RoutesApi(
    private val client: Call.Factory,
    private val json: Json,
    private val baseUrl: HttpUrl,
) {
    @Inject
    constructor(client: okhttp3.OkHttpClient, json: Json) : this(client, json, DEFAULT_BASE_URL.toHttpUrl())

    /**
     * [stops] are real stops in order (「経由する」, one leg each); [vias] ask for a detour through those points, in
     * order along the route (pass-through, no stop; the API takes up to 25 intermediates). Google gives no
     * alternatives when either is set.
     */
    fun buildWalkRequest(from: LatLng, to: LatLng, stops: List<Stop> = emptyList(), vias: List<LatLng> = emptyList()): Request =
        buildRequest(
            from, to,
            stops.map { RoutesWaypoint(waypoint(it.coord).location, via = false) } + vias.map { RoutesWaypoint(waypoint(it).location, via = true) },
        )

    /** Like [buildWalkRequest], with stops and pass-through points interleaved in the given (along-the-route) order. */
    fun buildWalkThroughRequest(from: LatLng, to: LatLng, points: List<WalkWaypoint>): Request =
        buildRequest(from, to, points.map { RoutesWaypoint(waypoint(it.coord).location, via = it.isVia) })

    private fun buildRequest(from: LatLng, to: LatLng, intermediates: List<RoutesWaypoint>): Request {
        val body = ComputeRoutesRequest(
            origin = waypoint(from),
            destination = waypoint(to),
            intermediates = intermediates.takeIf { it.isNotEmpty() },
            computeAlternativeRoutes = intermediates.isEmpty(),
        )
        return Request.Builder()
            .url(baseUrl.newBuilder().addEncodedPathSegments("directions/v2:computeRoutes").build())
            .header(PlacesApi.FIELD_MASK_HEADER, RoutesFieldMasks.WALK)
            .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    /** Google's default walking route from [from] to [to], departing at [departAt]; null when Google finds no route. */
    suspend fun walk(from: LatLng, to: LatLng, departAt: ZonedDateTime): Route? = walks(from, to, departAt).firstOrNull()

    /**
     * The walking route from [from] to [to] through [stops] in the given order (the caller orders them, see
     * `StopOrdering`). One leg per stop; the result is still one [io.github.nianztianp.yurusaka.core.model.Leg.Walk] with the legs
     * concatenated and [io.github.nianztianp.yurusaka.core.model.Leg.Walk.stops] filled. Same field mask as [walk].
     */
    suspend fun walkVia(from: LatLng, stops: List<Stop>, to: LatLng, departAt: ZonedDateTime): Route? =
        walks(from, to, departAt, stops = stops).firstOrNull()

    /**
     * The walking routes from [from] to [to]: Google's default first, then its alternatives (up to three). With [vias]
     * or [stops], the one route passing them. Empty when Google finds no route.
     */
    suspend fun walks(
        from: LatLng,
        to: LatLng,
        departAt: ZonedDateTime,
        vias: List<LatLng> = emptyList(),
        stops: List<Stop> = emptyList(),
    ): List<Route> = execute(buildWalkRequest(from, to, stops, vias), from, to, departAt, stops)

    /**
     * The one walking route from [from] to [to] through [points] in the given order: 「経由する」 stops (one leg each) and
     * the manual 「ここを経由」 pass-through point (`docs/HILLS.md` "0.4.0"). Null when Google finds no route.
     */
    suspend fun walkThrough(from: LatLng, to: LatLng, departAt: ZonedDateTime, points: List<WalkWaypoint>): Route? =
        execute(
            buildWalkThroughRequest(from, to, points), from, to, departAt,
            points.mapNotNull { p -> p.stop?.let { Stop(it.name, coord = it.coord) } },
        ).firstOrNull()

    private suspend fun execute(request: Request, from: LatLng, to: LatLng, departAt: ZonedDateTime, stops: List<Stop>): List<Route> {
        client.newCall(request).await().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                val err = runCatching { json.decodeFromString<GoogleErrorEnvelope>(text).error }.getOrNull()
                throw GoogleApiException(response.code, err?.status, err?.message ?: response.message.ifBlank { text.take(200) })
            }
            val parsed = try {
                json.decodeFromString<ComputeRoutesResponse>(text)
            } catch (e: IllegalArgumentException) {
                throw GoogleApiException(response.code, null, "unexpected response: ${e.message.orEmpty().take(160)}")
            }
            return WalkRouteMapper.mapAll(parsed, from, to, departAt, stops)
        }
    }

    private fun waypoint(p: LatLng) = RoutesWaypoint(RoutesLocation(LatLngDto(p.lat, p.lng)))

    companion object {
        const val DEFAULT_BASE_URL = "https://routes.googleapis.com/"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

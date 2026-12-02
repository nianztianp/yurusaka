package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.i18n.AppLanguage
import io.github.nianztianp.yurusaka.core.model.GeoBounds
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion
import io.github.nianztianp.yurusaka.core.route.along.AlongHit
import io.github.nianztianp.yurusaka.core.route.along.PolylineSimplifier
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import io.github.nianztianp.yurusaka.data.netlog.RequestLogBodyOptOut
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import javax.inject.Inject

/**
 * Thin REST client for Places API (New): Text Search, Autocomplete and Place Details.
 *
 * Invariants (design G2, §7.3, §9) enforced here and nowhere else:
 *  - `languageCode=ja` and `regionCode=JP` on **every** request ([AppLanguage]);
 *  - an explicit `X-Goog-FieldMask` on every request ([PlacesFieldMasks]);
 *  - the API key, `X-Android-Package` and `X-Android-Cert` headers are added by [GoogleApiHeadersInterceptor]
 *    on the shared OkHttp client, so photo requests made by Coil get them too.
 *
 * [client] is a [Call.Factory] and [baseUrl] a parameter so tests can point it at a MockWebServer.
 */
class PlacesApi(
    private val client: Call.Factory,
    private val json: Json,
    private val baseUrl: HttpUrl,
) {
    @Inject
    constructor(client: okhttp3.OkHttpClient, json: Json) : this(client, json, DEFAULT_BASE_URL.toHttpUrl())

    /** Text Search. [bias] only nudges ranking; [restrictTo] hard-limits results to a rectangle (nearby keyword search, §7.4). */
    suspend fun searchText(
        query: String,
        bias: LocationBias? = null,
        restrictTo: GeoBounds? = null,
        rankByDistance: Boolean = false,
        pageSize: Int = 20,
        fieldMask: String = PlacesFieldMasks.SEARCH_RESULT,
        /** False keeps the JSON body (coordinates) out of the request log. */
        logBody: Boolean = true,
    ): List<Place> {
        val body = SearchTextRequest(
            textQuery = query,
            pageSize = pageSize,
            locationBias = bias?.toDto(),
            locationRestriction = restrictTo?.toDto(),
            rankPreference = if (rankByDistance) "DISTANCE" else null,
        )
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addEncodedPathSegments("v1/places:searchText").build())
            .header(FIELD_MASK_HEADER, fieldMask)
            .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
            .apply { if (!logBody) tag(RequestLogBodyOptOut::class.java, RequestLogBodyOptOut) }
            .build()
        val response = execute<SearchTextResponse>(request)
        return response.places.filter { it.businessStatus != "CLOSED_PERMANENTLY" }.mapNotNull { it.toPlace() }.distinctBy { it.id }
    }

    /**
     * Text Search along [route] (ルート沿いで探す): one request for one [query]. [origin] is where the walk starts, so
     * Google can return the walking legs (origin to place, place to route end) per place. The route is simplified to
     * [MAX_ALONG_POINTS] points first; if Google answers 400 (the polyline limit is undocumented), the points are halved
     * and the request is made once more.
     */
    suspend fun searchAlongRoute(query: String, route: List<LatLng>, origin: LatLng): List<AlongHit> {
        return try {
            searchAlongRouteOnce(query, route, origin, MAX_ALONG_POINTS)
        } catch (e: GoogleApiException) {
            if (e.code != 400) throw e
            searchAlongRouteOnce(query, route, origin, MAX_ALONG_POINTS / 2)
        }
    }

    private suspend fun searchAlongRouteOnce(query: String, route: List<LatLng>, origin: LatLng, maxPoints: Int): List<AlongHit> {
        val line = PolylineSimplifier.simplify(route, ALONG_TOLERANCE_M, maxPoints)
        val body = SearchAlongRouteRequest(
            textQuery = query,
            searchAlongRouteParameters = SearchAlongRouteParametersDto(PolylineDto(PolylineCodec.encode(line))),
            routingParameters = RoutingParametersDto(LatLngDto(origin.lat, origin.lng), travelMode = "WALK"),
        )
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addEncodedPathSegments("v1/places:searchText").build())
            .header(FIELD_MASK_HEADER, PlacesFieldMasks.ALONG_ROUTE)
            .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val response = execute<SearchTextResponse>(request)
        // The summaries are matched to the places by position, so pair them before dropping places without coordinates.
        return response.places.mapIndexedNotNull { i, dto ->
            if (dto.businessStatus == "CLOSED_PERMANENTLY") return@mapIndexedNotNull null
            val place = dto.toPlace() ?: return@mapIndexedNotNull null
            val legs = response.routingSummaries.getOrNull(i)?.legs.orEmpty()
            val seconds = legs.mapNotNull { WalkRouteMapper.parseSeconds(it.duration) }
            // Anything but two legs is not the layout the detour math needs: the caller falls back to an estimate.
            AlongHit(place, if (legs.size == 2 && seconds.size == 2) seconds else emptyList())
        }.distinctBy { it.place.id }
    }

    /** Autocomplete. Pass the same [sessionToken] for all keystrokes of one search and to [details] afterwards. */
    suspend fun autocomplete(
        input: String,
        sessionToken: String,
        bias: LocationBias? = null,
        /** The user's position: Places then returns `distanceMeters` per suggestion. */
        origin: LatLng? = null,
    ): List<PlaceSuggestion> {
        val body = AutocompleteRequest(
            input = input,
            sessionToken = sessionToken,
            locationBias = bias?.toDto(),
            origin = origin?.let { LatLngDto(it.lat, it.lng) },
        )
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addEncodedPathSegments("v1/places:autocomplete").build())
            .header(FIELD_MASK_HEADER, PlacesFieldMasks.AUTOCOMPLETE)
            .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        // LazyRow keys are place ids: a repeated id would crash the list, so duplicates are dropped here.
        return execute<AutocompleteResponse>(request).suggestions.mapNotNull { it.toSuggestion() }.distinctBy { it.placeId }
    }

    /** Place Details with the full place-sheet field mask. */
    suspend fun details(placeId: String, sessionToken: String? = null): Place = details(placeId, sessionToken, PlacesFieldMasks.DETAILS)

    /** Name, address and position of a saved place ([PlacesFieldMasks.SUMMARY]). */
    suspend fun summary(placeId: String): Place = details(placeId, null, PlacesFieldMasks.SUMMARY)

    private suspend fun details(placeId: String, sessionToken: String?, fieldMask: String): Place {
        val url = baseUrl.newBuilder()
            .addPathSegment("v1")
            .addPathSegment("places")
            .addPathSegment(placeId)
            .addQueryParameter("languageCode", AppLanguage.GOOGLE_LANGUAGE_CODE)
            .addQueryParameter("regionCode", AppLanguage.GOOGLE_REGION_CODE)
            .apply { if (sessionToken != null) addQueryParameter("sessionToken", sessionToken) }
            .build()
        val request = Request.Builder().url(url).header(FIELD_MASK_HEADER, fieldMask).get().build()
        val dto = execute<PlaceDto>(request)
        return dto.toPlace() ?: throw GoogleApiException(200, null, "Place $placeId has no location")
    }

    /** URL of a photo (`places/…/photos/…`) at most [maxWidthPx] wide. The key header is added by the interceptor. */
    fun photoUrl(photoName: String, maxWidthPx: Int = 800): String =
        baseUrl.newBuilder()
            .addPathSegment("v1")
            .addEncodedPathSegments("$photoName/media")
            .addQueryParameter("maxWidthPx", maxWidthPx.toString())
            .build()
            .toString()

    private suspend inline fun <reified T> execute(request: Request): T {
        client.newCall(request).await().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) throw response.toException(text)
            return try {
                json.decodeFromString<T>(text)
            } catch (e: IllegalArgumentException) {
                // SerializationException is an IllegalArgumentException. A body of an unexpected shape must surface as an
                // API error (an IOException the callers handle), not crash the app from a ViewModel coroutine.
                throw GoogleApiException(response.code, null, "unexpected response: ${e.message.orEmpty().take(160)}")
            }
        }
    }

    private fun Response.toException(body: String): GoogleApiException {
        val err = runCatching { json.decodeFromString<GoogleErrorEnvelope>(body).error }.getOrNull()
        return GoogleApiException(code, err?.status, err?.message ?: message.ifBlank { body.take(200) })
    }

    private fun LocationBias.toDto() =
        LocationBiasDto(CircleDto(LatLngDto(center.lat, center.lng), radiusMeters.coerceIn(0.0, MAX_BIAS_RADIUS_M)))

    private fun GeoBounds.toDto() =
        LocationRestrictionDto(RectangleDto(LatLngDto(southWest.lat, southWest.lng), LatLngDto(northEast.lat, northEast.lng)))

    companion object {
        const val DEFAULT_BASE_URL = "https://places.googleapis.com/"
        const val FIELD_MASK_HEADER = "X-Goog-FieldMask"
        const val MAX_BIAS_RADIUS_M = 50_000.0
        const val MAX_ALONG_POINTS = 150
        const val ALONG_TOLERANCE_M = 10.0
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

/** Circle used to bias (not restrict) results. */
data class LocationBias(val center: LatLng, val radiusMeters: Double)

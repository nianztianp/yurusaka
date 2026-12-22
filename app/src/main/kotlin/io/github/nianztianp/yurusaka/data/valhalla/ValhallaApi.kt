package io.github.nianztianp.yurusaka.data.valhalla

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.route.walk.RequestThrottle
import io.github.nianztianp.yurusaka.data.google.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.ZonedDateTime

/** A non-2xx answer (or a body without a route) from Valhalla. */
class ValhallaException(val code: Int, message: String) : Exception(message)

/**
 * One extra walking candidate from a Valhalla server (OpenStreetMap data), `docs/HILLS.md`. **Off unless the user enters a
 * server URL in Settings** ([baseUrl] returns null otherwise): public demo servers such as FOSSGIS ask apps not to
 * hard-code their URL. We still keep to the FOSSGIS rules for any server: at most one request per second ([throttle]), a
 * real User-Agent ([userAgent]), 「© OpenStreetMap contributors」 where the route is shown (ODbL), no heavy use; the
 * service may stop at any time, so the caller treats every failure as "no extra route". Goes through the shared OkHttp
 * client, so the request log sees the call.
 */
class ValhallaApi(
    private val client: Call.Factory,
    private val json: Json,
    private val baseUrl: () -> HttpUrl?,
    private val userAgent: String,
    private val throttle: RequestThrottle = RequestThrottle(MIN_INTERVAL_MS),
) {
    /** A server URL is set. */
    val enabled: Boolean get() = baseUrl() != null

    fun buildRequest(
        from: LatLng,
        to: LatLng,
        url: HttpUrl,
        pedestrian: ValhallaPedestrianOptions = ValhallaPedestrianOptions(),
    ): Request {
        val body = ValhallaRequest(
            listOf(ValhallaLocation(from.lat, from.lng), ValhallaLocation(to.lat, to.lng)),
            costingOptions = ValhallaCostingOptions(pedestrian),
        )
        return Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .post(json.encodeToString(body).toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    /**
     * The pedestrian route with `use_hills = 0` from [from] to [to], or null when no server is set or Valhalla finds
     * none. Throws on failure. [pedestrian] adds the stairs option ([ValhallaCosting]).
     */
    suspend fun walk(
        from: LatLng,
        to: LatLng,
        departAt: ZonedDateTime,
        pedestrian: ValhallaPedestrianOptions = ValhallaPedestrianOptions(),
    ): Route? {
        val url = baseUrl() ?: return null
        throttle.acquire()
        client.newCall(buildRequest(from, to, url, pedestrian)).await().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                val err = runCatching { json.decodeFromString<ValhallaError>(text).error }.getOrNull()
                throw ValhallaException(response.code, err ?: response.message.ifBlank { text.take(200) })
            }
            val parsed = try {
                json.decodeFromString<ValhallaResponse>(text)
            } catch (e: IllegalArgumentException) {
                throw ValhallaException(response.code, "unexpected response: ${e.message.orEmpty().take(160)}")
            }
            return ValhallaRouteMapper.map(parsed, from, to, departAt)
        }
    }

    companion object {
        /** The public server allows one request per second. */
        const val MIN_INTERVAL_MS = 1_000L
        /** The route is mapped from Valhalla's answer; the card shows this credit next to it. */
        const val ATTRIBUTION = "© OpenStreetMap contributors"
        fun userAgent(versionName: String) = "Yurusaka/$versionName (+https://github.com/nianztianp/yurusaka)"
        /** The URL typed in Settings as an [HttpUrl], or null when blank or not an http(s) URL. */
        fun parseUrl(text: String): HttpUrl? = text.trim().takeIf { it.isNotEmpty() }?.toHttpUrlOrNull()
            ?.takeIf { it.scheme == "https" || it.scheme == "http" }
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

package io.github.nianztianp.yurusaka.data

import kotlinx.serialization.json.Json

/**
 * The one [Json] configuration of the REST clients (Places, Routes, Valhalla, GitHub).
 *
 *  - `ignoreUnknownKeys`: the APIs add fields all the time;
 *  - `coerceInputValues`: a `null` for a field that has a default (`"links": null`, `"types": null`) becomes the
 *    default instead of failing the whole response;
 *  - `explicitNulls = false`: absent and `null` are the same for nullable fields, and nulls aren't written;
 *  - `encodeDefaults`: the request DTOs carry `languageCode=ja` / `regionCode=JP` as defaults and they must be sent
 *    (design G2, §7.3).
 */
object ApiJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }
}

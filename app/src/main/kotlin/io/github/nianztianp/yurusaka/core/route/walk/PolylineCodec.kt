package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlin.math.roundToInt

/**
 * Google's encoded polyline algorithm, as returned by the Routes API `encodedPolyline` (precision 5, the default) and by
 * Valhalla's `shape` (precision 6, `docs/HILLS.md` "0.4.0").
 */
object PolylineCodec {

    fun decode(encoded: String, precision: Int = 5): List<LatLng> {
        val scale = Math.pow(10.0, precision.toDouble())
        val out = ArrayList<LatLng>()
        var index = 0
        var lat = 0
        var lng = 0
        while (index < encoded.length) {
            var shift = 0
            var result = 0
            var b: Int
            do {
                if (index >= encoded.length) return out
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            lat += if (result and 1 != 0) (result shr 1).inv() else result shr 1

            shift = 0
            result = 0
            do {
                if (index >= encoded.length) return out
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            lng += if (result and 1 != 0) (result shr 1).inv() else result shr 1

            out += LatLng(lat / scale, lng / scale)
        }
        return out
    }

    /** Inverse of [decode]; used by tests and fixtures. */
    fun encode(points: List<LatLng>, precision: Int = 5): String {
        val scale = Math.pow(10.0, precision.toDouble())
        val sb = StringBuilder()
        var pLat = 0
        var pLng = 0
        for (p in points) {
            val lat = (p.lat * scale).roundToInt()
            val lng = (p.lng * scale).roundToInt()
            encodeValue(lat - pLat, sb)
            encodeValue(lng - pLng, sb)
            pLat = lat
            pLng = lng
        }
        return sb.toString()
    }

    private fun encodeValue(value: Int, sb: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            sb.append((((v and 0x1f) or 0x20) + 63).toChar())
            v = v shr 5
        }
        sb.append((v + 63).toChar())
    }
}

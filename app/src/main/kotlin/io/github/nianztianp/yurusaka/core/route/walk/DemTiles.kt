package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** One 国土地理院 標高タイル layer (PNG). [maxZoom] is the zoom the layer has data at. */
enum class DemLayer(val path: String, val maxZoom: Int) {
    /** 5 m mesh from airborne laser scanning: most of the cities. */
    DEM5A("dem5a_png", 15),
    /** 5 m mesh from photogrammetry. */
    DEM5B("dem5b_png", 15),
    /** 10 m mesh: the whole country. */
    DEM10B("dem_png", 14),
    ;

    fun url(tile: DemTile): String = "https://cyberjapandata.gsi.go.jp/xyz/$path/${tile.z}/${tile.x}/${tile.y}.png"
}

data class DemTile(val z: Int, val x: Int, val y: Int)

/** A pixel of a tile (0–255 on each axis). */
data class DemPixel(val tile: DemTile, val px: Int, val py: Int)

/**
 * Tile math and pixel decoding of the 国土地理院 標高タイル (https://maps.gsi.go.jp/development/demtile.html):
 * Web Mercator XYZ tiles of 256×256 px; a pixel's height is `(R·2¹⁶ + G·2⁸ + B) × 0.01 m`, values ≥ 2²³ are negative
 * (two's complement), and `(128, 0, 0)` means no data.
 */
object DemTiles {
    const val TILE_PX = 256

    fun pixelOf(p: LatLng, z: Int): DemPixel {
        val n = (1 shl z).toDouble()
        val x = (p.lng + 180.0) / 360.0 * n
        val latRad = Math.toRadians(p.lat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        val tx = floor(x).toInt()
        val ty = floor(y).toInt()
        val px = ((x - tx) * TILE_PX).toInt().coerceIn(0, TILE_PX - 1)
        val py = ((y - ty) * TILE_PX).toInt().coerceIn(0, TILE_PX - 1)
        return DemPixel(DemTile(z, tx, ty), px, py)
    }

    /** Height in metres of an `0xRRGGBB` pixel (alpha ignored); null for "no data". */
    fun heightOf(rgb: Int): Double? {
        val v = rgb and 0xFFFFFF
        if (v == NO_DATA) return null
        val signed = if (v >= 0x800000) v - 0x1000000 else v
        return signed * 0.01
    }

    private const val NO_DATA = 0x800000
}

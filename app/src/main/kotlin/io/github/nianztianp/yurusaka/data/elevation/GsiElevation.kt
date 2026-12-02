package io.github.nianztianp.yurusaka.data.elevation

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.route.walk.DemLayer
import io.github.nianztianp.yurusaka.core.route.walk.DemTile
import io.github.nianztianp.yurusaka.core.route.walk.DemTiles
import io.github.nianztianp.yurusaka.core.route.walk.ElevationSource
import io.github.nianztianp.yurusaka.data.google.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ground heights from the 国土地理院 標高タイル (free, no key; 出典: 国土地理院). For each point the 5 m laser mesh
 * (DEM5A) is tried first, then DEM5B, then the nationwide 10 m mesh. Tiles are static, so the PNGs are kept in the
 * cache directory (a missing tile is remembered too) and decoded tiles in memory. 国土地理院 tiles are open data (公共データ利用規約 / PDL1.0): caching is fine; the credit is shown with every slope.
 */
@Singleton
class GsiElevation @Inject constructor(
    private val client: OkHttpClient,
    @ApplicationContext context: Context,
) : ElevationSource {

    private val dir = File(context.cacheDir, "gsi-dem")
    private val decoded = LruCache<String, FloatArray>(MEMORY_TILES)
    private val fetches = Semaphore(PARALLEL_FETCHES)

    override suspend fun heights(points: List<LatLng>): List<Double?> = coroutineScope {
        val result = arrayOfNulls<Double>(points.size)
        var pending = points.indices.toList()
        for (layer in DemLayer.entries) {
            if (pending.isEmpty()) break
            val pixels = pending.associateWith { DemTiles.pixelOf(points[it], layer.maxZoom) }
            val tiles = pixels.values.map { it.tile }.distinct()
                .map { t -> async { t to tile(layer, t) } }.awaitAll().toMap()
            pending = pending.filter { i ->
                val px = pixels.getValue(i)
                val h = tiles[px.tile]?.get(px.py * DemTiles.TILE_PX + px.px)?.takeUnless { it.isNaN() }
                if (h != null) result[i] = h.toDouble()
                h == null
            }
        }
        result.toList()
    }

    /** Heights of one tile (NaN = no data), or null when the layer has no tile there. */
    private suspend fun tile(layer: DemLayer, t: DemTile): FloatArray? {
        val key = "${layer.path}/${t.z}_${t.x}_${t.y}"
        decoded.get(key)?.let { return it }
        val png = File(dir, "$key.png")
        val none = File(dir, "$key.none")
        val bytes = withContext(Dispatchers.IO) {
            when {
                png.isFile -> png.readBytes()
                none.isFile -> null
                else -> download(layer, t, png, none)
            }
        } ?: return null
        val heights = decode(bytes) ?: return null
        decoded.put(key, heights)
        return heights
    }

    private suspend fun download(layer: DemLayer, t: DemTile, png: File, none: File): ByteArray? = fetches.withPermit {
        val request = Request.Builder().url(layer.url(t)).build()
        client.newCall(request).await().use { response ->
            if (response.code == 404) {
                none.parentFile?.mkdirs()
                none.createNewFile()
                return@withPermit null
            }
            if (!response.isSuccessful) throw IOException("GSI DEM ${response.code}")
            val bytes = response.body.bytes()
            png.parentFile?.mkdirs()
            png.writeBytes(bytes)
            trimDiskCache()
            bytes
        }
    }

    private fun decode(bytes: ByteArray): FloatArray? {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val n = DemTiles.TILE_PX
        if (bitmap.width != n || bitmap.height != n) return null
        val pixels = IntArray(n * n)
        bitmap.getPixels(pixels, 0, n, 0, 0, n, n)
        bitmap.recycle()
        return FloatArray(n * n) { i -> DemTiles.heightOf(pixels[i])?.toFloat() ?: Float.NaN }
    }

    /** Keeps the PNG cache under [MAX_DISK_BYTES], dropping the oldest tiles first. */
    private fun trimDiskCache() {
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        var total = files.sumOf { it.length() }
        if (total <= MAX_DISK_BYTES) return
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_DISK_BYTES * 3 / 4) break
            total -= f.length()
            f.delete()
        }
    }

    private companion object {
        /** A decoded tile is 256 KB. */
        const val MEMORY_TILES = 24
        const val PARALLEL_FETCHES = 4
        const val MAX_DISK_BYTES = 40L * 1024 * 1024
    }
}

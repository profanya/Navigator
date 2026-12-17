/*
 * Navigator - Android навигатор
 * Copyright (C) 2026 Profanya
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.example.navigator.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * Скачивает тайлы вокруг координаты в фоне и кладёт в filesDir/tiles.
 * Zoom 12-16, прямоугольник ±deltaDeg.
 */
class RegionDownloader(private val ctx: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val prefs = ctx.getSharedPreferences("region", Context.MODE_PRIVATE)
    private val tilesDir = File(ctx.filesDir, "tiles")
    private val servers = listOf(
        "https://tile.openstreetmap.org",
        "https://a.tile.openstreetmap.org",
        "https://b.tile.openstreetmap.org",
        "https://c.tile.openstreetmap.org"
    )

    /** Скачиваем регион вокруг точки. Возвращает количество скачанных тайлов. */
    suspend fun downloadAround(
        lat: Double, lon: Double,
        deltaDeg: Double = 0.15,   // ±0.15° ≈ ±16 км
        minZoom: Int = 12,
        maxZoom: Int = 16,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {

        // Уже скачано?
        val savedLat = prefs.getFloat("lat", 0f).toDouble()
        val savedLon = prefs.getFloat("lon", 0f).toDouble()
        val savedDelta = prefs.getFloat("delta", 0f).toDouble()
        if (savedLat != 0.0 && savedLon != 0.0 && savedDelta > 0.0) {
            if (kotlin.math.abs(lat - savedLat) < savedDelta * 0.7 &&
                kotlin.math.abs(lon - savedLon) < savedDelta * 0.7) {
                Log.d("RegionDL", "Регион уже скачан: $savedLat,$savedLon")
                return@withContext 0
            }
        }

        // Считаем какие тайлы нужны
        val tiles = mutableListOf<Triple<Int, Int, Int>>()
        for (z in minZoom..maxZoom) {
            val (x1, y1) = latLonToTile(lat + deltaDeg, lon - deltaDeg, z)
            val (x2, y2) = latLonToTile(lat - deltaDeg, lon + deltaDeg, z)
            val xs = minOf(x1, x2)..maxOf(x1, x2)
            val ys = minOf(y1, y2)..maxOf(y1, y2)
            for (x in xs) for (y in ys) tiles.add(Triple(z, x, y))
        }

        Log.d("RegionDL", "Начинаю скачивание ${tiles.size} тайлов")
        RegionState.start(tiles.size)
        var done = 0
        var downloaded = 0

        for ((z, x, y) in tiles) {
            if (RegionState.cancelled) { Log.d("RegionDL", "cancelled by user"); break }
            val f = File(tilesDir, "$z/$x/$y.png")
            if (f.exists() && f.length() > 200) { done++; continue }

            var ok = false
            for (base in servers) {
                try {
                    val url = "$base/$z/$x/$y.png"
                    val req = Request.Builder().url(url)
                        .header("User-Agent", "NavigatorApp/2.0 (Android; +https://nav.example)")
                        .build()
                    val bytes = client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) null else resp.body?.bytes()
                    }
                    if (bytes != null && bytes.size > 200) {
                        f.parentFile?.mkdirs()
                        f.writeBytes(bytes)
                        downloaded++
                        ok = true
                        break
                    }
                } catch (_: Exception) {}
            }
            done++
            RegionState.progress(done)
            if (done % 20 == 0) onProgress(done, tiles.size)
        }

        // Сохраняем регион
        prefs.edit()
            .putFloat("lat", lat.toFloat())
            .putFloat("lon", lon.toFloat())
            .putFloat("delta", deltaDeg.toFloat())
            .putLong("updated", System.currentTimeMillis())
            .putInt("tiles", downloaded)
            .apply()

        RegionState.progress(tiles.size)
        RegionState.finish()
        onProgress(tiles.size, tiles.size)
        Log.d("RegionDL", "Скачано $downloaded новых тайлов из ${tiles.size}")
        downloaded
    }

    fun hasRegion(): Boolean {
        val lat = prefs.getFloat("lat", 0f).toDouble()
        return lat != 0.0
    }

    fun lastUpdated(): Long = prefs.getLong("updated", 0L)
    fun lastTilesCount(): Int = prefs.getInt("tiles", 0)

    private fun latLonToTile(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val n = 2.0.pow(zoom)
        val x = ((lon + 180.0) / 360.0 * n).toInt()
        val latRad = Math.toRadians(lat)
        val y = ((1.0 - ln(tan(latRad) + 1.0 / kotlin.math.cos(latRad)) / Math.PI) / 2.0 * n).toInt()
        return x to y
    }
}

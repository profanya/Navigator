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
 * Скачивает все тайлы вдоль маршрута — чтобы можно было ехать офлайн.
 * Zoom 12..16 (от обзорного до детального).
 */
class TilePrefetcher(private val ctx: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val tilesDir = File(ctx.filesDir, "tiles").apply { if (!exists()) mkdirs() }
    private val servers = listOf(
        "https://tile.openstreetmap.org",
        "https://a.tile.openstreetmap.org",
        "https://b.tile.openstreetmap.org"
    )

    /**
     * Скачивает тайлы вдоль маршрута.
     * @param points геометрия маршрута
     * @param onProgress вызывается периодически (done, total)
     */
    suspend fun prefetchRoute(
        points: List<LatLon>,
        minZoom: Int = 12,
        maxZoom: Int = 16,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (points.size < 2) return@withContext
        val t0 = System.currentTimeMillis()

        // Собираем список нужных тайлов (zoom + x + y)
        val needed = mutableSetOf<Triple<Int, Int, Int>>()
        val sampledPoints = if (points.size > 500) {
            val step = points.size / 500
            points.filterIndexed { i, _ -> i % step == 0 }
        } else points

        for (z in minZoom..maxZoom) {
            for (p in sampledPoints) {
                val (tx, ty) = latLonToTile(p.lat, p.lon, z)
                // ±1 тайл для покрытия
                for (dx in -1..1) for (dy in -1..1) {
                    needed.add(Triple(z, tx + dx, ty + dy))
                }
            }
        }

        val total = needed.size
        Log.d("TilePrefetch", "Нужно скачать $total тайлов (zoom $minZoom..$maxZoom)")

        var done = 0
        var downloaded = 0
        var skipped = 0

        for ((z, x, y) in needed) {
            val file = File(tilesDir, "$z/$x/$y.png")
            if (file.exists() && file.length() > 200) {
                skipped++
                done++
                if (done % 20 == 0) onProgress(done, total)
                continue
            }
            // Скачиваем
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
                        file.parentFile?.mkdirs()
                        file.writeBytes(bytes)
                        downloaded++
                        ok = true
                        break
                    }
                } catch (_: Exception) {}
            }
            done++
            if (done % 10 == 0) onProgress(done, total)
        }

        onProgress(total, total)
        Log.d("TilePrefetch", "Готово: скачано $downloaded, уже было $skipped, всего $total за ${System.currentTimeMillis() - t0}ms")
    }

    /** Скачано ли уже достаточно тайлов для этой области? */
    fun hasTilesAround(lat: Double, lon: Double, zoom: Int = 15, radius: Int = 3): Boolean {
        val (cx, cy) = latLonToTile(lat, lon, zoom)
        var count = 0
        for (dx in -radius..radius) for (dy in -radius..radius) {
            val f = File(tilesDir, "$zoom/${cx+dx}/${cy+dy}.png")
            if (f.exists() && f.length() > 200) count++
        }
        val total = (radius * 2 + 1) * (radius * 2 + 1)
        return count > total / 2  // больше половины есть
    }

    private fun latLonToTile(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val n = 2.0.pow(zoom)
        val x = ((lon + 180.0) / 360.0 * n).toInt()
        val latRad = Math.toRadians(lat)
        val y = ((1.0 - ln(tan(latRad) + 1.0 / kotlin.math.cos(latRad)) / Math.PI) / 2.0 * n).toInt()
        return x to y
    }
}

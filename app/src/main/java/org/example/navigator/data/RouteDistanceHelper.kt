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

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Считает ДЛИНУ МАРШРУТА (не по прямой!) от точки до нескольких целей.
 * Использует OSRM. Результаты кэшируются в памяти.
 *
 * Пример:
 *   val dists = RouteDistanceHelper.distancesFrom(userLat, userLon, listOf(
 *       45.05 to 41.98, 44.78 to 44.16, ...
 *   ))
 *   dists[0]?.meters // длина по дорогам
 */
object RouteDistanceHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private const val OSRM = "https://router.project-osrm.org"
    private val cache = ConcurrentHashMap<String, RouteDistance>()
    private val mutex = Mutex()

    data class RouteDistance(
        val meters: Double,
        val durationSeconds: Double,
        val viaRoute: Boolean      // true = по дорогам, false = не удалось, вернули по прямой
    )

    /**
     * Считает длины маршрутов от (fromLat, fromLon) до каждой цели.
     * Возвращает список в том же порядке, что и входной. null — ошибка для этой точки.
     *
     * @param maxConcurrent одновременных запросов (OSRM public принимает ~1/сек, но кэш спасает)
     */
    suspend fun distancesFrom(
        fromLat: Double, fromLon: Double,
        targets: List<Pair<Double, Double>>,
        maxConcurrent: Int = 4
    ): List<RouteDistance?> = withContext(Dispatchers.IO) {
        if (targets.isEmpty()) return@withContext emptyList()
        val result = arrayOfNulls<RouteDistance>(targets.size)

        coroutineScope {
            // Разбиваем на группы по maxConcurrent
            targets.chunked(maxConcurrent).forEachIndexed { groupIdx, group ->
                val jobs = group.mapIndexed { i, (lat, lon) ->
                    async {
                        val idx = groupIdx * maxConcurrent + i
                        val key = cacheKey(fromLat, fromLon, lat, lon)
                        val cached = cache[key]
                        if (cached != null) {
                            result[idx] = cached
                            return@async
                        }
                        val r = try {
                            fetchDistance(fromLat, fromLon, lat, lon)
                        } catch (e: Exception) {
                            Log.w("RouteDist", "failed for $lat,$lon: ${e.message}")
                            null
                        }
                        if (r != null) {
                            if (cache.size > 500) cache.clear()
                            cache[key] = r
                            result[idx] = r
                        } else {
                            // fallback: прямая линия × 1.25 (грубая оценка)
                            val straight = haversine(fromLat, fromLon, lat, lon)
                            result[idx] = RouteDistance(straight * 1.25, straight * 1.25 / 13.9, false)
                        }
                    }
                }
                jobs.forEach { it.await() }
                // Небольшая задержка между группами — уважаем OSRM public
                kotlinx.coroutines.delay(150)
            }
        }
        result.toList()
    }

    private fun fetchDistance(
        fromLat: Double, fromLon: Double,
        toLat: Double, toLon: Double
    ): RouteDistance? {
        val url = "$OSRM/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat" +
                "?overview=false&steps=false&alternatives=false"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "NavigatorApp/2.0 (Android)")
            .build()
        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        } ?: return null
        val root = JSONObject(body)
        if (root.optString("code") != "Ok") return null
        val routes = root.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null
        val r = routes.getJSONObject(0)
        return RouteDistance(
            meters = r.getDouble("distance"),
            durationSeconds = r.getDouble("duration"),
            viaRoute = true
        )
    }

    private fun cacheKey(a: Double, b: Double, c: Double, d: Double): String =
        "%.3f_%.3f_%.3f_%.3f".format(a, b, c, d)

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat/2).let{it*it} +
                kotlin.math.cos(Math.toRadians(lat1)) *
                kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon/2).let{it*it}
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
    }

    /** Быстрая очистка кэша (например, при смене города). */
    suspend fun clearCache() = mutex.withLock {
        cache.clear()
    }
}
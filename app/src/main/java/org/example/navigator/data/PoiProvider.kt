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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class PoiPoint(val lat: Double, val lon: Double, val kind: PoiKind, val name: String)
enum class PoiKind { FUEL, SHOP, PHARMACY, CAFE, RESTAURANT, BANK, PARKING, HOTEL, SCHOOL, HOSPITAL, OTHER }

object PoiProvider {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchAlongRoute(ctx: Context, points: List<LatLon>): List<PoiPoint> = withContext(Dispatchers.IO) {
        if (points.isEmpty()) return@withContext emptyList()

        try {
            val store = org.example.navigator.data.offline.OfflineStore.getOrNull()
            if (store != null) {
                val out = mutableListOf<PoiPoint>()
                val seen = mutableSetOf<String>()
                val step = (points.size / 30).coerceAtLeast(1)
                var i = 0
                while (i < points.size) {
                    val p = points[i]
                    try {
                        store.poisNear(p.lat, p.lon, 0.01, 100).forEach { poi ->
                            val k = "${poi.name}_${poi.lat}_${poi.lon}"
                            if (seen.add(k)) {
                                val kind = when (poi.kind) {
                                    "fuel" -> PoiKind.FUEL
                                    "pharmacy" -> PoiKind.PHARMACY
                                    "restaurant" -> PoiKind.RESTAURANT
                                    "cafe" -> PoiKind.CAFE
                                    "parking" -> PoiKind.PARKING
                                    "bank" -> PoiKind.BANK
                                    "supermarket", "convenience" -> PoiKind.SHOP
                                    "hospital" -> PoiKind.HOSPITAL
                                    "school" -> PoiKind.SCHOOL
                                    else -> PoiKind.OTHER
                                }
                                out.add(PoiPoint(poi.lat, poi.lon, kind, poi.name.take(50)))
                            }
                        }
                    } catch (_: Throwable) {}
                    i += step
                }
                if (out.size >= 3) {
                    Log.d("PoiProvider", "OFFLINE: ${out.size} POIs")
                    return@withContext out
                }
            }
        } catch (_: Throwable) {}

        var minLat = points[0].lat; var maxLat = points[0].lat
        var minLon = points[0].lon; var maxLon = points[0].lon
        for (p in points) {
            if (p.lat < minLat) minLat = p.lat
            if (p.lat > maxLat) maxLat = p.lat
            if (p.lon < minLon) minLon = p.lon
            if (p.lon > maxLon) maxLon = p.lon
        }
        
        // Формат Nominatim: viewbox = left,top,right,bottom (lon,lat,lon,lat)
        val viewbox = "$minLon,$maxLat,$maxLon,$minLat"

        val categories = listOf(
            "АЗС" to PoiKind.FUEL,
            "Аптека" to PoiKind.PHARMACY,
            "Супермаркет" to PoiKind.SHOP,
            "Кафе" to PoiKind.CAFE,
            "Ресторан" to PoiKind.RESTAURANT,
            "Парковка" to PoiKind.PARKING
        )

        val allPois = mutableListOf<PoiPoint>()
        val seenNames = mutableSetOf<String>()

        for ((query, kind) in categories) {
            try {
                val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
                val url = "https://nominatim.openstreetmap.org/search?q=$encodedQuery&format=jsonv2&viewbox=$viewbox&bounded=1&limit=50"
                
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "NavigatorApp/2.0")
                    .build()
                
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w("PoiProvider", "HTTP ${resp.code} for $query")
                        return@use
                    }
                    val body = resp.body?.string() ?: return@use
                    val arr = JSONArray(body)
                    
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val lat = obj.getString("lat").toDoubleOrNull() ?: continue
                        val lon = obj.getString("lon").toDoubleOrNull() ?: continue
                        val displayName = obj.optString("display_name", "")
                        
                        // Берем только первую часть названия (до запятой)
                        val shortName = displayName.split(",").firstOrNull()?.trim() ?: continue
                        if (shortName.isEmpty()) continue
                        
                        // Пропускаем дубликаты
                        if (!seenNames.add(shortName)) continue
                        
                        allPois.add(PoiPoint(lat, lon, kind, shortName.take(50)))
                    }
                }
            } catch (e: Exception) {
                Log.e("PoiProvider", "Failed $query: ${e.message}")
            }
            delay(1000) // Лимит Nominatim: 1 запрос в секунду
        }
        
        Log.d("PoiProvider", "Parsed ${allPois.size} POIs total")
        allPois
    }
}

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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class HousePoint(
    val lat: Double,
    val lon: Double,
    val label: String,
    val isEntrance: Boolean
)

object HousesProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    private val servers = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    suspend fun fetchHouses(ctx: Context, points: List<LatLon>): List<HousePoint> = withContext(Dispatchers.IO) {
        if (points.size < 2) return@withContext emptyList()
        try {
            val segments = buildSegments(points)
            if (segments.isEmpty()) return@withContext emptyList()
            val dir = File(ctx.filesDir, "houses_cache")
            if (!dir.exists()) dir.mkdirs()
            val all = coroutineScope {
                val jobs = segments.map { seg ->
                    async {
                        val minLat = seg[0]
                        val minLon = seg[1]
                        val maxLat = seg[2]
                        val maxLon = seg[3]
                        val key = String.format("%.3f_%.3f_%.3f_%.3f", minLat, minLon, maxLat, maxLon)
                        val cacheFile = File(dir, key + ".json")
                        if (cacheFile.exists() && cacheFile.length() > 50L) {
                            try { return@async parse(cacheFile.readText()) } catch (_: Throwable) {}
                        }
                        val bbox = minLat.toString() + "," + minLon.toString() + "," + maxLat.toString() + "," + maxLon.toString()
                        val q = "[out:json][timeout:25];(" +
                            "node[\"entrance\"](" + bbox + ");" +
                            "way[\"building\"][\"addr:housenumber\"](" + bbox + ");" +
                            "node[\"addr:housenumber\"](" + bbox + ");" +
                            ");out body center 500;"
                        for (srv in servers) {
                            try {
                                val body = client.newCall(
                                    Request.Builder().url(srv)
                                        .post(FormBody.Builder().add("data", q).build())
                                        .header("User-Agent", "NavigatorApp/2.0")
                                        .build()
                                ).execute().use { if (it.isSuccessful) it.body?.string() else null } ?: continue
                                val json = JSONObject(body)
                                val els = json.optJSONArray("elements") ?: continue
                                val out = mutableListOf<HousePoint>()
                                for (i in 0 until els.length()) {
                                    val hp = parseOne(els.optJSONObject(i))
                                    if (hp != null) out.add(hp)
                                }
                                Log.d("HousesProvider", "seg " + key + " => " + out.size + " houses")
                                if (out.isNotEmpty()) {
                                    try { cacheFile.writeText(body) } catch (_: Throwable) {}
                                }
                                return@async out
                            } catch (e: Exception) {
                                Log.w("HousesProvider", "seg " + key + " " + srv + " fail: " + e.message)
                            }
                        }
                        emptyList()
                    }
                }
                jobs.map { it.await() }.flatten()
            }
            val dedup = all.distinctBy { it.lat.toString() + "_" + it.lon.toString() }
            Log.d("HousesProvider", "total unique: " + dedup.size + " (entrances: " + dedup.count { it.isEntrance } + ")")
            dedup
        } catch (e: Exception) {
            Log.e("HousesProvider", "fetch fail", e)
            emptyList()
        }
    }

    private fun buildSegments(points: List<LatLon>): List<Array<Double>> {
        if (points.size < 2) return emptyList()
        val out = mutableListOf<Array<Double>>()
        val step = (points.size / 6).coerceAtLeast(200)
        var i = 0
        while (i < points.size) {
            val j = (i + step).coerceAtMost(points.size - 1)
            var minLat = points[i].lat
            var maxLat = points[i].lat
            var minLon = points[i].lon
            var maxLon = points[i].lon
            for (k in i..j) {
                if (points[k].lat < minLat) minLat = points[k].lat
                if (points[k].lat > maxLat) maxLat = points[k].lat
                if (points[k].lon < minLon) minLon = points[k].lon
                if (points[k].lon > maxLon) maxLon = points[k].lon
            }
            minLat -= 0.008
            maxLat += 0.008
            minLon -= 0.008
            maxLon += 0.008
            out.add(arrayOf(minLat, minLon, maxLat, maxLon))
            if (j >= points.size - 1) break
            i = j
        }
        return out
    }

    private fun parse(raw: String): List<HousePoint> {
        try {
            val json = JSONObject(raw)
            val els = json.optJSONArray("elements") ?: return emptyList()
            val out = mutableListOf<HousePoint>()
            for (i in 0 until els.length()) {
                val hp = parseOne(els.optJSONObject(i))
                if (hp != null) out.add(hp)
            }
            return out
        } catch (_: Exception) { return emptyList() }
    }

    private fun parseOne(el: JSONObject?): HousePoint? {
        if (el == null) return null
        val tags = el.optJSONObject("tags") ?: return null
        val hasNum = tags.has("addr:housenumber")
        val isEnt = tags.has("entrance")
        if (!hasNum && !isEnt) return null
        val lat = if (el.has("lat")) el.getDouble("lat") else (el.optJSONObject("center")?.optDouble("lat", 0.0) ?: 0.0)
        val lon = if (el.has("lon")) el.getDouble("lon") else (el.optJSONObject("center")?.optDouble("lon", 0.0) ?: 0.0)
        if (lat == 0.0 && lon == 0.0) return null
        val num = tags.optString("addr:housenumber", "").trim()
        val label = when {
            isEnt && num.isNotBlank() -> "подъезд " + num
            isEnt -> "подъезд"
            num.isNotBlank() -> num
            else -> return null
        }
        return HousePoint(lat, lon, label, isEnt)
    }
}

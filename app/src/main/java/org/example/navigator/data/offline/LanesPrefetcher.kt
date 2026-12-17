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
package org.example.navigator.data.offline

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.example.navigator.data.LatLon
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Предзагрузка ВСЕХ turn:lanes для региона в LanesCache.
 * 8x8 = 64 ячейки, 5 серверов параллельно → ~1-2 мин → весь край в SQLite.
 * После этого enrich при построении маршрута — мгновенный (только SQLite).
 */
object LanesPrefetcher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    private val servers = listOf(
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter"
    )

    suspend fun downloadRegion(
        ctx: Context,
        south: Double, west: Double, north: Double, east: Double,
        grid: Int = 8,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        LanesCache.init(ctx)
        val cells = mutableListOf<Array<Double>>()
        for (i in 0 until grid) for (j in 0 until grid) {
            cells.add(arrayOf(
                south + (north - south) * i / grid,
                west  + (east - west)  * j / grid,
                south + (north - south) * (i + 1) / grid,
                west  + (east - west)  * (j + 1) / grid
            ))
        }
        val done = AtomicInteger(0)
        val total = cells.size
        Log.d("LanesPrefetch", "START: ${total} cells × ${servers.size} servers")
        val t0 = System.currentTimeMillis()

        coroutineScope {
            servers.mapIndexed { sIdx, srv ->
                async {
                    var idx = sIdx
                    while (idx < cells.size) {
                        val c = cells[idx]
                        try {
                            val added = fetchAndSave(ctx, srv, c[0], c[1], c[2], c[3])
                            Log.d("LanesPrefetch", "cell $idx @ ${srv.take(30)}: +$added ways")
                        } catch (e: Throwable) {
                            Log.e("LanesPrefetch", "cell $idx: ${e.message}")
                        }
                        onProgress(done.incrementAndGet(), total)
                        delay(400L)
                        idx += servers.size
                    }
                }
            }.forEach { it.await() }
        }

        val elapsed = (System.currentTimeMillis() - t0) / 1000.0
        val cnt = LanesCache.count()
        Log.d("LanesPrefetch", "DONE in ${"%.1f".format(elapsed)}s, total cache: $cnt ways")
        cnt
    }

    private fun fetchAndSave(ctx: Context, srv: String, s: Double, w: Double, n: Double, e: Double): Int {
        val bbox = "$s,$w,$n,$e"
        val q = "[out:json][timeout:90];" +
            "(way[\"turn:lanes\"]($bbox);" +
            "way[\"turn:lanes:forward\"]($bbox);" +
            "way[\"turn:lanes:backward\"]($bbox););" +
            "out body geom;"
        val resp = client.newCall(
            Request.Builder().url(srv)
                .post(FormBody.Builder().add("data", q).build())
                .header("User-Agent", "NavLanesPrefetch/1.0")
                .build()
        ).execute().use { r -> if (r.isSuccessful) r.body?.string() else null } ?: return 0
        if (!resp.trimStart().startsWith("{")) return 0
        val json = JSONObject(resp)
        val els = json.optJSONArray("elements") ?: return 0
        var added = 0
        for (i in 0 until els.length()) {
            try {
                val el = els.getJSONObject(i)
                if (el.optString("type") != "way") continue
                val tags = el.optJSONObject("tags") ?: continue
                val geom = el.optJSONArray("geometry") ?: continue
                if (geom.length() < 2) continue
                val pts = mutableListOf<LatLon>()
                for (j in 0 until geom.length()) {
                    val g = geom.getJSONObject(j)
                    pts.add(LatLon(g.getDouble("lat"), g.getDouble("lon")))
                }
                val id = el.optLong("id", 0L)
                val tl = tags.optString("turn:lanes", "")
                val tf = tags.optString("turn:lanes:forward", "")
                val tb = tags.optString("turn:lanes:backward", "")
                if (tl.isBlank() && tf.isBlank() && tb.isBlank()) continue
                LanesCache.put(ctx, id,
                    tags.optString("name", ""), tags.optString("highway", ""),
                    tags.optString("lanes", "0").toIntOrNull() ?: 0,
                    tl, tf, tb, pts)
                added++
            } catch (_: Throwable) {}
        }
        return added
    }
}
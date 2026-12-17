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
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object KraiDownloader {
    private const val SOUTH = 44.0
    private const val WEST  = 40.8
    private const val NORTH = 46.4
    private const val EAST  = 45.5
    private const val GRID  = 6

    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).callTimeout(150, TimeUnit.SECONDS).build()

    private val servers = listOf(
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.osm.jp/api/interpreter"
    )

    data class Cell(val south: Double, val west: Double, val north: Double, val east: Double)

    suspend fun downloadAll(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val store = OfflineStore.get(ctx)
        val db = store.writableDatabase
        val cells = mutableListOf<Cell>()
        for (i in 0 until GRID) for (j in 0 until GRID) cells.add(Cell(
            SOUTH + (NORTH - SOUTH) * i / GRID,
            WEST  + (EAST - WEST)  * j / GRID,
            SOUTH + (NORTH - SOUTH) * (i + 1) / GRID,
            WEST  + (EAST - WEST)  * (j + 1) / GRID
        ))
        OfflineState.start(cells.size)
        val done = AtomicInteger(0)
        val t0 = System.currentTimeMillis()
        Log.d("KraiDL", "START: ${cells.size} cells × ${servers.size} servers")
        coroutineScope {
            servers.mapIndexed { srvIdx, _ ->
                launch {
                    var idx = srvIdx
                    while (idx < cells.size) {
                        if (OfflineState.cancelled) return@launch
                        val cell = cells[idx]
                        try {
                            OfflineState.setPhase("Ячейка ${idx+1}/${cells.size}")
                            val poiD = async { queryCell(cell, QueryType.POI) }
                            val grD  = async { queryCell(cell, QueryType.GRAPH) }
                            val poi  = poiD.await()
                            val gra  = grD.await()
                            if (poi != null) {
                                val (p, a, e) = parseCell(store, db, poi)
                                Log.d("KraiDL", "cell $idx: $p POI + $a addr + $e entr")
                            }
                            if (gra != null) parseGraphCell(gra)
                        } catch (ex: Throwable) { Log.e("KraiDL", "cell $idx: ${ex.message}") }
                        OfflineState.progress(done.incrementAndGet())
                        delay(1000L)
                        idx += servers.size
                    }
                }
            }.forEach { it.join() }
        }
        Log.d("KraiDL", "DONE in ${"%.1f".format((System.currentTimeMillis()-t0)/1000.0)}s")
        OfflineState.finish()
        true
    }

    private enum class QueryType { POI, GRAPH }

    private fun queryCell(c: Cell, type: QueryType): JSONObject? {
        val bbox = "${c.south},${c.west},${c.north},${c.east}"
        val q = when (type) {
            QueryType.POI -> "[out:json][timeout:180];" +
                "(way[\"amenity\"~\"fuel|pharmacy|restaurant|cafe|fast_food|bar|pub|bank|atm|hospital|clinic|doctors|dentist|veterinary|school|university|college|kindergarten|parking|library|post_office|townhall|police|fire_station|place_of_worship|theatre|cinema|marketplace\"]($bbox);" +
                "way[\"shop\"]($bbox);" +
                "way[\"tourism\"]($bbox);" +
                "way[\"healthcare\"]($bbox);" +
                "way[\"building\"][\"addr:housenumber\"]($bbox);" +
                "node[\"amenity\"~\"fuel|pharmacy|restaurant|cafe|fast_food|bar|pub|bank|atm|hospital|clinic|doctors|dentist|veterinary|school|university|college|kindergarten|parking|library|post_office|townhall|police|fire_station|place_of_worship|theatre|cinema|marketplace\"]($bbox);" +
                "node[\"shop\"]($bbox);" +
                "node[\"tourism\"]($bbox);" +
                "node[\"healthcare\"]($bbox);" +
                "node[\"entrance\"]($bbox);" +
                "node[\"addr:flats\"]($bbox);" +
                "way[\"addr:housenumber\"]($bbox);" +
                "node[\"addr:housenumber\"]($bbox);" +
                ");out tags center;"
            QueryType.GRAPH -> "[out:json][timeout:120];" +
                "way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)\$\"]($bbox);" +
                "out body geom;"
        }
        for (srv in servers) {
            try {
                val resp = client.newCall(Request.Builder().url(srv).post(FormBody.Builder().add("data", q).build()).header("User-Agent", "NavigatorOffline/2.1").build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
                if (resp != null && resp.trimStart().startsWith("{")) return JSONObject(resp)
            } catch (ex: Throwable) { Log.w("KraiDL", "$srv ${type.name}: ${ex.message}") }
        }
        return null
    }

    private fun parseCell(store: OfflineStore, db: SQLiteDatabase, json: JSONObject): Triple<Int, Int, Int> {
        val els = json.optJSONArray("elements") ?: return Triple(0, 0, 0)
        var p = 0; var a = 0; var e = 0
        db.beginTransaction()
        try {
            for (i in 0 until els.length()) {
                val el = els.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val id = el.optLong("id", 0)
                val lat = if (el.has("lat")) el.getDouble("lat") else el.optJSONObject("center")?.optDouble("lat") ?: continue
                val lon = if (el.has("lon")) el.getDouble("lon") else el.optJSONObject("center")?.optDouble("lon") ?: continue
                val amenity = tags.optString("amenity", "")
                val shop = tags.optString("shop", "")
                val tourism = tags.optString("tourism", "")
                val healthcare = tags.optString("healthcare", "")
                val house = tags.optString("addr:housenumber", "")
                val street = tags.optString("addr:street", "")
                val entrance = tags.optString("entrance", "")
                val flats = tags.optString("addr:flats", "")
                val name = tags.optString("name", "")
                when {
                    entrance.isNotBlank() && house.isNotBlank() -> {
                        val suffix = if (entrance != "yes" && entrance != "main") "$house, подъезд $entrance" else "$house, подъезд"
                        store.insertAddress(db, id, street, suffix, lat, lon); e++
                    }
                    flats.isNotBlank() && house.isNotBlank() -> {
                        store.insertAddress(db, id, street, "$house, кв. $flats", lat, lon); e++
                    }
                    amenity.isNotBlank() || shop.isNotBlank() || tourism.isNotBlank() || healthcare.isNotBlank() -> {
                        val kind = amenity.ifBlank { shop.ifBlank { tourism.ifBlank { healthcare } } }
                        store.insertPoi(db, id, name, lat, lon, kind, tags.toString()); p++
                    }
                    house.isNotBlank() -> {
                        store.insertAddress(db, id, street, house, lat, lon); a++
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return Triple(p, a, e)
    }

    private fun parseGraphCell(json: JSONObject) {
        val gs = RoadGraphStore.getOrNull() ?: return
        val els = json.optJSONArray("elements") ?: return
        val nodes = mutableMapOf<Long, Pair<Double, Double>>()
        val ways = mutableListOf<RoadGraphStore.WayInfo>()
        val edges = mutableListOf<Triple<Long, RoadGraphStore.Edge, Long>>()
        for (i in 0 until els.length()) {
            val el = els.optJSONObject(i) ?: continue
            val type = el.optString("type", "")
            val id = el.optLong("id", 0)
            if (type == "node") {
                val lat = el.optDouble("lat", Double.NaN); val lon = el.optDouble("lon", Double.NaN)
                if (!lat.isNaN() && !lon.isNaN()) nodes[id] = lat to lon
            } else if (type == "way") {
                val tags = el.optJSONObject("tags") ?: continue
                val highway = tags.optString("highway", ""); if (highway.isBlank()) continue
                val name = tags.optString("name", "")
                val oneway = tags.optString("oneway", "") in listOf("yes","1","true","-1")
                val nids = el.optJSONArray("nodes") ?: continue
                val geom = el.optJSONArray("geometry") ?: continue
                ways.add(RoadGraphStore.WayInfo(id, name, highway, oneway))
                for (j in 0 until minOf(nids.length() - 1, geom.length() - 1)) {
                    val aId = nids.getLong(j); val bId = nids.getLong(j + 1)
                    val aP = geom.getJSONObject(j); val bP = geom.getJSONObject(j + 1)
                    val aLat = aP.getDouble("lat"); val aLon = aP.getDouble("lon")
                    val bLat = bP.getDouble("lat"); val bLon = bP.getDouble("lon")
                    nodes.putIfAbsent(aId, aLat to aLon); nodes.putIfAbsent(bId, bLat to bLon)
                    val d = haversineM(aLat, aLon, bLat, bLon)
                    edges.add(Triple(aId, RoadGraphStore.Edge(bId, id, d), bId))
                    if (!oneway) edges.add(Triple(bId, RoadGraphStore.Edge(aId, id, d), aId))
                }
            }
        }
        val db = gs.writableDatabase
        db.beginTransaction()
        try {
            val stN = db.compileStatement("INSERT OR REPLACE INTO nodes VALUES (?,?,?)")
            for ((id, ll) in nodes) { stN.clearBindings(); stN.bindLong(1, id); stN.bindDouble(2, ll.first); stN.bindDouble(3, ll.second); stN.executeInsert() }
            val stW = db.compileStatement("INSERT OR REPLACE INTO ways VALUES (?,?,?,?)")
            for (w in ways) { stW.clearBindings(); stW.bindLong(1, w.id); stW.bindString(2, w.name); stW.bindString(3, w.highway); stW.bindLong(4, if (w.oneway) 1 else 0); stW.executeInsert() }
            val stE = db.compileStatement("INSERT INTO edges VALUES (?,?,?,?)")
            for (t in edges) { stE.clearBindings(); stE.bindLong(1, t.first); stE.bindLong(2, t.second.toId); stE.bindLong(3, t.second.wayId); stE.bindDouble(4, t.second.dist); stE.executeInsert() }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat/2).let{it*it} + kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) * kotlin.math.sin(dLon/2).let{it*it}
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
    }
}
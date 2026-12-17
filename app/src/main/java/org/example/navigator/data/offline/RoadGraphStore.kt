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
import android.database.sqlite.SQLiteOpenHelper

class RoadGraphStore private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, "offline_graph.db", null, 1) {

    companion object {
        @Volatile private var instance: RoadGraphStore? = null
        fun init(ctx: Context) {
            if (instance == null) synchronized(this) {
                if (instance == null) instance = RoadGraphStore(ctx.applicationContext)
            }
        }
        fun getOrNull(): RoadGraphStore? = instance
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE nodes (id INTEGER PRIMARY KEY, lat REAL, lon REAL)")
        db.execSQL("CREATE TABLE ways (id INTEGER PRIMARY KEY, name TEXT, highway TEXT, oneway INTEGER)")
        db.execSQL("CREATE TABLE edges (from_id INTEGER, to_id INTEGER, way_id INTEGER, dist REAL)")
        db.execSQL("CREATE INDEX idx_edges_from ON edges(from_id)")
        db.execSQL("CREATE INDEX idx_nodes_ll ON nodes(lat, lon)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {
        db.execSQL("DROP TABLE IF EXISTS nodes")
        db.execSQL("DROP TABLE IF EXISTS ways")
        db.execSQL("DROP TABLE IF EXISTS edges")
        onCreate(db)
    }

    data class Node(val id: Long, val lat: Double, val lon: Double)
    data class Edge(val toId: Long, val wayId: Long, val dist: Double)
    data class WayInfo(val id: Long, val name: String, val highway: String, val oneway: Boolean)

    fun nearestNode(lat: Double, lon: Double, radiusDeg: Double = 0.005): Node? {
        var best: Node? = null
        var bestD = Double.MAX_VALUE
        readableDatabase.rawQuery(
            "SELECT id,lat,lon FROM nodes WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?",
            arrayOf((lat - radiusDeg).toString(), (lat + radiusDeg).toString(),
                    (lon - radiusDeg).toString(), (lon + radiusDeg).toString())
        ).use { c ->
            while (c.moveToNext()) {
                val n = Node(c.getLong(0), c.getDouble(1), c.getDouble(2))
                val d = (n.lat - lat) * (n.lat - lat) + (n.lon - lon) * (n.lon - lon)
                if (d < bestD) { bestD = d; best = n }
            }
        }
        return best
    }

    fun edgesFrom(nodeId: Long): List<Edge> {
        val out = ArrayList<Edge>(8)
        readableDatabase.rawQuery(
            "SELECT to_id,way_id,dist FROM edges WHERE from_id=?",
            arrayOf(nodeId.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(Edge(c.getLong(0), c.getLong(1), c.getDouble(2)))
        }
        return out
    }

    fun wayInfo(wayId: Long): WayInfo? {
        readableDatabase.rawQuery(
            "SELECT id,name,highway,oneway FROM ways WHERE id=?",
            arrayOf(wayId.toString())
        ).use { c ->
            if (c.moveToNext()) return WayInfo(c.getLong(0), c.getString(1) ?: "",
                c.getString(2) ?: "", c.getInt(3) == 1)
        }
        return null
    }

    fun nodeById(id: Long): Node? {
        readableDatabase.rawQuery("SELECT id,lat,lon FROM nodes WHERE id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToNext()) return Node(c.getLong(0), c.getDouble(1), c.getDouble(2))
        }
        return null
    }

    fun counts(): Pair<Int, Int> {
        val n = readableDatabase.rawQuery("SELECT COUNT(*) FROM nodes", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val e = readableDatabase.rawQuery("SELECT COUNT(*) FROM edges", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return n to e
    }

    fun clearAll() {
        writableDatabase.apply {
            beginTransaction()
            try { delete("nodes", null, null); delete("edges", null, null); delete("ways", null, null); setTransactionSuccessful() }
            finally { endTransaction() }
        }
    }
}
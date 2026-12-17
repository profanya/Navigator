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

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.example.navigator.data.LaneInfo
import org.example.navigator.data.LatLon

object LanesCache {
    private var helper: Helper? = null
    @Volatile private var ready = false

    fun init(ctx: Context) {
        if (ready) return
        synchronized(this) {
            if (!ready) {
                helper = Helper(ctx.applicationContext)
                helper!!.writableDatabase // trigger onCreate
                ready = true
            }
        }
    }

    data class CachedWay(
        val wayId: Long,
        val name: String,
        val highway: String,
        val lanes: Int,
        val turnLanes: String,
        val turnFwd: String,
        val turnBwd: String,
        val minLat: Double, val minLon: Double, val maxLat: Double, val maxLon: Double
    )

    fun put(ctx: Context, wayId: Long, name: String, highway: String, lanes: Int, tl: String, tf: String, tb: String, pts: List<LatLon>) {
        init(ctx)
        val h = helper ?: return
        if (pts.isEmpty()) return
        val minLat = pts.minOf { it.lat }; val maxLat = pts.maxOf { it.lat }
        val minLon = pts.minOf { it.lon }; val maxLon = pts.maxOf { it.lon }
        val db = h.writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", wayId); put("name", name); put("highway", highway); put("lanes", lanes)
                put("turn_lanes", tl); put("turn_fwd", tf); put("turn_bwd", tb)
                put("min_lat", minLat); put("min_lon", minLon); put("max_lat", maxLat); put("max_lon", maxLon)
                put("ts", System.currentTimeMillis())
            }
            db.insertWithOnConflict("lanes_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun queryByBBox(minLat: Double, minLon: Double, maxLat: Double, maxLon: Double): List<CachedWay> {
        val h = helper ?: return emptyList()
        val out = mutableListOf<CachedWay>()
        h.readableDatabase.rawQuery(
            "SELECT id,name,highway,lanes,turn_lanes,turn_fwd,turn_bwd,min_lat,min_lon,max_lat,max_lon FROM lanes_cache WHERE max_lat>=? AND min_lat<=? AND max_lon>=? AND min_lon<=? LIMIT 30000",
            arrayOf(minLat.toString(), maxLat.toString(), minLon.toString(), maxLon.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(CachedWay(
                    wayId = c.getLong(0), name = c.getString(1) ?: "", highway = c.getString(2) ?: "",
                    lanes = c.getInt(3), turnLanes = c.getString(4) ?: "",
                    turnFwd = c.getString(5) ?: "", turnBwd = c.getString(6) ?: "",
                    minLat = c.getDouble(7), minLon = c.getDouble(8),
                    maxLat = c.getDouble(9), maxLon = c.getDouble(10)
                ))
            }
        }
        return out
    }

    fun count(): Int {
        val h = helper ?: return 0
        return h.readableDatabase.rawQuery("SELECT COUNT(*) FROM lanes_cache", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    fun clear(ctx: Context) {
        init(ctx)
        helper?.writableDatabase?.delete("lanes_cache", null, null)
    }

    private class Helper(ctx: Context) : SQLiteOpenHelper(ctx, "lanes_cache.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE lanes_cache (
                    id INTEGER PRIMARY KEY,
                    name TEXT,
                    highway TEXT,
                    lanes INTEGER,
                    turn_lanes TEXT,
                    turn_fwd TEXT,
                    turn_bwd TEXT,
                    min_lat REAL, min_lon REAL, max_lat REAL, max_lon REAL,
                    ts INTEGER
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX idx_bbox ON lanes_cache(min_lat, max_lat, min_lon, max_lon)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {
            db.execSQL("DROP TABLE IF EXISTS lanes_cache"); onCreate(db)
        }
    }
}
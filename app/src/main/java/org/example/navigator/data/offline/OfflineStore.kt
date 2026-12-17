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
import android.util.Log

class OfflineStore private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, "offline.db", null, 1) {

    companion object {
        @Volatile private var instance: OfflineStore? = null
        @Volatile private var appCtx: Context? = null

        fun init(ctx: Context) {
            appCtx = ctx.applicationContext
            if (instance == null) synchronized(this) {
                if (instance == null) instance = OfflineStore(ctx.applicationContext)
            }
        }
        fun get(ctx: Context): OfflineStore {
            if (instance == null) init(ctx)
            return instance!!
        }
        fun getOrNull(): OfflineStore? = instance
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE ways (
                id INTEGER PRIMARY KEY,
                name TEXT,
                highway TEXT,
                lanes INTEGER,
                turn_lanes TEXT,
                turn_fwd TEXT,
                turn_bwd TEXT,
                oneway INTEGER,
                lat REAL,
                lon REAL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE pois (
                id INTEGER PRIMARY KEY,
                name TEXT,
                lat REAL,
                lon REAL,
                kind TEXT,
                tags TEXT
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE addresses (
                id INTEGER PRIMARY KEY,
                street TEXT,
                house TEXT,
                lat REAL,
                lon REAL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_ways_name ON ways(name)")
        db.execSQL("CREATE INDEX idx_ways_ll ON ways(lat, lon)")
        db.execSQL("CREATE INDEX idx_pois_name ON pois(name)")
        db.execSQL("CREATE INDEX idx_pois_ll ON pois(lat, lon)")
        db.execSQL("CREATE INDEX idx_addr_street ON addresses(street)")
        db.execSQL("CREATE INDEX idx_addr_ll ON addresses(lat, lon)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {
        db.execSQL("DROP TABLE IF EXISTS ways")
        db.execSQL("DROP TABLE IF EXISTS pois")
        db.execSQL("DROP TABLE IF EXISTS addresses")
        onCreate(db)
    }

    fun counts(): Triple<Int, Int, Int> {
        val db = readableDatabase
        return Triple(c(db, "ways"), c(db, "pois"), c(db, "addresses"))
    }
    private fun c(db: SQLiteDatabase, t: String): Int =
        db.rawQuery("SELECT COUNT(*) FROM $t", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun clearAll() {
        writableDatabase.apply {
            beginTransaction()
            try {
                delete("ways", null, null)
                delete("pois", null, null)
                delete("addresses", null, null)
                setTransactionSuccessful()
            } finally { endTransaction() }
        }
    }

    // ═══ INSERT ═══
    fun insertWay(db: SQLiteDatabase, id: Long, name: String, highway: String,
                  lanes: Int, tl: String, tlf: String, tlb: String,
                  oneway: Boolean, lat: Double?, lon: Double?) {
        db.execSQL("INSERT OR REPLACE INTO ways VALUES (?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(id, name, highway, lanes, tl, tlf, tlb, if (oneway) 1 else 0, lat, lon))
    }
    fun insertPoi(db: SQLiteDatabase, id: Long, name: String, lat: Double, lon: Double,
                  kind: String, tags: String) {
        db.execSQL("INSERT OR REPLACE INTO pois VALUES (?,?,?,?,?,?)",
            arrayOf<Any?>(id, name, lat, lon, kind, tags))
    }
    fun insertAddress(db: SQLiteDatabase, id: Long, street: String, house: String,
                      lat: Double, lon: Double) {
        db.execSQL("INSERT OR REPLACE INTO addresses VALUES (?,?,?,?,?)",
            arrayOf<Any?>(id, street, house, lat, lon))
    }

    // ═══ LOOKUP ═══
    data class WayRow(val id: Long, val name: String, val highway: String, val lanes: Int,
                      val turnLanes: String?, val turnFwd: String?, val turnBwd: String?,
                      val lat: Double?, val lon: Double?)

    fun waysNear(lat: Double, lon: Double, radiusDeg: Double = 0.003, limit: Int = 50): List<WayRow> {
        val minLat = lat - radiusDeg; val maxLat = lat + radiusDeg
        val minLon = lon - radiusDeg; val maxLon = lon + radiusDeg
        val out = mutableListOf<WayRow>()
        readableDatabase.rawQuery(
            "SELECT id,name,highway,lanes,turn_lanes,turn_fwd,turn_bwd,lat,lon FROM ways " +
            "WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? LIMIT ?",
            arrayOf(minLat.toString(), maxLat.toString(), minLon.toString(), maxLon.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += WayRow(
                    c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                    c.getInt(3), c.getString(4), c.getString(5), c.getString(6),
                    if (c.isNull(7)) null else c.getDouble(7),
                    if (c.isNull(8)) null else c.getDouble(8)
                )
            }
        }
        return out
    }

    data class PoiRow(val id: Long, val name: String, val lat: Double, val lon: Double,
                      val kind: String, val tags: String)

    fun searchPois(query: String, limit: Int = 30): List<PoiRow> {
        if (query.length < 2) return emptyList()
        val q = "%" + query.lowercase() + "%"
        val out = mutableListOf<PoiRow>()
        readableDatabase.rawQuery(
            "SELECT id,name,lat,lon,kind,tags FROM pois WHERE LOWER(name) LIKE ? LIMIT ?",
            arrayOf(q, limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += PoiRow(c.getLong(0), c.getString(1) ?: "", c.getDouble(2), c.getDouble(3),
                    c.getString(4) ?: "", c.getString(5) ?: "")
            }
        }
        return out
    }

    data class AddrRow(val id: Long, val street: String, val house: String,
                       val lat: Double, val lon: Double)

    fun searchAddresses(query: String, limit: Int = 30): List<AddrRow> {
        if (query.length < 2) return emptyList()
        val q = "%" + query.lowercase() + "%"
        val out = mutableListOf<AddrRow>()
        readableDatabase.rawQuery(
            "SELECT id,street,house,lat,lon FROM addresses WHERE LOWER(street) LIKE ? OR LOWER(house) LIKE ? LIMIT ?",
            arrayOf(q, q, limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += AddrRow(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                    c.getDouble(3), c.getDouble(4))
            }
        }
        return out
    }

    fun addressesNear(lat: Double, lon: Double, radiusDeg: Double = 0.002, limit: Int = 50): List<AddrRow> {
        val minLat = lat - radiusDeg; val maxLat = lat + radiusDeg
        val minLon = lon - radiusDeg; val maxLon = lon + radiusDeg
        val out = mutableListOf<AddrRow>()
        readableDatabase.rawQuery(
            "SELECT id,street,house,lat,lon FROM addresses WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? LIMIT ?",
            arrayOf(minLat.toString(), maxLat.toString(), minLon.toString(), maxLon.toString(), limit.toString())
        ).use { cur ->
            while (cur.moveToNext()) {
                out += AddrRow(cur.getLong(0), cur.getString(1) ?: "", cur.getString(2) ?: "",
                    cur.getDouble(3), cur.getDouble(4))
            }
        }
        return out
    }

    fun poisNear(lat: Double, lon: Double, radiusDeg: Double = 0.01, limit: Int = 100): List<PoiRow> {
        val minLat = lat - radiusDeg; val maxLat = lat + radiusDeg
        val minLon = lon - radiusDeg; val maxLon = lon + radiusDeg
        val out = mutableListOf<PoiRow>()
        readableDatabase.rawQuery(
            "SELECT id,name,lat,lon,kind,tags FROM pois WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? LIMIT ?",
            arrayOf(minLat.toString(), maxLat.toString(), minLon.toString(), maxLon.toString(), limit.toString())
        ).use { cur ->
            while (cur.moveToNext()) {
                out += PoiRow(cur.getLong(0), cur.getString(1) ?: "", cur.getDouble(2), cur.getDouble(3),
                    cur.getString(4) ?: "", cur.getString(5) ?: "")
            }
        }
        return out
    }
}

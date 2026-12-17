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
import java.io.File

object LanesSeedImporter {
    private const val ASSET = "lanes_seed.csv"
    private const val PREF = "lanes_v7"
    private const val KEY_VERSION = "v"
    private const val CURRENT_VERSION = 7

    private fun log(ctx: Context, msg: String) {
        try { File(ctx.filesDir, "lanes_import.log").appendText("[${System.currentTimeMillis()}] $msg\n") } catch (_: Throwable) {}
        android.util.Log.d("LanesSeed", msg)
    }

    fun importIfNeeded(ctx: Context) {
        File(ctx.filesDir, "lanes_import.log").delete()
        try {
            log(ctx, "=== START v$CURRENT_VERSION ===")
            val prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            val oldV = prefs.getInt(KEY_VERSION, 0)
            if (oldV >= CURRENT_VERSION) { log(ctx, "SKIP v$oldV"); return }
            log(ctx, "prefs=$PREF old=$oldV")

            OfflineStore.init(ctx)
            val store = OfflineStore.get(ctx)
            val db = store.writableDatabase

            var count = 0
            var skipped = 0
            var firstShow = 0

            db.beginTransaction()
            try {
                ctx.assets.open(ASSET).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.drop(1).forEach { rawLine ->
                        val line = rawLine.trim()
                        if (line.isEmpty()) return@forEach
                        if (firstShow < 2) { log(ctx, "RAW[$firstShow]=${line.take(160)}"); firstShow++ }

                        val parts = parseCsvLine(line).map { cleanField(it) }
                        if (parts.size < 8) { skipped++; return@forEach }

                        val wayId = parts[0].toLongOrNull()
                        val lat = parts[6].replace(",", ".").toDoubleOrNull()
                        val lon = parts[7].replace(",", ".").toDoubleOrNull()
                        if (wayId == null || lat == null || lon == null) {
                            if (skipped < 3) log(ctx, "bad parse id=${parts.getOrNull(0)} lat=${parts.getOrNull(6)} lon=${parts.getOrNull(7)}")
                            skipped++; return@forEach
                        }
                        val name = parts[1]
                        val highway = parts[2]
                        val lanes = parts[3].toIntOrNull() ?: 0
                        val tl = parts[4]
                        if (tl.isBlank()) { skipped++; return@forEach }

                        try {
                            db.execSQL(
                                "INSERT OR REPLACE INTO ways (id,name,highway,lanes,turn_lanes,turn_fwd,turn_bwd,oneway,lat,lon) VALUES (?,?,?,?,?,?,?,?,?,?)",
                                arrayOf<Any?>(wayId, name, highway, lanes, tl, "", "", 0, lat, lon)
                            )
                            count++
                        } catch (e: Throwable) {
                            if (skipped < 5) log(ctx, "INSERT FAIL id=$wayId: ${e.message}")
                            skipped++
                        }
                    }
                }
                db.setTransactionSuccessful()
                log(ctx, "TX OK: inserted=$count skipped=$skipped")
            } catch (e: Throwable) {
                log(ctx, "PARSE EXC: ${e.message}")
            } finally { try { db.endTransaction() } catch (_: Throwable) {} }

            if (count > 0) {
                prefs.edit().putInt(KEY_VERSION, CURRENT_VERSION).apply()
                log(ctx, "OK v$CURRENT_VERSION inserted=$count")
                log(ctx, "DB total: ${store.counts().first} ways")
            } else {
                log(ctx, "FAIL inserted=0 skipped=$skipped — prefs NOT saved")
            }
        } catch (e: Throwable) {
            log(ctx, "FATAL: ${e.message}")
        }
    }

    /** Убирает кавычки и заменяет запятую на точку */
    private fun cleanField(s: String): String {
        var r = s.trim()
        if (r.startsWith("\"") && r.endsWith("\"") && r.length >= 2) {
            r = r.substring(1, r.length - 1)
        }
        // запятая → точка для чисел
        return r
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var s = if (line.startsWith("\uFEFF")) line.substring(1) else line
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < s.length && s[i + 1] == '"') { sb.append('"'); i++ }
                    else { inQuotes = !inQuotes }
                }
                c == ',' && !inQuotes -> { out.add(sb.toString()); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }
}
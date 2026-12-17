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

data class Place(val name: String, val lat: Double, val lon: Double)

class QuickPlaces(ctx: Context) {
    private val p = ctx.getSharedPreferences("quick_places", Context.MODE_PRIVATE)

    fun getHome(): Place? = read("home")
    fun getWork(): Place? = read("work")
    fun setHome(pl: Place) = write("home", pl)
    fun setWork(pl: Place) = write("work", pl)
    fun clearHome() { p.edit().remove("home_name").remove("home_lat").remove("home_lon").apply() }
    fun clearWork() { p.edit().remove("work_name").remove("work_lat").remove("work_lon").apply() }

    fun getRecents(): List<Place> {
        val s = p.getString("recents", "") ?: return emptyList()
        if (s.isBlank()) return emptyList()
        return s.split(";;").mapNotNull { row ->
            val a = row.split("|")
            if (a.size != 3) null
            else try { Place(a[0], a[1].toDouble(), a[2].toDouble()) } catch (_: Exception) { null }
        }
    }

    fun addRecent(pl: Place) {
        val list = getRecents().toMutableList()
        list.removeAll { it.name == pl.name }
        list.add(0, pl)
        saveRecents(list.take(8))
    }

    fun removeRecent(pl: Place) {
        val list = getRecents().toMutableList()
        list.removeAll { it.name == pl.name && it.lat == pl.lat && it.lon == pl.lon }
        saveRecents(list)
    }

    fun clearRecents() { p.edit().remove("recents").apply() }

    private fun saveRecents(list: List<Place>) {
        p.edit().putString("recents", list.joinToString(";;") {
            it.name + "|" + it.lat + "|" + it.lon
        }).apply()
    }

    private fun read(k: String): Place? {
        val n = p.getString(k + "_name", null) ?: return null
        val la = p.getFloat(k + "_lat", Float.NaN)
        val lo = p.getFloat(k + "_lon", Float.NaN)
        if (la.isNaN() || lo.isNaN()) return null
        return Place(n, la.toDouble(), lo.toDouble())
    }
    private fun write(k: String, pl: Place) {
        p.edit().putString(k + "_name", pl.name)
            .putFloat(k + "_lat", pl.lat.toFloat())
            .putFloat(k + "_lon", pl.lon.toFloat())
            .apply()
    }

    // ─── История поисковых запросов ───
    fun getSearchHistory(): List<String> {
        val s = p.getString("search_history", "") ?: return emptyList()
        if (s.isBlank()) return emptyList()
        return s.split(";;").filter { it.isNotBlank() }
    }

    fun addSearchQuery(q: String) {
        val trimmed = q.trim()
        if (trimmed.length < 2) return
        val list = getSearchHistory().toMutableList()
        list.removeAll { it.equals(trimmed, ignoreCase = true) }
        list.add(0, trimmed)
        p.edit().putString("search_history", list.take(10).joinToString(";;")).apply()
    }

    fun removeSearchQuery(q: String) {
        val list = getSearchHistory().toMutableList()
        list.removeAll { it == q }
        p.edit().putString("search_history", list.joinToString(";;")).apply()
    }

    fun clearSearchHistory() { p.edit().remove("search_history").apply() }
    // ─── Кэш реальных маршрутов (расстояние/время от OSRM) ───
    fun setRouteCache(key: String, distanceMeters: Double, durationSeconds: Double) {
        if (distanceMeters <= 0 || durationSeconds <= 0) return
        p.edit()
            .putFloat("rc_${key}_d", distanceMeters.toFloat())
            .putFloat("rc_${key}_t", durationSeconds.toFloat())
            .putLong("rc_${key}_ts", System.currentTimeMillis())
            .apply()
    }

    fun getRouteCache(key: String, maxAgeMs: Long = 7L * 24 * 3600 * 1000): Pair<Double, Double>? {
        val ts = p.getLong("rc_${key}_ts", 0L)
        if (ts == 0L || System.currentTimeMillis() - ts > maxAgeMs) return null
        val d = p.getFloat("rc_${key}_d", 0f).toDouble()
        val t = p.getFloat("rc_${key}_t", 0f).toDouble()
        if (d <= 0 || t <= 0) return null
        return d to t
    }}


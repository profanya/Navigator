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
import org.json.JSONArray
import org.json.JSONObject

data class Trip(
    val fromName: String, val fromLat: Double, val fromLon: Double,
    val toName: String, val toLat: Double, val toLon: Double,
    val startMs: Long, val endMs: Long,
    val distanceMeters: Double, val durationSeconds: Double,
    val track: List<TrackPoint> = emptyList()
) {
    val avgSpeedKmh: Float
        get() = if (durationSeconds > 0) (distanceMeters / durationSeconds * 3.6).toFloat() else 0f
    val hasTrack: Boolean get() = track.size >= 2
}

class TripHistory(ctx: Context) {
    private val p = ctx.getSharedPreferences("trip_history", Context.MODE_PRIVATE)

    fun all(): List<Trip> {
        val s = p.getString("trips", "") ?: return emptyList()
        if (s.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(s)
            (0 until arr.length()).mapNotNull { i ->
                try {
                    val o = arr.getJSONObject(i)
                    Trip(
                        fromName = o.optString("from_name",""),
                        fromLat = o.optDouble("from_lat",0.0),
                        fromLon = o.optDouble("from_lon",0.0),
                        toName = o.optString("to_name",""),
                        toLat = o.optDouble("to_lat",0.0),
                        toLon = o.optDouble("to_lon",0.0),
                        startMs = o.optLong("start_ms",0L),
                        endMs = o.optLong("end_ms",0L),
                        distanceMeters = o.optDouble("distance_m",0.0),
                        durationSeconds = o.optDouble("duration_s",0.0),
                        track = parseTrack(o.optJSONArray("track"))
                    )
                } catch (_: Exception) { null }
            }
        } catch (_: Exception) { emptyList() }
    }

    fun add(trip: Trip) { val l = all().toMutableList(); l.add(0,trip); save(l.take(60)) }
    fun remove(trip: Trip) {
        val l = all().toMutableList()
        l.removeAll { it.startMs == trip.startMs && it.toName == trip.toName }
        save(l)
    }
    fun clear() { p.edit().remove("trips").apply() }

    private fun save(list: List<Trip>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("from_name",t.fromName); put("from_lat",t.fromLat); put("from_lon",t.fromLon)
                put("to_name",t.toName); put("to_lat",t.toLat); put("to_lon",t.toLon)
                put("start_ms",t.startMs); put("end_ms",t.endMs)
                put("distance_m",t.distanceMeters); put("duration_s",t.durationSeconds)
                if (t.track.isNotEmpty()) {
                    val ta = JSONArray()
                    t.track.forEach { tp -> ta.put(JSONArray().apply {
                        put(tp.lat); put(tp.lon); put(tp.tMs); put(tp.speedMs); put(tp.accuracy)
                    })}
                    put("track", ta)
                }
            })
        }
        p.edit().putString("trips", arr.toString()).apply()
    }

    private fun parseTrack(arr: JSONArray?): List<TrackPoint> {
        if (arr == null) return emptyList()
        return try {
            (0 until arr.length()).mapNotNull { i ->
                val a = arr.optJSONArray(i) ?: return@mapNotNull null
                TrackPoint(a.getDouble(0), a.getDouble(1), a.getLong(2),
                    a.optDouble(3,0.0).toFloat(), a.optDouble(4,0.0).toFloat())
            }
        } catch (_: Exception) { emptyList() }
    }

    fun avgSpeedFor(toName: String, distanceMeters: Double): Double? {
        val trips = all().filter {
            it.durationSeconds > 30 &&
            (it.toName.equals(toName, true) ||
             it.distanceMeters in (distanceMeters*0.7)..(distanceMeters*1.3))
        }
        if (trips.size < 2) return null
        return trips.map { it.distanceMeters / it.durationSeconds }.average()
    }

    fun predictEtaMins(toName: String, distanceMeters: Double): Int? {
        val v = avgSpeedFor(toName, distanceMeters) ?: return null
        if (v <= 0.5) return null
        return (distanceMeters / v / 60.0).toInt().coerceAtLeast(1)
    }

    data class Stats(val totalTrips: Int, val totalDistance: Double, val totalDuration: Double,
        val avgSpeed: Float, val avgTripDistance: Double, val avgTripDuration: Double,
        val maxSpeed: Float, val longestTrip: Trip?, val shortestTrip: Trip?)
    data class DayStat(val date: String, val trips: Int, val distance: Double)
    data class PlaceStat(val name: String, val count: Int, val totalDistance: Double)

    fun getStats(): Stats {
        val all = all()
        if (all.isEmpty()) return Stats(0,0.0,0.0,0f,0.0,0.0,0f,null,null)
        val td = all.sumOf { it.distanceMeters }
        val tt = all.sumOf { it.durationSeconds }
        var maxS = 0f
        all.forEach { t ->
            if (t.hasTrack) {
                val v = (TrackMath.maxSpeedMs(t.track) * 3.6).toFloat()
                if (v > maxS) maxS = v
            } else if (t.avgSpeedKmh > maxS) maxS = t.avgSpeedKmh
        }
        return Stats(all.size, td, tt,
            if (tt > 0) (td / tt * 3.6).toFloat() else 0f,
            td / all.size, tt / all.size, maxS,
            all.maxByOrNull { it.distanceMeters },
            all.minByOrNull { it.distanceMeters })
    }

    fun getDailyStats(days: Int = 7): List<DayStat> {
        val all = all()
        val fmt = java.text.SimpleDateFormat("dd.MM", java.util.Locale.getDefault())
        val cal = java.util.Calendar.getInstance()
        val r = mutableListOf<DayStat>()
        for (i in days - 1 downTo 0) {
            cal.timeInMillis = System.currentTimeMillis()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -i)
            val ds = cal.apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dt = all.filter { it.startMs in ds until (ds + 86400000L) }
            r.add(DayStat(fmt.format(java.util.Date(ds)), dt.size, dt.sumOf { it.distanceMeters }))
        }
        return r
    }

    fun getTopPlaces(limit: Int = 5): List<PlaceStat> =
        all().groupBy { it.toName }
            .map { (n, t) -> PlaceStat(n, t.size, t.sumOf { it.distanceMeters }) }
            .sortedByDescending { it.count }.take(limit)

    fun getTimeDistribution(): Map<String, Int> {
        val cal = java.util.Calendar.getInstance()
        var m=0; var a=0; var e=0; var n=0
        all().forEach { t ->
            cal.timeInMillis = t.startMs
            when (cal.get(java.util.Calendar.HOUR_OF_DAY)) {
                in 6..11 -> m++; in 12..17 -> a++; in 18..23 -> e++; else -> n++
            }
        }
        return mapOf("Утро" to m, "День" to a, "Вечер" to e, "Ночь" to n)
    }

    fun getFastestTrip(): Trip? = all().maxByOrNull { it.avgSpeedKmh }
    fun preciseDistance(trip: Trip): Double =
        if (trip.hasTrack) TrackMath.distanceOf(trip.track) else trip.distanceMeters
}
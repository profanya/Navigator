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

data class TrackPoint(
    val lat: Double, val lon: Double, val tMs: Long,
    val speedMs: Float = 0f, val accuracy: Float = 0f
)

object TrackMath {
    private const val EARTH_R = 6_371_000.0

    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat/2).let{it*it} +
                kotlin.math.cos(Math.toRadians(lat1)) *
                kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon/2).let{it*it}
        return 2 * EARTH_R * kotlin.math.asin(kotlin.math.sqrt(a))
    }

    fun distanceOf(track: List<TrackPoint>): Double {
        if (track.size < 2) return 0.0
        var d = 0.0
        var prev = track[0]
        for (i in 1 until track.size) {
            val p = track[i]
            val dt = (p.tMs - prev.tMs) / 1000.0
            if (dt <= 0.2) { prev = p; continue }
            val seg = haversine(prev.lat, prev.lon, p.lat, p.lon)
            val speed = seg / dt
            val bad = speed > 55.0 || (seg > 500.0 && dt < 5.0) ||
                      (p.accuracy > 0f && p.accuracy > 100f)
            if (!bad) { d += seg; prev = p }
        }
        return d
    }

    fun avgSpeedMs(track: List<TrackPoint>): Double {
        if (track.size < 2) return 0.0
        val dur = (track.last().tMs - track.first().tMs) / 1000.0
        if (dur <= 0) return 0.0
        return distanceOf(track) / dur
    }

    fun maxSpeedMs(track: List<TrackPoint>): Double {
        if (track.size < 2) return 0.0
        var max = 0.0
        var i = 0
        while (i < track.size) {
            var j = i + 1
            while (j < track.size && track[j].tMs - track[i].tMs < 5000) j++
            if (j >= track.size) break
            val seg = haversine(track[i].lat, track[i].lon, track[j].lat, track[j].lon)
            val dt = (track[j].tMs - track[i].tMs) / 1000.0
            if (dt > 0) {
                val v = seg / dt
                if (v < 55.0 && v > max) max = v
            }
            i = j
        }
        return max
    }

    fun simplify(track: List<TrackPoint>, toleranceDeg: Double = 0.0001): List<TrackPoint> {
        if (track.size < 3) return track
        val keep = BooleanArray(track.size)
        keep[0] = true; keep[track.size - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.add(0 to track.size - 1)
        while (stack.isNotEmpty()) {
            val (s, e) = stack.removeLast()
            if (e - s < 2) continue
            var maxD = 0.0; var maxI = s
            for (i in (s + 1) until e) {
                val d = perpDist(track[i], track[s], track[e])
                if (d > maxD) { maxD = d; maxI = i }
            }
            if (maxD > toleranceDeg) {
                keep[maxI] = true
                stack.add(s to maxI); stack.add(maxI to e)
            }
        }
        return track.filterIndexed { i, _ -> keep[i] }
    }

    private fun perpDist(p: TrackPoint, a: TrackPoint, b: TrackPoint): Double {
        val dx = b.lon - a.lon; val dy = b.lat - a.lat
        if (dx == 0.0 && dy == 0.0) return kotlin.math.hypot(p.lon - a.lon, p.lat - a.lat)
        val t = ((p.lon - a.lon) * dx + (p.lat - a.lat) * dy) / (dx * dx + dy * dy)
        return kotlin.math.hypot(p.lon - (a.lon + t * dx), p.lat - (a.lat + t * dy))
    }
}
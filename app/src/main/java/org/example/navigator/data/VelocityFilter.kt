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

import android.location.Location
import android.os.Build

class VelocityFilter {

    private data class Sample(val lat: Double, val lon: Double, val t: Long)

    private var kLat = 0.0
    private var kLon = 0.0
    private var kAcc = 1.0
    private var initialized = false

    private var last: Sample? = null
    private val speedBuffer = ArrayDeque<Float>()
    private var emaSpeed = 0f
    private var emaInitialized = false

    private var routePoints: List<LatLon> = emptyList()
    private var snapEnabled = false

    @Volatile var lastGpsSpeed: Float = -1f
    @Volatile var lastHaversineSpeed: Float = -1f
    @Volatile var lastFinalSpeed: Float = 0f
    @Volatile var lastSnapDist: Double = -1.0
    private var rejectSince = 0L
    private var rejectLat = 0.0
    private var rejectLon = 0.0

    fun setRoute(points: List<LatLon>) {
        routePoints = points
        snapEnabled = points.size >= 2
    }

    fun clearRoute() {
        routePoints = emptyList()
        snapEnabled = false
    }

    fun process(location: Location): Triple<Double, Double, Float> {
        val rawLat = location.latitude
        val rawLon = location.longitude
        val acc = if (location.hasAccuracy()) location.accuracy.toDouble() else 30.0

        var fLat = rawLat
        var fLon = rawLon
        val nowPre = if (location.time > 0) location.time else System.currentTimeMillis()
        if (initialized && last != null) {
            val dt = ((nowPre - last!!.t) / 1000.0).coerceAtLeast(0.05)
            val jump = haversine(kLat, kLon, rawLat, rawLon)
            val implied = jump / dt
            if (jump > 40.0 && implied > 55.0) {
                val nearReject = haversine(rejectLat, rejectLon, rawLat, rawLon) < 35.0
                if (rejectSince == 0L || !nearReject) {
                    rejectSince = nowPre
                    rejectLat = rawLat
                    rejectLon = rawLon
                } else if (nowPre - rejectSince > 2500L) {
                    kLat = rawLat
                    kLon = rawLon
                    kAcc = acc
                    rejectSince = 0L
                    last = Sample(rawLat, rawLon, nowPre)
                    return Triple(kLat, kLon, lastFinalSpeed)
                }
                return Triple(kLat, kLon, lastFinalSpeed)
            }
            rejectSince = 0L
        }
        if (!initialized) {
            kLat = rawLat; kLon = rawLon; kAcc = acc
            initialized = true
        } else {
            if (acc < 10.0 && kAcc > 50.0) {
                val k = 0.25
                fLat = kLat + k * (rawLat - kLat)
                fLon = kLon + k * (rawLon - kLon)
                kLat = fLat; kLon = fLon
                kAcc = acc
            } else {
                val k = (kAcc / (kAcc + acc)).coerceIn(0.1, 0.9)
                fLat = kLat + k * (rawLat - kLat)
                fLon = kLon + k * (rawLon - kLon)
                kLat = fLat; kLon = fLon
                kAcc = (1 - k) * kAcc + k * acc
            }
        }

        // ─── Snap-to-route: агрессивный, курсор на линии маршрута ───
        if (snapEnabled && routePoints.size >= 2) {
            val proj = projectOnRoute(fLat, fLon)
            if (proj != null) {
                val (sLat, sLon, sDist) = proj
                lastSnapDist = sDist
                val weight = when {
                    sDist < 5.0 -> 0.98
                    sDist < 10.0 -> 0.92
                    sDist < 20.0 -> 0.80
                    sDist < 30.0 -> 0.60
                    sDist < 50.0 -> 0.30
                    else -> 0.0
                }
                if (weight > 0.0) {
                    fLat = fLat * (1.0 - weight) + sLat * weight
                    fLon = fLon * (1.0 - weight) + sLon * weight
                }
            }
        }

        // ─── Скорость ───
        val now = if (location.time > 0) location.time else System.currentTimeMillis()

        var gpsSpeedMs = -1f
        val hasGps = location.hasSpeed() && location.speed >= 0f && location.speed < 90f
        val goodAccuracy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            !location.hasSpeedAccuracy() || location.speedAccuracyMetersPerSecond < 2.0f
        } else true
        if (hasGps && goodAccuracy) gpsSpeedMs = location.speed
        lastGpsSpeed = gpsSpeedMs

        val haversineSpeedMs = if (last == null) 0f else {
            val dt = ((now - last!!.t) / 1000.0).coerceAtLeast(0.2)
            val dist = haversine(last!!.lat, last!!.lon, fLat, fLon)
            if (dist < 0.5) 0f else (dist / dt).toFloat().coerceIn(0f, 90f)
        }
        lastHaversineSpeed = haversineSpeedMs

        val rawSpeed: Float = when {
            gpsSpeedMs >= 0f && haversineSpeedMs > 0.1f -> {
                val gw = when {
                    acc < 10.0 -> 0.92f
                    acc < 20.0 -> 0.85f
                    acc < 40.0 -> 0.70f
                    else -> 0.55f
                }
                gpsSpeedMs * gw + haversineSpeedMs * (1f - gw)
            }
            gpsSpeedMs >= 0f -> gpsSpeedMs
            else -> haversineSpeedMs
        }

        speedBuffer.addLast(rawSpeed)
        while (speedBuffer.size > 7) speedBuffer.removeFirst()
        val median: Float = if (speedBuffer.size < 3) rawSpeed
            else speedBuffer.toList().sorted()[speedBuffer.size / 2]

        if (!emaInitialized) { emaSpeed = median; emaInitialized = true }
        else {
            val delta = kotlin.math.abs(median - emaSpeed)
            val alpha = if (delta > 5f) 0.7f else 0.35f
            emaSpeed = emaSpeed + alpha * (median - emaSpeed)
        }

        val finalSpeed = when {
            emaSpeed < 0.55f -> 0f
            emaSpeed > 85f -> 85f
            else -> emaSpeed
        }
        lastFinalSpeed = finalSpeed
        last = Sample(fLat, fLon, now)
        return Triple(fLat, fLon, finalSpeed)
    }

    fun reset() {
        last = null; speedBuffer.clear(); emaSpeed = 0f
        emaInitialized = false; initialized = false; kAcc = 1.0
        lastGpsSpeed = -1f; lastHaversineSpeed = -1f
        lastFinalSpeed = 0f; lastSnapDist = -1.0
        rejectSince = 0L
    }

    private fun projectOnRoute(lat: Double, lon: Double): Triple<Double, Double, Double>? {
        if (routePoints.size < 2) return null
        var bestDist = Double.MAX_VALUE
        var bestLat = 0.0
        var bestLon = 0.0
        for (i in 0 until routePoints.size - 1) {
            val a = routePoints[i]
            val b = routePoints[i + 1]
            val r = projectOnSegment(lat, lon, a.lat, a.lon, b.lat, b.lon)
            if (r.third < bestDist) {
                bestDist = r.third
                bestLat = r.first
                bestLon = r.second
            }
        }
        return Triple(bestLat, bestLon, bestDist)
    }

    private fun projectOnSegment(
        pLat: Double, pLon: Double,
        aLat: Double, aLon: Double,
        bLat: Double, bLon: Double
    ): Triple<Double, Double, Double> {
        val dx = bLon - aLon
        val dy = bLat - aLat
        if (dx == 0.0 && dy == 0.0) {
            return Triple(aLat, aLon, haversine(pLat, pLon, aLat, aLon))
        }
        val t = ((pLon - aLon) * dx + (pLat - aLat) * dy) / (dx * dx + dy * dy)
        val tt = t.coerceIn(0.0, 1.0)
        val projLat = aLat + tt * dy
        val projLon = aLon + tt * dx
        return Triple(projLat, projLon, haversine(pLat, pLon, projLat, projLon))
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2).let { it * it } +
                kotlin.math.cos(Math.toRadians(lat1)) *
                kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon / 2).let { it * it }
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)))
    }
}
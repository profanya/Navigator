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
package org.example.navigator.ui.nav

import org.example.navigator.data.VoiceEngine
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class NavController(private val voice: VoiceEngine) {
    private val announced = mutableSetOf<String>()

    fun update(state: NavState, userLat: Double, userLon: Double, speedMs: Float = 0f) {
        val route = state.route ?: return
        val steps = route.steps
        if (steps.isEmpty()) return
        state.currentSpeedKmh = speedMs * 3.6f

        // ─── Режим по шагам ───
        if (state.stepMode) {
            state.currentStepIndex = state.manualStepIndex.coerceIn(0, steps.lastIndex)
            val s2 = steps[state.currentStepIndex]
            state.distanceToNextManeuver = haversine(userLat, userLon, s2.point.lat, s2.point.lon)
            val pts = route.points
            if (pts.size >= 2) {
                var bi = 0; var bd = Double.MAX_VALUE
                for (i in pts.indices) {
                    val d = haversine(userLat, userLon, pts[i].lat, pts[i].lon)
                    if (d < bd) { bd = d; bi = i }
                }
                var rem = bd
                for (i in bi until pts.size - 1) {
                    rem += haversine(pts[i].lat, pts[i].lon, pts[i+1].lat, pts[i+1].lon)
                }
                state.remainingDistance = rem
            }
            val routeAvg2 = max(route.distanceMeters / max(route.durationSeconds, 1.0), 1.0)
            val effSpeed2 = if (speedMs > 1.5f) speedMs.toDouble() else routeAvg2
            state.remainingTime = state.remainingDistance / effSpeed2
            state.arrivalEpochMs = System.currentTimeMillis() + (state.remainingTime * 1000).toLong()
            state.currentStreet = s2.streetName
            return
        }

        // ─── 1. Пропускаем depart (шаг 0) ───
        // Без этого distance показывается до точки СТАРТА и РАСТЁТ при движении.
        if (state.currentStepIndex == 0 && steps.size > 1) {
            state.currentStepIndex = 1
            announced.clear()
        }
        var idx = state.currentStepIndex
        // Продвигаемся только когда мы уже БЛИЖЕ к следующей точке, чем к текущей,
        // и одновременно в пределах 25 м от текущей. Исключает дёрганье на границе.
        while (idx < steps.lastIndex) {
            val dCur = haversine(userLat, userLon, steps[idx].point.lat, steps[idx].point.lon)
            if (dCur < 20.0) { idx++; continue }
            break
        }
        if (idx != state.currentStepIndex) {
            state.currentStepIndex = idx
            announced.clear()
        }
        val step = steps[idx]

        // ─── 2. Расстояние до манёвра ───
        state.distanceToNextManeuver = haversine(userLat, userLon, step.point.lat, step.point.lon)

        // ─── 3. Оставшееся расстояние по геометрии ───
        val points = route.points
        if (points.size >= 2) {
            var bestDist = Double.MAX_VALUE
            var bestIdx = 0
            var bestT = 0.0
            var bestSegLen = 0.0
            var i0 = 0
            while (i0 < points.size - 1) {
                val a = points[i0]; val b = points[i0 + 1]
                val dx = b.lon - a.lon; val dy = b.lat - a.lat
                val segLenSq = dx * dx + dy * dy
                if (segLenSq > 1e-18) {
                    val t = (((userLon - a.lon) * dx + (userLat - a.lat) * dy) / segLenSq).coerceIn(0.0, 1.0)
                    val pLat = a.lat + t * dy
                    val pLon = a.lon + t * dx
                    val d = haversine(userLat, userLon, pLat, pLon)
                    if (d < bestDist) {
                        bestDist = d; bestIdx = i0; bestT = t
                        bestSegLen = haversine(a.lat, a.lon, b.lat, b.lon)
                    }
                }
                i0++
            }
            var rem = bestSegLen * (1.0 - bestT)
            var i = bestIdx + 1
            while (i < points.size - 1) {
                rem += haversine(points[i].lat, points[i].lon, points[i+1].lat, points[i+1].lon)
                i++
            }
            state.remainingDistance = rem.coerceAtLeast(0.0)
        } else {
            var rem = state.distanceToNextManeuver
            for (i in idx + 1 until steps.size) rem += steps[i].distance
            state.remainingDistance = rem
        }

        // ─── 4. Оставшееся время ───
        val routeAvg = max(route.distanceMeters / max(route.durationSeconds, 1.0), 1.0)
        val effectiveSpeed = if (speedMs > 1.5f) speedMs.toDouble() else routeAvg
        state.remainingTime = state.remainingDistance / effectiveSpeed
        state.arrivalEpochMs = System.currentTimeMillis() + (state.remainingTime * 1000).toLong()

        // ─── 5. Текущая улица ───
        state.currentStreet = if (step.streetName.isNotBlank()) step.streetName
                              else steps.getOrNull(idx - 1)?.streetName ?: ""

        // ─── 6. Голос ───
        val text = step.instruction.ifBlank { "Продолжайте движение" }
        for (thr in intArrayOf(500, 200, 60)) {
            if (state.distanceToNextManeuver <= thr && announced.add(idx.toString() + "-" + thr)) {
                voice.speak(if (thr == 60) text else "Через $thr метров, $text")
                break
            }
        }
        if (idx == steps.lastIndex && state.distanceToNextManeuver < 25 && announced.add("arrive")) {
            voice.speak("Вы прибыли в пункт назначения")
            state.isNavigating = false
        }
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
        return 2 * r * asin(sqrt(a))
    }
}
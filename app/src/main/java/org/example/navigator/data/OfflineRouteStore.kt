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
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Полное хранилище маршрутов для офлайн-режима.
 * Каждый маршрут сохраняется целиком: геометрия + шаги + улицы + lanes.
 * Ключ — округлённые координаты старта и финиша (до 3 знаков = ~110 м).
 */
class OfflineRouteStore(ctx: Context) {

    private val dir = File(ctx.filesDir, "offline_routes").apply {
        if (!exists()) mkdirs()
    }

    /** Радиус поиска ближайшего кэша (метры). */
    private val matchRadius = 700.0

    /**
     * Сохранить маршрут.
     * Ключ формируется из округлённых координат — при повторе того же пути сработает кэш.
     */
    fun save(
        fromLat: Double, fromLon: Double,
        toLat: Double, toLon: Double,
        route: RouteResult
    ) {
        try {
            val key = makeKey(fromLat, fromLon, toLat, toLon)
            val json = JSONObject().apply {
                put("key", key)
                put("ts", System.currentTimeMillis())
                put("fromLat", fromLat)
                put("fromLon", fromLon)
                put("toLat", toLat)
                put("toLon", toLon)
                put("distance", route.distanceMeters)
                put("duration", route.durationSeconds)

                // Геометрия
                val pts = JSONArray()
                route.points.forEach { p ->
                    pts.put(JSONArray().apply {
                        put(p.lat); put(p.lon)
                    })
                }
                put("points", pts)

                // Шаги
                val steps = JSONArray()
                route.steps.forEach { s ->
                    steps.put(JSONObject().apply {
                        put("instruction", s.instruction)
                        put("streetName", s.streetName)
                        put("distance", s.distance)
                        put("lat", s.point.lat)
                        put("lon", s.point.lon)
                        val lanes = JSONArray()
                        s.lanes.forEach { l ->
                            lanes.put(JSONObject().apply {
                                put("valid", l.valid)
                                val ind = JSONArray()
                                l.indications.forEach { ind.put(it) }
                                put("indications", ind)
                            })
                        }
                        put("lanes", lanes)
                    })
                }
                put("steps", steps)
            }
            File(dir, "$key.json").writeText(json.toString())
            Log.d("OfflineRoutes", "Saved route: $key (${route.points.size} pts, ${route.distanceMeters.toInt()}m)")
            cleanupOld()
        } catch (e: Exception) {
            Log.e("OfflineRoutes", "save failed", e)
        }
    }

    /**
     * Найти ближайший кэшированный маршрут.
     * Сначала ищем точное совпадение ключа, потом fuzzy match по радиусу.
     */
    fun find(
        fromLat: Double, fromLon: Double,
        toLat: Double, toLon: Double,
        fuzzyRadiusMeters: Double = matchRadius
    ): RouteResult? {
        // 1. Точный ключ
        val key = makeKey(fromLat, fromLon, toLat, toLon)
        val exact = File(dir, "$key.json")
        if (exact.exists()) {
            try {
                val r = parse(exact.readText())
                if (r != null) {
                    Log.d("OfflineRoutes", "Exact hit: $key")
                    return r
                }
            } catch (_: Exception) {}
        }

        // 2. Fuzzy — ищем среди всех файлов
        var best: RouteResult? = null
        var bestScore = Double.MAX_VALUE
        try {
            dir.listFiles()?.forEach { f ->
                try {
                    val json = JSONObject(f.readText())
                    val fLat = json.getDouble("fromLat")
                    val fLon = json.getDouble("fromLon")
                    val tLat = json.getDouble("toLat")
                    val tLon = json.getDouble("toLon")
                    val startDist = haversine(fromLat, fromLon, fLat, fLon)
                    val endDist = haversine(toLat, toLon, tLat, tLon)
                    // Оба конца должны быть в радиусе
                    if (startDist < fuzzyRadiusMeters && endDist < fuzzyRadiusMeters) {
                        val score = startDist + endDist
                        if (score < bestScore) {
                            val r = parse(json.toString())
                            if (r != null) {
                                best = r
                                bestScore = score
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        if (best != null) {
            Log.d("OfflineRoutes", "Fuzzy hit: score=$bestScore (radius ${fuzzyRadiusMeters.toInt()}m)")
        }
        return best
    }

    fun count(): Int = dir.listFiles()?.count { it.name.endsWith(".json") } ?: 0

    fun clear() {
        try { dir.listFiles()?.forEach { it.delete() } } catch (_: Exception) {}
    }

    /** Удаляем старые (>30 дней) если накопилось >200. */
    private fun cleanupOld() {
        try {
            val files = dir.listFiles()?.filter { it.name.endsWith(".json") } ?: return
            if (files.size > 200) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - 200)
                    .forEach { it.delete() }
            }
        } catch (_: Exception) {}
    }

    private fun makeKey(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): String {
        return "${r3(fromLat)}_${r3(fromLon)}__${r3(toLat)}_${r3(toLon)}".replace('-', 'n').replace('.', 'p')
    }
    private fun r3(v: Double): String = "%.3f".format(v)

    private fun parse(body: String): RouteResult? {
        try {
            val json = JSONObject(body)
            val ptsArr = json.getJSONArray("points")
            val pts = (0 until ptsArr.length()).map { i ->
                val a = ptsArr.getJSONArray(i)
                LatLon(a.getDouble(0), a.getDouble(1))
            }
            val stepsArr = json.getJSONArray("steps")
            val steps = (0 until stepsArr.length()).map { i ->
                val s = stepsArr.getJSONObject(i)
                val lanesArr = s.optJSONArray("lanes") ?: JSONArray()
                val lanes = (0 until lanesArr.length()).map { j ->
                    val l = lanesArr.getJSONObject(j)
                    val indArr = l.optJSONArray("indications") ?: JSONArray()
                    val ind = (0 until indArr.length()).map { indArr.getString(it) }
                    LaneInfo(l.optBoolean("valid", true), ind)
                }
                RouteStep(
                    instruction = s.getString("instruction"),
                    streetName = s.optString("streetName", ""),
                    distance = s.getDouble("distance"),
                    point = LatLon(s.getDouble("lat"), s.getDouble("lon")),
                    lanes = lanes
                )
            }
            return RouteResult(
                steps = steps,
                distanceMeters = json.getDouble("distance"),
                durationSeconds = json.getDouble("duration"),
                points = pts
            )
        } catch (e: Exception) {
            Log.e("OfflineRoutes", "parse failed", e)
            return null
        }
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

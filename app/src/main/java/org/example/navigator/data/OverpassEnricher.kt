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

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object OverpassEnricher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val servers = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    private const val MATCH_RADIUS_M = 600.0
    private val bboxCache = ConcurrentHashMap<String, List<WayLanes>>()

    // ═══════════════════════════════════════════════════════════════════════
    // MODEL
    // ═══════════════════════════════════════════════════════════════════════

    data class WayLanes(
        val points: List<LatLon>,
        val turnLanes: String,
        val turnFwd: String,
        val turnBwd: String,
        val lanesCount: Int,
        val highway: String,
        val name: String,
        val oneway: Int
    ) {
        fun hasAnyTurn(): Boolean =
            turnLanes.isNotBlank() || turnFwd.isNotBlank() || turnBwd.isNotBlank()

        /**
         * Приоритет для нужного направления:
         *   forward:   turnFwd → turnLanes → turnBwd  (последнее как fallback «хоть что-то»)
         *   backward:  turnBwd → turnLanes → turnFwd  (последнее как fallback)
         */
        fun rawFor(isForward: Boolean): String {
            val primary   = if (isForward) turnFwd else turnBwd
            val secondary = turnLanes
            if (primary.isNotBlank())   return primary
            if (secondary.isNotBlank()) return secondary
            return ""
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PUBLIC
    // ═══════════════════════════════════════════════════════════════════════

    suspend fun enrichAll(routes: List<RouteResult>): List<RouteResult> = withContext(Dispatchers.IO) {
        if (routes.isEmpty()) return@withContext routes
        try {
            val allPts = mutableListOf<LatLon>()
            routes.forEach { r -> allPts.addAll(r.points) }
            if (allPts.size < 2) return@withContext routes
            val sorted = allPts.sortedBy { haversine(allPts.first().lat, allPts.first().lon, it.lat, it.lon) }
            val chunks = _splitRouteVar(sorted, 5000.0, 20000.0)
                .sortedBy { ch -> haversine(allPts.first().lat, allPts.first().lon, ch.first().lat, ch.first().lon) }
            val ways = mutableListOf<WayLanes>()
            val ex = java.util.concurrent.Executors.newFixedThreadPool(4)
            val fs = chunks.map { ch -> ex.submit(java.util.concurrent.Callable { _fetchChunk(ch) }) }
            fs.forEach { f -> try { ways.addAll(f.get(90, TimeUnit.SECONDS)) } catch (_: Throwable) {} }
            ex.shutdown()
            Log.d("Overpass", "enrichAll: ${routes.size} routes, ${chunks.size} chunks => ${ways.size} ways")
            if (ways.isEmpty()) return@withContext routes
            routes.map { r -> enrichRouteWithWays(r, ways) }
        } catch (e: Throwable) {
            Log.e("Overpass", "enrichAll failed", e)
            routes
        }
    }

    suspend fun enrich(route: RouteResult): RouteResult = withContext(Dispatchers.IO) {
        try {
            if (route.points.size >= 2) {
                val cached = loadCacheForRoute(route)
                if (cached.isNotEmpty()) {
                    val steps = route.steps.map { st ->
                        if (st.lanes.isNotEmpty()) return@map st
                        val raw = selectCacheLanes(st, cached)
                        if (raw.isBlank()) st else {
                            val parsed = parseTurnLanes(raw)
                            if (parsed.isEmpty()) st else st.copy(lanes = parsed)
                        }
                    }
                    val filled = steps.count { it.lanes.isNotEmpty() }
                    Log.d("Overpass", "CACHE: filled $filled/${steps.size} (cached=${cached.size})")
                    if (filled == route.steps.size) return@withContext route.copy(steps = steps)
                }
            }
        } catch (e: Throwable) { Log.w("Overpass", "cache query failed: ${e.message}") }

        if (route.points.isEmpty()) return@withContext route

        try {
            val len = _estLen(route.points)
            if (len > 30000.0) {
                val chunks = _splitRouteVar(route.points, 5000.0, 20000.0)
                    .sortedBy { ch -> haversine(route.points.first().lat, route.points.first().lon, ch.first().lat, ch.first().lon) }
                val ways = mutableListOf<WayLanes>()
                chunks.forEach { ch -> ways.addAll(_fetchChunk(ch)) }
                Log.d("Overpass", "CHUNKED ${chunks.size} => ${ways.size} ways (${len.toInt()}m)")
                if (ways.isNotEmpty()) return@withContext enrichRouteWithWays(route, ways)
            }
        } catch (_: Throwable) {}

        try {
            val minLat = route.points.minOf { it.lat } - 0.01
            val maxLat = route.points.maxOf { it.lat } + 0.01
            val minLon = route.points.minOf { it.lon } - 0.01
            val maxLon = route.points.maxOf { it.lon } + 0.01
            val key = "%.3f_%.3f_%.3f_%.3f".format(minLat, minLon, maxLat, maxLon)
            val ways = bboxCache[key] ?: run {
                val fetched = fetchWays(minLat, minLon, maxLat, maxLon)
                if (fetched.isNotEmpty()) {
                    if (bboxCache.size > 500) bboxCache.clear()
                    bboxCache[key] = fetched
                }
                fetched
            }
            if (ways.isEmpty()) return@withContext route
            enrichRouteWithWays(route, ways)
        } catch (e: Exception) {
            Log.e("Overpass", "enrich failed", e)
            route
        }
    }

    suspend fun enrichFromCacheOnly(route: RouteResult): RouteResult = withContext(Dispatchers.IO) {
        try {
            val cached = loadCacheForRoute(route)
            if (cached.isEmpty()) return@withContext route
            val steps = route.steps.map { st ->
                if (st.lanes.isNotEmpty()) return@map st
                val raw = selectCacheLanes(st, cached)
                if (raw.isBlank()) st else {
                    val parsed = parseTurnLanes(raw)
                    if (parsed.isEmpty()) st else st.copy(lanes = parsed)
                }
            }
            val filled = steps.count { it.lanes.isNotEmpty() }
            Log.d("Overpass", "enrichFromCacheOnly: filled $filled/${steps.size}")
            if (filled == 0) route else route.copy(steps = steps)
        } catch (e: Throwable) {
            Log.w("Overpass", "enrichFromCacheOnly failed: ${e.message}")
            route
        }
    }

    suspend fun enrichAllFromCacheOnly(routes: List<RouteResult>): List<RouteResult> = withContext(Dispatchers.IO) {
        if (routes.isEmpty()) return@withContext routes
        try {
            routes.map { r -> enrichFromCacheOnly(r) }
        } catch (e: Throwable) {
            Log.w("Overpass", "enrichAllFromCacheOnly failed: ${e.message}")
            routes
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CORE
    // ═══════════════════════════════════════════════════════════════════════

    private fun loadCacheForRoute(route: RouteResult): List<org.example.navigator.data.offline.LanesCache.CachedWay> {
        if (route.points.size < 2) return emptyList()
        val minLat = route.points.minOf { it.lat } - 0.001
        val maxLat = route.points.maxOf { it.lat } + 0.001
        val minLon = route.points.minOf { it.lon } - 0.001
        val maxLon = route.points.maxOf { it.lon } + 0.001
        return org.example.navigator.data.offline.LanesCache.queryByBBox(minLat, minLon, maxLat, maxLon)
    }

    private fun enrichRouteWithWays(route: RouteResult, ways: List<WayLanes>): RouteResult {
        val withTurn = ways.count { it.hasAnyTurn() }
        val withLanes = ways.count { it.lanesCount >= 2 }
        Log.d("Overpass", "ways=${ways.size} withTurn=$withTurn withLanes=$withLanes")

        var real = 0
        var synth = 0
        val enriched = route.steps.mapIndexed { idx, step ->
            if (step.lanes.isNotEmpty()) return@mapIndexed step
            val prev = route.steps.getOrNull(idx - 1)?.point
            val way = findBestWay(step, prev, ways) ?: return@mapIndexed step
            val isForward = when (way.oneway) { 1 -> true; -1 -> false; else -> wayDirectionMatchesRoute(prev, step.point, way.points) }
            val lanes = lanesForWay(way, isForward, step.instruction)
            if (lanes.isEmpty()) return@mapIndexed step
            if (lanes.any { it.valid }) real++ else synth++
            step.copy(lanes = lanes)
        }
        Log.d("Overpass", "real=$real synth=$synth / ${route.steps.size}")
        return route.copy(steps = enriched)
    }

    /**
     * Итоговые полосы для way + direction + step.instruction.
     * 1) turn:lanes нужного направления (валидные)
     * 2) fallback на другой набор (валидные)
     * 3) synth из lanes=N (все valid=false — серые, не врут про манёвр)
     */
    private fun lanesForWay(way: WayLanes, isForward: Boolean, instruction: String): List<LaneInfo> {
        val raw = way.rawFor(isForward)
        if (raw.isNotBlank()) {
            val parsed = parseTurnLanes(raw)
            if (parsed.isNotEmpty()) return parsed
        }
        if (way.lanesCount >= 2) return synthLanes(way.lanesCount, instruction)
        return emptyList()
    }

    /**
     * Синтез полос по количеству lanes=N + манёвру.
     * Все полосы valid=false (серые), потому что мы не знаем реального распределения.
     */
    private fun synthLanes(count: Int, instruction: String): List<LaneInfo> {
        if (count < 2) return emptyList()
        val kind = try { NavManeuver.kindOf(instruction) } catch (_: Throwable) { ManeuverKind.STRAIGHT }
        val base = List(count) { LaneInfo(false, listOf("straight")) }
        return when (kind) {
            ManeuverKind.LEFT, ManeuverKind.SLIGHT_LEFT, ManeuverKind.SHARP_LEFT,
            ManeuverKind.FORK_LEFT, ManeuverKind.MERGE_LEFT, ManeuverKind.EXIT_LEFT -> {
                val dir = when (kind) {
                    ManeuverKind.SHARP_LEFT -> "sharp left"
                    ManeuverKind.SLIGHT_LEFT, ManeuverKind.FORK_LEFT,
                    ManeuverKind.MERGE_LEFT, ManeuverKind.EXIT_LEFT -> "slight left"
                    else -> "left"
                }
                listOf(LaneInfo(false, listOf(dir))) + base.drop(1)
            }
            ManeuverKind.RIGHT, ManeuverKind.SLIGHT_RIGHT, ManeuverKind.SHARP_RIGHT,
            ManeuverKind.FORK_RIGHT, ManeuverKind.MERGE_RIGHT, ManeuverKind.EXIT_RIGHT -> {
                val dir = when (kind) {
                    ManeuverKind.SHARP_RIGHT -> "sharp right"
                    ManeuverKind.SLIGHT_RIGHT, ManeuverKind.FORK_RIGHT,
                    ManeuverKind.MERGE_RIGHT, ManeuverKind.EXIT_RIGHT -> "slight right"
                    else -> "right"
                }
                base.dropLast(1) + LaneInfo(false, listOf(dir))
            }
            ManeuverKind.UTURN -> listOf(LaneInfo(false, listOf("uturn"))) + base.drop(1)
            else -> base
        }
    }

    private fun wayDirectionMatchesRoute(
        prev: LatLon?,
        current: LatLon,
        wayPoints: List<LatLon>
    ): Boolean {
        if (wayPoints.size < 2) return true
        if (prev == null) return true
        val tPrev = positionOnWay(prev, wayPoints)
        val tCurr = positionOnWay(current, wayPoints)
        return tCurr >= tPrev
    }

    private fun positionOnWay(point: LatLon, wayPoints: List<LatLon>): Double {
        if (wayPoints.size < 2) return 0.0
        var totalLen = 0.0
        var i = 0
        while (i < wayPoints.size - 1) {
            totalLen += haversine(wayPoints[i].lat, wayPoints[i].lon, wayPoints[i+1].lat, wayPoints[i+1].lon)
            i++
        }
        if (totalLen < 0.01) return 0.0
        var cumBefore = 0.0
        var bestDist = Double.MAX_VALUE
        var bestPos = 0.0
        i = 0
        while (i < wayPoints.size - 1) {
            val a = wayPoints[i]; val b = wayPoints[i+1]
            val segLen = haversine(a.lat, a.lon, b.lat, b.lon)
            val dx = b.lon - a.lon; val dy = b.lat - a.lat
            val segLenSq = dx*dx + dy*dy
            val t = if (segLenSq > 1e-18)
                (((point.lon - a.lon) * dx + (point.lat - a.lat) * dy) / segLenSq).coerceIn(0.0, 1.0)
            else 0.0
            val pLat = a.lat + t * dy
            val pLon = a.lon + t * dx
            val d = haversine(point.lat, point.lon, pLat, pLon)
            if (d < bestDist) {
                bestDist = d
                bestPos = (cumBefore + segLen * t) / totalLen
            }
            cumBefore += segLen
            i++
        }
        return bestPos.coerceIn(0.0, 1.0)
    }

    // ═══════════════════════════════════════════════════════════════════════
    // WAY MATCHING
    // ═══════════════════════════════════════════════════════════════════════

    private fun findBestWay(step: RouteStep, prevPoint: LatLon?, ways: List<WayLanes>): WayLanes? {
        val stepName = step.streetName.lowercase().trim()
            .replace(Regex("[\\s·]+"), " ")
            .replace(Regex("\\s+"), " ")

        // 1) Есть имя — ищем по имени
        if (stepName.isNotBlank() && stepName.length >= 3) {
            var best: WayLanes? = null
            var bestDist = Double.MAX_VALUE
            for (w in ways) {
                if (w.name.isBlank()) continue
                val wName = w.name.lowercase().trim().replace(Regex("\\s+"), " ")
                val match = wName == stepName || wName.contains(stepName) || stepName.contains(wName)
                if (!match) continue
                for (p in w.points) {
                    val d = haversine(step.point.lat, step.point.lon, p.lat, p.lon)
                    if (d < bestDist && d < MATCH_RADIUS_M) { bestDist = d; best = w }
                }
            }
            if (best != null) return best
            // Если имя есть, но не сматчилось — не падаем в fallback, чтобы не взять чужое
            return null
        }

        // 2) Имени нет — ищем ближайший с turn или lanes
        var bestTurn: WayLanes? = null
        var bestTurnDist = Double.MAX_VALUE
        var bestLanes: WayLanes? = null
        var bestLanesDist = Double.MAX_VALUE
        for (w in ways) {
            for (p in w.points) {
                val d = haversine(step.point.lat, step.point.lon, p.lat, p.lon)
                if (d >= MATCH_RADIUS_M) continue
                if (w.hasAnyTurn() && d < bestTurnDist) { bestTurnDist = d; bestTurn = w }
                if (w.lanesCount >= 2 && d < bestLanesDist) { bestLanesDist = d; bestLanes = w }
            }
        }
        return bestTurn ?: bestLanes
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CACHE SELECT — fallback по приоритету, без skip при hasFwd && hasBwd
    // ═══════════════════════════════════════════════════════════════════════

    private fun selectCacheLanes(
        step: RouteStep,
        cached: List<org.example.navigator.data.offline.LanesCache.CachedWay>
    ): String {
        val withTurn = cached.filter {
            it.turnLanes.isNotBlank() || it.turnFwd.isNotBlank() || it.turnBwd.isNotBlank()
        }
        if (withTurn.isEmpty()) return ""

        val stepName = step.streetName.lowercase().trim()
        var best: org.example.navigator.data.offline.LanesCache.CachedWay? = null
        var bestDist = Double.MAX_VALUE

        if (stepName.length >= 3) {
            for (w in withTurn) {
                if (w.name.isBlank()) continue
                val wName = w.name.lowercase().trim()
                if (wName != stepName && !wName.contains(stepName) && !stepName.contains(wName)) continue
                val cLat = (w.minLat + w.maxLat) / 2.0
                val cLon = (w.minLon + w.maxLon) / 2.0
                val d = haversine(step.point.lat, step.point.lon, cLat, cLon)
                if (d < bestDist && d < MATCH_RADIUS_M) { bestDist = d; best = w }
            }
            if (best == null) return ""
        } else {
            for (w in withTurn) {
                val cLat = (w.minLat + w.maxLat) / 2.0
                val cLon = (w.minLon + w.maxLon) / 2.0
                val d = haversine(step.point.lat, step.point.lon, cLat, cLon)
                if (d < bestDist && d < MATCH_RADIUS_M) { bestDist = d; best = w }
            }
        }

        val w = best ?: return ""
        // Приоритет: turnLanes (общий) → turnFwd → turnBwd (fallback: лучше показать)
        return when {
            w.turnLanes.isNotBlank() -> w.turnLanes
            w.turnFwd.isNotBlank()   -> w.turnFwd
            
            else -> ""
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // FETCH — теперь парсит и lanes=N для synth
    // ═══════════════════════════════════════════════════════════════════════

    private fun fetchWays(minLat: Double, minLon: Double, maxLat: Double, maxLon: Double): List<WayLanes> {
        val query = """
            [out:json][timeout:120];
            (
              way["turn:lanes"]($minLat,$minLon,$maxLat,$maxLon);
              way["turn:lanes:forward"]($minLat,$minLon,$maxLat,$maxLon);
              way["turn:lanes:backward"]($minLat,$minLon,$maxLat,$maxLon);
              way["lanes"]($minLat,$minLon,$maxLat,$maxLon);
            );
            out geom tags;
        """.trimIndent()

        for (server in servers) {
            try {
                val body = client.newCall(
                    Request.Builder().url(server)
                        .post(FormBody.Builder().add("data", query).build())
                        .header("User-Agent", "NavigatorApp/2.0").build()
                ).execute().use { if (!it.isSuccessful) null else it.body?.string() } ?: continue

                val json = JSONObject(body)
                val els = json.optJSONArray("elements") ?: continue
                val out = mutableListOf<WayLanes>()

                for (i in 0 until els.length()) {
                    try {
                        val el = els.getJSONObject(i)
                        if (el.optString("type") != "way") continue
                        val tags = el.optJSONObject("tags") ?: continue
                        val geom = el.optJSONArray("geometry") ?: continue
                        if (geom.length() < 2) continue

                        val pts = (0 until geom.length()).mapNotNull { j ->
                            try {
                                val o = geom.getJSONObject(j)
                                LatLon(o.getDouble("lat"), o.getDouble("lon"))
                            } catch (_: Exception) { null }
                        }
                        if (pts.size < 2) continue

                        val hw = tags.optString("highway", "")
                        if (hw in listOf("footway","path","cycleway","steps","pedestrian",
                                         "track","bridleway","construction","proposed")) continue

                        val tl = tags.optString("turn:lanes", "")
                        val tf = tags.optString("turn:lanes:forward", "")
                        val tb = tags.optString("turn:lanes:backward", "")
                        val lanesN = tags.optString("lanes", "").toIntOrNull()
                            ?: tags.optString("lanes:forward", "").toIntOrNull()
                            ?: tags.optString("lanes:backward", "").toIntOrNull()
                            ?: 0
                        val hasTurn = tl.isNotBlank() || tf.isNotBlank() || tb.isNotBlank()
                        if (!hasTurn && lanesN < 2) continue

                        val owRaw = tags.optString("oneway",""); val oneway = when (owRaw) { "yes", "1", "true" -> 1; "-1" -> -1; else -> 0 }
                        out.add(WayLanes(pts, tl, tf, tb, lanesN, hw,
                            tags.optString("name", ""), oneway))
                    } catch (_: Exception) {}
                }
                if (out.isNotEmpty()) return out
            } catch (e: Exception) { Log.w("Overpass", "$server failed: ${e.message}") }
        }
        return emptyList()
    }

    private fun parseTurnLanes(tl: String): List<LaneInfo> {
        if (tl.isBlank()) return emptyList()
        return tl.split("|").map { part ->
            val raw = part.trim()
            if (raw.isBlank() || raw == "none") return@map LaneInfo(false, listOf("straight"))
            val ind = raw.split(";").mapNotNull { r ->
                when (r.trim().lowercase()) {
                    "left" -> "left"
                    "slight_left","slight left" -> "slight left"
                    "sharp_left","sharp left" -> "sharp left"
                    "right" -> "right"
                    "slight_right","slight right" -> "slight right"
                    "sharp_right","sharp right" -> "sharp right"
                    "through","straight","none" -> "straight"
                    "reverse","uturn","u_turn" -> "uturn"
                    "merge_to_left","merge_left" -> "slight left"
                    "merge_to_right","merge_right" -> "slight right"
                    else -> null
                }
            }.ifEmpty { listOf("straight") }
            LaneInfo(true, ind)
        }
    }

    private fun _estLen(pts: List<LatLon>): Double {
        if (pts.size < 2) return 0.0
        var s = 0.0
        var i = 1
        while (i < pts.size) {
            s += haversine(pts[i-1].lat, pts[i-1].lon, pts[i].lat, pts[i].lon)
            i++
        }
        return s
    }

    private fun _splitRouteVar(pts: List<LatLon>, firstM: Double, restM: Double): List<List<LatLon>> {
        if (pts.size < 2) return listOf(pts)
        val out = mutableListOf<List<LatLon>>()
        var cur = mutableListOf(pts[0])
        var acc = 0.0
        var limit = firstM
        var i = 1
        while (i < pts.size) {
            val d = haversine(pts[i-1].lat, pts[i-1].lon, pts[i].lat, pts[i].lon)
            acc += d
            cur.add(pts[i])
            if (acc >= limit) {
                out.add(cur.toList()); cur = mutableListOf(pts[i]); acc = 0.0; limit = restM
            }
            i++
        }
        if (cur.size >= 2) out.add(cur)
        return out
    }

    private fun _fetchChunk(pts: List<LatLon>): List<WayLanes> {
        val minLat = pts.minOf { it.lat } - 0.008
        val maxLat = pts.maxOf { it.lat } + 0.008
        val minLon = pts.minOf { it.lon } - 0.008
        val maxLon = pts.maxOf { it.lon } + 0.008
        return fetchWays(minLat, minLon, maxLat, maxLon)
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat/2)*sin(dLat/2) +
                cos(Math.toRadians(lat1))*cos(Math.toRadians(lat2))*sin(dLon/2)*sin(dLon/2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    suspend fun findCitiesInBox(
        minLat: Double, minLon: Double, maxLat: Double, maxLon: Double,
        limit: Int = 10
    ): List<Triple<Double, Double, String>> = withContext(Dispatchers.IO) {
        try {
            val q = """
                [out:json][timeout:10];
                node[place~"^(city|town)$"]($minLat,$minLon,$maxLat,$maxLon);
                out;
            """.trimIndent()
            val body = client.newCall(
                Request.Builder().url("https://overpass.kumi.systems/api/interpreter")
                    .post(FormBody.Builder().add("data", q).build())
                    .header("User-Agent", "NavigatorApp/2.0").build()
            ).execute().use { it.body?.string() } ?: return@withContext emptyList()
            val json = JSONObject(body)
            val els = json.optJSONArray("elements") ?: return@withContext emptyList()
            val res = mutableListOf<Triple<Double, Double, String>>()
            for (i in 0 until minOf(els.length(), limit * 2)) {
                try {
                    val el = els.getJSONObject(i)
                    val tags = el.optJSONObject("tags") ?: continue
                    val name = tags.optString("name", "")
                    if (name.isBlank()) continue
                    res.add(Triple(el.getDouble("lat"), el.getDouble("lon"), name))
                } catch (_: Exception) {}
            }
            res.take(limit)
        } catch (_: Exception) { emptyList() }
    }
}
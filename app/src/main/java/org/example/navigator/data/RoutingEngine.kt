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
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

class RoutingEngine(ctx: android.content.Context? = null) {

    private val offlineStore: OfflineRouteStore? = ctx?.let { OfflineRouteStore(it) }

    private val http: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(12, 10, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()

    private val servers = listOf(
        "https://router.project-osrm.org",
        "https://routing.openstreetmap.de/routed-car"
    )

    suspend fun reverse(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        try {
            val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lon&accept-language=ru"
            val req = Request.Builder().url(url).header("User-Agent", "NavigatorApp/2.0").build()
            val body = http.newCall(req).execute().use { it.body?.string() } ?: return@withContext ""
            val json = JSONObject(body)
            AddressFormatter.format(json.optString("display_name", ""), json.optJSONObject("address"))
        } catch (_: Exception) { "" }
    }

    suspend fun search(
        query: String,
        nearLat: Double? = null,
        nearLon: Double? = null
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        try {
            val sb = StringBuilder("https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&extratags=1&housenumbers=1&limit=20&q=")
            sb.append(URLEncoder.encode(query, "UTF-8"))
            if (nearLat != null && nearLon != null) {
                val d = 0.5
                sb.append("&viewbox=")
                sb.append(nearLon - d).append(",").append(nearLat - d).append(",")
                sb.append(nearLon + d).append(",").append(nearLat + d)
            }
            val req = Request.Builder().url(sb.toString())
                .header("User-Agent", "NavigatorApp/1.0").build()
            val body = http.newCall(req).execute().use { it.body?.string() }
                ?: return@withContext emptyList()
            val arr = JSONArray(body)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SearchResult(
                    displayName = AddressFormatter.format(
                        o.optString("display_name", ""),
                        o.optJSONObject("address")
                    ),
                    lat = o.getString("lat").toDouble(),
                    lon = o.getString("lon").toDouble(),
                    osmValue = o.optString("type", null),
                    houseNumber = AddressFormatter.houseNumber(
                        o.optString("display_name", ""),
                        o.optJSONObject("address")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("RoutingX", "search error", e)
            emptyList()
        }
    }

    /**
     * Один запрос с alternatives=true — OSRM сам даёт логичные альтернативы.
     * Затем жёсткая фильтрация — оставляем 1-3 САМЫХ ЛОГИЧНЫХ маршрута.
     */
    /**
     * Параллельные запросы ко всем waypoints через async.
     * Публикует промежуточные результаты через onPartial.
     * Итог: до 4 уникальных маршрутов.
     */
    /**
     * GRID SAMPLING — сетка 5×5 waypoints вокруг середины маршрута.
     * Шаг 20 км, 25 точек + direct.
     * Гарантированно находит альтернативные коридоры.
     */
    /** Публичный маршрут через точку: A → waypoint → B */
    suspend fun routeVia(
        fromLat: Double, fromLon: Double,
        viaLat: Double, viaLon: Double,
        toLat: Double, toLon: Double
    ): List<RouteResult> = withContext(Dispatchers.IO) {
        // Пробуем первый сервер
        try {
            val r = tryOneVia(servers[0], fromLat, fromLon, viaLat, viaLon, toLat, toLon)
            if (r.isNotEmpty()) return@withContext r
        } catch (_: Exception) {}
        // Второй сервер
        try {
            tryOneVia(servers[1], fromLat, fromLon, viaLat, viaLon, toLat, toLon)
        } catch (_: Exception) { emptyList() }
    }
    suspend fun route(
        fromLat: Double, fromLon: Double, toLat: Double, toLon: Double,
        onPartial: ((done: Int, total: Int, routes: List<RouteResult>) -> Unit)? = null
    ): List<RouteResult> = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        Log.e("RouteX", "=== START route() ===")

        // ═══ НЕ кэшируем при построении с альтернативами ═══
        // Кэш используется только для прямого маршрута без альтернатив
        // if (!requestAlternatives) { offlineStore?.find(...) }

        val server = servers[0]
        val allResults = mutableListOf<RouteResult>()

        // ═══ 1. Прямой запрос ═══
        Log.e("RouteX", ">>> direct")
        try {
            val direct = tryOne(server, fromLat, fromLon, toLat, toLon)
            Log.e("RouteX", "direct вернул ${direct.size}")
            allResults.addAll(direct)
        } catch (e: Exception) {
            Log.e("RouteX", "direct FAILED: ${e.message}")
        }

        // ═══ 2. Захардкоженные waypoints (города Ставропольского края) ═══
        // Александровское, Благодарный, Ипатово, Светлоград, Будённовск
        val hardcodedWaypoints = listOf(
            Triple(44.7144, 43.0014, "Александровское"),
            Triple(45.0977, 43.4359, "Благодарный"),
            Triple(45.7181, 42.9033, "Ипатово"),
            Triple(45.3330, 42.8558, "Светлоград"),
            Triple(44.7818, 44.1643, "Будённовск")
        )

        // Фильтруем — waypoint должен быть в 50-350 км от старта и конца
        val validWaypoints = hardcodedWaypoints.filter { (wLat, wLon, _) ->
            val dFrom = haversine(fromLat, fromLon, wLat, wLon)
            val dTo = haversine(toLat, toLon, wLat, wLon)
            val totalDist = haversine(fromLat, fromLon, toLat, toLon)
            dFrom > 30000 && dTo > 30000 && (dFrom + dTo) < totalDist * 1.5
        }

        Log.e("RouteX", "валидных waypoints: ${validWaypoints.size}")

        // ═══ 3. Параллельные запросы через валидные города ═══
        if (validWaypoints.isNotEmpty()) {
            val total = validWaypoints.size
            val atomicDone = java.util.concurrent.atomic.AtomicInteger(0)

            coroutineScope {
                val jobs = validWaypoints.map { (wLat, wLon, wName) ->
                    async(Dispatchers.IO) {
                        Log.e("RouteX", ">>> via $wName (${wLat},${wLon})")
                        val result = try {
                            tryOneVia(server, fromLat, fromLon, wLat, wLon, toLat, toLon)
                        } catch (e: Exception) {
                            Log.e("RouteX", "$wName FAILED: ${e.message}")
                            emptyList()
                        }
                        val done = atomicDone.incrementAndGet()
                        if (result.isNotEmpty()) {
                            val r = result[0]
                            Log.e("RouteX", "✓ $wName: ${r.distanceMeters.toInt()}м ${(r.durationSeconds/60).toInt()}мин (done=$done/$total)")
                        } else {
                            Log.e("RouteX", "✗ $wName: EMPTY (done=$done/$total)")
                        }
                        synchronized(allResults) { allResults.addAll(result) }
                        onPartial?.invoke(done, total, filterLogical(allResults.toList()))
                        result
                    }
                }
                jobs.forEach { it.await() }
            }
        }

        val filtered = filterLogical(filterYardRoutes(allResults))
        Log.e("RouteX", "=== RESULT: ${filtered.size} уникальных из ${allResults.size} ===")
        filtered.forEachIndexed { i, r ->
            val mid = if (r.points.size > 0) r.points[r.points.size/2] else null
            Log.e("RouteX", "  #$i: ${r.distanceMeters.toInt()}м ${(r.durationSeconds/60).toInt()}мин mid=(${mid?.lat},${mid?.lon})")
        }

        try {
            filtered.firstOrNull()?.let { best ->
                offlineStore?.save(fromLat, fromLon, toLat, toLon, best)
            }
        } catch (_: Exception) {}

        // Если OSRM ничего не дал — пробуем Valhalla
        if (filtered.isEmpty()) {
            Log.e("RoutingX", "OSRM пуст, пробую Valhalla")
            val v = tryValhalla(fromLat, fromLon, toLat, toLon)
            if (v.isNotEmpty()) {
                return@withContext v
            }
        }
        // ═══ БЫСТРЫЙ RETURN ═══
        return@withContext filtered
    }
    private fun tryOneVia(
        server: String,
        fromLat: Double, fromLon: Double,
        viaLat: Double, viaLon: Double,
        toLat: Double, toLon: Double
    ): List<RouteResult> {
        // ═══ ЯВНОЕ кодирование координат (проблема с ; и , в URL) ═══
        val coords = "$fromLon,$fromLat;$viaLon,$viaLat;$toLon,$toLat"
            .replace(",", "%2C")
            .replace(";", "%3B")
        val radiuses = "15000%3B15000%3B15000"

        val url = "$server/route/v1/driving/$coords" +
                "?overview=full&geometries=geojson&steps=true&radiuses=$radiuses"

        val body = http.newCall(
            Request.Builder().url(url).header("User-Agent", "NavigatorApp/1.0").build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.e("RoutingX", "via HTTP ${resp.code}")
                return emptyList()
            }
            resp.body?.string()
        } ?: return emptyList()

        val root = JSONObject(body)
        if (root.optString("code") != "Ok") {
            Log.e("RoutingX", "via code=${root.optString("code")}")
            return emptyList()
        }
        val routes = root.optJSONArray("routes") ?: return emptyList()
        if (routes.length() == 0) return emptyList()

        val out = mutableListOf<RouteResult>()
        for (rIdx in 0 until routes.length()) {
            try {
                val route = routes.getJSONObject(rIdx)
                val coordsArr = route.getJSONObject("geometry").getJSONArray("coordinates")
                val allPts = (0 until coordsArr.length()).map { i ->
                    val c = coordsArr.getJSONArray(i)
                    LatLon(c.getDouble(1), c.getDouble(0))
                }
                val points = simplify(allPts, 0.00001)

                val legs = route.getJSONArray("legs")
                val allSteps = mutableListOf<RouteStep>()
                for (lIdx in 0 until legs.length()) {
                    val leg = legs.getJSONObject(lIdx)
                    val stepsArr = leg.getJSONArray("steps")
                    for (sIdx in 0 until stepsArr.length()) {
                        val s = stepsArr.getJSONObject(sIdx)
                        val m = s.getJSONObject("maneuver")
                        val loc = m.getJSONArray("location")
                        allSteps.add(RouteStep(
                            instruction = buildInstruction(s),
                            streetName = extractRoadName(s),
                            distance = s.getDouble("distance"),
                            point = LatLon(loc.getDouble(1), loc.getDouble(0)),
                            lanes = parseLanes(s.optJSONArray("intersections"))
                        ))
                    }
                }
                if (allSteps.size < 2) continue
                out.add(RouteResult(allSteps, route.getDouble("distance"), route.getDouble("duration"), points))
            } catch (_: Exception) {}
        }
        return out
    }
    /**
     * Семантическая дедупликация:
     *  - Сравниваем СЕРЕДИНЫ маршрутов
     *  - Если середины в 3 км друг от друга → дубликат
     *  - Иначе → разные маршруты (даже если время близко)
     *  - Максимум 4 маршрута, отсортированы по времени
     */
    private fun filterLogical(raw: List<RouteResult>): List<RouteResult> {
        if (raw.isEmpty()) return emptyList()
        if (raw.size == 1) return raw

        val sorted = raw.sortedBy { it.durationSeconds }

        // Убираем совсем безумные (+50%)
        val baseTime = sorted.first().durationSeconds
        val notCrazy = sorted.filter { it.durationSeconds <= baseTime * 1.5 }

        // ═══ Семантическая дедупликация по геометрии ═══
        val unique = mutableListOf<RouteResult>()
        for (r in notCrazy) {
            if (r.points.size < 2) continue
            val rMid = r.points[r.points.size / 2]

            val isDup = unique.any { existing ->
                if (existing.points.size < 2) return@any false
                val eMid = existing.points[existing.points.size / 2]
                val midDist = haversine(rMid.lat, rMid.lon, eMid.lat, eMid.lon)
                // Если середины ближе 3 км — это один маршрут
                midDist < 3000.0
            }

            if (!isDup) unique.add(r)
        }

        return unique.take(4)
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
    }
    private fun tryOne(
        server: String, fromLat: Double, fromLon: Double, toLat: Double, toLon: Double
    ): List<RouteResult> {
        // alternatives=true → OSRM даст до 3 логичных альтернатив
        // overview=full → точная геометрия
        // БЕЗ exclude — не даём OSRM повода делать странные объезды
        val url = "$server/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat" +
                "?overview=full&geometries=geojson&steps=true&alternatives=true&annotations=true&continue_straight=false"

        val body = http.newCall(
            Request.Builder().url(url).header("User-Agent", "NavigatorApp/1.0").build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.e("RoutingX", "HTTP ${resp.code}")
                return emptyList()
            }
            resp.body?.string()
        } ?: return emptyList()

        val root = JSONObject(body)
        if (root.optString("code") != "Ok") return emptyList()
        val routes = root.optJSONArray("routes") ?: return emptyList()
        if (routes.length() == 0) return emptyList()

        val out = mutableListOf<RouteResult>()
        for (rIdx in 0 until routes.length()) {
            try {
                val route = routes.getJSONObject(rIdx)
                val coordsArr = route.getJSONObject("geometry").getJSONArray("coordinates")
                val allPts = (0 until coordsArr.length()).map { i ->
                    val c = coordsArr.getJSONArray(i)
                    LatLon(c.getDouble(1), c.getDouble(0))
                }
                val points = simplify(allPts, 0.00001)

                val stepsArr = route.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")
                val steps = (0 until stepsArr.length()).map { i ->
                    val s = stepsArr.getJSONObject(i)
                    val m = s.getJSONObject("maneuver")
                    val loc = m.getJSONArray("location")
                    RouteStep(
                        instruction = buildInstruction(s),
                        streetName = extractRoadName(s),
                        distance = s.getDouble("distance"),
                        point = LatLon(loc.getDouble(1), loc.getDouble(0)),
                        lanes = parseLanes(s.optJSONArray("intersections"))
                    )
                }
                if (steps.size < 2) continue
                out.add(RouteResult(steps, route.getDouble("distance"), route.getDouble("duration"), points))
                Log.e("RoutingX", "  raw[$rIdx]: ${points.size} pts, ${route.getDouble("distance").toInt()}м, ${route.getDouble("duration").toInt()}с")
            } catch (_: Exception) {}
        }
        return out
    }

    // ─── Douglas-Peucker ───
    private fun simplify(points: List<LatLon>, tolerance: Double): List<LatLon> {
        if (points.size < 3) return points
        val keep = BooleanArray(points.size)
        keep[0] = true; keep[points.size - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.add(0 to points.size - 1)
        while (stack.isNotEmpty()) {
            val (start, end) = stack.removeLast()
            if (end - start < 2) continue
            var maxDist = 0.0; var maxIdx = start
            for (i in (start + 1) until end) {
                val d = perpDist(points[i], points[start], points[end])
                if (d > maxDist) { maxDist = d; maxIdx = i }
            }
            if (maxDist > tolerance) {
                keep[maxIdx] = true
                stack.add(start to maxIdx); stack.add(maxIdx to end)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }
    private fun perpDist(p: LatLon, a: LatLon, b: LatLon): Double {
        val dx = b.lon - a.lon; val dy = b.lat - a.lat
        if (dx == 0.0 && dy == 0.0) return sqrt((p.lon - a.lon).pow(2) + (p.lat - a.lat).pow(2))
        val t = ((p.lon - a.lon) * dx + (p.lat - a.lat) * dy) / (dx * dx + dy * dy)
        return sqrt((p.lon - (a.lon + t * dx)).pow(2) + (p.lat - (a.lat + t * dy)).pow(2))
    }

    private fun extractRoadName(step: JSONObject): String {
        val name = step.optString("name", "").trim()
        val ref = step.optString("ref", "").trim()
        val refRu = step.optString("ref:ru", "").trim()
        val dest = step.optString("destination", "").trim()
        val roadId = refRu.ifBlank { ref }
        return when {
            name.isNotBlank() && roadId.isNotBlank() && name != roadId -> "$name · $roadId"
            name.isNotBlank() -> name
            roadId.isNotBlank() -> roadId
            dest.isNotBlank() -> dest
            else -> ""
        }
    }

    private fun parseLanes(intersections: JSONArray?): List<LaneInfo> {
        if (intersections == null || intersections.length() == 0) return emptyList()
        val lanesArr = intersections.getJSONObject(0).optJSONArray("lanes") ?: return emptyList()
        if (lanesArr.length() == 0) return emptyList()
        val result = mutableListOf<LaneInfo>()
        for (i in 0 until lanesArr.length()) {
            val l = lanesArr.getJSONObject(i)
            val ind = l.optJSONArray("indications") ?: return emptyList()
            if (ind.length() == 0) return emptyList()
            val indications = (0 until ind.length()).map { ind.getString(it) }
            result.add(LaneInfo(l.optBoolean("valid", true), indications))
        }
        return result
    }

    private fun buildInstruction(step: JSONObject): String {
        val m = step.getJSONObject("maneuver")
        val type = m.optString("type", "")
        val modifier = m.optString("modifier", "")
        val name = step.optString("name", "")
        val ruMod = when (modifier) {
            "left" -> "налево"; "right" -> "направо"
            "slight left" -> "плавно налево"; "slight right" -> "плавно направо"
            "sharp left" -> "резко налево"; "sharp right" -> "резко направо"
            "uturn" -> "разворот"; "straight" -> "прямо"
            else -> modifier
        }
        val fullName = extractRoadName(step)
        val nameForInstr = if (fullName.isNotBlank()) fullName else name
        return when (type) {
            "turn" -> "Поверните $ruMod" + (if (nameForInstr.isNotEmpty()) " на $nameForInstr" else "")
            "depart" -> {
                val isYard = nameForInstr.isNotBlank() && (
                    nameForInstr.lowercase().startsWith("ул") ||
                    nameForInstr.lowercase().contains("улица") ||
                    nameForInstr.lowercase().contains("проспект") ||
                    nameForInstr.lowercase().contains("шоссе") ||
                    nameForInstr.lowercase().contains("переулок") ||
                    nameForInstr.lowercase().contains("бульвар") ||
                    nameForInstr.lowercase().contains("тракт")
                )
                when {
                    nameForInstr.isBlank() -> "Выезжайте из двора"
                    isYard -> "Выезжайте на $nameForInstr"
                    else -> "Выезжайте на $nameForInstr"
                }
            }
            "arrive" -> "Вы прибыли в пункт назначения"
            "roundabout" -> "Круговое движение" + (if (nameForInstr.isNotEmpty()) ", выезд на $nameForInstr" else "")
            "merge" -> "Вливайтесь в поток" + (if (nameForInstr.isNotEmpty()) " на $nameForInstr" else "")
            "fork" -> "Держитесь $ruMod" + (if (nameForInstr.isNotEmpty()) " на $nameForInstr" else "")
            "end of road" -> "Поверните $ruMod" + (if (nameForInstr.isNotEmpty()) " на $nameForInstr" else "")
            "continue" -> if (nameForInstr.isNotEmpty()) "Продолжайте по $nameForInstr" else "Продолжайте движение"
            "new name" -> if (nameForInstr.isNotEmpty()) "Перейдите на $nameForInstr" else "Продолжайте движение"
            else -> listOf(ruMod, nameForInstr).filter { it.isNotEmpty() }.joinToString(" ").ifBlank { "Продолжайте движение" }
        }
    }

    /** Отбрасываем маршруты, где >35% первых 1.5 км — по безымянным дорогам (дворы). */
    private fun filterYardRoutes(routes: List<RouteResult>): List<RouteResult> {
        if (routes.size <= 1) return routes
        return routes.filter { r ->
            if (r.points.size < 4 || r.steps.isEmpty()) return@filter true
            var total = 0.0; var unnamed = 0.0; var cum = 0.0
            for (s in r.steps) {
                if (cum > 1500.0) break
                val seg = s.distance.coerceAtLeast(0.0)
                total += seg
                if (s.streetName.isBlank()) unnamed += seg
                cum += seg
            }
            if (total < 50.0) return@filter true
            val ratio = unnamed / total
            android.util.Log.d("RoutingX", "yard check: ${r.distanceMeters.toInt()}м unnamed=${(ratio*100).toInt()}%")
            ratio < 0.35
        }.ifEmpty { routes }
    }

    // ═══ VALHALLA ═══
    private val valhallaServers = listOf(
        "https://valhalla1.openstreetmap.de/route",
        "https://valhalla.openstreetmap.de/route"
    )

    private suspend fun tryValhalla(
        fromLat: Double, fromLon: Double,
        toLat: Double, toLon: Double
    ): List<RouteResult> = withContext(Dispatchers.IO) {
        val jsonBody = org.json.JSONObject().apply {
            put("locations", org.json.JSONArray().apply {
                put(org.json.JSONObject().apply { put("lat", fromLat); put("lon", fromLon) })
                put(org.json.JSONObject().apply { put("lat", toLat); put("lon", toLon) })
            })
            put("costing", "auto")
            put("directions_options", org.json.JSONObject().apply {
                put("units", "kilometers")
                put("language", "ru-RU")
            })
        }.toString()

        for (server in valhallaServers) {
            try {
                val body = http.newCall(
                    Request.Builder()
                        .url(server)
                        .post(jsonBody.toRequestBody("application/json".toMediaType()))
                        .header("User-Agent", "NavigatorApp/2.0 (Android)")
                        .build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w("RoutingX", "Valhalla $server HTTP ${resp.code}")
                        null
                    } else resp.body?.string()
                } ?: continue

                val root = org.json.JSONObject(body)
                val trip = root.optJSONObject("trip") ?: continue
                val legs = trip.optJSONArray("legs") ?: continue

                val steps = mutableListOf<RouteStep>()
                val points = mutableListOf<LatLon>()

                for (li in 0 until legs.length()) {
                    val leg = legs.getJSONObject(li)
                    val shape = leg.optString("shape", "")
                    if (shape.isNotBlank()) {
                        points.addAll(decodePolyline6(shape))
                    }
                    val maneuvers = leg.optJSONArray("maneuvers") ?: continue
                    for (mi in 0 until maneuvers.length()) {
                        val m = maneuvers.getJSONObject(mi)
                        val loc = m.optJSONObject("location") ?: continue
                        val streets = m.optJSONArray("street_names")
                        val streetName = if (streets != null && streets.length() > 0) {
                            streets.getString(0)
                        } else ""
                        val distanceKm = m.optDouble("length", 0.0)
                        steps.add(RouteStep(
                            instruction = m.optString("instruction", ""),
                            streetName = streetName,
                            distance = distanceKm * 1000.0,
                            point = LatLon(loc.getDouble("lat"), loc.getDouble("lon")),
                            lanes = emptyList()
                        ))
                    }
                }

                if (steps.size < 2) continue
                val summary = trip.optJSONObject("summary")
                val distKm = summary?.optDouble("length", 0.0) ?: 0.0
                val durationSec = summary?.optDouble("time", 0.0) ?: 0.0

                Log.e("RoutingX", "Valhalla OK: ${distKm.toInt()}км ${steps.size} шагов")
                return@withContext listOf(RouteResult(steps, distKm * 1000.0, durationSec, points))
            } catch (e: Exception) {
                Log.w("RoutingX", "Valhalla $server failed: ${e.message}")
            }
        }
        emptyList()
    }

    /** Декодер polyline6 (Valhalla использует precision 1e6) */
    private fun decodePolyline6(encoded: String): List<LatLon> {
        val coords = mutableListOf<LatLon>()
        var index = 0
        var lat = 0
        var lon = 0
        while (index < encoded.length) {
            var shift = 0
            var result = 0
            var b: Int
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lat += dLat

            shift = 0; result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLon = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lon += dLon

            coords.add(LatLon(lat / 1e6, lon / 1e6))
        }
        return coords
    }

    /**
     * Асинхронно обогащает маршруты полосами. Не блокирует UI.
     * Для каждого маршрута публикует обновление через onUpdate.
     * 
     * Вызывать ПОСЛЕ того как пользователь уже видит маршруты из route().
     */
    suspend fun enrichAsync(
        routes: List<RouteResult>,
        onUpdate: (index: Int, enriched: RouteResult) -> Unit
    ): List<RouteResult> = withContext(Dispatchers.IO) {
        if (routes.isEmpty()) return@withContext routes
        try {
            coroutineScope {
                val jobs = routes.mapIndexed { idx, r ->
                    async {
                        if (r.steps.all { it.lanes.isNotEmpty() }) {
                            // уже с полосами — не трогаем
                            return@async r
                        }
                        try {
                            val enriched = OverpassEnricher.enrich(r)
                            if (enriched != r) {
                                onUpdate(idx, enriched)
                            }
                            enriched
                        } catch (e: Throwable) {
                            android.util.Log.e("RoutingX", "enrich[$idx] failed", e)
                            r
                        }
                    }
                }
                jobs.map { it.await() }
            }
        } catch (e: Throwable) {
            android.util.Log.e("RoutingX", "enrichAsync failed", e)
            routes
        }
    }
}

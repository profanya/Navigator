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
import java.util.concurrent.TimeUnit

object OverpassLanesTester {

    data class Result(
        val street: String,
        val wayCount: Int,
        val withLanes: Int,
        val withTurnLanes: Int,
        val sampleLanes: String,
        val synthesis: String,
        val error: String? = null
    ) {
        fun toText(): String = if (error != null) {
            "❌ $error"
        } else buildString {
            appendLine("═══ РЕАЛЬНЫЕ ПОЛОСЫ (OSM) ═══")
            appendLine("Улица: $street")
            appendLine("Way найдено: $wayCount")
            appendLine("С lanes=N:     $withLanes")
            appendLine("С turn:lanes: $withTurnLanes")
            appendLine()
            if (wayCount > 0) {
                appendLine(sampleLanes)
            }
            appendLine()
            appendLine("═══ СИНТЕЗ (по типу манёвра) ═══")
            append(synthesis)
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private val servers = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    /** Синтез для типовых инструкций — показывает что будет в UI */
    private fun testSynthesis(): String {
        val testCases = listOf(
            "Поверните налево",
            "Поверните направо",
            "Разворот",
            "Круговое движение",
            "Держитесь левее",
            "Съезд направо",
            "Продолжайте движение",
            "Продолжайте по трассе М-4",
            "Вы прибыли в пункт назначения"
        )
        return buildString {
            testCases.forEach { instr ->
                val lanes = synthesizeLanes(instr)
                appendLine("«$instr»")
                if (lanes.isEmpty()) {
                    appendLine("  → (без полос)")
                } else {
                    val active = lanes.indexOfFirst { it.valid }
                    val arrow = { ind: String ->
                        when (ind) {
                            "left" -> "←"
                            "slight left" -> "↖"
                            "sharp left" -> "↰"
                            "right" -> "→"
                            "slight right" -> "↗"
                            "sharp right" -> "↱"
                            "uturn" -> "↺"
                            else -> "↑"
                        }
                    }
                    val str = lanes.mapIndexed { i, l ->
                        val a = l.indications.firstOrNull() ?: "straight"
                        if (i == active) "[${arrow(a)}]" else " ${arrow(a)} "
                    }.joinToString(" ")
                    appendLine("  → $str")
                }
            }
        }
    }

    /** Копия логики из OverpassEnricher — для проверки синтеза в тесте */
    private fun synthesizeLanes(instruction: String): List<LaneInfo> {
        if (instruction.isBlank()) return emptyList()
        val low = instruction.lowercase()
        if (low.contains("прибыли") || low.contains("прибытие")) return emptyList()
        if (low.contains("начните") || low.contains("начало движения")) return emptyList()

        val isLeft = low.contains("налево") || low.contains("левее")
        val isRight = low.contains("направо") || low.contains("правее")
        val isUturn = low.contains("разворот")
        val isRound = low.contains("круговое")
        val isFork = low.contains("развилк") || low.contains("держитесь")
        val isMerge = low.contains("вливайтесь")
        val isExit = low.contains("съезд") || low.contains("съезжайте")

        return when {
            isUturn -> listOf(
                LaneInfo(false, listOf("straight")),
                LaneInfo(true, listOf("uturn")),
                LaneInfo(false, listOf("straight"))
            )
            isRound -> listOf(
                LaneInfo(false, listOf("left")),
                LaneInfo(true, listOf("straight")),
                LaneInfo(false, listOf("right"))
            )
            isLeft -> listOf(
                LaneInfo(true, listOf("left")),
                LaneInfo(false, listOf("straight")),
                LaneInfo(false, listOf("straight"))
            )
            isRight -> listOf(
                LaneInfo(false, listOf("straight")),
                LaneInfo(false, listOf("straight")),
                LaneInfo(true, listOf("right"))
            )
            isFork -> if (isLeft) listOf(
                LaneInfo(true, listOf("slight left")),
                LaneInfo(false, listOf("straight"))
            ) else listOf(
                LaneInfo(false, listOf("straight")),
                LaneInfo(true, listOf("slight right"))
            )
            isMerge || isExit -> listOf(
                LaneInfo(true, listOf(if (isLeft) "left" else "right")),
                LaneInfo(false, listOf("straight"))
            )
            else -> listOf(
                LaneInfo(true, listOf("straight")),
                LaneInfo(true, listOf("straight")),
                LaneInfo(true, listOf("straight"))
            )
        }
    }

    suspend fun test(
        streetPattern: String,
        minLat: Double, minLon: Double, maxLat: Double, maxLon: Double
    ): Result = withContext(Dispatchers.IO) {
        val synthText = testSynthesis()
        val query = """
            [out:json][timeout:25];
            way["name"~"$streetPattern",i]($minLat,$minLon,$maxLat,$maxLon);
            out geom tags;
        """.trimIndent()

        var lastError: String? = null
        for (server in servers) {
            try {
                val body = client.newCall(
                    Request.Builder()
                        .url(server)
                        .post(FormBody.Builder().add("data", query).build())
                        .header("User-Agent", "NavigatorApp/2.0 (Android)")
                        .build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) { lastError = "HTTP ${resp.code}"; null }
                    else resp.body?.string()
                } ?: continue

                val json = JSONObject(body)
                val els = json.optJSONArray("elements") ?: continue

                var withLanes = 0
                var withTurn = 0
                val samples = mutableListOf<String>()

                for (i in 0 until els.length()) {
                    try {
                        val el = els.getJSONObject(i)
                        if (el.optString("type") != "way") continue
                        val tags = el.optJSONObject("tags") ?: continue
                        val lanes = tags.optString("lanes", "")
                        val turn = tags.optString("turn:lanes", "")
                        val turnF = tags.optString("turn:lanes:forward", "")
                        val hw = tags.optString("highway", "")

                        if (lanes.isNotBlank()) withLanes++
                        if (turn.isNotBlank() || turnF.isNotBlank()) withTurn++

                        if (samples.size < 4 && (lanes.isNotBlank() || turn.isNotBlank())) {
                            val sb = StringBuilder("  • $hw")
                            if (lanes.isNotBlank()) sb.append(" lanes=$lanes")
                            if (turn.isNotBlank()) sb.append(" turn=[$turn]")
                            samples.add(sb.toString())
                        }
                    } catch (_: Exception) {}
                }

                return@withContext Result(
                    street = streetPattern,
                    wayCount = els.length(),
                    withLanes = withLanes,
                    withTurnLanes = withTurn,
                    sampleLanes = if (samples.isEmpty()) "  (нет данных)" else samples.joinToString("\n"),
                    synthesis = synthText
                )
            } catch (e: Exception) {
                Log.w("LanesTest", "$server failed: ${e.message}")
                lastError = e.message
            }
        }
        Result(streetPattern, 0, 0, 0, "  (Overpass недоступен)", synthText, error = lastError)
    }
}

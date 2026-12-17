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
package org.example.navigator.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.TripHistory

private val Green = Color(0xFF2E7D32)
private val GreenBright = Color(0xFF4CAF50)
private val Lime = Color(0xFF7BE03B)
private val CardBg = Color(0xFF1B1C1F)
private val CardFg = Color(0xFFFFFFFF)
private val CardDim = Color(0xFFB0B3B8)

@Composable
fun AnalyticsScreen(tripHistory: TripHistory) {
    val all = remember { tripHistory.all() }
    val stats = remember { tripHistory.getStats() }
    val daily = remember { tripHistory.getDailyStats(7) }
    val topPlaces = remember { tripHistory.getTopPlaces(5) }
    val timeDist = remember { tripHistory.getTimeDistribution() }
    val fastest = remember { tripHistory.getFastestTrip() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("Аналитика", fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(16.dp))

            if (stats.totalTrips == 0) {
                // Пусто
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.DirectionsCar, null,
                        modifier = Modifier.size(72.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    Spacer(Modifier.height(12.dp))
                    Text("Пока нет поездок", fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Завершите первую навигацию — статистика появится здесь",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            } else {

            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {

                // ═══ Общая статистика (4 карточки) ═══
                item {
                    Text("Общая статистика", fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatBox("Поездок", "${stats.totalTrips}", Modifier.weight(1f))
                        StatBox("Километров",
                            "%.1f".format(stats.totalDistance / 1000.0),
                            Modifier.weight(1f))
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatBox("Времени",
                            fmtDuration(stats.totalDuration),
                            Modifier.weight(1f))
                        StatBox("Ср. скорость",
                            "${stats.avgSpeed.toInt()} км/ч",
                            Modifier.weight(1f))
                    }
                }

                // ═══ Активность по дням (7 дней) ═══
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("Активность за 7 дней", fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            val maxDist = daily.maxOfOrNull { it.distance } ?: 1.0
                            daily.forEach { day ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(day.date, fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(48.dp))
                                    // Bar
                                    Box(
                                        Modifier.weight(1f).height(20.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        val fraction = if (maxDist > 0) (day.distance / maxDist).toFloat() else 0f
                                        if (fraction > 0) {
                                            Box(
                                                Modifier.fillMaxWidth(fraction)
                                                    .height(16.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(GreenBright)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        if (day.distance > 0)
                                            "%.1f км".format(day.distance / 1000.0)
                                        else "—",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.width(60.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // ═══ Топ мест ═══
                if (topPlaces.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("Топ мест", fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                topPlaces.forEachIndexed { i, place ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (i == 0) Lime else MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text("${i + 1}",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (i == 0) Color(0xFF0A3D0A) else MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(place.name.take(40),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis)
                                            Text("${place.count} поездок · %.0f км".format(place.totalDistance / 1000.0),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ═══ Время суток ═══
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("Когда ездишь", fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            val total = timeDist.values.sum().coerceAtLeast(1)
                            timeDist.forEach { (label, count) ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(60.dp))
                                    Box(
                                        Modifier.weight(1f).height(18.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        val fraction = count.toFloat() / total
                                        if (fraction > 0) {
                                            Box(
                                                Modifier.fillMaxWidth(fraction)
                                                    .height(14.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(
                                                        when (label) {
                                                            "Утро" -> Color(0xFFFFB74D)
                                                            "День" -> Lime
                                                            "Вечер" -> GreenBright
                                                            else -> Color(0xFF4A4A4A)
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text("$count", fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.width(30.dp))
                                }
                            }
                        }
                    }
                }

                // ═══ Рекорды ═══
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("Рекорды", fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            RecordRow("Самая длинная поездка",
                                stats.longestTrip?.let { "%.1f км".format(it.distanceMeters / 1000.0) } ?: "—")
                            RecordRow("Самая короткая",
                                stats.shortestTrip?.let { "%.1f км".format(it.distanceMeters / 1000.0) } ?: "—")
                            RecordRow("Макс. средняя скорость",
                                "${stats.maxSpeed.toInt()} км/ч")
                            RecordRow("Средняя поездка",
                                "%.1f км".format(stats.avgTripDistance / 1000.0))
                            RecordRow("Среднее время в пути",
                                fmtDuration(stats.avgTripDuration))
                            if (fastest != null) {
                                RecordRow("Быстрейшая поездка",
                                    fastest.toName.take(30))
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        modifier = modifier
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(label, fontSize = 12.sp, color = CardDim)
            Spacer(Modifier.height(6.dp))
            Text(value, fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = CardFg,
                maxLines = 1)
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

private fun fmtDuration(s: Double): String {
    val t = s.toInt()
    val h = t / 3600
    val m = (t % 3600) / 60
    return when {
        h > 0 -> "${h}ч ${m}м"
        m > 0 -> "${m}м"
        else -> "<1м"
    }
}


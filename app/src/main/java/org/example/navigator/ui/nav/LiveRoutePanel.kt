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

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DarkBg = Color(0xFF1B1C1F)
private val White = Color(0xFFFFFFFF)

@Composable
fun LiveRoutePanel(
    currentStreet: String,
    speedKmh: Float,
    remainingMeters: Double,
    remainingSeconds: Double,
    arrivalEpochMs: Long,
    progressFraction: Float,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = DarkBg,
        contentColor = White,
        shadowElevation = 12.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = White, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(10.dp))
                // 1. РАССТОЯНИЕ
                Text(text = formatDist(remainingMeters), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = White)
                Spacer(Modifier.weight(1f))
                // 2. ВРЕМЯ В ПУТИ
                Text(text = formatTime(remainingSeconds), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = White)
                Spacer(Modifier.weight(1f))
                // 3. ВРЕМЯ ПРИБЫТИЯ
                Text(text = eta(arrivalEpochMs), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = White)
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onStop, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Стоп", tint = White, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            RouteProgressBar(progressFraction)
        }
    }
}

@Composable
private fun RouteProgressBar(fraction: Float) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
        val h = size.height
        val w = size.width
        val trackH = h * 0.55f
        val top = (h - trackH) / 2f
        val r = trackH / 2f

        drawRoundRect(color = Color(0xFF3A3A3C), topLeft = androidx.compose.ui.geometry.Offset(0f, top), size = androidx.compose.ui.geometry.Size(w, trackH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        val startX = w * fraction.coerceIn(0f, 1f)
        drawRoundRect(color = Color(0xFF7BE03B), topLeft = androidx.compose.ui.geometry.Offset(startX, top), size = androidx.compose.ui.geometry.Size(w - startX, trackH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        
        val marks = listOf(0.12f, 0.24f, 0.38f, 0.53f, 0.67f, 0.82f, 0.93f)
        for (m in marks) {
            if (m > fraction) drawRect(color = Color(0xFFFFC400), topLeft = androidx.compose.ui.geometry.Offset(w * m, top), size = androidx.compose.ui.geometry.Size(4f, trackH))
        }
        
        val tw = 12f
        val th = h
        val cx = startX.coerceIn(tw, w - tw)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx - tw / 2f, (h - th) / 2f)
            lineTo(cx + tw / 2f, h / 2f)
            lineTo(cx - tw / 2f, (h + th) / 2f)
            close()
        }
        drawPath(path, color = Color(0xFFFFD400))
        drawPath(path, color = Color(0xFF000000), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
    }
}

private fun formatDist(m: Double): String = when {
    m < 10 -> "Сейчас"
    m < 1000 -> "${m.toInt()} м"
    else -> { val k = m / 1000.0; if (k < 10) "%.1f км".format(k) else "${k.toInt()} км" }
}

private fun formatTime(sec: Double): String {
    val t = sec.toInt(); val h = t / 3600; val m = (t % 3600) / 60
    return if (h > 0) "$h ч $m мин" else "$m мин"
}

private fun eta(ms: Long): String = if (ms <= 0) "--:--" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
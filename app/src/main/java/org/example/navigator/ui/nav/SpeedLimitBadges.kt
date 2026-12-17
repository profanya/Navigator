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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DarkBg = Color(0xFF1B1C1F)
private val White = Color(0xFFFFFFFF)
private val Red = Color(0xFFFF3B30)
private val Yellow = Color(0xFFFFC400)

@Composable
fun SpeedLimitBadges(currentKmh: Float, limitKmh: Int, modifier: Modifier = Modifier) {
    // ═══ Плавная анимация цифры скорости ═══
    val animatedSpeed by animateIntAsState(
        targetValue = currentKmh.toInt().coerceIn(0, 350),
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "speed"
    )

    // ═══ Цвет фона зависит от скорости ═══
    val bgColor by animateColorAsState(
        targetValue = when {
            currentKmh < 1f -> DarkBg
            currentKmh > 130f -> Color(0xFFB71C1C)  // очень быстро
            currentKmh > 100f -> Color(0xFFD32F2F)  // быстро
            currentKmh > 60f -> DarkBg              // обычно
            else -> DarkBg
        },
        animationSpec = tween(300),
        label = "bg"
    )

    // ═══ Текст становится жёлтым при превышении лимита ═══
    val speedTextColor by animateColorAsState(
        targetValue = if (limitKmh > 0 && currentKmh > limitKmh + 5f) Yellow else White,
        animationSpec = tween(300),
        label = "fg"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Скорость — чёрный круг (краснеет при >100)
        Surface(
            shape = CircleShape,
            color = bgColor,
            contentColor = speedTextColor,
            modifier = Modifier.size(54.dp),
            shadowElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (animatedSpeed < 1) "0" else animatedSpeed.toString(),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = speedTextColor
                )
            }
        }
        // Лимит — белый круг с красным кольцом
        if (limitKmh > 0) {
            Surface(
                shape = CircleShape,
                color = White,
                contentColor = DarkBg,
                border = BorderStroke(4.dp, Red),
                modifier = Modifier.size(54.dp),
                shadowElevation = 6.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = limitKmh.toString(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = DarkBg
                    )
                }
            }
        }
    }
}
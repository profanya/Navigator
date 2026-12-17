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
package org.example.navigator.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive loading indicator:
 * — внешняя яркая дуга, «дышит» и вращается
 * — внутренняя тонкая дуга в accent-цвете, вращается в обратную сторону
 */
@Composable
fun ExpressiveLoadingIndicator(
    size: Dp = 28.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
    strokeWidth: Dp = 4.dp
) {
    val transition = rememberInfiniteTransition(label = "expressive")

    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val sweep by transition.animateFloat(
        initialValue = 40f,
        targetValue = 260f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sweep"
    )

    val accentRotation by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "accentRotation"
    )

    val accentSweep by transition.animateFloat(
        initialValue = 20f,
        targetValue = 120f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "accentSweep"
    )

    Canvas(Modifier.size(size)) {
        // ВАЖНО: this.size — это DrawScope.size (Size), а не параметр size: Dp
        val canvasSize: Size = this.size
        val strokePx: Float = strokeWidth.toPx()
        val sidePx: Float = canvasSize.minDimension
        val r: Float = (sidePx - strokePx) / 2f
        val cx: Float = canvasSize.width / 2f
        val cy: Float = canvasSize.height / 2f
        val center = Offset(cx, cy)

        // Внешняя яркая дуга
        rotate(rotation, pivot = center) {
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        // Внутренняя тонкая дуга — accent
        val innerR: Float = r - strokePx * 1.3f
        if (innerR > 0f) {
            rotate(accentRotation, pivot = center) {
                drawArc(
                    color = accentColor.copy(alpha = 0.7f),
                    startAngle = 0f,
                    sweepAngle = accentSweep,
                    useCenter = false,
                    topLeft = Offset(cx - innerR, cy - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = strokePx * 0.6f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

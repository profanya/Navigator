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
package org.example.navigator.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─── M3 Expressive палитра ───
private val DeepGreen = Color(0xFF082010)
private val MidGreen = Color(0xFF1B5E20)
private val LightGreen = Color(0xFF4CAF50)
private val Lime = Color(0xFF7BE03B)
private val White = Color(0xFFFFFFFF)
private val WhiteDim = Color(0xB3FFFFFF)

@Composable
fun SplashScreen(progress: Float, stage: String, version: String) {
    // ─── Spring для прогресса ───
    val smooth by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "p"
    )
    // ─── Вход логотипа ───
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(60); entered = true }
    val logoScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.75f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "logoScale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(400),
        label = "logoAlpha"
    )

    // ─── Бесконечная анимация волн ───
    val inf = rememberInfiniteTransition(label = "splash")
    val wavePhase by inf.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(4500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )
    val breathe by inf.animateFloat(
        initialValue = 0.98f, targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(MidGreen, DeepGreen),
                center = Offset(0.5f, 0.38f),
                radius = 1300f
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        // ═══ ВОЛНЫ M3 EXPRESSIVE ═══
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.38f

            // 3 слоя волн — концентрические окружности с прогрессом
            // Внешний (1) — самый прозрачный
            // Средний (2) — средний
            // Внутренний (3) — яркий, синхронизирован с прогрессом
            for (layer in 1..3) {
                val baseRadius = 140f + layer * 90f
                val radius = baseRadius * (0.85f + 0.15f * breathe)
                val strokeW = (6f - layer).coerceAtLeast(2f)
                val alpha = (0.08f + (4 - layer) * 0.04f)
                drawCircle(
                    color = Lime.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeW)
                )
            }

            // Волны-дуги, бегущие по кругу (как M3 loading)
            for (i in 0..2) {
                val phase = wavePhase + i * (2f * PI.toFloat() / 3f)
                val waveRadius = 170f + i * 55f
                val startAngle = (phase * 180f / PI.toFloat()) % 360f
                val sweepAngle = 60f + 30f * sin(phase)

                drawArc(
                    color = Lime.copy(alpha = 0.45f - i * 0.1f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(cx - waveRadius, cy - waveRadius),
                    size = androidx.compose.ui.geometry.Size(waveRadius * 2, waveRadius * 2),
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }

            // Нижняя волна — заливка под логотипом
            val waveY = h * 0.72f
            val wavePath = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h)
                lineTo(0f, waveY)
                var x = 0f
                while (x <= w) {
                    val y = waveY + sin((x / w * 2 * PI).toFloat() + wavePhase * 1.5f) * 22f
                    lineTo(x, y)
                    x += 8f
                }
                lineTo(w, h)
                close()
            }
            drawPath(
                path = wavePath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        LightGreen.copy(alpha = 0.06f),
                        Lime.copy(alpha = 0.12f)
                    )
                )
            )
        }

        // ═══ ЦЕНТРАЛЬНЫЙ КОНТЕНТ ═══
        Column(
            Modifier.fillMaxSize().padding(horizontal = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))

            // ─── Логотип ───
            Box(
                modifier = Modifier.size(140.dp)
                    .scale(logoScale * breathe),
                contentAlignment = Alignment.Center
            ) {
                // Кольцо прогресса — тонкое
                Canvas(Modifier.fillMaxSize()) {
                    drawArc(
                        color = Lime.copy(alpha = 0.9f),
                        startAngle = -90f,
                        sweepAngle = 360f * smooth,
                        useCenter = false,
                        topLeft = Offset(6f, 6f),
                        size = androidx.compose.ui.geometry.Size(
                            size.width - 12f,
                            size.height - 12f
                        ),
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                }
                // Круг с иконкой — минималистично
                Surface(
                    shape = CircleShape,
                    color = White,
                    shadowElevation = 18.dp,
                    modifier = Modifier.size(104.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Explore,
                            contentDescription = null,
                            tint = MidGreen,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // ─── Название ───
            Text(
                "Navigator",
                fontSize = 36.sp,
                fontWeight = FontWeight.Black,
                color = White,
                letterSpacing = 3.sp
            )

            Spacer(Modifier.height(4.dp))

            Text(
                "OSM · Android Auto",
                fontSize = 11.sp,
                color = WhiteDim,
                letterSpacing = 2.sp
            )

            Spacer(Modifier.weight(1f))

            // ─── Статус ───
            Text(
                stage,
                fontSize = 12.sp,
                color = WhiteDim
            )

            Spacer(Modifier.height(8.dp))

            // ─── Тонкий прогресс-бар ───
            Canvas(Modifier.size(width = 180.dp, height = 3.dp)) {
                // Track
                drawRoundRect(
                    color = White.copy(alpha = 0.1f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f, 1.5f)
                )
                // Progress
                val w = size.width * smooth
                if (w > 2f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(LightGreen, Lime)),
                        size = androidx.compose.ui.geometry.Size(w, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f, 1.5f)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                "v$version",
                fontSize = 10.sp,
                color = White.copy(alpha = 0.4f)
            )

            Spacer(Modifier.height(40.dp))
        }
    }
}

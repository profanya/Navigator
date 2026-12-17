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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.ManeuverIcons
import org.example.navigator.data.RouteStep

private val Green = Color(0xFF2E7D32)
private val GreenPressed = Color(0xFF1B5E20)
private val Orange = Color(0xFFE65100)
private val White = Color.White
private val DimOnGreen = Color(0xCCFFFFFF)

@Composable
fun TurnBanner(
    step: RouteStep?,
    distanceMeters: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = step != null,
        modifier = modifier,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + fadeIn(tween(240)) + scaleIn(
            initialScale = 0.85f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        ),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(220)
        ) + fadeOut(tween(180)) + scaleOut(targetScale = 0.85f, animationSpec = tween(220))
    ) {
        val s = step ?: return@AnimatedVisibility
        TurnBannerContent(s, distanceMeters, onClick, Modifier.fillMaxSize())
    }
}

@Composable
private fun TurnBannerContent(
    step: RouteStep,
    distanceMeters: Double,
    onClick: () -> Unit,
    modifier: Modifier
) {
    // Плавное расстояние; при смене шага - сразу без анимации.
    val animDist = remember { Animatable(distanceMeters.toFloat()) }
    var prevStepKey by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(distanceMeters, step.point) {
        val target = distanceMeters.toFloat().coerceAtLeast(0f)
        val stepKey: Any? = step.point
        if (prevStepKey != stepKey) {
            animDist.snapTo(target)     // новый шаг - мгновенно, без анимации
            prevStepKey = stepKey
        } else {
            animDist.animateTo(target, tween(280, easing = LinearEasing))
        }
    }

    // Цвет «urgency» тоже от анимированного значения - иначе мигает
    val d = animDist.value
    val urgency = when {
        d < 60f -> 1f
        d < 200f -> ((200f - d) / 140f)
        else -> 0f
    }
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulseRaw by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "pulseRaw"
    )
    val pulse = 1f + pulseRaw * urgency * 0.04f

    // МОРФ: круг ↔ квадрат
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 8.dp else 22.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "corner"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "pressScale"
    )

    val baseColor = lerp(Green, Orange, urgency * 0.85f)
    val bgColor by animateColorAsState(
        targetValue = if (pressed) lerp(baseColor, GreenPressed, 0.6f) else baseColor,
        animationSpec = tween(180), label = "bg"
    )

    val shadowElev by animateDpAsState(
        targetValue = if (pressed) 12.dp else (8.dp + (urgency * 6).dp),
        animationSpec = tween(220), label = "shadow"
    )

    Surface(
        modifier = modifier
            .height(72.dp)
            .scale(pulse * pressScale)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        contentColor = White,
        shadowElevation = shadowElev
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = ManeuverIcons.resId(step.instruction),
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialScale = 0.7f
                    )) togetherWith (fadeOut(tween(120)) + scaleOut(
                        targetScale = 0.7f,
                        animationSpec = tween(120)
                    ))
                }, label = "i"
            ) { resId ->
                Icon(
                    painter = painterResource(resId),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = White
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = fmtDist(animDist.value.toDouble()),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = White,
                    maxLines = 1
                )
                if (step.streetName.isNotBlank()) {
                    Text(
                        text = step.streetName.trim(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = DimOnGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun fmtDist(m: Double): String = when {
    m < 10 -> "0 м"
    m < 1000 -> "${m.toInt()} м"
    else -> "%.1f км".format(m / 1000.0).replace('.', ',')
}
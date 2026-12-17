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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MorphButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    text: String? = null,
    size: Dp = 48.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    inverse: Boolean = false,
    cornerIdle: Dp = size / 2,
    cornerPressed: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val corner by animateDpAsState(
        targetValue = if (inverse) {
            if (pressed) cornerIdle else cornerPressed
        } else {
            if (pressed) cornerPressed else cornerIdle
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "corner"
    )

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "scale"
    )

    val bgColor by animateColorAsState(
        targetValue = if (pressed) containerColor.copy(alpha = 0.7f) else containerColor,
        animationSpec = tween(200),
        label = "bg"
    )

    val elevation by animateDpAsState(
        targetValue = if (pressed) 14.dp else 4.dp,
        animationSpec = tween(200),
        label = "elev"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.size(size).scale(scale),
        shape = RoundedCornerShape(corner),
        color = bgColor,
        contentColor = contentColor,
        tonalElevation = 2.dp,
        shadowElevation = elevation,
        interactionSource = interaction
    ) {
        Box(
            Modifier.padding(contentPadding).size(size),
            contentAlignment = Alignment.Center
        ) {
            when {
                icon != null -> Icon(icon, null, Modifier.size(size * 0.5f), tint = contentColor)
                text != null -> Text(
                    text,
                    fontSize = (size.value * 0.35f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
fun MorphActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    cornerIdle: Dp = 28.dp,
    cornerPressed: Dp = 8.dp
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val corner by animateDpAsState(
        targetValue = if (pressed) cornerPressed else cornerIdle,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "corner"
    )

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "scale"
    )

    val bgColor by animateColorAsState(
        targetValue = if (pressed) containerColor.copy(alpha = 0.75f) else containerColor,
        animationSpec = tween(180),
        label = "bg"
    )

    val elevation by animateDpAsState(
        targetValue = if (pressed) 16.dp else 6.dp,
        animationSpec = tween(180),
        label = "elev"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.scale(scale),
        shape = RoundedCornerShape(corner),
        color = bgColor,
        contentColor = contentColor,
        shadowElevation = elevation,
        interactionSource = interaction
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(20.dp), tint = contentColor)
                Spacer(Modifier.width(8.dp))
            }
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = contentColor)
        }
    }
}


// ─── Morph Components ──────────────────────────────────────────────
// Универсальные обёртки с анимацией "круг ↔ квадрат" при нажатии.

@Composable
fun MorphSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    cornerIdle: Dp = 20.dp,
    cornerPressed: Dp = 6.dp,
    shadowElevationIdle: Dp = 2.dp,
    shadowElevationPressed: Dp = 10.dp,
    scalePressed: Float = 0.94f,
    content: @Composable () -> Unit
) {
    val ia = remember { MutableInteractionSource() }
    val pressed by ia.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) cornerPressed else cornerIdle,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "morphCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) scalePressed else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow),
        label = "morphScale"
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) containerColor.copy(alpha = 0.85f) else containerColor,
        animationSpec = tween(180), label = "morphBg"
    )
    val elev by animateDpAsState(
        targetValue = if (pressed) shadowElevationPressed else shadowElevationIdle,
        animationSpec = tween(200), label = "morphElev"
    )
    Surface(
        onClick = onClick,
        modifier = modifier.scale(scale),
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = contentColor,
        shadowElevation = elev,
        interactionSource = ia
    ) { content() }
}

@Composable
fun MorphIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 48.dp,
    containerColor: Color = Color.Transparent,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    MorphButton(
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        size = size,
        containerColor = containerColor,
        contentColor = contentColor,
        cornerIdle = size / 2,
        cornerPressed = 8.dp
    )
}

@Composable
fun MorphTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    cornerIdle: Dp = 22.dp,
    cornerPressed: Dp = 8.dp
) {
    MorphActionButton(
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        text = text,
        containerColor = containerColor,
        contentColor = contentColor,
        cornerIdle = cornerIdle,
        cornerPressed = cornerPressed
    )
}
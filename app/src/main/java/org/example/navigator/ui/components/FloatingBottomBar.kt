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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class BottomBarItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun FloatingBottomBar(
    modifier: Modifier = Modifier,
    items: List<BottomBarItem>,
    currentRoute: String?,
    large: Boolean = false,
    onSelect: (String) -> Unit,
) {
    if (items.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val metrics = remember(large) {
        if (large) BarMetrics(64.dp, 6.dp, 10.dp,
            RoundedCornerShape(32.dp), RoundedCornerShape(40.dp), 56.dp)
        else BarMetrics(44.dp, 4.dp, 6.dp,
            RoundedCornerShape(22.dp), RoundedCornerShape(28.dp), 56.dp)
    }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val itemWidthDp: Dp = if (large) {
        val inner = screenWidthDp - 16.dp * 2 - metrics.panelPadding * 2
        val gaps = metrics.itemGap * (items.size - 1)
        ((inner - gaps) / items.size).coerceAtLeast(48.dp)
    } else metrics.compactItemWidth

    val stepDp = itemWidthDp + metrics.itemGap
    val stepPx = with(density) { stepDp.toPx() }

    val activeIdx = items.indexOfFirst { it.route == currentRoute }.let { if (it < 0) 0 else it }
    var pillX by remember { mutableFloatStateOf(stepPx * activeIdx) }
    var isDragging by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }

    val currentActiveIdx by rememberUpdatedState(activeIdx)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val velocityTracker = remember { VelocityTracker() }
    val rowArrangement = remember(metrics.itemGap) { Arrangement.spacedBy(metrics.itemGap) }

    LaunchedEffect(stepPx) { pillX = stepPx * activeIdx }
    LaunchedEffect(activeIdx, isDragging, stepPx) {
        if (isDragging == 0f) {
            val targetX = stepPx * activeIdx
            if (abs(targetX - pillX) > 0.5f) {
                val anim = Animatable(pillX)
                anim.animateTo(targetX, spring(0.65f, Spring.StiffnessMediumLow)) { pillX = value }
            }
        }
    }

    val pillScaleAnimated by animateFloatAsState(
        targetValue = if (pressed || isDragging > 0f) 1.08f else 1.0f,
        animationSpec = spring(0.85f, Spring.StiffnessMediumLow),
        label = "pillScale",
    )

    Box(
        modifier = modifier.fillMaxWidth().padding(
            start = 16.dp, end = if (large) 16.dp else 0.dp, bottom = 24.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Surface(
            modifier = if (large) Modifier.fillMaxWidth() else Modifier,
            shape = metrics.panelShape,
            color = cs.surfaceContainerHigh.copy(alpha = 0.75f),
            shadowElevation = 0.dp, tonalElevation = 0.dp,
        ) {
            Box(
                modifier = Modifier.pointerInput(items.size, stepPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(false, PointerEventPass.Initial)
                        pressed = true
                        val startX = down.position.x
                        val startPillX = pillX
                        var rawDx = 0f
                        var started = false
                        velocityTracker.resetTracking()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            rawDx = change.position.x - startX
                            if (!started && abs(rawDx) > viewConfiguration.touchSlop) {
                                started = true; isDragging = 1f
                            }
                            if (started) {
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val slop = viewConfiguration.touchSlop
                                val adjusted = rawDx - (if (rawDx > 0f) slop else -slop)
                                pillX = startPillX + adjusted
                            }
                        }
                        if (started) {
                            val velocity = velocityTracker.calculateVelocity().x
                            val slop = viewConfiguration.touchSlop
                            val adjustedEnd = rawDx - (if (rawDx > 0f) slop else -slop)
                            val endX = startPillX + adjustedEnd
                            val fling = abs(velocity) > 1000f
                            val newIdx = when {
                                fling && velocity > 0 && currentActiveIdx < items.size - 1 -> currentActiveIdx + 1
                                fling && velocity < 0 && currentActiveIdx > 0 -> currentActiveIdx - 1
                                else -> (endX / stepPx).roundToInt().coerceIn(0, items.size - 1)
                            }
                            isDragging = 0f
                            if (newIdx != currentActiveIdx) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnSelect(items[newIdx].route)
                            }
                        } else isDragging = 0f
                        pressed = false
                    }
                }.padding(metrics.panelPadding),
            ) {
                var contextMenuTarget by remember { mutableStateOf<BottomBarItem?>(null) }
                Box {
                    Box(
                        modifier = Modifier.width(itemWidthDp).height(metrics.itemHeight)
                            .graphicsLayer {
                                translationX = pillX
                                scaleX = pillScaleAnimated
                                scaleY = pillScaleAnimated
                                shape = metrics.pillShape; clip = true
                            }.background(cs.secondaryContainer),
                    )
                    Row(horizontalArrangement = rowArrangement,
                        verticalAlignment = Alignment.CenterVertically) {
                        items.forEachIndexed { idx, item ->
                            NavIcon(
                                icon = item.icon, label = item.label,
                                selected = idx == activeIdx,
                                selectedTint = cs.onSecondaryContainer,
                                inactiveTint = cs.onSurfaceVariant,
                                large = large, itemWidth = itemWidthDp,
                                itemHeight = metrics.itemHeight,
                                pillShape = metrics.pillShape,
                                onClick = {
                                    if (idx != activeIdx) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentOnSelect(item.route)
                                    }
                                },
                                onLongClick = { contextMenuTarget = item },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIcon(
    icon: ImageVector, label: String, selected: Boolean,
    selectedTint: Color, inactiveTint: Color, large: Boolean,
    itemWidth: Dp, itemHeight: Dp, pillShape: RoundedCornerShape,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        if (selected) selectedTint else inactiveTint,
        tween(200, easing = FastOutSlowInEasing), label = "navTint")
    Box(
        modifier = Modifier.width(itemWidth).height(itemHeight)
            .graphicsLayer { shape = pillShape; clip = true }
            .pointerInput(onClick, onLongClick) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick?.invoke() }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (large) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(2.dp))
                Text(label, style = MaterialTheme.typography.labelSmall,
                    color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else Icon(icon, label, tint = tint)
    }
}

private class BarMetrics(
    val itemHeight: Dp, val itemGap: Dp, val panelPadding: Dp,
    val pillShape: RoundedCornerShape, val panelShape: RoundedCornerShape,
    val compactItemWidth: Dp,
)

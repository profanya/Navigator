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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.Place
import org.example.navigator.data.QuickPlaces
import org.example.navigator.data.RouteDistanceHelper
import org.example.navigator.data.RoutingEngine
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val CardBg = Color(0xFF1B1C1F)
private val CardBgPressed = Color(0xFF2A2B2F)
private val CardFg = Color(0xFFFFFFFF)
private val CardDim = Color(0xFFB0B3B8)
private val GreenAccent = Color(0xFF2E7D32)
private val GreenAccentLight = Color(0xFF7BE03B)

private data class QuickItem(
    val place: Place,
    val label: String?,
    val icon: ImageVector
)

@Composable
fun QuickRoutesBar(
    quickPlaces: QuickPlaces,
    routing: RoutingEngine,
    home: Place?,
    work: Place?,
    recents: List<Place>,
    userLocation: Pair<Double, Double>?,
    currentSpeedKmh: Float = 0f,
    onRouteRequested: (Double, Double, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember(home, work, recents) {
        buildList {
            home?.let { add(QuickItem(it, "Дом", Icons.Default.Home)) }
            work?.let { add(QuickItem(it, "Работа", Icons.Default.Work)) }
            recents.forEach { add(QuickItem(it, null, Icons.Default.History)) }
        }
    }
    if (items.isEmpty()) return

    var realDistances by remember { mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap()) }
    var lastFetchMs by remember { mutableLongStateOf(0L) }
    var lastFetchLat by remember { mutableStateOf(0.0) }
    var lastFetchLon by remember { mutableStateOf(0.0) }

    LaunchedEffect(userLocation, items) {
        val loc = userLocation ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        val moved = if (lastFetchLat != 0.0 || lastFetchLon != 0.0) {
            haversine(lastFetchLat, lastFetchLon, loc.first, loc.second)
        } else 9999.0
        val elapsed = now - lastFetchMs
        if (realDistances.isNotEmpty() && elapsed < 8000 && moved < 100) return@LaunchedEffect
        lastFetchMs = now
        lastFetchLat = loc.first
        lastFetchLon = loc.second
        try {
            val targets = items.map { it.place.lat to it.place.lon }
            val dists = RouteDistanceHelper.distancesFrom(loc.first, loc.second, targets)
            val update = mutableMapOf<String, Pair<Double, Double>>()
            items.forEachIndexed { i, item ->
                val key = cacheKeyFor(item)
                val d = dists.getOrNull(i)
                if (d != null && d.viaRoute) update[key] = d.meters to d.durationSeconds
            }
            if (update.isNotEmpty()) realDistances = realDistances + update
        } catch (_: Exception) {}
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) {
        items(items, key = { it.place.name + it.place.lat + it.place.lon }) { item ->
            val key = cacheKeyFor(item)
            val cached = realDistances[key] ?: quickPlaces.getRouteCache(key)
            QuickRouteCard(
                item = item,
                routeData = cached,
                userLocation = userLocation,
                currentSpeedKmh = currentSpeedKmh,
                onClick = { onRouteRequested(item.place.lat, item.place.lon, item.place.name) }
            )
        }
    }
}

private fun cacheKeyFor(item: QuickItem): String = when (item.label) {
    "Дом" -> "home"
    "Работа" -> "work"
    else -> "name_${item.place.name.take(60)}"
}

@Composable
private fun QuickRouteCard(
    item: QuickItem,
    routeData: Pair<Double, Double>?,
    userLocation: Pair<Double, Double>?,
    currentSpeedKmh: Float,
    onClick: () -> Unit
) {
    val straightDist = userLocation?.let {
        haversine(it.first, it.second, item.place.lat, item.place.lon)
    } ?: 0.0

    val targetDist: Double? = when {
        straightDist > 1.0 && routeData != null && routeData.first > 0 -> {
            val ratio = (routeData.first / straightDist.coerceAtLeast(1.0)).coerceIn(1.05, 2.0)
            straightDist * ratio
        }
        straightDist > 1.0 -> straightDist * 1.4
        routeData != null && routeData.first > 0 -> routeData.first
        else -> null
    }

    val targetTime: Double? = when {
        targetDist == null -> null
        currentSpeedKmh > 15f -> {
            val speedMs = currentSpeedKmh * 1000.0 / 3600.0
            targetDist / speedMs
        }
        routeData != null && routeData.second > 0 -> routeData.second
        targetDist > 0 -> targetDist / 13.9
        else -> null
    }

    val animDist by animateFloatAsState(
        targetValue = (targetDist ?: 0.0).toFloat(),
        animationSpec = tween(400, easing = FastOutSlowInEasing),
        label = "qd"
    )
    val animTime by animateFloatAsState(
        targetValue = (targetTime ?: 0.0).toFloat(),
        animationSpec = tween(400, easing = FastOutSlowInEasing),
        label = "qt"
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 28.dp else 20.dp,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "cardCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "cardScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (pressed) CardBgPressed else CardBg,
        animationSpec = tween(280),
        label = "cardBg"
    )
    val elevation by animateDpAsState(
        targetValue = if (pressed) 12.dp else 6.dp,
        animationSpec = tween(280),
        label = "cardElev"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        contentColor = CardFg,
        shadowElevation = elevation,
        interactionSource = interaction,
        modifier = Modifier.scale(scale)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (pressed) GreenAccentLight else GreenAccent,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        item.icon, null,
                        tint = if (pressed) Color(0xFF0A3D0A) else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.widthIn(max = 160.dp)) {
                Text(
                    item.label ?: item.place.name.take(24),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CardFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (targetDist != null && targetTime != null) {
                    Text(
                        fmtDistTime(animDist.toDouble(), animTime.toDouble()),
                        fontSize = 12.sp,
                        color = CardDim,
                        maxLines = 1
                    )
                } else {
                    Text("—", fontSize = 12.sp, color = CardDim)
                }
            }
        }
    }
}

private fun fmtDistTime(distMeters: Double, durSeconds: Double): String {
    val d = when {
        distMeters < 100.0 -> "рядом"
        distMeters < 1000.0 -> "${distMeters.toInt()} м"
        else -> {
            val km = distMeters / 1000.0
            if (km < 10.0) "%.1f км".format(km).replace('.', ',') else "${km.toInt()} км"
        }
    }
    val t = when {
        durSeconds < 60 -> "<1 мин"
        durSeconds < 3600 -> "${(durSeconds / 60.0).roundToInt()} мин"
        else -> {
            val totalMin = (durSeconds / 60.0).roundToInt()
            "${totalMin / 60} ч ${totalMin % 60} мин"
        }
    }
    return "$d · $t"
}

private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a))
}
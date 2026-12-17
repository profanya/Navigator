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

import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.example.navigator.data.RouteResult
import org.example.navigator.ui.components.MorphActionButton
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

// ─── Цвета ───
private val BgDark = Color(0xFF0F1410)
private val CardDark = Color(0xFF1B1C1F)
private val CardDarkHigh = Color(0xFF25272B)
private val Green = Color(0xFF2E7D32)
private val GreenBright = Color(0xFF4CAF50)
private val Lime = Color(0xFF7BE03B)
private val White = Color.White
private val Dim = Color(0xFFB0B3B8)

@Composable
fun RoutePickerScreen(
    destinationName: String,
    routes: List<RouteResult>,
    userLat: Double,
    userLon: Double,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableIntStateOf(0) }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleRef by remember { mutableStateOf<Style?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var mapReady by remember { mutableStateOf(false) }
    var firstBoundsDone by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(BgDark)) {

        // ═══════════════════════════════════════════════════════
        //  КАРТА НА ВЕСЬ ЭКРАН
        // ═══════════════════════════════════════════════════════
        if (routes.isNotEmpty()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    MapLibre.getInstance(c)
                    MapView(c).apply {
                        onCreate(null)
                        getMapAsync { map ->
                            map.setStyle(
                                Style.Builder().fromUri("https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json")
                            ) { style ->
                                try {
                                    // // MapStyleExpressive.apply(style)
                                } catch (_: Throwable) {}

                                // Альтернативы
                                style.addSource(GeoJsonSource("rp-alt", FeatureCollection.fromFeatures(arrayOf())))
                                style.addLayer(
                                    LineLayer("rp-alt-layer", "rp-alt").withProperties(
                                        PropertyFactory.lineColor(AndroidColor.parseColor("#78909C")),
                                        PropertyFactory.lineWidth(5f),
                                        PropertyFactory.lineCap("round"),
                                        PropertyFactory.lineJoin("round"),
                                        PropertyFactory.lineOpacity(0.85f)
                                    )
                                )

                                // Выбранный
                                style.addSource(GeoJsonSource("rp-sel", FeatureCollection.fromFeatures(arrayOf())))
                                style.addLayer(
                                    LineLayer("rp-sel-shadow", "rp-sel").withProperties(
                                        PropertyFactory.lineColor(AndroidColor.parseColor("#1B3D1B")),
                                        PropertyFactory.lineWidth(12f),
                                        PropertyFactory.lineCap("round"),
                                        PropertyFactory.lineJoin("round")
                                    )
                                )
                                style.addLayer(
                                    LineLayer("rp-sel-layer", "rp-sel").withProperties(
                                        PropertyFactory.lineColor(AndroidColor.parseColor("#4CAF50")),
                                        PropertyFactory.lineWidth(7f),
                                        PropertyFactory.lineCap("round"),
                                        PropertyFactory.lineJoin("round")
                                    )
                                )

                                // Пользователь
                                style.addSource(GeoJsonSource("rp-user", FeatureCollection.fromFeatures(arrayOf())))
                                style.addLayer(
                                    CircleLayer("rp-user-layer", "rp-user").withProperties(
                                        PropertyFactory.circleRadius(9f),
                                        PropertyFactory.circleColor(AndroidColor.parseColor("#0061FF")),
                                        PropertyFactory.circleStrokeWidth(3f),
                                        PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
                                    )
                                )

                                // Назначение
                                style.addSource(GeoJsonSource("rp-dest", FeatureCollection.fromFeatures(arrayOf())))
                                style.addLayer(
                                    CircleLayer("rp-dest-layer", "rp-dest").withProperties(
                                        PropertyFactory.circleRadius(10f),
                                        PropertyFactory.circleColor(AndroidColor.parseColor("#2E7D32")),
                                        PropertyFactory.circleStrokeWidth(3f),
                                        PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
                                    )
                                )

                                styleRef = style
                                mapReady = true
                            }
                            mapRef = map
                        }
                        mapView = this
                    }
                }
            )
        }

        // Lifecycle
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val obs = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START -> mapView?.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                    Lifecycle.Event.ON_STOP -> mapView?.onStop()
                    Lifecycle.Event.ON_DESTROY -> mapView?.onDestroy()
                    else -> {}
                }
            }
            lifecycle.addObserver(obs)
            onDispose { lifecycle.removeObserver(obs) }
        }

        // Заполняем точки при загрузке
        LaunchedEffect(mapReady, routes) {
            if (!mapReady || routes.isEmpty()) return@LaunchedEffect
            val style = styleRef ?: return@LaunchedEffect
            val firstPt = routes.firstOrNull()?.points?.firstOrNull()
            val userPoint: Point? = when {
                userLat != 0.0 && userLon != 0.0 -> Point.fromLngLat(userLon, userLat)
                firstPt != null -> Point.fromLngLat(firstPt.lon, firstPt.lat)
                else -> null
            }
            if (userPoint != null) {
                style.getSourceAs<GeoJsonSource>("rp-user")?.setGeoJson(userPoint)
            }
            routes.firstOrNull()?.points?.lastOrNull()?.let { dest ->
                style.getSourceAs<GeoJsonSource>("rp-dest")
                    ?.setGeoJson(Point.fromLngLat(dest.lon, dest.lat))
            }
            if (!firstBoundsDone) {
                try {
                    val b = LatLngBounds.Builder()
                    routes.forEach { r -> r.points.forEach { p -> b.include(LatLng(p.lat, p.lon)) } }
                    if (userLat != 0.0 && userLon != 0.0) b.include(LatLng(userLat, userLon))
                    // Отступы: слева/сверху/справа/снизу.
                    // Низ большой — чтобы маршруты были НАД панелью с карточками.
                    mapRef?.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(b.build(), 100, 100, 100, 700),
                        800
                    )
                    firstBoundsDone = true
                } catch (_: Throwable) {}
            }
        }

        // Обновляем маршруты при смене выбранного
        LaunchedEffect(selected, mapReady, routes) {
            if (!mapReady) return@LaunchedEffect
            val style = styleRef ?: return@LaunchedEffect
            val altFeatures = routes.filterIndexed { i, _ -> i != selected }
                .filter { it.points.size >= 2 }
                .map { r -> Feature.fromGeometry(LineString.fromLngLats(
                    r.points.map { Point.fromLngLat(it.lon, it.lat) }
                )) }
            style.getSourceAs<GeoJsonSource>("rp-alt")
                ?.setGeoJson(FeatureCollection.fromFeatures(altFeatures.toTypedArray()))
            routes.getOrNull(selected)?.points?.let { pts ->
                if (pts.size >= 2) {
                    val f = Feature.fromGeometry(LineString.fromLngLats(
                        pts.map { Point.fromLngLat(it.lon, it.lat) }
                    ))
                    style.getSourceAs<GeoJsonSource>("rp-sel")
                        ?.setGeoJson(FeatureCollection.fromFeatures(arrayOf(f)))
                }
            }
        }

        // ═══════════════════════════════════════════════════════
        //  ВЕРХНЯЯ ПАНЕЛЬ — поверх карты
        // ═══════════════════════════════════════════════════════
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Кнопка назад — MorphButton (круг↔квадрат)
            org.example.navigator.ui.components.MorphButton(
                onClick = onDismiss,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                size = 48.dp,
                containerColor = CardDark,
                contentColor = White
            )

            Spacer(Modifier.weight(1f))

            // Кнопка «+ Остановка» — с анимацией
            MorphActionButton(
                onClick = {
                    try { org.example.navigator.data.NavBus.startWaypointAdd() } catch (_: Throwable) {}
                },
                icon = Icons.Default.Add,
                text = "Остановка",
                containerColor = Green,
                contentColor = White,
                cornerIdle = 24.dp,
                cornerPressed = 8.dp
            )
        }

        // ═══════════════════════════════════════════════════════
        //  НИЖНЯЯ ПАНЕЛЬ — список маршрутов поверх карты
        // ═══════════════════════════════════════════════════════
        Surface(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = CardDark.copy(alpha = 0.95f),
            shadowElevation = 16.dp
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                // Название пункта назначения
                Text(
                    "Куда: ${destinationName.take(50)}",
                    fontSize = 13.sp,
                    color = Dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(12.dp))

                // Карточки маршрутов
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                ) {
                    itemsIndexed(routes) { idx, route ->
                        RouteOptionCard(
                            index = idx,
                            route = route,
                            selected = idx == selected,
                            isBest = idx == 0,
                            onClick = { selected = idx }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Кнопки Отмена / Поехали
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MorphActionButton(
                        onClick = onDismiss,
                        text = "Отмена",
                        containerColor = CardDarkHigh,
                        contentColor = Dim
                    )
                    Spacer(Modifier.weight(1f))
                    MorphActionButton(
                        onClick = { onSelect(selected) },
                        icon = Icons.Default.DirectionsCar,
                        text = "Поехали",
                        containerColor = Green,
                        contentColor = White
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteOptionCard(
    index: Int,
    route: RouteResult,
    selected: Boolean,
    isBest: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) Green else CardDarkHigh
    val fg = White
    val dim = if (selected) Color(0xCCFFFFFF) else Dim

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "cardScale"
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 8.dp else 22.dp,
        animationSpec = tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "cardCorner"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = bg,
        shadowElevation = if (selected) 8.dp else 2.dp,
        interactionSource = interaction,
        modifier = Modifier.scale(scale)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) White else CardDark,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (selected) {
                        Icon(Icons.Default.Check, null,
                            modifier = Modifier.size(24.dp),
                            tint = Green)
                    } else {
                        Text("${index + 1}", fontSize = 20.sp,
                            fontWeight = FontWeight.Bold, color = White)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(fmtTime(route.durationSeconds), fontSize = 22.sp,
                    fontWeight = FontWeight.Bold, color = fg)
                Text(fmtDist(route.distanceMeters), fontSize = 13.sp, color = dim)
                if (isBest && !selected) {
                    Text("Быстрейший", fontSize = 11.sp,
                        color = Lime, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun fmtTime(s: Double): String {
    val t = s.toInt()
    val h = t / 3600
    val m = (t % 3600) / 60
    return if (h > 0) "$h ч $m мин" else "$m мин"
}

private fun fmtDist(m: Double): String {
    val k = m / 1000.0
    return if (k < 10) "%.1f км".format(k).replace('.', ',') else "${k.toInt()} км"
}

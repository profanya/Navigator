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
package org.example.navigator.ui.map

import android.graphics.Color as AndroidColor
import android.util.Log
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.example.navigator.data.LatLon
import org.example.navigator.data.PoiKind
import org.example.navigator.data.NavBus
import org.example.navigator.data.CameraState
import org.example.navigator.ui.nav.NavState
import org.example.navigator.ui.search.PlaceInfo
import org.example.navigator.ui.components.MorphButton
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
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
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    state: NavState,
    userLocation: Pair<Double, Double>?,
    selectedPoi: PlaceInfo?,
    focusPoint: LatLon?,
    onFocusComplete: () -> Unit,
    onPoiTap: (PlaceInfo) -> Unit,
    /** Точки перекрёстков — кнопки-кружки, только в dev-режиме */
    editStepPoints: List<Triple<Double, Double, String>> = emptyList(),
    onEditStep: ((lat: Double, lon: Double, name: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    paused: Boolean = false,
    bearing: Float = 0f,
    devMode: Boolean = false,
    onLongPress: ((lat: Double, lon: Double, name: String) -> Unit)? = null,
    recenterToken: Int = 0,
) {
    val ctx = LocalContext.current
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleRef by remember { mutableStateOf<Style?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var firstFix by remember { mutableStateOf(false) }
    var mapReady by remember { mutableStateOf(false) }
    var is3DActive by remember { mutableStateOf(false) }
    val poiList by NavBus.poi.collectAsState()
    var followUser by remember { mutableStateOf(true) }
    LaunchedEffect(state.isNavigating) { if (state.isNavigating) followUser = true }
    LaunchedEffect(mapReady) {
        if (!mapReady) return@LaunchedEffect
        NavBus.camera.collect { cam ->
            if (cam == null) return@collect
            if (!followUser) return@collect
            try {
                val m = mapRef ?: return@collect
                m.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(cam.lat, cam.lon))
                    .zoom(cam.zoom)
                    .bearing(cam.bearing)
                    .tilt(cam.tilt)
                    .build()
            } catch (_: Throwable) {}
        }
    }
        // ═══ 3D: tilt=45° и bearing по направлению ═══
        LaunchedEffect(bearing, state.isNavigating, mapReady, is3DActive) {
        if (!mapReady) return@LaunchedEffect
        try {
            val m = mapRef ?: return@LaunchedEffect
            val cur = m.cameraPosition
            val wantTilt = if (state.isNavigating || is3DActive) 45.0 else 0.0
            val wantBearing = if (state.isNavigating) bearing.toDouble() else cur.bearing
            if (kotlin.math.abs(cur.tilt - wantTilt) > 0.3 || kotlin.math.abs(cur.bearing - wantBearing) > 0.3) {
                m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(cur).tilt(0.0).bearing(wantBearing).build()), 400)
            }
        } catch (_: Throwable) {}
    }
        // ═══ 3D: tilt=45° и bearing по направлению ═══
        LaunchedEffect(bearing, state.isNavigating, mapReady, is3DActive) {
        if (!mapReady) return@LaunchedEffect
        try {
            val m = mapRef ?: return@LaunchedEffect
            val cur = m.cameraPosition
            val wantTilt = if (state.isNavigating || is3DActive) 45.0 else 0.0
            val wantBearing = if (state.isNavigating) bearing.toDouble() else cur.bearing
            if (kotlin.math.abs(cur.tilt - wantTilt) > 0.3 || kotlin.math.abs(cur.bearing - wantBearing) > 0.3) {
                m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(cur).tilt(0.0).bearing(wantBearing).build()), 400)
            }
        } catch (_: Throwable) {}
    }
    var editScreenPositions by remember {
        mutableStateOf<List<Triple<Float, Float, Int>>>(emptyList())
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                MapLibre.getInstance(c)
                MapView(c).apply {
                    onCreate(null)
                    getMapAsync { map ->
                        // Отключаем встроенный компас (слишком высоко в углу)
                        try { map.uiSettings.isCompassEnabled = false
                        map.uiSettings.isRotateGesturesEnabled = false
                        map.uiSettings.isTiltGesturesEnabled = false } catch (_: Throwable) {}
                                                map.setStyle(Style.Builder().fromUri(org.example.navigator.data.ThemeManager.currentStyle())) { style -> 
        // Принудительно включаем здания на всех зумах
        if (style.getLayer("custom-buildings") == null) {
            style.addLayer(org.maplibre.android.style.layers.FillLayer("custom-buildings", "building").withProperties(
                org.maplibre.android.style.layers.PropertyFactory.fillColor("#2A2B2F"),
                org.maplibre.android.style.layers.PropertyFactory.fillOpacity(0.8f)
            ))
        }
                            // // MapStyleExpressive.apply(style)

                            // ═══ Курсор: синий круг с белой обводкой (виден всегда) ═══
                            style.addSource(GeoJsonSource("user-loc", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(
                                CircleLayer("user-loc-layer", "user-loc").withProperties(
                                    PropertyFactory.circleRadius(14f),
                                    PropertyFactory.circleColor(AndroidColor.parseColor("#FFC400")),
                                    PropertyFactory.circleStrokeWidth(4f),
                                    PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
                                )
                            )
                            // Внутренняя точка
                            style.addLayer(
                                CircleLayer("user-dot-layer", "user-loc").withProperties(
                                    PropertyFactory.circleRadius(5f),
                                    PropertyFactory.circleColor(AndroidColor.WHITE)
                                )
                            )
                            // Альтернативы (серые линии) — под основным маршрутом
                            style.addSource(GeoJsonSource("alternatives", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(
                                LineLayer("alternatives-layer", "alternatives").withProperties(
                                    PropertyFactory.lineColor(AndroidColor.parseColor("#00000000")),
                                    PropertyFactory.lineWidth(10f),
                                    PropertyFactory.lineCap("round"),
                                    PropertyFactory.lineJoin("round"),
                                    PropertyFactory.lineOpacity(0.6f)
                                )
                            )

                            style.addSource(GeoJsonSource("route", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(
                                LineLayer("route-line", "route").withProperties(
                                    PropertyFactory.lineColor(AndroidColor.parseColor("#7BE03B")),
                                    PropertyFactory.lineWidth(12f),
                                    PropertyFactory.lineCap("round"),
                                    PropertyFactory.lineJoin("round")
                                )
                            )
                            style.addSource(GeoJsonSource("selected-poi", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(
                                CircleLayer("selected-poi-layer", "selected-poi").withProperties(
                                    PropertyFactory.circleRadius(12f),
                                    PropertyFactory.circleColor(AndroidColor.parseColor("#FFD400")),
                                    PropertyFactory.circleStrokeWidth(4f),
                                    PropertyFactory.circleStrokeColor(AndroidColor.parseColor("#2E7D32"))
                                )
                            )
                            style.addSource(GeoJsonSource("poi-fuel", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(CircleLayer("poi-fuel-layer", "poi-fuel").withProperties(PropertyFactory.circleRadius(8f), PropertyFactory.circleColor(AndroidColor.parseColor("#D32F2F")), PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor(AndroidColor.WHITE)))
                            style.addSource(GeoJsonSource("poi-pharmacy", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(CircleLayer("poi-pharmacy-layer", "poi-pharmacy").withProperties(PropertyFactory.circleRadius(7f), PropertyFactory.circleColor(AndroidColor.parseColor("#2E7D32")), PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor(AndroidColor.WHITE)))
                            style.addSource(GeoJsonSource("poi-other", FeatureCollection.fromFeatures(arrayOf())))
                            style.addLayer(CircleLayer("poi-other-layer", "poi-other").withProperties(PropertyFactory.circleRadius(7f), PropertyFactory.circleColor(AndroidColor.parseColor("#90A4AE")), PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor(AndroidColor.WHITE)))
                            localizePlaceLabels(style)
                            styleRef = style
                            mapReady = true
                        }

                        map.addOnCameraMoveStartedListener {
                            try { followUser = false } catch (_: Throwable) {}
                        }
                        map.addOnCameraIdleListener {
                            try {
                                val cp = map.cameraPosition
                                val t = cp.target ?: return@addOnCameraIdleListener
                                NavBus.setCamera(CameraState(
                                    lat = t.latitude,
                                    lon = t.longitude,
                                    zoom = cp.zoom,
                                    bearing = cp.bearing.toDouble(),
                                    tilt = cp.tilt.toDouble()
                                ))
                            } catch (_: Throwable) {}
                        }
                        map.addOnCameraMoveListener {
                            try {
                                if (devMode && editStepPoints.isNotEmpty()) {
                                    val np = mutableListOf<Triple<Float, Float, Int>>()
                                    var ci = 0
                                    while (ci < editStepPoints.size) {
                                        val p = editStepPoints[ci]
                                        val sp = map.projection.toScreenLocation(
                                            org.maplibre.android.geometry.LatLng(p.first, p.second)
                                        )
                                        np.add(Triple(sp.x, sp.y, ci))
                                        ci++
                                    }
                                    editScreenPositions = np
                                }
                            } catch (_: Throwable) {}
                        }
                        map.addOnMapClickListener { latLng ->
                            try {
                                val poi = queryPoiAt(map, latLng)
                                if (poi != null) { onPoiTap(poi); true } else false
                            } catch (e: Throwable) {
                                Log.e("NavDebug", "poi click error", e); false
                            }
                        }
                        map.addOnMapLongClickListener { latLng ->
                            try {
                                val poi = queryPoiAt(map, latLng)
                                val name = poi?.displayName
                                    ?: "Точка %.5f,%.5f".format(latLng.latitude, latLng.longitude)
                                onLongPress?.invoke(latLng.latitude, latLng.longitude, name)
                                true
                            } catch (e: Throwable) {
                                Log.e("NavDebug", "poi long click error", e)
                                false
                            }
                        }

                        val cur = userLocation
                        if (cur != null && cur.first != 0.0 && cur.second != 0.0
                            && kotlin.math.abs(cur.first) > 0.1 && kotlin.math.abs(cur.second) > 0.1) {
                            map.cameraPosition = CameraPosition.Builder()
                                .target(LatLng(cur.first, cur.second))
                                .zoom(15.0)
                                .build()
                            firstFix = true
                        }
                        mapRef = map
                    }
                    mapView = this
                }
            }
        )

        LaunchedEffect(paused) {
            try {
                if (paused) mapView?.onPause() else mapView?.onResume()
            } catch (_: Throwable) {}
        }

        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> mapView?.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                    Lifecycle.Event.ON_STOP -> mapView?.onStop()
                    Lifecycle.Event.ON_DESTROY -> mapView?.onDestroy()
                    else -> {}
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
            lifecycle.removeObserver(observer)
            // не уничтожаем MapView полностью — он переиспользуется
        }
        }

        LaunchedEffect(selectedPoi, mapReady) {
            if (!mapReady) return@LaunchedEffect
            val src = styleRef?.getSourceAs<GeoJsonSource>("selected-poi") ?: return@LaunchedEffect
            if (selectedPoi == null) {
                src.setGeoJson(FeatureCollection.fromFeatures(arrayOf()))
            } else {
                src.setGeoJson(Point.fromLngLat(selectedPoi.lon, selectedPoi.lat))
            }
        }

        LaunchedEffect(focusPoint, mapReady) {
            if (!mapReady) return@LaunchedEffect
            val p = focusPoint ?: return@LaunchedEffect
            try {
                Log.d("NavDebug", "MapScreen focus → ${p.lat},${p.lon}")
                val map = mapRef
                if (map != null) {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), 17.5)
                    )
                    Log.d("NavDebug", "animateCamera OK")
                } else {
                    Log.w("NavDebug", "mapRef null — пропускаю")
                }
            } catch (e: Throwable) {
                Log.e("NavDebug", "focus error", e)
            } finally {
                try { onFocusComplete() } catch (_: Throwable) {}
            }
        }

                // ═══ ПЛАВНЫЙ КУРСОР: Animatable(Float) + snapshotFlow ═══
        val animatedLat = remember { Animatable(0f) }
        val animatedLon = remember { Animatable(0f) }

        LaunchedEffect(state.smoothedLat, state.smoothedLon, userLocation?.first, userLocation?.second, mapReady) {
            if (!mapReady) return@LaunchedEffect
            val smoothedLoc = if (state.smoothedLat != 0.0 && state.smoothedLon != 0.0) Pair(state.smoothedLat, state.smoothedLon) else null
            val loc = smoothedLoc ?: userLocation ?: return@LaunchedEffect
            val lat = loc.first
            val lon = loc.second
            if (lat == 0.0 && lon == 0.0) return@LaunchedEffect
            if (kotlin.math.abs(lat) < 0.1 || kotlin.math.abs(lon) < 0.1) return@LaunchedEffect
            try {
                styleRef?.getSourceAs<GeoJsonSource>("user-loc")
                    ?.setGeoJson(Point.fromLngLat(lon, lat))
            } catch (_: Throwable) {}
            if (!firstFix) {
                firstFix = true
                try {
                    mapRef?.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(lat, lon))
                        .zoom(18.0)
                        .build()
                } catch (_: Throwable) {}
                return@LaunchedEffect
            }
            if (followUser && !paused) {
                try {
                    mapRef?.animateCamera(
                        CameraUpdateFactory.newLatLng(LatLng(lat, lon)),
                        400
                    )
                } catch (_: Throwable) {}
            }
        }

        LaunchedEffect(mapReady) { }

        // Альтернативы — серые линии
        LaunchedEffect(state.alternatives, state.selectedIndex, mapReady) {
            if (!mapReady) return@LaunchedEffect
            val style = styleRef ?: return@LaunchedEffect
            val src = style.getSourceAs<GeoJsonSource>("alternatives") ?: return@LaunchedEffect
            try {
                val lines = state.alternatives
                    .filterIndexed { idx, _ -> idx != state.selectedIndex }
                    .mapNotNull { r ->
                        if (r.points.size < 2) null else {
                            val coords = r.points.map { Point.fromLngLat(it.lon, it.lat) }
                            Feature.fromGeometry(LineString.fromLngLats(coords))
                        }
                    }
                src.setGeoJson(FeatureCollection.fromFeatures(lines.toTypedArray()))
            } catch (_: Throwable) {}
        }

        LaunchedEffect(poiList, mapReady) {
            android.util.Log.e("NavDebug", "POI_EFFECT_CALLED: mapReady=$mapReady, size=${poiList.size}")
            if (!mapReady) return@LaunchedEffect
            val st = styleRef ?: return@LaunchedEffect
            try {
                val f1 = poiList.filter { it.kind == PoiKind.FUEL }.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }
                val f2 = poiList.filter { it.kind == PoiKind.PHARMACY }.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }
                val f3 = poiList.filter { it.kind != PoiKind.FUEL && it.kind != PoiKind.PHARMACY }.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }
                st.getSourceAs<GeoJsonSource>("poi-fuel")?.setGeoJson(FeatureCollection.fromFeatures(f1.toTypedArray()))
                st.getSourceAs<GeoJsonSource>("poi-pharmacy")?.setGeoJson(FeatureCollection.fromFeatures(f2.toTypedArray()))
                st.getSourceAs<GeoJsonSource>("poi-other")?.setGeoJson(FeatureCollection.fromFeatures(f3.toTypedArray()))
            } catch (_: Throwable) {}
        }
        LaunchedEffect(state.route, mapReady) {
            if (!mapReady) return@LaunchedEffect
            val style = styleRef ?: return@LaunchedEffect
            val src = style.getSourceAs<GeoJsonSource>("route") ?: return@LaunchedEffect
            val route = state.route
            if (route == null || route.points.size < 2) {
                src.setGeoJson(FeatureCollection.fromFeatures(arrayOf()))
                return@LaunchedEffect
            }
            // Без прореживания — MapLibre сам оптимизирует рендер
            val pts = if (route.points.size > 3000) {
                val step = route.points.size / 3000 + 1
                route.points.filterIndexed { i, _ -> i % step == 0 }
            } else route.points
            try {
                val coords = pts.map { Point.fromLngLat(it.lon, it.lat) }
                val line = LineString.fromLngLats(coords)
                src.setGeoJson(FeatureCollection.fromFeatures(arrayOf(Feature.fromGeometry(line))))
            } catch (_: Throwable) {}
            val p = route.points.first()
            if (kotlin.math.abs(p.lat) > 0.1 && kotlin.math.abs(p.lon) > 0.1) {
                mapRef?.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(p.lat, p.lon))
                    .zoom(14.0)
                    .build()
            }
        }


        // ═══ Круглые кнопки-карандаши на перекрёстках (только в dev-режиме) ═══
        if (devMode && editStepPoints.isNotEmpty()) {
            val ld = LocalDensity.current
            LaunchedEffect(editStepPoints, mapReady, mapRef, devMode) {
                if (!mapReady) return@LaunchedEffect
                val m = mapRef ?: return@LaunchedEffect
                try {
                    val np = mutableListOf<Triple<Float, Float, Int>>()
                    var i = 0
                    while (i < editStepPoints.size) {
                        val pt = editStepPoints[i]
                        val sp = m.projection.toScreenLocation(
                            org.maplibre.android.geometry.LatLng(pt.first, pt.second)
                        )
                        np.add(Triple(sp.x, sp.y, i))
                        i++
                    }
                    editScreenPositions = np
                } catch (_: Throwable) {}
            }
            val halfPx = with(ld) { 16.dp.toPx() }
            var i = 0
            while (i < editScreenPositions.size) {
                val pos = editScreenPositions[i]
                i++
                val pt = editStepPoints.getOrNull(pos.third) ?: continue
                val xDp = with(ld) { (pos.first - halfPx).toDp() }
                val yDp = with(ld) { (pos.second - halfPx).toDp() }
                Surface(
                    modifier = Modifier
                        .offset(x = xDp, y = yDp)
                        .size(32.dp)
                        .clickable { onEditStep?.invoke(pt.first, pt.second, pt.third) },
                    shape = CircleShape,
                    color = Color(0xFF2E7D32),
                    contentColor = Color.White,
                    shadowElevation = 4.dp
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Color.White
                        )
                    }
                }
            }
        }    }
}
private fun queryPoiAt(map: MapLibreMap, latLng: LatLng): PlaceInfo? {
    return try {
        val point = map.projection.toScreenLocation(latLng)
        val features = map.queryRenderedFeatures(point) ?: return null
        for (f in features) {
            val name = f.getStringProperty("name")
                ?: f.getStringProperty("name:ru")
                ?: f.getStringProperty("name:en")
            if (!name.isNullOrBlank()) {
                val geom = f.geometry()
                val lat = if (geom is Point) geom.latitude() else latLng.latitude
                val lon = if (geom is Point) geom.longitude() else latLng.longitude
                val cls = f.getStringProperty("class")
                    ?: f.getStringProperty("type")
                    ?: f.getStringProperty("subclass")
                return PlaceInfo(name, lat, lon, cls)
            }
        }
        null
    } catch (_: Throwable) { null }
}




















private fun localizePlaceLabels(style: Style) {
    try {
        style.layers.forEach { layer ->
            if (layer is SymbolLayer) {
                val id = layer.id
                if (id.contains("place", true) || id.contains("country", true) || id.contains("state", true)) {
                    try { layer.setProperties(PropertyFactory.textField(Expression.coalesce(Expression.get("name:ru"), Expression.get("name")))) } catch (_: Throwable) {}
                }
            }
        }
    } catch (_: Throwable) {}
}
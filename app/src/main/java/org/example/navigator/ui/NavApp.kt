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

import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.layout.Column

import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.example.navigator.data.LanesOverride
import org.example.navigator.data.LatLon
import org.example.navigator.data.ManeuverKind
import org.example.navigator.data.NavBus
import org.example.navigator.data.MotionGlide
import org.example.navigator.data.NavManeuver
import org.example.navigator.data.formatHintDistance
import org.example.navigator.data.lerpHeading
import org.example.navigator.data.PoiProvider
import org.example.navigator.data.QuickPlaces
import org.example.navigator.data.RoutingEngine
import org.example.navigator.data.TripHistory
import org.example.navigator.ui.analytics.AnalyticsScreen
import org.example.navigator.ui.components.BottomBarItem
import org.example.navigator.ui.components.FloatingBottomBar
import org.example.navigator.ui.components.MorphActionButton
import org.example.navigator.ui.components.MorphButton
import org.example.navigator.ui.map.MapScreen
import org.example.navigator.ui.nav.LanesEditorDialog
import org.example.navigator.ui.nav.LanesRow
import org.example.navigator.ui.nav.NavState
import org.example.navigator.ui.nav.QuickRoutesBar
import org.example.navigator.ui.nav.RoutePickerScreen
import org.example.navigator.ui.search.PlaceInfo
import org.example.navigator.ui.search.PlaceInfoSheet
import org.example.navigator.ui.search.SearchScreen
import org.example.navigator.ui.settings.SettingsScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.example.navigator.ui.components.MorphTextButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

@Composable
fun NavApp(
    state: NavState,
    routing: RoutingEngine,
    quickPlaces: QuickPlaces,
    tripHistory: TripHistory,
    userLocation: Pair<Double, Double>?,
    onRouteRequested: (Double, Double, String) -> Unit,
    onStop: () -> Unit
) {
    val ctx = LocalContext.current
    val tab by NavBus.phoneTab.collectAsStateWithLifecycle()
    val items = listOf(
        BottomBarItem("map", "Карта", Icons.Default.Map),
        BottomBarItem("settings", "Настройки", Icons.Default.Settings),
        BottomBarItem("history", "Аналитика", Icons.Default.Speed)
    )

    val carConnected by NavBus.carConnected.collectAsStateWithLifecycle()
    val mapOnPhone by NavBus.mapOnPhone.collectAsStateWithLifecycle()
    val largeBottomBar by NavBus.largeBottomBar.collectAsStateWithLifecycle()

    var mapPoi by remember { mutableStateOf<PlaceInfo?>(null) }
    var searchSaveTarget by remember { mutableStateOf<String?>(null) }
    var focusPoint by remember { mutableStateOf<LatLon?>(null) }
    var recenterToken by remember { mutableIntStateOf(0) }
    val routePreview by NavBus.routePreview.collectAsStateWithLifecycle()
    val routePreviewDest by NavBus.routePreviewDest.collectAsStateWithLifecycle()
    val waypointAddMode by NavBus.waypointAddMode.collectAsStateWithLifecycle()

    var devMode by remember { mutableStateOf(LanesOverride.isDevMode()) }
    var showLanesEditor by remember { mutableStateOf(false) }
    var devLanesEditPoint by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
    LaunchedEffect(tab) { devMode = LanesOverride.isDevMode() }

    // ═══ ТЕСТОВАЯ ЗАГРУЗКА POI ═══
    var regionPoiFetched by remember { mutableStateOf(false) }
    LaunchedEffect(userLocation) {
        if (!regionPoiFetched) {
            regionPoiFetched = true
            // Жестко задаем координаты Ставрополя для теста
            val lat = 45.0433
            val lon = 41.9691
            val bounds = listOf(
                LatLon(lat - 0.02, lon - 0.02),
                LatLon(lat + 0.02, lon + 0.02)
            )
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try {
                    android.util.Log.e("PoiFetch", "START HARDCODED POI for Stavropol")
                    val ps = org.example.navigator.data.PoiProvider.fetchAlongRoute(ctx, bounds)
                    NavBus.setPoi(ps)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        android.util.Log.e("PoiFetch", "DONE: ${ps.size} POI")
                        Toast.makeText(ctx, "Тест POI: ${ps.size} мест", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("PoiFetch", "ERROR: ${e.message}", e)
                }
            }
        }
    }


    val liveLoc = rememberUpdatedState(userLocation)
    // ═══ Курсор и дистанция: только вдоль маршрута, GPS не телепортирует ═══
    LaunchedEffect(state.route) {
        val route = state.route
        if (route == null || route.points.size < 2) {
            state.smoothedLat = 0.0
            state.smoothedLon = 0.0
            state.smoothedBearing = 0f
            state.smoothedDistance = 0.0
            return@LaunchedEffect
        }
        val pts = route.points
        val cum = navCum(pts)
        val total = cum[cum.size - 1]
        val glide = MotionGlide()
        state.currentProgressSmooth = 0.0
        state.targetProgressSmooth = 0.0
        var bearingReady = false
        var manKey = Int.MIN_VALUE
        var manProg = 0.0
        var lostSince = 0L
        var lastTick = System.currentTimeMillis()
        while (true) {
            kotlinx.coroutines.delay(32)
            val now = System.currentTimeMillis()
            val dt = ((now - lastTick) / 1000.0).coerceIn(0.0, 0.08)
            lastTick = now
            val loc = liveLoc.value
            val around = state.currentProgressSmooth
            val lostFor = if (lostSince == 0L) 0L else now - lostSince
            val back = if (lostFor > 2000L) 400.0 else 70.0
            val ahead = if (lostFor > 2000L) 900.0 else 160.0
            val lateralLimit = if (lostFor > 2000L) 280.0 else 55.0
            if (loc != null && loc.first != 0.0 && loc.second != 0.0) {
                val near = navProjNear(pts, cum, loc.first, loc.second, around, back, ahead)
                if (near != null && near.second <= lateralLimit) {
                    state.targetProgressSmooth = near.first
                    if (near.second < 40.0) lostSince = 0L
                } else if (lostSince == 0L) {
                    lostSince = now
                }
            }
            val spdMs = state.currentSpeedKmh / 3.6
            state.currentProgressSmooth = glide.glideProgress(
                state.targetProgressSmooth, spdMs, dt, now, total
            )
            val pos = navPosAtProgress(pts, cum, total, state.currentProgressSmooth)
            if (pos != null) {
                state.smoothedLat = pos.first
                state.smoothedLon = pos.second
                val aheadPos = navPosAtProgress(
                    pts, cum, total,
                    (state.currentProgressSmooth + 24.0).coerceAtMost(total)
                )
                if (aheadPos != null) {
                    val heading = navHeading(pos.first, pos.second, aheadPos.first, aheadPos.second)
                    state.smoothedBearing = if (!bearingReady) {
                        bearingReady = true
                        heading
                    } else {
                        lerpHeading(state.smoothedBearing, heading, 0.18f)
                    }
                }
            }
            val step = state.currentStep
            val idx = state.currentStepIndex
            if (idx != manKey) {
                manKey = idx
                manProg = if (step != null) {
                    navProjOnRoute(pts, cum, step.point.lat, step.point.lon).coerceAtLeast(0.0)
                } else total
            }
            val along = if (manProg > 1.0) {
                (manProg - state.currentProgressSmooth).coerceAtLeast(0.0)
            } else {
                state.distanceToNextManeuver
            }
            val stepKey = idx.toString() + "|" + (step?.instruction ?: "")
            state.smoothedDistance = glide.glideDistance(along, spdMs, dt, now, stepKey)
        }
    }
    val route = state.route
    val hasRoute = state.isNavigating && route != null && route.steps.size >= 2

    if (waypointAddMode) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            SearchScreen(routing = routing, quickPlaces = quickPlaces, userLocation = { userLocation }, saveAsTarget = null, onSaveAsComplete = {}, onRouteRequested = { lat, lon, name -> NavBus.finishWaypointAdd(lat, lon, name) })
        }
        return
    }

    val _rp = routePreview
    val _rpd = routePreviewDest
    if (_rp != null && _rpd != null) {
        val _rawRoutes = _rp
        val _routesSafe = _rawRoutes.filter { r -> r.points.size >= 2 && r.points.all { p -> !p.lat.isNaN() && !p.lon.isNaN() } }
        val _finalRoutes = _routesSafe.ifEmpty { _rawRoutes }
        val _uLat = userLocation?.first ?: _finalRoutes.firstOrNull()?.points?.firstOrNull()?.lat ?: 0.0
        val _uLon = userLocation?.second ?: _finalRoutes.firstOrNull()?.points?.firstOrNull()?.lon ?: 0.0
        android.util.Log.d("NavApp", "preview raw=${_rawRoutes.size} safe=${_routesSafe.size} final=${_finalRoutes.size} uLat=$_uLat uLon=$_uLon")
        if (_finalRoutes.isNotEmpty()) {
            RoutePickerScreen(destinationName = _rpd.third.ifBlank { "Точка" }, routes = _finalRoutes, userLat = _uLat, userLon = _uLon, onSelect = { idx -> NavBus.confirmRouteIndex(idx) }, onDismiss = { NavBus.clearRoutePreview() })
            return
        }
    }

    if (hasRoute && !mapOnPhone) {
        PhoneControlScreen(remainingMeters = state.remainingDistance, remainingSeconds = state.remainingTime, arrivalEpochMs = state.arrivalEpochMs, isNavigating = state.isNavigating, onShowMapHere = { NavBus.setMapOnPhone(true) }, onStop = onStop)
        return
    }

    val step = state.currentStep
    val isRealRoute = route != null && route.steps.size > 2
    val lastIdx = route?.steps?.lastIndex ?: 0
    val arrived = isRealRoute && state.currentStepIndex == lastIdx && state.isNavigating

    Box(Modifier.fillMaxSize()) {
        MapScreen(
            state = state, userLocation = userLocation, selectedPoi = mapPoi, focusPoint = focusPoint,
            onFocusComplete = { focusPoint = null }, onPoiTap = { poi -> mapPoi = poi },
            devMode = devMode, onLongPress = { lat, lon, name -> mapPoi = PlaceInfo(name, lat, lon) },
            editStepPoints = emptyList(),
            onEditStep = { lat, lon, name -> devLanesEditPoint = Triple(lat, lon, name) },
            modifier = Modifier.fillMaxSize(), paused = tab != "map",
            recenterToken = recenterToken
        )

        if (tab == "map") {
            if (carConnected) {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 14.dp)) {
                    Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF2E7D32), shadowElevation = 6.dp) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Android Auto", fontSize = 12.sp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            MorphTextButton(
                                text = "Передать",
                                onClick = { NavBus.setMapOnPhone(false) },
                                containerColor = Color(0xFF2E7D32),
                                contentColor = Color.White,
                                cornerIdle = 16.dp
                            )
                        }
                    }
                }
            }

            if (!state.isNavigating) {
                QuickRoutesBar(quickPlaces = quickPlaces, routing = routing, home = quickPlaces.getHome(), work = quickPlaces.getWork(), recents = quickPlaces.getRecents().take(6), userLocation = userLocation, onRouteRequested = { lat, lon, name -> NavBus.requestRoutePreview(lat, lon, name) }, currentSpeedKmh = state.currentSpeedKmh, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (largeBottomBar) 140.dp else 88.dp))
            }

            if (state.isNavigating && state.route != null && !arrived) {
                val hintInter = remember { MutableInteractionSource() }
                val hintPressed by hintInter.collectIsPressedAsState()
                val hintCorner by animateDpAsState(targetValue = if (hintPressed) 8.dp else 24.dp, animationSpec = tween(320, easing = FastOutSlowInEasing), label = "hintCorner")
                val hintScale by animateFloatAsState(targetValue = if (hintPressed) 0.92f else 1f, animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow), label = "hintScale")
                Row(
    modifier = Modifier.align(Alignment.TopStart)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = 8.dp, start = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Top
) {
    Row(
        modifier = Modifier
            .height(64.dp).widthIn(max = 230.dp).scale(hintScale)
            .clip(RoundedCornerShape(hintCorner))
            .background(Color(0xFF2E7D32))
            .clickable(interactionSource = hintInter, indication = null) {
                try {
                    val pt = state.currentStep?.point
                    if (pt != null && pt.lat != 0.0 && pt.lon != 0.0) { focusPoint = pt }
                } catch (_: Throwable) {}
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val kind = if (step != null) NavManeuver.kindOf(step.instruction) else ManeuverKind.STRAIGHT
        val iconRes = NavManeuver.resId(kind)
        Icon(painter = painterResource(id = iconRes), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.widthIn(max = 130.dp)) {
            Text(text = formatHintDistance(state.smoothedDistance), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (!step?.streetName.isNullOrBlank()) Text(step!!.streetName, color = Color(0xCCFFFFFF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val _lns = step?.lanes ?: emptyList()
    if (_lns.isNotEmpty()) {
        val _hl = highlightLanesFor(_lns, step?.instruction.orEmpty())
        Box(
            modifier = Modifier
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF2E7D32))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            LanesRow(
                lanes = _hl,
                activeBg = Color.White,
                activeFg = Color(0xFF2E7D32),
                inactiveBg = Color(0x22FFFFFF),
                inactiveFg = Color(0xFFFFFFFF),
                pillW = if (_hl.size <= 3) 28.dp else if (_hl.size == 4) 24.dp else 22.dp,
                pillH = if (_hl.size <= 3) 38.dp else 32.dp,
                iconSz = if (_hl.size <= 3) 20.dp else 16.dp,
                spacing = if (_hl.size <= 3) 4.dp else 3.dp
            )
        }
    }
}

                Column(modifier = Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(56.dp).background(Color(0xFF1B1C1F), CircleShape), contentAlignment = Alignment.Center) {
                        Text(state.currentSpeedKmh.toInt().toString(), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.size(56.dp).background(Color.White, CircleShape).border(4.dp, Color.Red, CircleShape), contentAlignment = Alignment.Center) {
                        Text("20", color = Color.Black, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Column(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (largeBottomBar) 130.dp else 90.dp).fillMaxWidth().padding(horizontal = 16.dp).background(Color(0xFF2E7D32), RoundedCornerShape(24.dp)).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fmtDist(state.remainingDistance), color = Color(0xFF7BE03B), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(if (state.arrivalEpochMs > 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(state.arrivalEpochMs)) else "--:--", color = Color.White, fontSize = 20.sp)
                        Spacer(Modifier.weight(1f))
                        MorphActionButton(onClick = onStop, icon = Icons.Default.Close, text = "Отмена", containerColor = Color(0xFF333333), contentColor = Color.White, cornerIdle = 22.dp, cornerPressed = 8.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearWavyProgressIndicator(progress = { (1f - (state.remainingDistance / (route?.distanceMeters ?: 1.0)).toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(16.dp), color = Color(0xFF7BE03B), trackColor = Color(0xFF333333))
                }
            }

            // Кнопка Поиска (Круг -> Квадрат)
            MorphButton(
                onClick = { NavBus.setPhoneTab("search") },
                icon = Icons.Default.Search,
                size = 56.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = if (largeBottomBar) 44.dp else 24.dp, end = 16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                cornerIdle = 28.dp,
                cornerPressed = 8.dp
            )

            // Кнопка Локации (Круг -> Квадрат)
            MorphButton(
                onClick = {
                    recenterToken++
                    val loc = userLocation
                    if (loc != null) { focusPoint = LatLon(loc.first, loc.second) }
                },
                icon = Icons.Default.MyLocation,
                size = 56.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = if (largeBottomBar) 230.dp else 180.dp, end = 16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                cornerIdle = 28.dp,
                cornerPressed = 8.dp
            )
        }

        if (tab == "search") { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { SearchScreen(routing = routing, quickPlaces = quickPlaces, userLocation = { userLocation }, saveAsTarget = searchSaveTarget, onSaveAsComplete = { searchSaveTarget = null }, onRouteRequested = { lat, lon, name -> NavBus.requestRoutePreview(lat, lon, name); NavBus.setPhoneTab("map") }) } }
        if (tab == "settings") { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { SettingsScreen(quickPlaces = quickPlaces, userLocation = { userLocation }, onOpenSearchToSave = { target -> searchSaveTarget = target; NavBus.setPhoneTab("search") }) } }
        if (tab == "history") { AnalyticsScreen(tripHistory = tripHistory) }

        FloatingBottomBar(modifier = Modifier.align(Alignment.BottomStart), items = items, currentRoute = tab, large = largeBottomBar, onSelect = { NavBus.setPhoneTab(it) })
    }

    if (showLanesEditor && step != null) { LanesEditorDialog(lat = step.point.lat, lon = step.point.lon, streetName = step.streetName.ifBlank { step.instruction.take(50) }, initialLanes = step.lanes, onDismiss = { showLanesEditor = false }, onSave = { newLanes -> LanesOverride.set(step.point.lat, step.point.lon, newLanes); showLanesEditor = false }, onDelete = { LanesOverride.remove(step.point.lat, step.point.lon); showLanesEditor = false }) }
    val editPoint = devLanesEditPoint
    if (editPoint != null) { LanesEditorDialog(lat = editPoint.first, lon = editPoint.second, streetName = editPoint.third, initialLanes = LanesOverride.get(editPoint.first, editPoint.second) ?: emptyList(), onDismiss = { devLanesEditPoint = null }, onSave = { newLanes -> LanesOverride.set(editPoint.first, editPoint.second, newLanes); devLanesEditPoint = null }, onDelete = { LanesOverride.remove(editPoint.first, editPoint.second); devLanesEditPoint = null }) }
    val poi = mapPoi
    if (poi != null) { PlaceInfoSheet(info = poi, onDismiss = { mapPoi = null }, onRoute = { NavBus.requestRoutePreview(poi.lat, poi.lon, poi.displayName); mapPoi = null }, onSaveHome = { quickPlaces.setHome(org.example.navigator.data.Place(poi.displayName.take(60), poi.lat, poi.lon)); Toast.makeText(ctx, "Дом сохранен", Toast.LENGTH_SHORT).show(); mapPoi = null }, onSaveWork = { quickPlaces.setWork(org.example.navigator.data.Place(poi.displayName.take(60), poi.lat, poi.lon)); Toast.makeText(ctx, "Работа сохранена", Toast.LENGTH_SHORT).show(); mapPoi = null }) }
}

fun fmtTime(s: Double): String {
    val t = s.toInt()
    val h = t / 3600
    val m = (t % 3600) / 60
    return when { h > 0 -> "${h}ч ${m}м"; m > 0 -> "${m}м"; else -> "<1м" }
}


private fun navCum(pts: List<org.example.navigator.data.LatLon>): DoubleArray {
    val cum = DoubleArray(pts.size)
    var i = 1
    while (i < pts.size) {
        cum[i] = cum[i-1] + navHav(pts[i-1].lat, pts[i-1].lon, pts[i].lat, pts[i].lon)
        i++
    }
    return cum
}

private fun navProjOnRoute(pts: List<org.example.navigator.data.LatLon>, cum: DoubleArray, lat: Double, lon: Double): Double {
    if (pts.size < 2 || cum.isEmpty()) return -1.0
    var bestDist = Double.MAX_VALUE
    var bestProg = 0.0
    var i = 0
    while (i < pts.size - 1) {
        val a = pts[i]; val b = pts[i + 1]
        val dx = b.lon - a.lon; val dy = b.lat - a.lat
        val segLenSq = dx * dx + dy * dy
        if (segLenSq < 1e-18) { i++; continue }
        val t = (((lon - a.lon) * dx + (lat - a.lat) * dy) / segLenSq).coerceIn(0.0, 1.0)
        val pLat = a.lat + t * dy
        val pLon = a.lon + t * dx
        val d = navHav(lat, lon, pLat, pLon)
        if (d < bestDist) {
            bestDist = d
            bestProg = cum[i] + (cum[i + 1] - cum[i]) * t
        }
        i++
    }
    return bestProg
}

private fun navPosAtProgress(pts: List<org.example.navigator.data.LatLon>, cum: DoubleArray, total: Double, progress: Double): Pair<Double, Double>? {
    if (pts.size < 2 || cum.size < pts.size) return null
    val p = progress.coerceIn(0.0, total)
    var lo = 0
    var hi = cum.size - 1
    while (lo < hi - 1) { val mid = (lo + hi) / 2; if (cum[mid] <= p) lo = mid else hi = mid }
    val segLen = cum[hi] - cum[lo]
    if (segLen < 0.01) return pts[lo].lat to pts[lo].lon
    val t = ((p - cum[lo]) / segLen).coerceIn(0.0, 1.0)
    val a = pts[lo]; val b = pts[hi]
    return (a.lat + (b.lat - a.lat) * t) to (a.lon + (b.lon - a.lon) * t)
}

private fun navHav(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
    return 2 * r * Math.asin(Math.sqrt(a))
}

private fun highlightLanesFor(lanes: List<org.example.navigator.data.LaneInfo>, instruction: String): List<org.example.navigator.data.LaneInfo> {
    if (lanes.isEmpty()) return lanes
    val k = try { org.example.navigator.data.NavManeuver.kindOf(instruction) } catch (_: Throwable) { org.example.navigator.data.ManeuverKind.STRAIGHT }
    val tg: Set<String> = when (k) { org.example.navigator.data.ManeuverKind.LEFT -> setOf("left"); org.example.navigator.data.ManeuverKind.RIGHT -> setOf("right"); org.example.navigator.data.ManeuverKind.UTURN -> setOf("uturn"); else -> setOf("straight","through") }
    val hl = lanes.map { l -> l.copy(valid = l.indications.any { i -> tg.any { t -> i.lowercase().contains(t) } }) }
    if (hl.any { it.valid }) return hl
    return when (k) { org.example.navigator.data.ManeuverKind.LEFT, org.example.navigator.data.ManeuverKind.UTURN -> hl.mapIndexed { i, l -> l.copy(valid = i == 0) }; org.example.navigator.data.ManeuverKind.RIGHT -> hl.mapIndexed { i, l -> l.copy(valid = i == hl.size - 1) }; else -> hl.map { it.copy(valid = true) } }
}
// ═════ Auto-added: navHeading + navProjNear ═════════════════════════
private fun navHeading(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val dLon = Math.toRadians(lon2 - lon1)
    val y = kotlin.math.sin(dLon) * kotlin.math.cos(Math.toRadians(lat2))
    val x = kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.sin(Math.toRadians(lat2)) -
            kotlin.math.sin(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) * kotlin.math.cos(dLon)
    return ((Math.toDegrees(kotlin.math.atan2(y, x)).toFloat() + 360f) % 360f)
}

private fun navProjNear(
    pts: List<org.example.navigator.data.LatLon>,
    cum: DoubleArray,
    lat: Double,
    lon: Double,
    around: Double,
    back: Double,
    ahead: Double
): Pair<Double, Double>? {
    if (pts.size < 2 || cum.size < pts.size) return null
    val total = cum.last()
    if (total <= 0.0) return null
    val lo = (around - back).coerceAtLeast(0.0)
    val hi = (around + ahead).coerceAtMost(total)
    if (hi <= lo) return null
    var iStart = 0
    while (iStart < cum.size - 1 && cum[iStart + 1] < lo) iStart++
    var iEnd = iStart
    while (iEnd < cum.size - 1 && cum[iEnd] < hi) iEnd++
    var bestProg = -1.0
    var bestLat = Double.MAX_VALUE
    var i = iStart
    while (i < iEnd.coerceAtMost(pts.size - 1)) {
        val a = pts[i]
        val b = pts[i + 1]
        val segLen = cum[i + 1] - cum[i]
        if (segLen > 1e-6) {
            val dx = b.lon - a.lon
            val dy = b.lat - a.lat
            val segSq = dx * dx + dy * dy
            val t = if (segSq > 1e-18) (((lon - a.lon) * dx + (lat - a.lat) * dy) / segSq).coerceIn(0.0, 1.0) else 0.0
            val pLat = a.lat + t * dy
            val pLon = a.lon + t * dx
            val dLatM = Math.toRadians(pLat - lat) * 6371000.0
            val dLonM = Math.toRadians(pLon - lon) * 6371000.0 * kotlin.math.cos(Math.toRadians(lat))
            val latDist = kotlin.math.sqrt(dLatM * dLatM + dLonM * dLonM)
            val prog = cum[i] + t * segLen
            if (prog in lo..hi && latDist < bestLat) {
                bestLat = latDist
                bestProg = prog
            }
        }
        i++
    }
    return if (bestProg >= 0.0) bestProg to bestLat else null
}
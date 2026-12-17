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
package org.example.navigator.ui.settings

import org.example.navigator.ui.components.MorphSurface

import org.example.navigator.ui.components.MorphTextButton

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Work

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.example.navigator.data.OverpassLanesTester
import org.example.navigator.data.LanesOverride
import org.example.navigator.data.Place
import org.example.navigator.data.QuickPlaces
import org.example.navigator.widget.NavWidgetProvider
import org.example.navigator.data.NavBus


private fun refreshWidget(ctx: android.content.Context) {
    try { NavWidgetProvider.refreshAll(ctx) } catch (_: Throwable) {}
}

@Composable
fun SettingsScreen(
    quickPlaces: QuickPlaces,
    userLocation: () -> Pair<Double, Double>? = { null },
    onOpenSearchToSave: (String) -> Unit = {}
) {
    val ctx = LocalContext.current
    var home by remember { mutableStateOf(quickPlaces.getHome()) }
    var work by remember { mutableStateOf(quickPlaces.getWork()) }
    var editing by remember { mutableStateOf<String?>(null) }
    var showOffline by remember { mutableStateOf(false) }

    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<OverpassLanesTester.Result?>(null) }
    var showTestDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text("Настройки", fontSize = 28.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(20.dp))

            Text("Мои места", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            SavedPlaceCard(Icons.Default.Home, "Дом", home) { editing = "home" }
            Spacer(Modifier.height(10.dp))
            SavedPlaceCard(Icons.Default.Work, "Работа", work) { editing = "work" }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            Text("Офлайн-карта", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            MorphTextButton(text = "Скачать офлайн-данные Ставрополья", icon = androidx.compose.material.icons.Icons.Default.Refresh, onClick = { showOffline = true }, modifier = Modifier.fillMaxWidth().height(50.dp), cornerIdle = 20.dp, cornerPressed = 8.dp)
            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            
            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            LargeBarSection()

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // DevModeSection() disabled


            Text("О приложении", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            InfoRow("Версия", "2.0-elite")
            InfoRow("Карты", "OpenStreetMap · MapLibre")
            InfoRow("Маршруты", "OSRM · BRouter")
            InfoRow("Поиск", "Nominatim OSM")
            InfoRow("Дизайн", "Material 3 · Android Auto")

            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text("Диагностика", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))

            MorphSurface(
                onClick = {
                    if (!testing) {
                        testing = true
                        scope.launch {
                            val r = OverpassLanesTester.test(
                                streetPattern = "Лермонтова",
                                minLat = 45.0300, minLon = 41.9550,
                                maxLat = 45.0550, maxLon = 41.9850
                            )
                            testResult = r
                            testing = false
                            showTestDialog = true
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                cornerIdle = 20.dp,
                cornerPressed = 8.dp,
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Опрос Overpass…", fontSize = 14.sp)
                } else {
                    Text("🧪 Тест полос — Лермонтова, Ставрополь", fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(40.dp))
        }
    }

    if (showOffline) {
        org.example.navigator.ui.offline.OfflineSetupScreen(
            mandatory = false,
            onDone = { showOffline = false }
        )
    }

    if (showTestDialog) {
        val r = testResult
        AlertDialog(
            onDismissRequest = { showTestDialog = false },
            title = { Text("Результат теста полос") },
            text = {
                Text(
                    r?.toText() ?: "…",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 17.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showTestDialog = false }) { Text("OK") }
            }
        )
    }

    val target = editing
    if (target != null) {
        PlaceEditorScreen(
            title = if (target == "home") "Дом" else "Работа",
            emoji = if (target == "home") "🏠" else "💼",
            currentPlace = if (target == "home") home else work,
            onBack = { editing = null },
            onSaveByGps = {
                val loc = userLocation()
                if (loc != null) {
                    val np = Place(if (target == "home") "Дом" else "Работа", loc.first, loc.second)
                    if (target == "home") { quickPlaces.setHome(np); home = np }
                    else { quickPlaces.setWork(np); work = np }
                    refreshWidget(ctx); editing = null
                }
            },
            onSaveByAddress = { onOpenSearchToSave(target); editing = null },
            onDelete = {
                if (target == "home") { quickPlaces.clearHome(); home = null }
                else { quickPlaces.clearWork(); work = null }
                refreshWidget(ctx); editing = null
            }
        )
    }
}

@Composable
private fun SavedPlaceCard(
    icon: ImageVector,
    title: String,
    place: Place?,
    onClick: () -> Unit
) {
    val ia = remember { MutableInteractionSource() }
    val pressed by ia.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 26.dp else 20.dp,
        animationSpec = tween(320, easing = FastOutSlowInEasing), label = "c")
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(0.55f, Spring.StiffnessLow), label = "s")
    val elev by animateDpAsState(
        targetValue = if (pressed) 10.dp else 1.dp,
        animationSpec = tween(260), label = "e")
    val bg by animateColorAsState(
        targetValue = when {
            pressed -> MaterialTheme.colorScheme.surfaceContainerHighest
            place != null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        }, animationSpec = tween(280), label = "b")

    Surface(
        shape = RoundedCornerShape(corner),
        color = bg,
        tonalElevation = 0.dp,
        shadowElevation = elev,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clickable(interactionSource = ia, indication = null, onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconScale by animateFloatAsState(
                targetValue = if (place != null) 1f else 0.9f,
                animationSpec = spring(0.5f, Spring.StiffnessMediumLow), label = "i")
            Surface(
                shape = CircleShape,
                color = if (place != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(48.dp).scale(iconScale)
            ) {
                Icon(icon, null, modifier = Modifier.padding(11.dp),
                    tint = if (place != null) MaterialTheme.colorScheme.onPrimary
                           else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface)
                if (place != null) {
                    Text(place.name.take(60), fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("%.5f, %.5f".format(place.lat, place.lon), fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                } else {
                    Text("Не задано — нажми, чтобы добавить", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
            val arrow by animateFloatAsState(
                targetValue = if (pressed) 1f else 0f,
                animationSpec = spring(0.5f, Spring.StiffnessLow), label = "a")
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                modifier = Modifier.size(28.dp).scale(1f + arrow * 0.15f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface)
    }
}
@Composable
private fun _disabledDevModeSection() {
    var enabled by remember { mutableStateOf(LanesOverride.isDevMode()) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Режим разработчика", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Text("Правка полос на перекрёстках", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                enabled = it
                LanesOverride.setDevMode(it)
            }
        )
    }
}

@Composable
private fun LargeBarSection() {
    var enabled by remember { mutableStateOf(NavBus.largeBottomBar.value) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Большая нижняя панель", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("С надписями и увеличенными иконками", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = enabled, onCheckedChange = { enabled = it; NavBus.setLargeBottomBar(it) })
    }
}

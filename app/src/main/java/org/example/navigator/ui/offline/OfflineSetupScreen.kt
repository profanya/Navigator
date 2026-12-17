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
package org.example.navigator.ui.offline

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.example.navigator.data.offline.KraiDownloader
import org.example.navigator.data.offline.OfflineState
import org.example.navigator.data.offline.OfflineStore
import org.example.navigator.ui.components.MorphSurface

@Composable
fun OfflineSetupScreen(onDone: () -> Unit, mandatory: Boolean = false) {
    val ctx = LocalContext.current
    val running by OfflineState.running.collectAsStateWithLifecycle()
    val done by OfflineState.done.collectAsStateWithLifecycle()
    val total by OfflineState.total.collectAsStateWithLifecycle()
    val phase by OfflineState.phase.collectAsStateWithLifecycle()
    val error by OfflineState.error.collectAsStateWithLifecycle()
    val finished by OfflineState.finished.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var counts by remember { mutableStateOf(Triple(0, 0, 0)) }
    LaunchedEffect(Unit) { counts = OfflineStore.get(ctx).counts() }
    LaunchedEffect(finished) { if (finished) counts = OfflineStore.get(ctx).counts() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(40.dp))
            Icon(Icons.Default.Map, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(80.dp))
            Spacer(Modifier.height(16.dp))
            Text("Офлайн-карта", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text("Ставропольский край", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))

            if (!running && !finished) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Что будет скачано:", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(8.dp))
                        Text("• POI: АЗС, аптеки, кафе, магазины, банки, парковки, отели и др.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• Адреса и подъезды домов", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• Дороги с разметкой полос", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Text("~5 мин · 30–150 МБ · Wi-Fi рекомендуется", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(24.dp))
                MorphSurface(
                    onClick = { scope.launch { KraiDownloader.downloadAll(ctx) } },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    cornerIdle = 28.dp,
                    cornerPressed = 8.dp
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Refresh, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Скачать офлайн-карту", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                MorphSurface(
                    onClick = {
                        scope.launch {
                            try {
                                val n = org.example.navigator.data.offline.LanesPrefetcher.downloadRegion(
                                    ctx, 44.0, 40.8, 46.4, 45.5, grid = 8
                                ) { _, _ -> }
                                android.widget.Toast.makeText(ctx, "Полосы: ${n} дорог", android.widget.Toast.LENGTH_LONG).show()
                            } catch (e: Throwable) {
                                android.widget.Toast.makeText(ctx, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    cornerIdle = 24.dp,
                    cornerPressed = 8.dp
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "🛣 Загрузить полосы края (5 МБ)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (!mandatory) {
                    Spacer(Modifier.height(12.dp))
                    MorphSurface(
                        onClick = onDone,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        cornerIdle = 22.dp,
                        cornerPressed = 8.dp
                    ) {
                        Text("Пропустить", modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontSize = 14.sp)
                    }
                }
            }

            if (running) {
                Spacer(Modifier.height(24.dp))
                val frac = if (total > 0) done.toFloat() / total else 0f
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(10.dp), color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("$done / $total", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(phase, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                MorphSurface(
                    onClick = { OfflineState.cancel() },
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    cornerIdle = 22.dp,
                    cornerPressed = 8.dp
                ) {
                    Text("Отменить", modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontSize = 14.sp)
                }
            }

            if (finished) {
                Spacer(Modifier.height(24.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Готово!", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(8.dp))
                        Text("Дорог: ${counts.first}", fontSize = 14.sp)
                        Text("POI: ${counts.second}", fontSize = 14.sp)
                        Text("Адресов: ${counts.third}", fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(24.dp))
                MorphSurface(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    cornerIdle = 28.dp,
                    cornerPressed = 8.dp
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Продолжить", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                MorphSurface(
                    onClick = { OfflineStore.get(ctx).clearAll(); counts = OfflineStore.get(ctx).counts() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cornerIdle = 24.dp,
                    cornerPressed = 8.dp
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Удалить офлайн-данные", fontSize = 14.sp)
                    }
                }
            }

            if (error != null) {
                Spacer(Modifier.height(16.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(error!!, modifier = Modifier.padding(12.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }
    }
}
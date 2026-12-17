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
package org.example.navigator.ui.search

import android.widget.Toast
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.example.navigator.data.Place
import org.example.navigator.data.QuickPlaces
import org.example.navigator.data.RoutingEngine
import org.example.navigator.data.SearchResult
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.example.navigator.ui.components.MorphIconButton
import androidx.compose.ui.graphics.Color

// ─── Быстрые категории ───
private data class SearchCategory(val emoji: String, val label: String, val query: String)
private val CATEGORIES = listOf(
    SearchCategory("⛽", "АЗС", "АЗС"),
    SearchCategory("🍔", "Фастфуд", "фастфуд"),
    SearchCategory("☕", "Кафе", "кафе"),
    SearchCategory("🍽", "Ресторан", "ресторан"),
    SearchCategory("🛒", "Магазин", "магазин"),
    SearchCategory("💊", "Аптека", "аптека"),
    SearchCategory("🅿", "Парковка", "парковка"),
    SearchCategory("🏦", "Банк", "банк"),
    SearchCategory("🏨", "Отель", "отель"),
    SearchCategory("🏫", "Школа", "школа"),
)

@Composable
fun SearchScreen(
    routing: RoutingEngine,
    quickPlaces: QuickPlaces,
    userLocation: () -> Pair<Double, Double>?,
    saveAsTarget: String? = null,
    onSaveAsComplete: () -> Unit = {},
    onRouteRequested: (Double, Double, String) -> Unit
) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var recents: List<Place> by remember { mutableStateOf(quickPlaces.getRecents()) }
    var history: List<String> by remember { mutableStateOf(quickPlaces.getSearchHistory()) }
    var infoSheet: PlaceInfo? by remember { mutableStateOf(null) }
    var home: Place? by remember { mutableStateOf(quickPlaces.getHome()) }
    var work: Place? by remember { mutableStateOf(quickPlaces.getWork()) }
    var showCategories by remember { mutableStateOf(false) }

    LaunchedEffect(q) {
        if (q.trim().length < 2) { list = emptyList(); return@LaunchedEffect }
        delay(350)
        loading = true
        val loc = userLocation()
        list = routing.search(q, loc?.first, loc?.second)
        loading = false
    }

    fun runQuery(query: String) {
        q = query
        if (query.trim().length >= 2) {
            quickPlaces.addSearchQuery(query)
            history = quickPlaces.getSearchHistory()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {

            if (saveAsTarget != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Text(
                        if (saveAsTarget == "home") "🏠 Выберите место для Дома"
                        else "💼 Выберите место для Работы",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            OutlinedTextField(
                value = q, onValueChange = { q = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Адрес, кафе, АЗС, магазин…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (saveAsTarget == null && q.isEmpty()) {
                            MorphIconButton(
                                icon = Icons.Default.MyLocation,
                                contentDescription = "Рядом со мной",
                                onClick = { showCategories = true },
                                size = 40.dp,
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (q.isNotEmpty()) {
                            MorphIconButton(
                                icon = Icons.Default.Clear,
                                contentDescription = "Очистить",
                                onClick = { q = ""; list = emptyList() },
                                size = 40.dp,
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true, shape = RoundedCornerShape(28.dp)
            )
            Spacer(Modifier.height(10.dp))
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

            // ═══ ПУСТОЕ ПОЛЕ ═══
            if (q.trim().length < 2) {
                LazyColumn(Modifier.fillMaxSize()) {

                    // Быстрые маршруты
                    if (saveAsTarget == null && (home != null || work != null)) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text("Быстрый маршрут", fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                home?.let { h ->
                                    AssistChip(
                                        onClick = {
                                            quickPlaces.addRecent(Place(h.name.take(60), h.lat, h.lon))
                                            onRouteRequested(h.lat, h.lon, h.name)
                                        },
                                        label = { Text("🏠 Дом", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        )
                                    )
                                }
                                work?.let { w ->
                                    AssistChip(
                                        onClick = {
                                            quickPlaces.addRecent(Place(w.name.take(60), w.lat, w.lon))
                                            onRouteRequested(w.lat, w.lon, w.name)
                                        },
                                        label = { Text("💼 Работа", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    // История поиска
                    if (saveAsTarget == null && history.isNotEmpty()) {
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("История поиска", fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    quickPlaces.clearSearchHistory(); history = emptyList()
                                }) { Text("Очистить", fontSize = 12.sp) }
                            }
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(history) { h ->
                                    AssistChip(
                                        onClick = { runQuery(h) },
                                        label = { Text(h.take(24), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = {
                                            Icon(Icons.Default.History, null,
                                                modifier = Modifier.size(16.dp))
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    // Категории
                    item {
                        Text("Категории", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CATEGORIES.chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { cat ->
                                        AssistChip(
                                            onClick = { runQuery(cat.query) },
                                            label = { Text("${cat.emoji} ${cat.label}") },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    // Недавние места
                    if (saveAsTarget == null && recents.isNotEmpty()) {
                        item {
                            Text("Недавние места", fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                        }
                        items(recents) { p ->
                            ListItem(
                                modifier = Modifier.combinedClickable(
                                    onClick = { infoSheet = PlaceInfo(p.name, p.lat, p.lon) },
                                    onLongClick = { infoSheet = PlaceInfo(p.name, p.lat, p.lon) }
                                ),
                                headlineContent = { Text(p.name.take(60), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(fmtDistOrDash(haversineOrNull(userLocation(), p.lat, p.lon))) },
                                leadingContent = {
                                    Icon(Icons.Default.NearMe, null,
                                        tint = MaterialTheme.colorScheme.primary)
                                },
                                trailingContent = {
                                    MorphIconButton(
                                        icon = Icons.Default.Clear,
                                        contentDescription = "Удалить",
                                        onClick = {
                                            quickPlaces.removeRecent(p); recents = quickPlaces.getRecents()
                                        },
                                        size = 36.dp,
                                        containerColor = Color.Transparent,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
            // ═══ РЕЗУЛЬТАТЫ ═══
            else {
                if (list.isEmpty() && !loading) {
                    Spacer(Modifier.height(40.dp))
                    Text("Ничего не найдено",
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(list) { r ->
                            val loc = userLocation()
                            val dist = if (loc != null) haversine(loc.first, loc.second, r.lat, r.lon) else null
                            val eta = dist?.let { (it / 13.9 / 60.0).roundToInt().coerceAtLeast(1) }
                            ListItem(
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        quickPlaces.addSearchQuery(q)
                                        history = quickPlaces.getSearchHistory()
                                        if (saveAsTarget != null) {
                                            val np = Place(r.displayName.take(60), r.lat, r.lon)
                                            if (saveAsTarget == "home") { quickPlaces.setHome(np); home = np }
                                            else { quickPlaces.setWork(np); work = np }
                                            Toast.makeText(ctx, "✓ Сохранено", Toast.LENGTH_SHORT).show()
                                            onSaveAsComplete()
                                        } else {
                                            infoSheet = PlaceInfo(r.displayName, r.lat, r.lon, r.osmValue)
                                        }
                                    },
                                    onLongClick = { infoSheet = PlaceInfo(r.displayName, r.lat, r.lon, r.osmValue) }
                                ),
                                headlineContent = { Text(r.displayName.take(90), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    if (dist != null && eta != null) Text("${fmtDist(dist)} · $eta мин")
                                    else if (dist != null) Text(fmtDist(dist))
                                    else Text("%.4f, %.4f".format(r.lat, r.lon))
                                if (r.houseNumber != null) {
                                        Text("🏠 дом ${r.houseNumber}", fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                leadingContent = {
                                    Icon(PlaceIcons.byOsmValue(r.osmValue), null,
                                        modifier = Modifier.size(28.dp),
                                        tint = MaterialTheme.colorScheme.primary)
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    // ─── Диалог категорий ───
    if (showCategories) {
        AlertDialog(
            onDismissRequest = { showCategories = false },
            title = { Text("📍 Рядом со мной") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Что искать поблизости?", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    CATEGORIES.chunked(2).forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { cat ->
                                Surface(
                                    onClick = {
                                        showCategories = false
                                        runQuery(cat.query)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(cat.emoji, fontSize = 20.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(cat.label, fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCategories = false }) { Text("Отмена") }
            }
        )
    }

    val sheet = infoSheet
    if (sheet != null) {
        PlaceInfoSheet(
            info = sheet,
            onDismiss = { infoSheet = null },
            onRoute = {
                quickPlaces.addRecent(Place(sheet.displayName.take(60), sheet.lat, sheet.lon))
                recents = quickPlaces.getRecents()
                onRouteRequested(sheet.lat, sheet.lon, sheet.displayName)
                infoSheet = null
            },
            onSaveHome = {
                val np = Place(sheet.displayName.take(60), sheet.lat, sheet.lon)
                quickPlaces.setHome(np); home = np
                Toast.makeText(ctx, "✓ Дом сохранён", Toast.LENGTH_SHORT).show()
                infoSheet = null
            },
            onSaveWork = {
                val np = Place(sheet.displayName.take(60), sheet.lat, sheet.lon)
                quickPlaces.setWork(np); work = np
                Toast.makeText(ctx, "✓ Работа сохранена", Toast.LENGTH_SHORT).show()
                infoSheet = null
            }
        )
    }
}

private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a))
}
private fun haversineOrNull(loc: Pair<Double, Double>?, lat: Double, lon: Double): Double =
    if (loc != null) haversine(loc.first, loc.second, lat, lon) else 0.0
private fun fmtDistOrDash(m: Double): String = if (m <= 0.0) "—" else fmtDist(m)
private fun fmtDist(m: Double): String = when {
    m <= 0.0 -> "—"
    m < 1000 -> "${m.toInt()} м"
    else -> "%.1f км".format(m / 1000.0)
}


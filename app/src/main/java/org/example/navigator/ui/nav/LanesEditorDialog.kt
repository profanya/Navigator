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

import org.example.navigator.ui.components.MorphSurface

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.LaneInfo
import org.example.navigator.ui.components.MorphTextButton

private data class ArrowOpt(val code: String, val label: String, val icon: String)

private val ARROWS = listOf(
    ArrowOpt("sharp left", "Резко ↰", "↰"),
    ArrowOpt("left", "Лево ←", "←"),
    ArrowOpt("slight left", "Плавно ↖", "↖"),
    ArrowOpt("straight", "Прямо ↑", "↑"),
    ArrowOpt("slight right", "Плавно ↗", "↗"),
    ArrowOpt("right", "Право →", "→"),
    ArrowOpt("sharp right", "Резко ↱", "↱"),
    ArrowOpt("uturn", "Разворот ↺", "↺")
)

@Composable
fun LanesEditorDialog(
    lat: Double,
    lon: Double,
    streetName: String,
    initialLanes: List<LaneInfo>,
    onDismiss: () -> Unit,
    onSave: (List<LaneInfo>) -> Unit,
    onDelete: () -> Unit
) {
    var lanes by remember(lat, lon) {
        mutableStateOf(initialLanes.ifEmpty { listOf(LaneInfo(true, listOf("straight"))) })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("✏️ Полосы", fontWeight = FontWeight.Bold)
                if (streetName.isNotBlank()) {
                    Text(streetName.take(60), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("%.5f, %.5f".format(lat, lon),
                    fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().height(400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Полос: ${lanes.size}", fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(36.dp).clickable {
                            if (lanes.size > 1) lanes = lanes.dropLast(1)
                        }) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Remove, null, modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp).clickable {
                            if (lanes.size < 8) lanes = lanes + LaneInfo(true, listOf("straight"))
                        }) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }

                Text("Шаблоны:", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn("Прямо ×3") {
                        lanes = List(3) { LaneInfo(true, listOf("straight")) }
                    }
                    SmallBtn("Лево + Прямо ×2") {
                        lanes = listOf(
                            LaneInfo(true, listOf("left")),
                            LaneInfo(true, listOf("straight")),
                            LaneInfo(true, listOf("straight"))
                        )
                    }
                    SmallBtn("Прямо ×2 + Право") {
                        lanes = listOf(
                            LaneInfo(true, listOf("straight")),
                            LaneInfo(true, listOf("straight")),
                            LaneInfo(true, listOf("right"))
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                lanes.forEachIndexed { idx, lane ->
                    LaneRow(
                        index = idx + 1,
                        lane = lane,
                        onDirectionChange = { dir ->
                            val newList = lanes.toMutableList()
                            newList[idx] = LaneInfo(true, listOf(dir))
                            lanes = newList
                        }
                    )
                }
            }
        },
        confirmButton = {
            MorphTextButton(
                text = "Сохранить",
                onClick = { onSave(lanes) }
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MorphTextButton(
                    text = "Удалить",
                    icon = Icons.Default.Delete,
                    onClick = { onDelete() },
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
                MorphTextButton(
                    text = "Отмена",
                    onClick = onDismiss,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun LaneRow(index: Int, lane: LaneInfo, onDirectionChange: (String) -> Unit) {
    val current = lane.indications.firstOrNull() ?: "straight"
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(index.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(ARROWS.firstOrNull { it.code == current }?.label ?: current,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ARROWS.forEach { arrow ->
                    val active = arrow.code == current
                    Surface(shape = RoundedCornerShape(8.dp),
                        color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(32.dp).clickable { onDirectionChange(arrow.code) }) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(arrow.icon, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallBtn(text: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.clickable(onClick = onClick)) {
        Text(text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
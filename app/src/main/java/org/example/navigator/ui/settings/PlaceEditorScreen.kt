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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditLocation
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.Place

@Composable
fun PlaceEditorScreen(
    title: String, emoji: String, currentPlace: Place?,
    onBack: () -> Unit, onSaveByGps: () -> Unit,
    onSaveByAddress: () -> Unit, onDelete: () -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedBackButton(onBack)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("$emoji $title", fontSize = 26.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground)
                    if (currentPlace != null) {
                        Text(currentPlace.name.take(60), fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            if (currentPlace != null) {
                Surface(shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Сохранено", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(currentPlace.name.take(80), fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("%.5f, %.5f".format(currentPlace.lat, currentPlace.lon),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            Text("Как указать место", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            BigChoiceButton(Icons.Default.MyLocation, "По GPS",
                "Использовать текущие координаты", onSaveByGps)
            Spacer(Modifier.height(10.dp))
            BigChoiceButton(Icons.Default.EditLocation, "Ввести адрес",
                "Найти место в поиске и сохранить", onSaveByAddress)
            Spacer(Modifier.weight(1f))
            if (currentPlace != null) {
                DeleteButton(onDelete); Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AnimatedBackButton(onBack: () -> Unit) {
    val ia = remember { MutableInteractionSource() }
    val pressed by ia.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.85f else 1f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow), label = "bs")
    val bg by animateColorAsState(
        if (pressed) MaterialTheme.colorScheme.surfaceContainerHighest
        else MaterialTheme.colorScheme.surfaceVariant, tween(200), label = "bb")
    Surface(shape = CircleShape, color = bg,
        modifier = Modifier.size(48.dp).scale(scale)
            .clickable(interactionSource = ia, indication = null, onClick = onBack)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад",
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BigChoiceButton(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val ia = remember { MutableInteractionSource() }
    val pressed by ia.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "bs")
    val corner by animateDpAsState(if (pressed) 26.dp else 20.dp, tween(300), label = "c")
    val bg by animateColorAsState(
        if (pressed) MaterialTheme.colorScheme.surfaceContainerHighest
        else MaterialTheme.colorScheme.surfaceVariant, tween(240), label = "b")
    Surface(shape = RoundedCornerShape(corner), color = bg,
        modifier = Modifier.fillMaxWidth().scale(scale)
            .clickable(interactionSource = ia, indication = null, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val isc by animateFloatAsState(if (pressed) 1.1f else 1f,
                spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow), label = "i")
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp).scale(isc)) {
                Icon(icon, null, modifier = Modifier.padding(12.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    val ia = remember { MutableInteractionSource() }
    val pressed by ia.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow), label = "d")
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().height(52.dp).scale(scale)
            .clickable(interactionSource = ia, indication = null, onClick = onClick)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(8.dp))
            Text("Удалить место", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}
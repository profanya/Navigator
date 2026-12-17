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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.example.navigator.R
import org.example.navigator.data.LaneInfo

// ─── Зелёный фон как у TurnBanner ───
private val Green = Color(0xFF2E7D32)

// ─── Активная: белый фон + синяя стрелка ───
private val ActiveBg = Color(0xFFFFFFFF)
private val ActiveFg = Color(0xFF1268CC)

// ─── Неактивная: полупрозрачный белый на зелёном ───
private val InactiveBg = Color(0x33FFFFFF)
private val InactiveFg = Color(0xCCFFFFFF)

@Composable
fun LanesHintCard(lanes: List<LaneInfo>, modifier: Modifier = Modifier) {
    if (lanes.isEmpty()) return
    Surface(
        modifier = modifier.height(72.dp),
        shape = RoundedCornerShape(20.dp),
        color = Green,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier.height(72.dp).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            lanes.take(8).forEach { lane ->
                LanePillBig(lane)
            }
        }
    }
}

@Composable
private fun LanePillBig(lane: LaneInfo) {
    val active = lane.valid
    val bg = if (active) ActiveBg else InactiveBg
    val fg = if (active) ActiveFg else InactiveFg

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        contentColor = fg,
        border = if (active) null else BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.size(width = 40.dp, height = 52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            val ind = lane.indications.firstOrNull() ?: "straight"
            Icon(
                painter = painterResource(iconRes(ind)),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = fg
            )
        }
    }
}

private fun iconRes(ind: String): Int = when (ind) {
    "left" -> R.drawable.ic_man_left
    "slight left" -> R.drawable.ic_man_slight_left
    "sharp left" -> R.drawable.ic_man_sharp_left
    "right" -> R.drawable.ic_man_right
    "slight right" -> R.drawable.ic_man_slight_right
    "sharp right" -> R.drawable.ic_man_sharp_right
    "uturn" -> R.drawable.ic_man_uturn
    else -> R.drawable.ic_man_straight
}

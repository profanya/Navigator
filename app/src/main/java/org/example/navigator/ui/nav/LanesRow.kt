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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.example.navigator.R
import org.example.navigator.data.LaneInfo

@Composable
fun LanesRow(
    lanes: List<LaneInfo>,
    modifier: Modifier = Modifier,
    activeBg: Color = Color(0xFFFFFFFF),
    activeFg: Color = Color(0xFF1268CC),
    inactiveBg: Color = Color(0x331B1C1F),
    inactiveFg: Color = Color(0xCCFFFFFF),
    pillW: Dp = 38.dp,
    pillH: Dp = 48.dp,
    iconSz: Dp = 26.dp,
    spacing: Dp = 6.dp
) {
    if (lanes.isEmpty()) return
    if (lanes.any { it.indications.isEmpty() }) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        lanes.forEach {
            LanePill(
                lane = it,
                activeBg = activeBg, activeFg = activeFg,
                inactiveBg = inactiveBg, inactiveFg = inactiveFg,
                pillW = pillW, pillH = pillH, iconSz = iconSz
            )
        }
    }
}

@Composable
private fun LanePill(
    lane: LaneInfo,
    activeBg: Color, activeFg: Color,
    inactiveBg: Color, inactiveFg: Color,
    pillW: Dp, pillH: Dp, iconSz: Dp
) {
    val active = lane.valid
    val bg = if (active) activeBg else inactiveBg
    val fg = if (active) activeFg else inactiveFg

    Surface(
        shape = RoundedCornerShape(pillW / 4),
        color = bg,
        contentColor = fg,
        border = if (active) null else BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.size(width = pillW, height = pillH)
    ) {
        Box(contentAlignment = Alignment.Center) {
            val ind = lane.indications.firstOrNull() ?: "straight"
            Icon(
                painter = painterResource(iconRes(ind)),
                contentDescription = null,
                modifier = Modifier.size(iconSz),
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
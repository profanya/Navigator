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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SelBg = Color(0xFF2E7D32)
private val SelFg = Color(0xFFFFFFFF)
private val NormBg = Color(0xFF1B1C1F)
private val NormFg = Color(0xFFFFFFFF)
private val NormSub = Color(0xFF9BA1A6)
private val SelSub = Color(0xCCFFFFFF)

@Composable
fun AlternativeCard(
    durationSeconds: Double, distanceMeters: Double, selected: Boolean,
    onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) SelBg else NormBg,
        contentColor = if (selected) SelFg else NormFg,
        border = if (selected) null else BorderStroke(1.dp, Color(0x22FFFFFF)),
        shadowElevation = if (selected) 8.dp else 3.dp
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(fmtMin(durationSeconds), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(fmtKm(distanceMeters), fontSize = 13.sp, color = if (selected) SelSub else NormSub)
        }
    }
}
private fun fmtMin(s: Double): String { val t=s.toInt(); val h=t/3600; val m=(t%3600)/60; return if(h>0)"$h ч $m мин" else "$m мин" }
private fun fmtKm(m: Double): String { val k=m/1000.0; return if(k<10)"%.1f км".format(k) else "${k.toInt()} км" }

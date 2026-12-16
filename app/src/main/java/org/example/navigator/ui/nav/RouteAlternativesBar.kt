package org.example.navigator.ui.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.RouteResult

@Composable
fun RouteAlternativesBar(
    alternatives: List<RouteResult>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (alternatives.size <= 1) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) {
        itemsIndexed(alternatives) { idx, route ->
            val selected = idx == selectedIndex
            RouteCard(
                route = route,
                selected = selected,
                isMain = idx == 0,
                onClick = { onSelect(idx) }
            )
        }
    }
}

@Composable
private fun RouteCard(
    route: RouteResult,
    selected: Boolean,
    isMain: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary
             else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
             else MaterialTheme.colorScheme.onSurface
    val dim = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
              else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = bg,
        contentColor = fg,
        shadowElevation = if (selected) 8.dp else 3.dp,
        tonalElevation = if (selected) 4.dp else 0.dp
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                fmtTime(route.durationSeconds),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Spacer(Modifier.height(2.dp))
            Text(
                fmtDist(route.distanceMeters),
                fontSize = 13.sp,
                color = dim
            )
            if (isMain && !selected) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "основной",
                    fontSize = 10.sp,
                    color = dim
                )
            }
        }
    }
}

private fun fmtTime(s: Double): String {
    val t = s.toInt()
    val h = t / 3600
    val m = (t % 3600) / 60
    return if (h > 0) "$h ч $m мин" else "$m мин"
}
private fun fmtDist(m: Double): String {
    val k = m / 1000.0
    return if (k < 10) "%.1f км".format(k).replace('.', ',') else "${k.toInt()} км"
}

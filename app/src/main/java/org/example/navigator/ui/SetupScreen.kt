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

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.navigator.data.OfflineMapManager
import kotlin.math.sin

@Composable
fun SetupScreen(styleUrl: String, onReady: () -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else true) }
    var progress by remember { mutableStateOf(0) }
    var isDownloading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    if (!hasPermission) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Для работы офлайн-карт нужен доступ к файлам", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))) } }) { Text("Разрешить доступ") }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else true }) { Text("Проверить снова") }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Офлайн-карта", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("Ставропольский край", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))

        if (isDownloading) {
            WavyProgressBar(progress = progress / 100f)
            Spacer(Modifier.height(24.dp))
            Text("$progress%", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4CAF50))
        } else {
            Button(onClick = {
                isDownloading = true
                error = null
                OfflineMapManager.downloadRegion(context, styleUrl, { pct -> progress = pct }, { success ->
                    isDownloading = false
                    if (success) onReady() else error = "Ошибка загрузки. Проверьте интернет."
                })
            }) { Text("Скачать карту") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 16.dp)) }
    }
}

@Composable
fun WavyProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition()
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 2 * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart)
    )
    Canvas(modifier = modifier.fillMaxWidth().height(40.dp)) {
        val w = size.width
        val h = size.height
        val path = Path()
        val amplitude = 8.dp.toPx()
        val frequency = 3.5f
        for (x in 0..w.toInt()) {
            val xFloat = x.toFloat()
            val y = h / 2 + amplitude * sin(frequency * (xFloat / w) * 2 * Math.PI + phase).toFloat()
            if (x == 0) path.moveTo(xFloat, y) else path.lineTo(xFloat, y)
        }
        drawPath(path, color = Color.Gray.copy(alpha = 0.3f), style = Stroke(width = 10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        clipRect(right = w * progress) {
            drawPath(path, color = Color(0xFF4CAF50), style = Stroke(width = 10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}
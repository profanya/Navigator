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
package org.example.navigator.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TileProvider(private val ctx: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val memCache = ConcurrentHashMap<String, Bitmap>()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val loading = ConcurrentHashMap.newKeySet<String>()

    private val executor = Executors.newFixedThreadPool(4)

    private val tilesDir: File = File(ctx.filesDir, "tiles").apply { if (!exists()) mkdirs() }

    private val servers = listOf(
        "https://tile.openstreetmap.org",
        "https://a.tile.openstreetmap.org",
        "https://b.tile.openstreetmap.org",
        "https://tile.openstreetmap.de"
    )

    /** Только из памяти/диска. Не блокирует. */
    fun getCached(z: Int, x: Int, y: Int): Bitmap? {
        val key = "$z/$x/$y"
        memCache[key]?.let { return it }
        val f = fileFor(z, x, y)
        if (f.exists() && f.length() > 200) {
            return try {
                BitmapFactory.decodeFile(f.absolutePath)?.also { memCache[key] = it }
            } catch (_: Exception) { null }
        }
        return null
    }

    fun isFailed(z: Int, x: Int, y: Int): Boolean = failed.contains("$z/$x/$y")

    /** Асинхронный запрос. Возвращает сразу, грузит в фоне. */
    fun request(z: Int, x: Int, y: Int, onReady: () -> Unit = {}) {
        val key = "$z/$x/$y"
        if (memCache.containsKey(key)) return
        if (failed.contains(key)) return
        if (!loading.add(key)) return
        executor.execute {
            try {
                var bmp: Bitmap? = null
                for (base in servers) {
                    try {
                        val url = "$base/$z/$x/$y.png"
                        val req = Request.Builder().url(url)
                            .header("User-Agent", "NavigatorApp/2.0 (Android; +https://nav.example)")
                            .build()
                        val bytes = client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) null else resp.body?.bytes()
                        }
                        if (bytes != null && bytes.size > 200) {
                            val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (b != null) {
                                bmp = b
                                try {
                                    val f = fileFor(z, x, y)
                                    f.parentFile?.mkdirs()
                                    f.writeBytes(bytes)
                                } catch (_: Exception) {}
                                break
                            }
                        }
                    } catch (_: Exception) {}
                }
                if (bmp != null) {
                    memCache[key] = bmp!!
                    onReady()
                } else {
                    failed.add(key)
                }
            } finally {
                loading.remove(key)
            }
        }
    }

    private fun fileFor(z: Int, x: Int, y: Int): File = File(tilesDir, "$z/$x/$y.png")
}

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
import android.os.Environment
import android.util.Log
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.io.File

object OfflineMapManager {
    private const val TAG = "OfflineMap"
    private const val DB_NAME = "mbgl-offline.db"
    private const val FOLDER_NAME = "NavigatorMaps"

    fun getPublicFolder(context: Context): File {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), FOLDER_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getPublicDbFile(context: Context): File = File(getPublicFolder(context), DB_NAME)
    fun getInternalDbFile(context: Context): File = context.getDatabasePath(DB_NAME)

    fun isMapAvailable(context: Context): Boolean {
        return getPublicDbFile(context).exists() || getInternalDbFile(context).exists()
    }

    fun restoreFromPublic(context: Context) {
        val pub = getPublicDbFile(context)
        val internal = getInternalDbFile(context)
        if (pub.exists() && !internal.exists()) {
            try {
                pub.copyTo(internal, overwrite = true)
                Log.d(TAG, "Restored DB from public storage")
            } catch (e: Exception) { Log.e(TAG, "Restore failed", e) }
        }
    }

    fun downloadRegion(
        context: Context,
        styleUrl: String,
        onProgress: (Int) -> Unit,
        onComplete: (Boolean) -> Unit
    ) {
        val offlineManager = OfflineManager.getInstance(context)
        val bounds = LatLngBounds.from(44.8, 41.5, 45.2, 42.2) // Ставрополь, можно поменять на динамические
        val definition = OfflineTilePyramidRegionDefinition(styleUrl, bounds, 10.0, 14.0, context.resources.displayMetrics.density)

        // Передаем пустой ByteArray вместо null
        offlineManager.createOfflineRegion(definition, ByteArray(0), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        val pct = if (status.requiredResourceCount > 0) (status.completedResourceCount * 100 / status.requiredResourceCount).toInt() else 0
                        onProgress(pct)
                        if (status.isComplete) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            try {
                                val internal = getInternalDbFile(context)
                                val pub = getPublicDbFile(context)
                                if (internal.exists()) {
                                    internal.copyTo(pub, overwrite = true)
                                    Log.d(TAG, "DB copied to public storage")
                                }
                            } catch (e: Exception) { Log.e(TAG, "Copy failed", e) }
                            onComplete(true)
                        }
                    }
                    override fun onError(error: OfflineRegionError) {
                        Log.e(TAG, "Download error: ${error.message}")
                        onComplete(false)
                    }
                    override fun mapboxTileCountLimitExceeded(limit: Long) {
                        Log.e(TAG, "Tile limit exceeded: $limit")
                    }
                })
            }
            override fun onError(error: String) { Log.e(TAG, "Create error: $error"); onComplete(false) }
        })
    }
}

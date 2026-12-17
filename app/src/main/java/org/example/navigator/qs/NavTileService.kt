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
package org.example.navigator.qs

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import org.example.navigator.R
import org.example.navigator.data.NavBus
import org.example.navigator.data.QuickPlaces

@RequiresApi(Build.VERSION_CODES.N)
class NavTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        update()
    }
    override fun onClick() {
        super.onClick()
        val p = QuickPlaces(this).getHome() ?: return
        NavBus.requestRoute(p.lat, p.lon, p.name)
        packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT)
        }?.let { startActivityAndCollapse(it) }
    }
    private fun update() {
        val t = qsTile ?: return
        t.state = Tile.STATE_INACTIVE
        t.icon = Icon.createWithResource(this, R.drawable.ic_nav_notify)
        t.label = "Домой"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.subtitle = "Navigator"
        t.updateTile()
    }
}
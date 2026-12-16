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
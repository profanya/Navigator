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
package org.example.navigator.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import org.example.navigator.data.NavBus
import org.example.navigator.data.QuickPlaces

class ExternalRouteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "onReceive: $action extras=${intent.extras}")
        when (action) {
            ACTION_ROUTE_HOME -> {
                val p = QuickPlaces(context).getHome()
                if (p == null) { toast(context, "Дом не задан"); return }
                trigger(context, p.lat, p.lon, p.name)
            }
            ACTION_ROUTE_WORK -> {
                val p = QuickPlaces(context).getWork()
                if (p == null) { toast(context, "Работа не задана"); return }
                trigger(context, p.lat, p.lon, p.name)
            }
            ACTION_ROUTE_TO -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
                val lon = intent.getDoubleExtra(EXTRA_LON, Double.NaN)
                if (lat.isNaN() || lon.isNaN()) return
                trigger(context, lat, lon, intent.getStringExtra(EXTRA_NAME) ?: "Точка")
            }
            ACTION_STOP_NAV -> try { NavBus.requestStop() } catch (_: Throwable) {}
            ACTION_SEARCH -> {
                val q = intent.getStringExtra(EXTRA_QUERY) ?: return
                try { NavBus.requestVoiceQuery(q) } catch (_: Throwable) {}
            }
        }
    }
    private fun trigger(ctx: Context, lat: Double, lon: Double, name: String) {
        try {
            NavBus.requestRoute(lat, lon, name)
            ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                         Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT or
                         Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }?.let { ctx.startActivity(it) }
        } catch (e: Throwable) { Log.e(TAG, "trigger failed", e) }
    }
    private fun toast(c: Context, m: String) {
        try { Toast.makeText(c, m, Toast.LENGTH_SHORT).show() } catch (_: Throwable) {}
    }
    companion object {
        private const val TAG = "ExtRoute"
        const val ACTION_ROUTE_HOME = "org.example.navigator.ROUTE_HOME"
        const val ACTION_ROUTE_WORK = "org.example.navigator.ROUTE_WORK"
        const val ACTION_ROUTE_TO   = "org.example.navigator.ROUTE_TO"
        const val ACTION_STOP_NAV   = "org.example.navigator.STOP_NAV"
        const val ACTION_SEARCH     = "org.example.navigator.SEARCH"
        const val EXTRA_LAT   = "lat"
        const val EXTRA_LON   = "lon"
        const val EXTRA_NAME  = "name"
        const val EXTRA_QUERY = "query"
    }
}
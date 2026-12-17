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
package org.example.navigator.navisland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import org.example.navigator.data.NavBus

class NavActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Log.d("NavAction", "incoming: ${intent.action}")
        when (intent.action) {
            NavIslandContract.ACTION_MUTE_FROM_ISLAND -> {
                val prefs = ctx.getSharedPreferences(NavIslandContract.PREFS, Context.MODE_PRIVATE)
                val nowMuted = !prefs.getBoolean(NavIslandContract.KEY_MUTED, false)
                prefs.edit().putBoolean(NavIslandContract.KEY_MUTED, nowMuted).apply()
                Log.d("NavAction", "muted=$nowMuted")
                ctx.sendBroadcast(
                    Intent(NavIslandContract.ACTION_MUTED_ACK)
                        .setPackage(NavIslandContract.ISLAND_PACKAGE)
                        .putExtra("muted", nowMuted)
                )
            }
            NavIslandContract.ACTION_STOP_FROM_ISLAND -> {
                Log.d("NavAction", "stop requested")
                NavBus.requestStop()
            }
        }
    }
}
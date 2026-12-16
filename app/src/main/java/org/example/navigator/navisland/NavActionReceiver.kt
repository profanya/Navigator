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
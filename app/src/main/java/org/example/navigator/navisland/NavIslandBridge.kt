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

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.example.navigator.data.ManeuverKind
import org.example.navigator.data.NavManeuver
import org.example.navigator.data.NavSnapshot

object NavIslandBridge {

    private const val TAG = "NavIsland"

    @Volatile private var registered = false
    @Volatile private var lastSentForeground: Boolean? = null

    fun ensureRegistered(context: Context) {
        if (registered) return
        registered = true
        val appCtx = context.applicationContext
        try {
            val lc = ProcessLifecycleOwner.get().lifecycle
            lc.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    Log.d(TAG, ">>> onStart (ProcessLifecycle)")
                    notifyForeground(appCtx, true)
                }
                override fun onStop(owner: LifecycleOwner) {
                    Log.d(TAG, ">>> onStop (ProcessLifecycle)")
                    notifyForeground(appCtx, false)
                }
            })
            Log.d(TAG, "observer registered, currentState=${lc.currentState}")
            if (lc.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                notifyForeground(appCtx, true)
            }

            // Watchdog: каждые 2 сек синхронизирует состояние.
            // Если observer пропустил onStart/onStop (бывает при некоторых activity transitions),
            // watchdog гарантированно восстановит правильное состояние.
            CoroutineScope(Dispatchers.Default).launch {
                while (true) {
                    delay(2000)
                    try {
                        val state = lc.currentState
                        val shouldBeFg = state.isAtLeast(Lifecycle.State.STARTED)
                        if (shouldBeFg != lastSentForeground) {
                            Log.d(TAG, "watchdog: state=$state, forcing NAV_${if (shouldBeFg) "FOREGROUND" else "BACKGROUND"}")
                            notifyForeground(appCtx, shouldBeFg)
                        }
                    } catch (_: Throwable) {}
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "ensureRegistered failed", e)
            notifyForeground(appCtx, true)
        }
    }

    fun update(context: Context, s: NavSnapshot, isOffRoute: Boolean = false) {
        try {
            ensureRegistered(context)
            val kind = try { NavManeuver.kindOf(s.instruction) }
                       catch (_: Throwable) { ManeuverKind.STRAIGHT }
            val muted = context.getSharedPreferences(NavIslandContract.PREFS, Context.MODE_PRIVATE)
                .getBoolean(NavIslandContract.KEY_MUTED, false)
            val progress = if (s.totalMeters > 0.0)
                ((s.totalMeters - s.remainingMeters) / s.totalMeters).toFloat().coerceIn(0f, 1f)
            else 0f
            val laneDirs = s.lanes.map { l ->
                when (l.indications.firstOrNull()?.lowercase()) {
                    "left", "slight left", "sharp left" -> "LEFT"
                    "right", "slight right", "sharp right" -> "RIGHT"
                    "uturn", "u-turn" -> "U_TURN"
                    else -> "STRAIGHT"
                }
            }.toTypedArray()
            val laneActive = s.lanes.indexOfFirst { it.valid }.let { if (it < 0) 0 else it }
            val iconBitmap = decodeIconFor(kind, context.resources, context.packageName)

            val intent = Intent(NavIslandContract.ACTION_UPDATE)
                .setPackage(NavIslandContract.ISLAND_PACKAGE)
                .apply {
                    putExtra("is_active", true)
                    putExtra("current_road", s.street)
                    putExtra("next_turn_type", kind.toTurnTypeString())
                    putExtra("next_turn_distance_m", s.distanceToManeuver.toInt().coerceAtLeast(0))
                    putExtra("next_turn_road", s.nextInstruction.ifBlank { s.street })
                    putExtra("next_turn_exit", -1)
                    putExtra("lanes_directions", laneDirs)
                    putExtra("lanes_active_index", laneActive)
                    putExtra("remaining_distance_m", s.remainingMeters.toInt().coerceAtLeast(0))
                    putExtra("remaining_time_s", s.remainingSeconds.toInt().coerceAtLeast(0))
                    putExtra("eta_epoch_ms", s.arrivalEpochMs)
                    putExtra("speed_kmh", s.speedKmh.toInt())
                    putExtra("speed_limit_kmh", 0)
                    putExtra("is_off_route", isOffRoute)
                    putExtra("muted", muted)
                    putExtra("progress", progress)
                    putExtra("route_progress", progress)
                    if (iconBitmap != null) putExtra("icon_bitmap", iconBitmap)
                }
            Log.d(TAG, "UPDATE road=${s.street} turn=${kind.toTurnTypeString()} d=${s.distanceToManeuver.toInt()}m icon=${iconBitmap != null}")
            context.sendBroadcast(intent)
        } catch (e: Throwable) { Log.w(TAG, "update failed", e) }
    }

    fun stop(context: Context) {
        try {
            ensureRegistered(context)
            Log.d(TAG, "STOP")
            context.sendBroadcast(
                Intent(NavIslandContract.ACTION_STOP_FROM_NAV)
                    .setPackage(NavIslandContract.ISLAND_PACKAGE)
                    .putExtra("is_active", false)
            )
        } catch (e: Throwable) { Log.w(TAG, "stop failed", e) }
    }

    fun notifyForeground(context: Context, inForeground: Boolean) {
        try {
            if (inForeground == lastSentForeground) return
            lastSentForeground = inForeground
            val action = if (inForeground) NavIslandContract.ACTION_NAV_FOREGROUND
                         else NavIslandContract.ACTION_NAV_BACKGROUND
            context.sendBroadcast(Intent(action).setPackage(NavIslandContract.ISLAND_PACKAGE))
            Log.d(TAG, "sent $action")
        } catch (e: Throwable) { Log.w(TAG, "notifyForeground failed", e) }
    }

    private fun decodeIconFor(kind: ManeuverKind, res: Resources, pkg: String): Bitmap? {
        val candidates = when (kind) {
            ManeuverKind.LEFT -> listOf("ic_turn_left", "ic_man_left", "ic_maneuver_left")
            ManeuverKind.RIGHT -> listOf("ic_turn_right", "ic_man_right", "ic_maneuver_right")
            ManeuverKind.SLIGHT_LEFT -> listOf("ic_turn_slight_left", "ic_man_slight_left")
            ManeuverKind.SLIGHT_RIGHT -> listOf("ic_turn_slight_right", "ic_man_slight_right")
            ManeuverKind.SHARP_LEFT -> listOf("ic_turn_sharp_left", "ic_man_sharp_left")
            ManeuverKind.SHARP_RIGHT -> listOf("ic_turn_sharp_right", "ic_man_sharp_right")
            ManeuverKind.STRAIGHT -> listOf("ic_turn_straight", "ic_man_straight")
            ManeuverKind.UTURN -> listOf("ic_turn_uturn", "ic_man_uturn")
            ManeuverKind.ROUNDABOUT -> listOf("ic_turn_roundabout", "ic_roundabout")
            ManeuverKind.ARRIVE -> listOf("ic_turn_arrive", "ic_arrive")
            ManeuverKind.DEPART -> listOf("ic_turn_depart", "ic_depart")
            else -> listOf("ic_turn_straight", "ic_man_straight")
        }
        for (name in candidates) {
            val id = try { res.getIdentifier(name, "drawable", pkg) } catch (_: Throwable) { 0 }
            if (id != 0) {
                try { return BitmapFactory.decodeResource(res, id) } catch (_: Throwable) {}
            }
        }
        return null
    }

    private fun ManeuverKind.toTurnTypeString(): String = when (this) {
        ManeuverKind.DEPART -> "DEPART"
        ManeuverKind.STRAIGHT -> "STRAIGHT"
        ManeuverKind.LEFT -> "LEFT"
        ManeuverKind.SLIGHT_LEFT -> "SLIGHT_LEFT"
        ManeuverKind.SHARP_LEFT -> "SHARP_LEFT"
        ManeuverKind.RIGHT -> "RIGHT"
        ManeuverKind.SLIGHT_RIGHT -> "SLIGHT_RIGHT"
        ManeuverKind.SHARP_RIGHT -> "SHARP_RIGHT"
        ManeuverKind.UTURN -> "U_TURN"
        ManeuverKind.ROUNDABOUT -> "ROUNDABOUT"
        ManeuverKind.EXIT_LEFT, ManeuverKind.MERGE_LEFT, ManeuverKind.FORK_LEFT -> "SLIGHT_LEFT"
        ManeuverKind.EXIT_RIGHT, ManeuverKind.MERGE_RIGHT, ManeuverKind.FORK_RIGHT -> "SLIGHT_RIGHT"
        ManeuverKind.ARRIVE -> "ARRIVE"
    }
}
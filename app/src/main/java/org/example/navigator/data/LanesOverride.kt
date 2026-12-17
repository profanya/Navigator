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
import org.json.JSONArray
import org.json.JSONObject

object LanesOverride {
    private const val PREF = "dev_lanes"
    private const val KEY_DEV_MODE = "dev_mode_enabled"
    private const val KEY_PREFIX = "ov_"

    private var appCtx: Context? = null

    fun init(context: Context) { appCtx = context.applicationContext }

    fun isDevMode(): Boolean {
        val c = appCtx ?: return false
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEV_MODE, false)
    }

    fun setDevMode(on: Boolean) {
        val c = appCtx ?: return
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DEV_MODE, on).apply()
    }

    fun get(lat: Double, lon: Double): List<LaneInfo>? {
        val c = appCtx ?: return null
        val raw = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(key(lat, lon), null) ?: return null
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val inds = o.optJSONArray("i") ?: JSONArray()
                val indications = (0 until inds.length()).map { inds.getString(it) }
                LaneInfo(o.optBoolean("v", true), indications)
            }
        } catch (_: Exception) { null }
    }

    fun set(lat: Double, lon: Double, lanes: List<LaneInfo>) {
        val c = appCtx ?: return
        try {
            val arr = JSONArray()
            lanes.forEach { l ->
                arr.put(JSONObject().apply {
                    put("v", l.valid)
                    val inds = JSONArray()
                    l.indications.forEach { inds.put(it) }
                    put("i", inds)
                })
            }
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(key(lat, lon), arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun remove(lat: Double, lon: Double) {
        val c = appCtx ?: return
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().remove(key(lat, lon)).apply()
    }

    fun applyTo(route: RouteResult): RouteResult {
        if (appCtx == null) return route
        val newSteps = route.steps.map { s ->
            val ov = get(s.point.lat, s.point.lon) ?: return@map s
            s.copy(lanes = ov)
        }
        return route.copy(steps = newSteps)
    }

    private fun key(lat: Double, lon: Double): String =
        KEY_PREFIX + "%.5f_%.5f".format(lat, lon).replace('-', 'n').replace('.', 'p')
}
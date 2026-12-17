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
package org.example.navigator.auto

import android.content.Intent
import android.util.Log
import androidx.car.app.Screen
import androidx.car.app.Session
import org.example.navigator.data.NavBus

class NavigationSession : Session() {

    override fun onCreateScreen(intent: Intent): Screen {
        Log.e("NavSession", "onCreateScreen — машина подключена")
        try {
            NavBus.setCarConnected(true)
            NavBus.setMapOnPhone(false)
        } catch (e: Throwable) { Log.e("NavSession", "setCarConnected", e) }
        return NavigationScreen(carContext)
    }
    override fun onCarConfigurationChanged(newConfiguration: android.content.res.Configuration) {
        try { NavBus.setCarConnected(true) } catch (_: Throwable) {}
    }
}
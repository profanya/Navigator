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
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LocationEngine(context: Context) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            Log.e("LocationEngine", "RAW FIX: lat=${location.latitude} lon=${location.longitude} acc=${location.accuracy}")
            if (location.latitude != 0.0 && location.longitude != 0.0) {
                _location.value = location
            }
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
    }

    @SuppressLint("MissingPermission")
    fun start() {
        Log.e("LocationEngine", "=== START CALLED ===")
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper()); Log.e("LocationEngine", "GPS requested") } catch (e: Exception) { Log.e("LocationEngine", "GPS failed", e) }
        try { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 0f, listener, Looper.getMainLooper()); Log.e("LocationEngine", "NET requested") } catch (e: Exception) { Log.e("LocationEngine", "NET failed", e) }
    }

    fun stop() { try { lm.removeUpdates(listener) } catch (_: Exception) {} }
}
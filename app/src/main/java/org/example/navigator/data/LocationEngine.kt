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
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
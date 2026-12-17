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
package org.example.navigator.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.example.navigator.data.LatLon
import org.example.navigator.data.RouteResult
import org.example.navigator.data.RouteStep

class NavState {
    var stepMode by mutableStateOf(false)
    var manualStepIndex by mutableStateOf(0)
    var destination by mutableStateOf<LatLon?>(null)
    var route by mutableStateOf<RouteResult?>(null)
    var alternatives by mutableStateOf<List<RouteResult>>(emptyList())
    var selectedIndex by mutableStateOf(0)
    var currentStepIndex by mutableStateOf(0)
    var distanceToNextManeuver by mutableStateOf(0.0)
    var remainingDistance by mutableStateOf(0.0)
    var remainingTime by mutableStateOf(0.0)
    var isNavigating by mutableStateOf(false)
    var isRouting by mutableStateOf(false)
    var currentStreet by mutableStateOf("")
    var currentSpeedKmh by mutableStateOf(0f)
    var arrivalEpochMs by mutableStateOf(0L)

    var smoothedLat by mutableStateOf(0.0)
    var smoothedLon by mutableStateOf(0.0)
    var smoothedBearing by mutableStateOf(0f)
    var smoothedDistance by mutableStateOf(0.0)
    var currentProgressSmooth by mutableStateOf(0.0)
    var targetProgressSmooth by mutableStateOf(0.0)

    val currentStep: RouteStep?
        get() = route?.steps?.getOrNull(currentStepIndex)

    fun selectAlternative(index: Int) {
        val r = alternatives.getOrNull(index) ?: return
        route = r
        selectedIndex = index
        currentStepIndex = 0
        distanceToNextManeuver = 0.0
        remainingDistance = r.distanceMeters
        remainingTime = r.durationSeconds
    }

    fun clear() {
        destination = null; route = null
        alternatives = emptyList(); selectedIndex = 0
        currentStepIndex = 0
        distanceToNextManeuver = 0.0; remainingDistance = 0.0; remainingTime = 0.0
        isNavigating = false; currentStreet = ""; currentSpeedKmh = 0f; arrivalEpochMs = 0L
        smoothedLat = 0.0; smoothedLon = 0.0; smoothedBearing = 0f; smoothedDistance = 0.0
        currentProgressSmooth = 0.0; targetProgressSmooth = 0.0
    }
}
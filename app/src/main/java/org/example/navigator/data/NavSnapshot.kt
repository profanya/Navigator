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

data class NavSnapshot(
    val instruction: String,
    val distanceToManeuver: Double,
    val street: String,
    val speedKmh: Float,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    val arrivalEpochMs: Long,
    val totalMeters: Double,
    val lanes: List<LaneInfo> = emptyList(),
    val routePoints: List<LatLon> = emptyList(),
    val userLat: Double = 0.0,
    val userLon: Double = 0.0,
    val destName: String = "",
    val nextInstruction: String = "",
    val nextDistanceMeters: Double = 0.0
)

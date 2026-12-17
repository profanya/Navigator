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

data class LatLon(val lat: Double, val lon: Double)

data class LaneInfo(
    val valid: Boolean,
    val indications: List<String> = emptyList()
)

data class RouteStep(
    val instruction: String,
    val streetName: String,
    val distance: Double,
    val point: LatLon,
    val lanes: List<LaneInfo> = emptyList()
)

data class RouteResult(
    val steps: List<RouteStep>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val points: List<LatLon> = emptyList()
)

data class SearchResult(
    val displayName: String,
    val lat: Double,
    val lon: Double,
    val osmValue: String? = null,
    val houseNumber: String? = null
)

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
package org.example.navigator.ui.search

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.graphics.vector.ImageVector

object PlaceIcons {
    fun byOsmValue(v: String?): ImageVector = when (v) {
        "fuel", "charging_station" -> Icons.Default.LocalGasStation
        "restaurant", "cafe", "fast_food", "bar", "pub" -> Icons.Default.Restaurant
        "pharmacy", "hospital", "clinic", "doctors", "dentist" -> Icons.Default.LocalPharmacy
        "supermarket", "convenience", "grocery", "greengrocer" -> Icons.Default.LocalGroceryStore
        "parking" -> Icons.Default.LocalParking
        "school", "university", "college", "kindergarten" -> Icons.Default.School
        "bank", "atm", "bureau_de_change" -> Icons.Default.AccountBalance
        "hotel", "hostel", "guest_house", "motel" -> Icons.Default.Hotel
        "bus_station", "railway_station", "subway_entrance", "halt" -> Icons.Default.DirectionsBus
        else -> Icons.Default.Place
    }
}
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
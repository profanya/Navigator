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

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

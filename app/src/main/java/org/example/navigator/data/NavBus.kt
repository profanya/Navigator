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

import android.os.Handler
import android.os.Looper

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CameraState(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
    val bearing: Double = 0.0,
    val tilt: Double = 0.0
)

/**
 * Единая шина между телефоном и Android Auto.
 * Все состояния — StateFlow, синхронизируются автоматически.
 */
object NavBus {

    private val main = Handler(Looper.getMainLooper())

    // ═══ Снимок текущей навигации ═══
    private val _snapshot = MutableStateFlow<NavSnapshot?>(null)
    val snapshot: StateFlow<NavSnapshot?> = _snapshot.asStateFlow()

    // ═══ Машина подключена ═══
    private val _carConnected = MutableStateFlow(false)
    val carConnected: StateFlow<Boolean> = _carConnected.asStateFlow()

    // ═══ Где сейчас карта: true=телефон, false=машина ═══
    private val _mapOnPhone = MutableStateFlow(true)
    val mapOnPhone: StateFlow<Boolean> = _mapOnPhone.asStateFlow()

    // ═══ Текущая вкладка телефона ═══
    private val _phoneTab = MutableStateFlow("map")
    val phoneTab: StateFlow<String> = _phoneTab.asStateFlow()

    // ═══ Камера (синхронизация карты) ═══
    private val _camera = MutableStateFlow<CameraState?>(null)
    val camera: StateFlow<CameraState?> = _camera.asStateFlow()

    // ═══ Выбранный индекс альтернативы ═══
    private val _selectedRouteIndex = MutableStateFlow(0)
    val selectedRouteIndex: StateFlow<Int> = _selectedRouteIndex.asStateFlow()

    // ═══ Превью маршрутов ═══
    private val _routePreview = MutableStateFlow<List<RouteResult>?>(null)
    val routePreview: StateFlow<List<RouteResult>?> = _routePreview.asStateFlow()

    private val _routePreviewDest = MutableStateFlow<Triple<Double, Double, String>?>(null)
    val routePreviewDest: StateFlow<Triple<Double, Double, String>?> = _routePreviewDest.asStateFlow()

    private val _routePreviewProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val routePreviewProgress: StateFlow<Pair<Int, Int>?> = _routePreviewProgress.asStateFlow()

    // ═══ Остановки по пути ═══
    private val _routeWaypoints = MutableStateFlow<List<Place>>(emptyList())
    val routeWaypoints: StateFlow<List<Place>> = _routeWaypoints.asStateFlow()

    private val _waypointAddMode = MutableStateFlow(false)
    val waypointAddMode: StateFlow<Boolean> = _waypointAddMode.asStateFlow()

    private val _waypointAddResult = MutableSharedFlow<Triple<Double, Double, String>>(extraBufferCapacity = 1)
    val waypointAddResult: SharedFlow<Triple<Double, Double, String>> = _waypointAddResult

    // ═══ Команды AA → телефон ═══
    private val _stopRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val stopRequest: SharedFlow<Unit> = _stopRequest

    private val _startRouteRequest = MutableSharedFlow<Triple<Double, Double, String>>(extraBufferCapacity = 2)
    val startRouteRequest: SharedFlow<Triple<Double, Double, String>> = _startRouteRequest

    private val _routePreviewRequest = MutableSharedFlow<Triple<Double, Double, String>>(extraBufferCapacity = 2)
    val routePreviewRequest: SharedFlow<Triple<Double, Double, String>> = _routePreviewRequest

    private val _confirmRoute = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val confirmRoute: SharedFlow<Int> = _confirmRoute

    private val _voiceQueryRequest = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val voiceQueryRequest: SharedFlow<String> = _voiceQueryRequest

    // ═══ Наблюдатели (для legacy) ═══
    var observer: ((NavSnapshot?) -> Unit)? = null
    var mapOnPhoneObserver: ((Boolean) -> Unit)? = null
    var phoneTabObserver: ((String) -> Unit)? = null
    var cameraObserver: ((CameraState) -> Unit)? = null

    // ═══ Heartbeat от машины ═══
    @Volatile private var lastCarPingMs: Long = 0L
    @Volatile private var heartbeatWatchdogStarted: Boolean = false

    fun heartbeatFromCar() {
        lastCarPingMs = System.currentTimeMillis()
        if (!heartbeatWatchdogStarted) {
            heartbeatWatchdogStarted = true
            Thread {
                while (true) {
                    try { Thread.sleep(3000) } catch (_: Throwable) {}
                    val age = System.currentTimeMillis() - lastCarPingMs
                    if (lastCarPingMs > 0L && age > 8000L) {
                        if (_carConnected.value) {
                            lastCarPingMs = 0L
                            setCarConnected(false)
                        }
                    }
                }
            }.also { it.isDaemon = true; it.start() }
        }
    }

    // ═══ Публикация snapshot ═══
    fun publish(s: NavSnapshot?) {
        _snapshot.value = s
        main.post { try { observer?.invoke(s) } catch (_: Throwable) {} }
    }

    fun setCarConnected(on: Boolean) {
        _carConnected.value = on
        if (!on) setMapOnPhone(true)
    }

    fun setMapOnPhone(on: Boolean) {
        if (_mapOnPhone.value == on) return
        _mapOnPhone.value = on
        main.post { try { mapOnPhoneObserver?.invoke(on) } catch (_: Throwable) {} }
    }

    fun setPhoneTab(t: String) {
        if (_phoneTab.value == t) return
        _phoneTab.value = t
        main.post { try { phoneTabObserver?.invoke(t) } catch (_: Throwable) {} }
    }

    fun setCamera(c: CameraState) {
        _camera.value = c
        main.post { try { cameraObserver?.invoke(c) } catch (_: Throwable) {} }
    }

    // POI along route
    private val _poi = MutableStateFlow<List<PoiPoint>>(emptyList())
    val poi: StateFlow<List<PoiPoint>> = _poi.asStateFlow()
    fun setPoi(list: List<PoiPoint>) { android.util.Log.e("NavDebug", "POI_SET: ${list.size}"); _poi.value = list }
    fun clearPoi() { _poi.value = emptyList() }

    private val _largeBottomBar = MutableStateFlow(false)
    val largeBottomBar: StateFlow<Boolean> = _largeBottomBar.asStateFlow()
    fun setLargeBottomBar(large: Boolean) { _largeBottomBar.value = large }

    fun setSelectedRouteIndex(i: Int) {
        _selectedRouteIndex.value = i
    }

    // ═══ Превью ═══
    fun publishRoutePreview(routes: List<RouteResult>, lat: Double, lon: Double, name: String) {
        _routePreview.value = routes
        _routePreviewDest.value = Triple(lat, lon, name)
    }

    fun setRoutePreviewProgress(done: Int, total: Int) {
        _routePreviewProgress.value = done to total
    }

    fun clearRoutePreview() {
        _routePreview.value = null
        _routePreviewDest.value = null
        _routePreviewProgress.value = null
        _routeWaypoints.value = emptyList()
    }

    fun requestRoutePreview(lat: Double, lon: Double, name: String) {
        _routePreviewRequest.tryEmit(Triple(lat, lon, name))
    }

    fun confirmRouteIndex(idx: Int) { _confirmRoute.tryEmit(idx) }

    // ═══ Остановки по пути ═══
    fun startWaypointAdd() { _waypointAddMode.value = true }
    fun cancelWaypointAdd() { _waypointAddMode.value = false }
    fun finishWaypointAdd(lat: Double, lon: Double, name: String) {
        _waypointAddMode.value = false
        _waypointAddResult.tryEmit(Triple(lat, lon, name))
    }

    fun addWaypoint(place: Place) {
        _routeWaypoints.value = _routeWaypoints.value + place
    }
    fun removeWaypoint(place: Place) {
        _routeWaypoints.value = _routeWaypoints.value - place
    }
    fun clearWaypoints() {
        _routeWaypoints.value = emptyList()
    }

    // ═══ Команды ═══
    fun requestStop() { _stopRequest.tryEmit(Unit) }
    fun requestRoute(lat: Double, lon: Double, name: String) {
        _startRouteRequest.tryEmit(Triple(lat, lon, name))
    }
    fun requestVoiceQuery(query: String) { _voiceQueryRequest.tryEmit(query) }
}

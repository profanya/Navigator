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
package org.example.navigator

import android.Manifest
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.example.navigator.data.RouteResult
import org.example.navigator.data.RouteStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.example.navigator.data.LatLon
import org.example.navigator.data.LocationEngine
import org.example.navigator.data.NavBus
import org.example.navigator.data.PoiProvider
import org.example.navigator.data.NavSnapshot
import org.example.navigator.data.QuickPlaces
import org.example.navigator.data.RegionDownloader
import org.example.navigator.data.RoutingEngine
import org.example.navigator.data.Trip
import org.example.navigator.data.TripHistory
import org.example.navigator.data.VelocityFilter
import org.example.navigator.data.VoiceEngine
import org.example.navigator.nav.NavService
import org.example.navigator.navisland.NavIslandBridge
import org.example.navigator.ui.NavApp
import org.example.navigator.ui.SplashScreen
import org.example.navigator.ui.nav.NavController
import org.example.navigator.ui.nav.NavState
import org.example.navigator.ui.theme.NavTheme

class MainActivity : ComponentActivity() {

    private lateinit var navState: NavState
    private lateinit var voice: VoiceEngine
    private lateinit var navController: NavController
    private lateinit var locationEngine: LocationEngine
    private lateinit var routing: RoutingEngine
    private lateinit var quickPlaces: QuickPlaces
    private lateinit var regionDownloader: RegionDownloader
    private lateinit var tripHistory: TripHistory
    private val velocityFilter = VelocityFilter()
    private val _filteredLoc = kotlinx.coroutines.flow.MutableStateFlow<Pair<Double, Double>?>(null)
    @Volatile private var filteredLat: Double = 0.0
    @Volatile private var lastPoiFetchKey: String = ""
    @Volatile private var filteredLon: Double = 0.0
    @Volatile private var lastSpeedLogMs: Long = 0L

    private val tripTrack = mutableListOf<org.example.navigator.data.TrackPoint>()
    @Volatile private var lastTrackPointMs: Long = 0L
    private val trackIntervalMs = 5000L

    // ─── Интерполяция подсказок между GPS-фиксами ───
    @Volatile private var lastInterpMs: Long = 0L
    @Volatile private var lastGpsDistance: Double = 0.0
    @Volatile private var lastGpsSpeedMs: Float = 0f

    // ─── Текущая поездка ───
    @Volatile private var currentTripStartMs: Long = 0L
    @Volatile private var currentTripFromLat: Double = 0.0
    @Volatile private var currentTripFromLon: Double = 0.0
    @Volatile private var currentTripRouteDist: Double = 0.0
    @Volatile private var currentTripRouteSec: Double = 0.0

    private val permissionHandled = mutableStateOf(false)
    private val permissionGranted = mutableStateOf(false)

    private val perms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted.value = result.values.any { it }
        permissionHandled.value = true
        if (permissionGranted.value) {
            try { locationEngine.start() } catch (_: Exception) {}
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { NavIslandBridge.ensureRegistered(applicationContext) } catch (_: Exception) {}
        try { org.example.navigator.data.offline.OfflineStore.init(this) }
        catch (e: Throwable) { android.util.Log.e("LanesSeed", "OfflineStore.init fail", e) }
        try { org.example.navigator.data.offline.LanesCache.init(this) } catch (e: Throwable) { android.util.Log.e("LanesSeed", "LanesCache.init fail", e) }
        try { org.example.navigator.data.offline.RoadGraphStore.init(this) }
        catch (e: Throwable) { android.util.Log.e("LanesSeed", "RoadGraphStore.init fail", e) }
        val _navSeedCtx = this.applicationContext
        kotlin.concurrent.thread {
            try {
                android.util.Log.d("LanesSeed", "starting import from ${_navSeedCtx}")
                org.example.navigator.data.offline.LanesSeedImporter.importIfNeeded(_navSeedCtx)
            } catch (e: Throwable) { android.util.Log.e("LanesSeed", "import fail", e) }
        }
        try { org.example.navigator.data.LanesOverride.init(this) } catch (_: Throwable) {}
        enableEdgeToEdge()

        // ─── TEST_LANES: показать mock-маршрут с полосами ───
        if (intent?.action == "org.example.navigator.TEST_LANES") {
            lifecycleScope.launch {
                delay(1500)
                publishTestLanes()
            }
        }

        // Ловим ВСЕ краши в logcat
        try {
            val default = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                Log.e("NavCrash", "КРАШ в ${t.name}: ${e.message}", e)
                default?.uncaughtException(t, e)
            }
        } catch (_: Throwable) {}
        // reset isRouting at startup
        try { navState.isRouting = false } catch (_: Throwable) {}

        navState = NavState()
        voice = VoiceEngine(this)
        navController = NavController(voice)
        locationEngine = LocationEngine(this)
        routing = RoutingEngine(this)
        quickPlaces = QuickPlaces(this)
        regionDownloader = RegionDownloader(this)
        tripHistory = TripHistory(this)
        try { handleExternalIntent(intent) } catch (_: Throwable) {}

        // PRE-WARM: cache lanes around last known location
        try {
            val _pl = getSharedPreferences("last_location", MODE_PRIVATE)
            val _pLat = _pl.getFloat("lat", 0f).toDouble()
            val _pLon = _pl.getFloat("lon", 0f).toDouble()
            if (_pLat != 0.0 && _pLon != 0.0) {
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        org.example.navigator.data.offline.LanesPrefetcher.downloadRegion(
                            applicationContext, _pLat - 0.08, _pLon - 0.08, _pLat + 0.08, _pLon + 0.08, grid = 3
                        ) { _, _ -> }
                    } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {}

        val versionName: String = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) { "1.0" }

        setContent {
            NavTheme {
                var ready by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var progress by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0f) }
                var stage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Запуск…") }

                val userPair by _filteredLoc.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    stage = "Проверка разрешений"
                    progress = 0.15f
                    val permList = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permList.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    perms.launch(permList.toTypedArray())
                    while (!permissionHandled.value) delay(80)

                    if (!permissionGranted.value) {
                        stage = "Нет разрешения на геолокацию"
                        progress = 1f
                        delay(2000)
                        ready = true
                        return@LaunchedEffect
                    }
                    progress = 0.35f

                    stage = "Запуск GPS…"
                    try { locationEngine.start() } catch (_: Exception) {}
                    delay(400)

                    stage = "Почти готово…"
                    progress = 0.85f
                    delay(300)

                    stage = "Подготовка голоса…"
                    progress = 0.85f
                    delay(400)

                    stage = "Готово"
                    progress = 1f
                    delay(300)
                    ready = true
                }

                if (ready) {
                    NavApp(
                        state = navState,
                        routing = routing,
                        quickPlaces = quickPlaces,
                        tripHistory = tripHistory,
                        userLocation = userPair,
                        onRouteRequested = { lat, lon, name -> startRoute(lat, lon, name) },
                        onStop = { stopNavigation() }
                    )
                } else {
                    SplashScreen(progress = progress, stage = stage, version = versionName)
                }
            }
        }

        // ─── Реактивный observer локации с Kalman-фильтром ───
        lifecycleScope.launch {
            locationEngine.location.collect { loc ->
                if (loc == null || !isValidFix(loc)) return@collect

                // Kalman + snap-to-route
                val (fLat, fLon, speed) = velocityFilter.process(loc)
                _filteredLoc.value = fLat to fLon
                filteredLat = fLat
                filteredLon = fLon
                navState.currentSpeedKmh = speed * 3.6f

                // ─── Лог скорости каждые 5 сек ───
                try {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastSpeedLogMs > 5000L) {
                        lastSpeedLogMs = nowMs
                        android.util.Log.d("SpeedDebug",
                            "GPS=${velocityFilter.lastGpsSpeed}ms " +
                            "Hav=${velocityFilter.lastHaversineSpeed}ms " +
                            "Final=${speed}ms = ${"%.1f".format(speed*3.6f)}км/ч " +
                            "acc=${if (loc.hasAccuracy()) loc.accuracy.toInt() else -1}м")
                    }
                } catch (_: Throwable) {}

                if (navState.isNavigating) {
                    val now = System.currentTimeMillis()
                    if (now - lastTrackPointMs >= trackIntervalMs) {
                        lastTrackPointMs = now
                        tripTrack.add(org.example.navigator.data.TrackPoint(
                            lat = fLat, lon = fLon, tMs = now, speedMs = speed,
                            accuracy = if (loc.hasAccuracy()) loc.accuracy else 0f
                        ))
                    }
                }
                if (navState.isNavigating) {
                    navController.update(navState, fLat, fLon, speed)

                    // ─── Автоматическое перестроение маршрута ───
                    checkAndReroute(fLat, fLon)
                }
                publishSnapshot()

                getSharedPreferences("last_location", MODE_PRIVATE).edit()
                    .putFloat("lat", fLat.toFloat())
                    .putFloat("lon", fLon.toFloat())
                    .apply()
            }
        }

        // ─── Голос в машине: следим за подключением AA ───
        NavBus.carConnected.onEach { connected ->
            try { voice.setCarConnected(connected) } catch (_: Exception) {}
        }.launchIn(lifecycleScope)

                // ─── Голосовой поиск из AA ───
        NavBus.voiceQueryRequest.onEach { query ->
            lifecycleScope.launch {
                val loc = locationEngine.location.value
                if (loc == null || !isValidFix(loc)) {
                    Toast.makeText(this@MainActivity, "Ждём GPS…", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                try {
                    val results = routing.search(query, loc.latitude, loc.longitude)
                    val first = results.firstOrNull()
                    if (first != null) {
                        startRoute(first.lat, first.lon, first.displayName)
                    } else {
                        Toast.makeText(this@MainActivity, "Ничего не найдено: $query", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {}
            }
        }.launchIn(lifecycleScope)


        // ─── Добавление остановки по пути ───
        NavBus.waypointAddResult.onEach { (wLat, wLon, wName) ->
            lifecycleScope.launch {
                val loc = locationEngine.location.value
                val dest = NavBus.routePreviewDest.value
                if (loc == null || dest == null) return@launch
                navState.isRouting = true
                try {
                    val results = routing.routeVia(
                        loc.latitude, loc.longitude,
                        wLat, wLon,
                        dest.first, dest.second
                    )
                    if (results.isNotEmpty()) {
                        NavBus.publishRoutePreview(results, dest.first, dest.second, dest.third)
                    }
                } catch (e: Exception) {
                    android.util.Log.e("RouteVia", "failed", e)
                } finally {
                    navState.isRouting = false
                }
            }
        }.launchIn(lifecycleScope)

        NavBus.stopRequest.onEach { stopNavigation() }.launchIn(lifecycleScope)

        // Запрос маршрута из AA
                // ─── Preview маршрутов: строим и публикуем в NavBus ───
        NavBus.routePreviewRequest.onEach { (lat, lon, name) ->
            lifecycleScope.launch {
                val loc = locationEngine.location.value
                if (loc == null || !isValidFix(loc)) {
                    Toast.makeText(this@MainActivity, "Ждём GPS-сигнал", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                navState.isRouting = true
                publishSnapshot()
                try {
                    // Публикуем сразу пустой preview + прогресс 0/N
                    NavBus.publishRoutePreview(emptyList(), lat, lon, name)
                    NavBus.setRoutePreviewProgress(0, 13)

                    val results = routing.route(
                        loc.latitude, loc.longitude, lat, lon
                    ) { done, total, partialRoutes ->
                        // Обновляем прогресс + промежуточные результаты
                        NavBus.setRoutePreviewProgress(done, total)
                        if (partialRoutes.isNotEmpty()) {
                            NavBus.publishRoutePreview(partialRoutes, lat, lon, name)
                        }
                    }

                    // ═══ ПОКАЗЫВАЕМ НА ЭКРАНЕ СКОЛЬКО МАРШРУТОВ ═══
                    if (results.isNotEmpty()) {
                        val instantRoutes = try { withTimeoutOrNull(400L) { results.map { r -> org.example.navigator.data.OverpassEnricher.enrichFromCacheOnly(r) ?: r } } } catch (_: Throwable) { null } ?: results
                        val msg = buildString {
                            append("Найдено ${results.size} маршрут")
                            if (results.size > 1) append("ов")
                            append(":")
                            results.take(4).forEachIndexed { i, r ->
                                append("\n")
                                append("${i+1}) ")
                                append("${(r.distanceMeters/1000).toInt()}км ")
                                append("${(r.durationSeconds/60).toInt()}мин")
                            }
                        }
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                                                NavBus.publishRoutePreview(instantRoutes, lat, lon, name)
                        lifecycleScope.launch {
                            val _enr = try { org.example.navigator.data.OverpassEnricher.enrichAll(results) } catch (_: Throwable) { results }
                            if (_enr !== results) try { NavBus.publishRoutePreview(_enr, lat, lon, name) } catch (_: Throwable) {}
                        }
                    } else {
                        Toast.makeText(this@MainActivity, "Маршрут не найден", Toast.LENGTH_LONG).show()
                        NavBus.clearRoutePreview()
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "preview failed", e)
                    NavBus.clearRoutePreview()
                } finally {
                    navState.isRouting = false
                    NavBus.setRoutePreviewProgress(0, 0)
                    publishSnapshot()
                }
            }
        }.launchIn(lifecycleScope)

        // ─── Пользователь выбрал вариант — стартуем ───
        NavBus.confirmRoute.onEach { idx ->
            val routes = NavBus.routePreview.value
            val dest = NavBus.routePreviewDest.value
            if (routes != null && dest != null && idx in routes.indices) {
                val chosen = routes[idx]
                val loc = locationEngine.location.value
                if (loc != null) {
                    navState.alternatives = routes.map { org.example.navigator.data.LanesOverride.applyTo(it) }
                    navState.selectedIndex = idx
                    navState.route = org.example.navigator.data.LanesOverride.applyTo(chosen)
                    fetchPoiForRoute()
                    navState.destination = LatLon(dest.first, dest.second)
                    navState.currentStepIndex = 0
                    navState.remainingDistance = chosen.distanceMeters
                    navState.remainingTime = chosen.durationSeconds
                    navState.isNavigating = true
                    tripTrack.clear(); lastTrackPointMs = 0L; currentTripStartMs = System.currentTimeMillis()
                    currentTripFromLat = loc.latitude
                    currentTripFromLon = loc.longitude
                    currentTripRouteDist = chosen.distanceMeters
                    currentTripRouteSec = chosen.durationSeconds
                    navController.update(navState, loc.latitude, loc.longitude, 0f)
                    velocityFilter.reset()
                    startNavService()
                    publishSnapshot()
                    
                    // ═══ ФОНОВЫЙ ENRICH ═══
                    val routesForEnrich = routes.toList()
                    lifecycleScope.launch {
                        try {
                            routing.enrichAsync(routesForEnrich) { i, enriched ->
                                if (i < navState.alternatives.size) {
                                    val nl = navState.alternatives.toMutableList()
                                    nl[i] = enriched
                                    navState.alternatives = nl
                                }
                                if (i == navState.selectedIndex) {
                                    navState.route = enriched
                                    publishSnapshot()
                                }
                            }
                        } catch (_: Throwable) {}
                    }


                    // Сохраняем реальное расстояние в кэш
                    try {
                        val home = quickPlaces.getHome()
                        val work = quickPlaces.getWork()
                        val kH = home != null &&
                            kotlin.math.abs(home.lat - dest.first) < 0.0005 &&
                            kotlin.math.abs(home.lon - dest.second) < 0.0005
                        val kW = work != null &&
                            kotlin.math.abs(work.lat - dest.first) < 0.0005 &&
                            kotlin.math.abs(work.lon - dest.second) < 0.0005
                        when {
                            kH -> quickPlaces.setRouteCache("home", chosen.distanceMeters, chosen.durationSeconds)
                            kW -> quickPlaces.setRouteCache("work", chosen.distanceMeters, chosen.durationSeconds)
                        }
                        if (dest.third.isNotBlank()) {
                            quickPlaces.setRouteCache("name_${dest.third.take(60)}", chosen.distanceMeters, chosen.durationSeconds)
                        }
                    } catch (_: Throwable) {}
                }
            }
            NavBus.clearRoutePreview()
        }.launchIn(lifecycleScope)
NavBus.startRouteRequest.onEach { (lat, lon, name) ->
            Log.d("MainActivity", "AA route request: $lat,$lon $name")
            startRoute(lat, lon, name)
        }.launchIn(lifecycleScope)

        // Маршрут, запрошенный из Android Auto
    }

    private fun isValidFix(loc: Location): Boolean {
        if (loc.latitude == 0.0 && loc.longitude == 0.0) return false
        if (kotlin.math.abs(loc.latitude) < 0.1) return false
        if (kotlin.math.abs(loc.longitude) < 0.1) return false
        if (loc.hasAccuracy() && loc.accuracy > 5000f) return false
        if (System.currentTimeMillis() - loc.time > 120_000L) return false
        return true
    }

    private fun startRoute(lat: Double, lon: Double, name: String) {
        Log.d("NavDebug", "startRoute ENTER: $lat,$lon → $name")
        val loc = locationEngine.location.value
        if (loc == null || !isValidFix(loc)) {
            Log.w("NavDebug", "GPS плохой: $loc")
            Toast.makeText(this, "Ждём GPS-сигнал", Toast.LENGTH_LONG).show()
            return
        }
        if (navState.isRouting) {
            Log.w("NavDebug", "Уже строится, пропускаю")
            return
        }
        navState.isRouting = true
        Log.d("NavDebug", "isRouting=true, запускаю корутину")

        // Watchdog — ГАРАНТИРОВАННЫЙ сброс через 10 сек независимо ни от чего
        lifecycleScope.launch {
            delay(10_000L)
            if (navState.isRouting) {
                Log.e("NavDebug", "WATCHDOG: принудительный сброс isRouting")
                navState.isRouting = false
                publishSnapshot()
                try {
                    Toast.makeText(this@MainActivity, "Таймаут маршрута", Toast.LENGTH_LONG).show()
                } catch (_: Throwable) {}
            }
        }

        lifecycleScope.launch {
            Log.d("NavDebug", "coroutine запущена")
            try {
                Log.d("NavDebug", ">>> вызываю routing.route()")
                val results = routing.route(loc.latitude, loc.longitude, lat, lon)
                Log.d("NavDebug", "<<< routing.route вернул: ${results.size} маршрутов")

                if (results.isEmpty() || results[0].points.size < 2 || results[0].steps.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Не удалось построить маршрут", Toast.LENGTH_LONG).show()
                } else {
                    val real = try { withTimeoutOrNull(300L) { org.example.navigator.data.OverpassEnricher.enrichFromCacheOnly(results[0]) } } catch (_: Throwable) { null } ?: results[0]
                    navState.alternatives = results.map { org.example.navigator.data.LanesOverride.applyTo(it) }
                    navState.selectedIndex = 0
                    Log.d("NavDebug", "Применяю маршрут")
                    navState.route = org.example.navigator.data.LanesOverride.applyTo(real)
                    fetchPoiForRoute()
                    velocityFilter.setRoute(real.points)

                    navState.destination = LatLon(lat, lon)
                    navState.currentStepIndex = 0
                    navState.remainingDistance = real.distanceMeters
                    navState.remainingTime = real.durationSeconds
                    navState.isNavigating = true
                    tripTrack.clear(); lastTrackPointMs = 0L; currentTripStartMs = System.currentTimeMillis()
                    currentTripFromLat = loc.latitude
                    currentTripFromLon = loc.longitude
                    currentTripRouteDist = real.distanceMeters
                    currentTripRouteSec = real.durationSeconds
                    navController.update(navState, loc.latitude, loc.longitude, 0f)
                    velocityFilter.reset()
                    startNavService()
                    publishSnapshot()
                    Toast.makeText(this@MainActivity, "Маршрут готов", Toast.LENGTH_SHORT).show()
                    
                    // ═══ ФОНОВЫЙ ENRICH: полосы подтягиваются асинхронно ═══
                    lifecycleScope.launch {
                        try {
                            val updated = routing.enrichAsync(results) { idx, enriched ->
                                // Обновляем список альтернатив
                                if (idx < navState.alternatives.size) {
                                    val newList = navState.alternatives.toMutableList()
                                    newList[idx] = enriched
                                    navState.alternatives = newList
                                }
                                // Если это текущий маршрут — обновляем и его
                                if (idx == navState.selectedIndex) {
                                    navState.route = enriched
                                    publishSnapshot()
                                    Log.d("NavDebug", "enrich[$idx] applied, lanes=${enriched.steps.count { it.lanes.isNotEmpty() }}")
                                }
                            }
                        } catch (e: Throwable) {
                            Log.e("NavDebug", "enrichAsync failed", e)
                        }
                    }
                    Log.d("NavDebug", "route applied OK")
                }
            } catch (e: Throwable) {
                Log.e("NavDebug", "startRoute exception: ${e::class.simpleName}: ${e.message}", e)
                Toast.makeText(this@MainActivity, "Ошибка: ${e.message?.take(50)}", Toast.LENGTH_LONG).show()
            } finally {
                Log.d("NavDebug", "FINALLY: isRouting=false")
                navState.isRouting = false
                publishSnapshot()
            }
        }
    }
    // ─── Реактивный рерутинг ───
    @Volatile private var lastRerouteMs: Long = 0L
    @Volatile private var rerouteInProgress: Boolean = false

    /**
     * Проверяет, нужно ли перестроить маршрут.
     * Условия:
     *  - мы на навигации
     *  - расстояние до маршрута > 45 м
     *  - прошло > 8 сек с последнего перестроения
     *  - не идёт другое перестроение
     */
    private fun checkAndReroute(userLat: Double, userLon: Double) {
        if (!navState.isNavigating) return
        if (rerouteInProgress) return
        val now = System.currentTimeMillis()
        if (now - lastRerouteMs < 8_000L) return

        val route = navState.route ?: return
        val dest = navState.destination ?: return

        // Расстояние до ближайшей точки маршрута
        val minDist = route.points.minOfOrNull { p ->
            haversine(userLat, userLon, p.lat, p.lon)
        } ?: return

        // Если ушли с маршрута больше чем на 45 метров — перестроить
        if (minDist > 45.0) {
            Log.d("MainActivity", "REROUTE: dist to route = ${minDist.toInt()}m")
            lastRerouteMs = now
            rerouteInProgress = true

            lifecycleScope.launch {
                try {
                    val results = routing.route(userLat, userLon, dest.lat, dest.lon)
                    if (results.isNotEmpty()) {
                        val real = results[0]
                        navState.route = org.example.navigator.data.LanesOverride.applyTo(real)
                    fetchPoiForRoute()
                    velocityFilter.setRoute(real.points)

                        navState.alternatives = results.map { org.example.navigator.data.LanesOverride.applyTo(it) }
                        navState.selectedIndex = 0
                        navState.currentStepIndex = 0
                        navState.remainingDistance = real.distanceMeters
                        navState.remainingTime = real.durationSeconds
                        navState.isRouting = false
                        // Переустанавливаем маршрут в фильтр для snap-to-route
                        navController.update(navState, userLat, userLon, 0f)
                        publishSnapshot()
                        Toast.makeText(this@MainActivity, "Маршрут перестроен", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "reroute failed", e)
                } finally {
                    rerouteInProgress = false
                }
            }
        }
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2).let { it * it } +
                kotlin.math.cos(Math.toRadians(lat1)) *
                kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon / 2).let { it * it }
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
    }
    
    // ─── Тест полос: mock snapshot ───
    private fun publishTestLanes() {
        try {
            val lanes = listOf(
                org.example.navigator.data.LaneInfo(true, listOf("left")),
                org.example.navigator.data.LaneInfo(true, listOf("straight")),
                org.example.navigator.data.LaneInfo(false, listOf("right"))
            )
            val step = org.example.navigator.data.RouteStep(
                instruction = "Поверните направо",
                streetName = "улица Ленина · М-5",
                distance = 250.0,
                point = org.example.navigator.data.LatLon(55.75, 37.62),
                lanes = lanes
            )
            val steps = listOf(step, step, step, step)
            val route = org.example.navigator.data.RouteResult(
                steps = steps,
                distanceMeters = 5000.0,
                durationSeconds = 600.0,
                points = listOf(
                    org.example.navigator.data.LatLon(55.75, 37.62),
                    org.example.navigator.data.LatLon(55.76, 37.64)
                )
            )
            navState.route = route
            navState.isNavigating = true
            navState.currentStepIndex = 0
            navState.distanceToNextManeuver = 250.0
            navState.remainingDistance = 5000.0
            navState.remainingTime = 600.0
            navState.arrivalEpochMs = System.currentTimeMillis() + 600_000L

            publishSnapshot()
            Toast.makeText(this@MainActivity, "Тест полос включён", Toast.LENGTH_SHORT).show()
            Log.d("NavDebug", "TEST_LANES activated")
        } catch (e: Exception) {
            Log.e("NavDebug", "test lanes failed", e)
        }
    }

    private fun stopNavigation() {
        saveCurrentTripIfAny()
        velocityFilter.clearRoute()
        navState.clear()
        NavBus.publish(null)
        try { stopService(Intent(this, NavService::class.java)) } catch (_: Exception) {}
        try { NavIslandBridge.stop(applicationContext) } catch (_: Exception) {}
    }

    private fun saveCurrentTripIfAny() {
        val startMs = currentTripStartMs
        if (startMs <= 0L) return
        val dur = (System.currentTimeMillis() - startMs) / 1000.0
        if (dur < 60.0) { currentTripStartMs = 0L; tripTrack.clear(); return }
        val dest = navState.destination ?: run { currentTripStartMs = 0L; tripTrack.clear(); return }
        val toName = try {
            navState.route?.steps?.lastOrNull()?.streetName?.takeIf { it.isNotBlank() }
                ?: "Точка назначения"
        } catch (_: Exception) { "Точка назначения" }
        val snapped = org.example.navigator.data.TrackMath.simplify(tripTrack.toList())
        val exactDist = if (snapped.size >= 2)
            org.example.navigator.data.TrackMath.distanceOf(snapped) else currentTripRouteDist
        val realDur = if (snapped.size >= 2)
            (snapped.last().tMs - snapped.first().tMs) / 1000.0 else dur
        try {
            tripHistory.add(Trip(
                fromName = "Моё местоположение",
                fromLat = currentTripFromLat, fromLon = currentTripFromLon,
                toName = toName.take(80),
                toLat = dest.lat, toLon = dest.lon,
                startMs = startMs, endMs = System.currentTimeMillis(),
                distanceMeters = if (exactDist > 100) exactDist else currentTripRouteDist,
                durationSeconds = if (realDur > 30) realDur else currentTripRouteSec,
                track = snapped
            ))
        } catch (_: Exception) {}
        currentTripStartMs = 0L
        tripTrack.clear()
    }

    private fun startNavService() {
        val i = Intent(this, NavService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i)
            else startService(i)
        } catch (_: Exception) {}
    }

    private fun fetchPoiForRoute() {
    try {
        val rr = navState.route ?: return
        if (rr.points.size < 2) return
        val k = rr.points.first().lat.toString() + "_" + rr.points.last().lon.toString()
        android.util.Log.d("PoiFetch", "called, key=" + k)
        if (k == lastPoiFetchKey) { android.util.Log.d("PoiFetch", "skip same key"); return }
        android.util.Log.d("PoiFetch", "new key, launching")
        lastPoiFetchKey = k
        lifecycleScope.launch {
            try {
                android.util.Log.d("PoiFetch", "in coroutine, calling PoiProvider")
                val ps = PoiProvider.fetchAlongRoute(applicationContext, rr.points)
                android.util.Log.d("PoiFetch", "result count=" + ps.size)
                NavBus.setPoi(ps)
            } catch (e: Throwable) { android.util.Log.e("PoiFetch", "crash", e) }
        }
    } catch (_: Throwable) {}
}

    private fun publishSnapshot() {
        val r = navState.route
        if (r == null || !navState.isNavigating) {
            NavBus.publish(null)
            try { NavIslandBridge.stop(applicationContext) } catch (_: Exception) {}
            return
        }
        val step = navState.currentStep
        val next = r.steps.getOrNull(navState.currentStepIndex + 1)
        val loc = locationEngine.location.value
        try {
            val snap = NavSnapshot(
                instruction = step?.instruction ?: "",
                distanceToManeuver = navState.distanceToNextManeuver,
                street = navState.currentStreet,
                speedKmh = navState.currentSpeedKmh,
                remainingMeters = navState.remainingDistance,
                remainingSeconds = navState.remainingTime,
                arrivalEpochMs = navState.arrivalEpochMs,
                totalMeters = r.distanceMeters,
                lanes = step?.lanes ?: emptyList(),
                routePoints = r.points,
                userLat = filteredLat,
                userLon = filteredLon,
                destName = r.steps.lastOrNull()?.streetName?.takeIf { it.isNotBlank() } ?: "Назначение",
                nextInstruction = next?.instruction.orEmpty(),
                nextDistanceMeters = next?.distance ?: 0.0
            )
            NavBus.publish(snap)

            // NavIsland sync
            try { NavIslandBridge.update(applicationContext, snap) } catch (_: Exception) {}
        } catch (e: Exception) {
            Log.e("MainActivity", "publishSnapshot failed", e)
        try {
            val rr = navState.route
            if (rr != null && rr.points.size >= 2) {
                val k = rr.points.first().lat.toString() + "_" + rr.points.last().lon.toString()
        android.util.Log.d("PoiFetch", "called, key=" + k)
                if (k != lastPoiFetchKey) {
                    lastPoiFetchKey = k
                    lifecycleScope.launch {
                        try {
                            val ps = PoiProvider.fetchAlongRoute(applicationContext, rr.points)
                            NavBus.setPoi(ps)
                        } catch (_: Throwable) {}
                    }
                }
            }
        } catch (_: Throwable) {}

        }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent) {
        val action = intent.action
        val data = intent.data

        when (action) {
            "org.example.navigator.ROUTE_HOME" -> {
                val h = quickPlaces.getHome()
                if (h != null) startRoute(h.lat, h.lon, h.name)
                else Toast.makeText(this, "Дом не задан", Toast.LENGTH_SHORT).show()
                return
            }
            "org.example.navigator.ROUTE_WORK" -> {
                val w = quickPlaces.getWork()
                if (w != null) startRoute(w.lat, w.lon, w.name)
                else Toast.makeText(this, "Работа не задана", Toast.LENGTH_SHORT).show()
                return
            }
            "org.example.navigator.ROUTE_TO" -> {
                val lat = intent.getDoubleExtra("lat", Double.NaN)
                val lon = intent.getDoubleExtra("lon", Double.NaN)
                val name = intent.getStringExtra("name") ?: "Точка"
                if (!lat.isNaN() && !lon.isNaN()) startRoute(lat, lon, name)
                return
            }
            "org.example.navigator.STOP_NAV" -> { stopNavigation(); return }
            "org.example.navigator.SEARCH" -> {
                val q = intent.getStringExtra("query")
                if (!q.isNullOrBlank()) { NavBus.setPhoneTab("search"); NavBus.requestVoiceQuery(q) }
                return
            }
        }

        if (data?.scheme == "nav") {
            if (data.host == "route" && data.lastPathSegment == "home") {
                val h = quickPlaces.getHome()
                if (h != null) startRoute(h.lat, h.lon, h.name)
                else Toast.makeText(this, "Дом не задан. Открой Настройки.", Toast.LENGTH_LONG).show()
                return
            }
            if (data.host == "route" && data.lastPathSegment == "work") {
                val w = quickPlaces.getWork()
                if (w != null) startRoute(w.lat, w.lon, w.name)
                else Toast.makeText(this, "Работа не задана. Открой Настройки.", Toast.LENGTH_LONG).show()
                return
            }
            if (data.host == "route") {
                val lat = data.getQueryParameter("lat")?.toDoubleOrNull()
                val lon = data.getQueryParameter("lon")?.toDoubleOrNull()
                val name = data.getQueryParameter("name") ?: "Точка"
                if (lat != null && lon != null) { startRoute(lat, lon, name); return }
            }
            if (data.host == "search") {
                val q = data.getQueryParameter("q")
                if (!q.isNullOrBlank()) { NavBus.setPhoneTab("search"); NavBus.requestVoiceQuery(q) }
                return
            }
        }

        if (action == Intent.ACTION_VIEW && data?.scheme == "geo") {
            val q = data.getQueryParameter("q")?.lowercase()?.trim() ?: return
            when {
                q.contains("дом") || q.contains("home") -> {
                    val h = quickPlaces.getHome()
                    if (h != null) startRoute(h.lat, h.lon, h.name)
                }
                q.contains("работ") || q.contains("work") -> {
                    val w = quickPlaces.getWork()
                    if (w != null) startRoute(w.lat, w.lon, w.name)
                }
            }
        }
    }

    override fun onDestroy() {
        locationEngine.stop()
        voice.shutdown()
        try { NavIslandBridge.stop(applicationContext) } catch (_: Exception) {}
        super.onDestroy()
    }
}

























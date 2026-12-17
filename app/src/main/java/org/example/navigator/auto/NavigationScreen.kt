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
package org.example.navigator.auto

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.Lane
import androidx.car.app.navigation.model.LaneDirection
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.model.Trip
import androidx.core.graphics.drawable.IconCompat
import org.example.navigator.R
import org.example.navigator.data.CameraState
import org.example.navigator.data.LaneInfo
import org.example.navigator.data.LatLon
import org.example.navigator.data.ManeuverKind
import org.example.navigator.data.NavBus
import org.example.navigator.data.NavManeuver
import org.example.navigator.data.NavSnapshot
import org.example.navigator.data.Place
import org.example.navigator.data.QuickPlaces
import org.example.navigator.data.TileProvider
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

class NavigationScreen(carContext: CarContext) : Screen(carContext) {
    private var carMapRenderer: CarMapRenderer? = null

    @Volatile private var snap: NavSnapshot? = null
    @Volatile private var mapOnPhone: Boolean = true
    @Volatile private var phoneTab: String = "map"
    @Volatile private var navigating: Boolean = false

    private var surface: android.view.Surface? = null
    private var sw = 0; private var sh = 0
    @Volatile private var running = false
    private var thread: Thread? = null
    @Volatile private var surfaceAttached = false

    // ─── Камера ───
    @Volatile private var camLat: Double = 0.0
    @Volatile private var camLon: Double = 0.0
    @Volatile private var camZoom: Double = 16.0
    @Volatile private var targetLat: Double = 0.0
    @Volatile private var targetLon: Double = 0.0
    @Volatile private var targetZoom: Double = 16.0
    @Volatile private var firstFix: Boolean = false
    private val lerpSpeed = 0.11f

    // ─── Bearing ───
    @Volatile private var prevLat: Double = 0.0
    @Volatile private var prevLon: Double = 0.0
    @Volatile private var userBearing: Float = 0f

    // ─── Dirty flag ───
    @Volatile private var dirty = true
    @Volatile private var currentProgress: Double = 0.0
    @Volatile private var targetProgress: Double = 0.0
    @Volatile private var maneuverProgress: Double = 0.0
    @Volatile private var routePts: List<LatLon> = emptyList()
    @Volatile private var routeCumDist: DoubleArray = DoubleArray(0)
    @Volatile private var routeTotal: Double = 0.0
    @Volatile private var lastProgressMs: Long = 0L
    @Volatile private var lastFrameMs: Long = 0L
    @Volatile private var camPitch: Float = 0f
    @Volatile private var targetPitch: Float = 0f
    @Volatile private var followUser: Boolean = true
    @Volatile private var smoothedDistance: Double = 0.0
    @Volatile private var lastInstruction: String = ""
    @Volatile private var lastDistTickMs: Long = 0L
    private var lastDrawMs = 0L
    private val minFrameIntervalMs = 33L

    private val tiles = TileProvider(carContext)
    private val navManager = carContext.getCarService(NavigationManager::class.java)
    init {
        try {
            navManager.setNavigationManagerCallback(object : androidx.car.app.navigation.NavigationManagerCallback {
                override fun onStopNavigation() {
                    NavBus.requestStop()
                }
                override fun onAutoDriveEnabled() {
                    NavBus.setMapOnPhone(false)
                }
            })
        } catch (_: Throwable) {}
    }
    private val main = Handler(Looper.getMainLooper())

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val routePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val userPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val BG = Color.parseColor("#F5EFF7")
    private val ROUTE = Color.parseColor("#1268CC")
    private val USER_BLUE = Color.parseColor("#0061FF")
    private val WHITE = Color.WHITE
    private val GREEN = Color.parseColor("#2E7D32")

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(c: SurfaceContainer) {
                carMapRenderer?.onSurfaceAvailable(c)
            try {
                surface = c.surface
                sw = c.width; sh = c.height
                dirty = true
                startLoop()
                Log.e(TAG, "Surface: ${c.width}x${c.height}")
            } catch (e: Throwable) { Log.e(TAG, "surfaceAvailable", e) }
        }
        override fun onSurfaceDestroyed(c: SurfaceContainer) { stopLoop(); surface = null }
        override fun onVisibleAreaChanged(a: Rect) {}
        override fun onStableAreaChanged(a: Rect) {}
        override fun onScroll(dx: Float, dy: Float) { if (!firstFix) return; val ts = 256.0; val scale = Math.pow(2.0, camZoom); val dLon = -dx / ts / scale * 360.0; val dLat = dy / ts / scale * 360.0; targetLon += dLon; targetLat += dLat; camLat = targetLat; camLon = targetLon; dirty = true; invalidateOnMain() }
        override fun onScale(fx: Float, fy: Float, sf: Float) {
            if (sf == 1f) return
            followUser = false
            camZoom = (camZoom + ln(sf.toDouble()) / ln(2.0)).coerceIn(8.0, 19.0)
            targetZoom = camZoom
            try { NavBus.setCamera(org.example.navigator.data.CameraState(camLat, camLon, camZoom, 0.0, camPitch.toDouble())) } catch (_: Throwable) {}
            dirty = true
        }
        override fun onFling(vx: Float, vy: Float) {}
    }

    init {
        try {
            snap = NavBus.snapshot.value
            mapOnPhone = NavBus.mapOnPhone.value
            phoneTab = NavBus.phoneTab.value
            navigating = (snap?.routePoints?.size ?: 0) > 0

            NavBus.observer = { s ->
                snap = s
        carMapRenderer?.updateMapLayers(s)
                val wasNav = navigating
                    navigating = (s?.routePoints?.size ?: 0) > 0
                    if (wasNav != navigating) { try { if (navigating) navManager.navigationStarted() else navManager.navigationEnded() } catch (_: Throwable) {}; updateSurface() }
                if (s != null && s.userLat != 0.0 && s.userLon != 0.0) {
                    if (followUser) {
                        targetLat = s.userLat
                        targetLon = s.userLon
                        targetZoom = zoomForSpeed(s.speedKmh)
                    }
                    // Обновляем bearing
                    if (prevLat != 0.0 && prevLon != 0.0) {
                        val dist = haversine(prevLat, prevLon, s.userLat, s.userLon)
                        if (dist > 3.0) {
                            val newBearing = bearingBetween(prevLat, prevLon, s.userLat, s.userLon)
                            userBearing = smoothBearing(userBearing, newBearing)
                        }
                    }
                    prevLat = s.userLat
                    prevLon = s.userLon
                    val targetDist = s.distanceToManeuver
                    if (lastInstruction != s.instruction) {
                        smoothedDistance = targetDist
                        lastInstruction = s.instruction
                    } else if (smoothedDistance <= 0.0) {
                        smoothedDistance = targetDist
                    } else {
                        smoothedDistance = smoothedDistance * 0.7 + targetDist * 0.3
                    }
                }
                dirty = true
                invalidateOnMain()
            }

            NavBus.mapOnPhoneObserver = { p ->
                mapOnPhone = p
                updateSurface()
                invalidateOnMain()
            }

            NavBus.phoneTabObserver = { t ->
                phoneTab = t
                dirty = true
                updateSurface()
                invalidateOnMain()
            }

            NavBus.cameraObserver = { cam ->
                if (followUser) {
                    targetLat = cam.lat; targetLon = cam.lon; targetZoom = cam.zoom
                    firstFix = true
                    dirty = true
                    invalidateOnMain()
                }
            }

            NavBus.setCarConnected(true)
            NavBus.heartbeatFromCar()
            updateSurface()

        try {
            val styleUrl = "https://demotiles.maplibre.org/style.json" // TODO: заменить на ваш стиль телефона
            carMapRenderer = CarMapRenderer(carContext).also { it.onCreate() }
        } catch (e: Throwable) { Log.e(TAG, "CarMapRenderer init failed", e) }

        lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                try { NavBus.observer = null; NavBus.mapOnPhoneObserver = null; NavBus.phoneTabObserver = null; NavBus.cameraObserver = null; stopLoop(); surface = null } catch (_: Throwable) {}
            }
        })
        } catch (e: Throwable) { Log.e(TAG, "init", e) }
    }

    private fun invalidateOnMain() { main.post { try { invalidate() } catch (_: Throwable) {} } }

    private fun updateSurface() {
        val want = navigating
        if (!surfaceAttached) {
            try {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
                surfaceAttached = true
            } catch (e: Throwable) { Log.e(TAG, "attach", e) }
        } else if (false) {
            try {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
                surfaceAttached = false
                stopLoop()
            } catch (e: Throwable) { Log.e(TAG, "detach", e) }
        }
        if (want) {
            dirty = true
            if (surface != null && !running) startLoop()
            invalidateOnMain()
        }
    }

    private fun startLoop() {
        if (running && thread?.isAlive == true) return
        running = true
        thread = Thread {
            while (running) {
                val now = System.currentTimeMillis()
                if (carMapRenderer != null || (dirty && (now - lastDrawMs) >= minFrameIntervalMs)) {
                    try { renderFrame() } catch (e: Throwable) { Log.e(TAG, "frame", e) }
                    lastDrawMs = System.currentTimeMillis()
                }
                if ((now - lastDrawMs) > 2000 && !mapOnPhone && phoneTab == "map" && surface != null) {
                    dirty = true
                }
                try { Thread.sleep(if (dirty) 16L else 33L) } catch (_: Throwable) {}
            }
        }.also { it.isDaemon = true; it.start() }
    }

    private fun stopLoop() {
        running = false
        try { thread?.join(500) } catch (_: Throwable) {}
        thread = null
    }

    private fun renderFrame() {
        carMapRenderer?.drawOnSurface()
        if (carMapRenderer != null) return
        if (!navigating) return
        val s = surface ?: return
        if (sw <= 0 || sh <= 0) return
        val c = try { s.lockCanvas(null) } catch (_: Throwable) { return } ?: return
        try {
            drawEverything(c, sw.toFloat(), sh.toFloat())
            dirty = false
        } finally { try { s.unlockCanvasAndPost(c) } catch (_: Throwable) {} }
    }

    private fun drawEverything(c: Canvas, w: Float, h: Float) {
        val nowFrame = System.currentTimeMillis()
        val dtF = if (lastFrameMs == 0L) 0f else ((nowFrame - lastFrameMs) / 1000.0).toFloat().coerceIn(0f, 0.5f)
        lastFrameMs = nowFrame
        tickProgress()
        if (navigating && smoothedDistance > 0.5) {
            val spdMs = (snap?.speedKmh ?: 0f) / 3.6f
            if (spdMs > 0.5f) smoothedDistance = (smoothedDistance - spdMs * dtF).coerceAtLeast(0.0)
        }
        val s = snap
        if (!firstFix && s != null && s.userLat != 0.0 && s.userLon != 0.0) {
            camLat = s.userLat; camLon = s.userLon
            targetLat = s.userLat; targetLon = s.userLon
            camZoom = 16.0; targetZoom = 16.0
            firstFix = true
        }
        if (firstFix) {
            val dLat = targetLat - camLat
            val dLon = targetLon - camLon
            val dZoom = targetZoom - camZoom
            if (abs(dLat) > 1e-7 || abs(dLon) > 1e-7 || abs(dZoom) > 0.005) {
                camLat += dLat * lerpSpeed
                camLon += dLon * lerpSpeed
                camZoom += dZoom * lerpSpeed
                dirty = true
            } else {
                camLat = targetLat; camLon = targetLon; camZoom = targetZoom
            }
        }
        if (kotlin.math.abs(targetPitch - camPitch) > 0.01f) {
            camPitch += (targetPitch - camPitch) * 0.15f
            dirty = true
        }
        var mat: android.graphics.Matrix? = null
        if (camPitch > 0.5f) {
            val k = (camPitch / 60f).coerceIn(0f, 1f)
            val cx = w / 2f
            val horizonY = h * 0.22f
            val squeeze = 1f - 0.8f * k
            val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dst = floatArrayOf(cx - cx * squeeze, horizonY, cx + cx * squeeze, horizonY, w, h, 0f, h)
            val m = android.graphics.Matrix()
            if (m.setPolyToPoly(src, 0, dst, 0, 4)) {
                c.save()
                c.concat(m)
                mat = m
            }
        }
        c.drawColor(BG)
        if (camLat == 0.0 && camLon == 0.0) {
            if (mat != null) { try { c.restore() } catch (_: Throwable) {} }
            drawUserCursor(c, w, h, userBearing, mat)
            return
        }
        val z = camZoom.toInt().coerceIn(8, 19)
        val ctr = latLonToTile(camLat, camLon, z)
        val tilesMissing = drawTiles(c, w, h, z, ctr.first, ctr.second)
        if (tilesMissing) dirty = true
        if (s != null && s.routePoints.size >= 2)
            drawRoute(c, w, h, s.routePoints, z, ctr.first, ctr.second)
        if (mat != null) { try { c.restore() } catch (_: Throwable) {} }
        drawUserCursor(c, w, h, userBearing, mat)
        // maneuver is rendered natively by NavigationTemplate banner
    }

    private fun drawTiles(c: Canvas, w: Float, h: Float, z: Int, cfx: Double, cfy: Double): Boolean {
        val ts = 256
        val worldTiles = 1 shl z
        val leftT = floor(cfx - (w / 2f / ts) - 1).toInt()
        val rightT = floor(cfx + (w / 2f / ts) + 1).toInt()
        val topT = floor(cfy - (h / 2f / ts) - 1).toInt()
        val botT = floor(cfy + (h / 2f / ts) + 1).toInt()
        var missing = false
        for (tx in leftT..rightT) for (ty in topT..botT) {
            if (ty < 0 || ty >= worldTiles) continue
            val wx = ((tx % worldTiles) + worldTiles) % worldTiles
            val dx = (w / 2f + (tx - cfx).toFloat() * ts)
            val dy = (h / 2f + (ty - cfy).toFloat() * ts)
            val dst = RectF(dx, dy, dx + ts, dy + ts)
            val bmp = tiles.getCached(z, wx, ty)
            if (bmp != null) c.drawBitmap(bmp, null, dst, paint)
            else if (!tiles.isFailed(z, wx, ty)) {
                tiles.request(z, wx, ty) { dirty = true; invalidateOnMain() }
                missing = true
            }
        }
        return missing
    }

    private fun drawRoute(c: Canvas, w: Float, h: Float, pts: List<LatLon>, z: Int, cfx: Double, cfy: Double) {
        val path = Path(); var started = false; val ts = 256
        for (p in pts) {
            val tp = latLonToTile(p.lat, p.lon, z)
            val x = (w / 2f + (tp.first - cfx).toFloat() * ts)
            val y = (h / 2f + (tp.second - cfy).toFloat() * ts)
            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
        }
        routePaint.style = Paint.Style.STROKE
        routePaint.strokeCap = Paint.Cap.ROUND
        routePaint.strokeJoin = Paint.Join.ROUND
        routePaint.strokeWidth = 12f
        routePaint.color = 0x33000000
        c.drawPath(path, routePaint)
        routePaint.strokeWidth = 6f
        routePaint.color = ROUTE
        c.drawPath(path, routePaint)
    }

    /** Курсор навигации — треугольник как у Яндекса. */
    private fun drawUserCursor(c: Canvas, w: Float, h: Float, bearing: Float, mat: android.graphics.Matrix? = null) {
        val ss = snap
        var cx = w / 2f
        var cy = h / 2f
        if (ss != null && ss.userLat != 0.0 && ss.userLon != 0.0 && camLat != 0.0 && camLon != 0.0) {
            val z = camZoom.toInt().coerceIn(8, 19)
            val ut = latLonToTile(ss.userLat, ss.userLon, z)
            val ct = latLonToTile(camLat, camLon, z)
            cx = w / 2f + (ut.first - ct.first).toFloat() * 256f
            cy = h / 2f + (ut.second - ct.second).toFloat() * 256f
        }
        if (mat != null) {
            val pt = floatArrayOf(cx, cy)
            mat.mapPoints(pt)
            cx = pt[0]
            cy = pt[1]
        }
        val sz = 56f

        c.save()
        c.translate(cx, cy)
        c.rotate(bearing)

        val noseY = -sz
        val baseY = sz * 0.7f
        val halfWidth = sz * 0.65f

        val triPath = Path().apply {
            moveTo(0f, noseY)
            lineTo(halfWidth, baseY)
            lineTo(-halfWidth, baseY)
            close()
        }

        // Тень
        arrowPaint.style = Paint.Style.FILL
        arrowPaint.color = 0x99000000.toInt()
        c.save()
        c.translate(3f, 5f)
        c.drawPath(triPath, arrowPaint)
        c.restore()

        // Белая обводка
        arrowPaint.style = Paint.Style.FILL
        arrowPaint.color = WHITE
        c.drawPath(triPath, arrowPaint)

        // Синяя заливка
        val innerPath = Path().apply {
            moveTo(0f, noseY + 6f)
            lineTo(halfWidth - 5f, baseY - 5f)
            lineTo(-halfWidth + 5f, baseY - 5f)
            close()
        }
        arrowPaint.color = USER_BLUE
        c.drawPath(innerPath, arrowPaint)

        // Чёрная тонкая обводка
        arrowPaint.style = Paint.Style.STROKE
        arrowPaint.strokeWidth = 2f
        arrowPaint.strokeJoin = Paint.Join.ROUND
        arrowPaint.color = 0x99000000.toInt()
        c.drawPath(triPath, arrowPaint)

        c.restore()
    }

    /** Стрелка манёвра в углу + луч направления. */
    private fun drawManeuverCorner(c: Canvas, w: Float, h: Float, instr: String) {
        val kind = NavManeuver.kindOf(instr)
        val angle = when (kind) {
            ManeuverKind.LEFT, ManeuverKind.SHARP_LEFT, ManeuverKind.SLIGHT_LEFT,
            ManeuverKind.FORK_LEFT, ManeuverKind.MERGE_LEFT, ManeuverKind.EXIT_LEFT -> -35f
            ManeuverKind.RIGHT, ManeuverKind.SHARP_RIGHT, ManeuverKind.SLIGHT_RIGHT,
            ManeuverKind.FORK_RIGHT, ManeuverKind.MERGE_RIGHT, ManeuverKind.EXIT_RIGHT -> 35f
            ManeuverKind.UTURN -> 180f
            else -> 0f
        }
        val cx = w - 90f
        val cy = 90f
        val radius = 52f

        arrowPaint.style = Paint.Style.FILL
        arrowPaint.color = 0xE61B1C1F.toInt()
        c.drawCircle(cx, cy, radius, arrowPaint)

        arrowPaint.style = Paint.Style.STROKE
        arrowPaint.strokeWidth = 4f
        arrowPaint.color = GREEN
        c.drawCircle(cx, cy, radius - 1f, arrowPaint)

        arrowPaint.style = Paint.Style.STROKE
        arrowPaint.strokeWidth = 5f
        arrowPaint.color = 0x66FFD400.toInt()
        c.save()
        c.rotate(angle, cx, cy)
        c.drawLine(cx, cy, cx, cy - radius * 2.4f, arrowPaint)
        c.restore()

        arrowPaint.style = Paint.Style.FILL
        arrowPaint.color = WHITE
        val arrowSize = 30f
        val path = Path().apply {
            moveTo(cx, cy - arrowSize)
            lineTo(cx + arrowSize * 0.65f, cy + arrowSize * 0.7f)
            lineTo(cx, cy + arrowSize * 0.3f)
            lineTo(cx - arrowSize * 0.65f, cy + arrowSize * 0.7f)
            close()
        }
        c.save()
        c.rotate(angle, cx, cy)
        c.drawPath(path, arrowPaint)
        arrowPaint.style = Paint.Style.STROKE
        arrowPaint.strokeWidth = 3f
        arrowPaint.color = Color.BLACK
        c.drawPath(path, arrowPaint)
        c.restore()
    }

    private fun latLonToTile(lat: Double, lon: Double, z: Int): Pair<Double, Double> {
        val n = 2.0.pow(z)
        val x = (lon + 180.0) / 360.0 * n
        val lr = Math.toRadians(lat)
        val y = (1.0 - ln(tan(lr) + 1.0 / kotlin.math.cos(lr)) / Math.PI) / 2.0 * n
        return x to y
    }

    private fun zoomForSpeed(kmh: Float): Double = when {
        kmh < 15f -> 19.0
        kmh < 30f -> 18.5
        kmh < 50f -> 18.0
        kmh < 80f -> 17.0
        else -> 16.0
    }

    private fun bearingBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val dLon = Math.toRadians(lon2 - lon1)
        val y = kotlin.math.sin(dLon) * kotlin.math.cos(Math.toRadians(lat2))
        val x = kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.sin(Math.toRadians(lat2)) -
                kotlin.math.sin(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) * kotlin.math.cos(dLon)
        return ((Math.toDegrees(kotlin.math.atan2(y, x)).toFloat() + 360f) % 360f)
    }

    private fun smoothBearing(old: Float, new: Float): Float {
        val diff = ((new - old + 540f) % 360f) - 180f
        return ((old + diff * 0.25f) + 360f) % 360f
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)))
    }

    // ═══════════════════════════════════════════════════════
    override fun onGetTemplate(): Template {
        try {
            val s = snap
            val nav = s?.routePoints?.isNotEmpty() == true
            Log.d(TAG, "onGetTemplate nav=$nav mapOnPhone=$mapOnPhone snap=${s != null} routePts=${s?.routePoints?.size} tab=$phoneTab")
            return when {
                nav && !mapOnPhone -> try { buildNav(s!!) } catch (e: Throwable) { Log.e(TAG, "buildNav CRASH", e); buildMapFallback() }
                nav && mapOnPhone -> try { buildContinueInCar() } catch (e: Throwable) { Log.e(TAG, "buildContinueInCar CRASH", e); buildMapFallback() }
                phoneTab == "search" -> try { buildSearchTab() } catch (e: Throwable) { Log.e(TAG, "buildSearchTab CRASH", e); buildMapFallback() }
                phoneTab == "settings" -> try { buildSettingsTab() } catch (e: Throwable) { Log.e(TAG, "buildSettingsTab CRASH", e); buildMapFallback() }
                else -> try { buildIdle() } catch (e: Throwable) { Log.e(TAG, "buildIdle CRASH", e); buildMapFallback() }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "onGetTemplate fatal", e)
            return buildMapFallback()
        }
    }

    private fun buildMapFallback(): Template = try {
        val step = Step.Builder()
            .setManeuver(Maneuver.Builder(Maneuver.TYPE_DEPART).build())
            .setRoad("Navigator").build()
        val info = RoutingInfo.Builder()
            .setCurrentStep(step, Distance.create(1.0, Distance.UNIT_METERS)).build()
        val strip = ActionStrip.Builder()
            .addAction(Action.Builder().setTitle("Стоп").setOnClickListener {
                try { NavBus.requestStop(); NavBus.publish(null) } catch (_: Throwable) {}
                invalidateOnMain()
            }.build()).build()
        NavigationTemplate.Builder().setNavigationInfo(info).setActionStrip(strip).build()
    } catch (_: Throwable) {
        MessageTemplate.Builder("Navigator").setTitle("Navigator").build()
    }

    private fun buildIdle(): Template = try {
        val qp = QuickPlaces(carContext)
        val h = qp.getHome(); val wk = qp.getWork(); val rc = qp.getRecents().take(6)
        val lb = ItemList.Builder()
        if (h != null) lb.addItem(Row.Builder().setTitle("🏠 Дом").addText(h.name.take(60)).setBrowsable(true).setOnClickListener { onPlaceTap(h) }.build())
        if (wk != null) lb.addItem(Row.Builder().setTitle("💼 Работа").addText(wk.name.take(60)).setBrowsable(true).setOnClickListener { onPlaceTap(wk) }.build())
        if (h == null && wk == null && rc.isEmpty()) lb.addItem(Row.Builder().setTitle("📍 Сохраните Дом или Работу").addText("Navigator на телефоне").setBrowsable(true).build())
        rc.forEach { p -> lb.addItem(Row.Builder().setTitle(p.name.take(60)).setBrowsable(true).setOnClickListener { onPlaceTap(p) }.build()) }
        PlaceListMapTemplate.Builder().setTitle("Navigator").setCurrentLocationEnabled(true).setHeaderAction(Action.APP_ICON).setItemList(lb.build()).build()
    } catch (e: Throwable) { Log.e(TAG, "idle", e); buildMapFallback() }

    private fun buildSearchTab(): Template = try {
        val qp = QuickPlaces(carContext)
        val h = qp.getHome(); val wk = qp.getWork(); val rc = qp.getRecents().take(8)
        val lb = ItemList.Builder()
        lb.addItem(Row.Builder().setTitle("⌨️ Введите адрес на телефоне")
            .addText("Откройте поиск на телефоне")
            .setOnClickListener { bringPhoneToFront("search") }.build())
        if (h != null) lb.addItem(Row.Builder().setTitle("🏠 Дом")
            .addText(h.name.take(60)).setOnClickListener { onPlaceTap(h) }.build())
        if (wk != null) lb.addItem(Row.Builder().setTitle("💼 Работа")
            .addText(wk.name.take(60)).setOnClickListener { onPlaceTap(wk) }.build())
        rc.forEach { p ->
            lb.addItem(Row.Builder().setTitle("🕘 ${p.name.take(60)}")
                .setOnClickListener { onPlaceTap(p) }.build())
        }
        ListTemplate.Builder().setTitle("🔍 Поиск")
            .setSingleList(lb.build()).setHeaderAction(Action.APP_ICON).build()
    } catch (e: Throwable) { Log.e(TAG, "searchTab", e); buildMapFallback() }

    private fun buildSettingsTab(): Template = try {
        val qp = QuickPlaces(carContext)
        val h = qp.getHome(); val wk = qp.getWork()
        val lb = ItemList.Builder()
        lb.addItem(Row.Builder().setTitle("🏠 Дом")
            .addText(h?.name ?: "Не задан").build())
        lb.addItem(Row.Builder().setTitle("💼 Работа")
            .addText(wk?.name ?: "Не задан").build())
        lb.addItem(Row.Builder().setTitle("🕘 Недавних")
            .addText(qp.getRecents().size.toString()).build())
        lb.addItem(Row.Builder().setTitle("⚙️ Открыть настройки на телефоне")
            .setOnClickListener { bringPhoneToFront("settings") }.build())
        ListTemplate.Builder().setTitle("⚙️ Настройки")
            .setSingleList(lb.build()).setHeaderAction(Action.APP_ICON).build()
    } catch (e: Throwable) { Log.e(TAG, "settingsTab", e); buildMapFallback() }

    private fun bringPhoneToFront(target: String) {
        try {
            NavBus.setPhoneTab(target)
            val launch = carContext.packageManager.getLaunchIntentForPackage(carContext.packageName) ?: return
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT)
            carContext.startActivity(launch)
        } catch (e: Throwable) { Log.e(TAG, "bringPhoneToFront", e) }
    }

    private fun onPlaceTap(p: Place) {
        try {
            NavBus.requestRoute(p.lat, p.lon, p.name)
            NavBus.setMapOnPhone(false)
            followUser = true
            invalidateOnMain()
        } catch (e: Throwable) { Log.e(TAG, "onPlaceTap", e) }
    }

    private fun buildContinueInCar(): Template = try {
        androidx.car.app.model.MessageTemplate.Builder("Сейчас вы используете приложение в телефоне")
            .setTitle("Навигация остановлена")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle("Продолжить в автомобиле")
                            .setOnClickListener {
                                try { NavBus.setMapOnPhone(false) } catch (_: Throwable) {}
                                invalidateOnMain()
                            }
                            .build()
                    )
                    .build()
            )
            .build()
    } catch (e: Throwable) { Log.e(TAG, "continueInCar", e); buildMapFallback() }

    private fun buildNav(s: NavSnapshot): Template {
        Log.d(TAG, "buildNav: instr=`${s.instruction.take(40)} d=`${s.distanceToManeuver.toInt()} mapOnPhone=$mapOnPhone")
        return try {
            val kind = NavManeuver.kindOf(s.instruction)
            val mb = Maneuver.Builder(carTypeOf(kind))
            try {
                val res = NavManeuver.resId(kind)
                if (res != 0) mb.setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, res)).build())
            } catch (e: Throwable) { Log.w(TAG, "icon fail", e) }
            val road = if (s.street.isNotBlank()) s.street else s.instruction.ifBlank { "Продолжайте" }
            try { navManager.updateTrip(Trip.Builder().setCurrentRoad(road).build()) } catch (e: Throwable) { Log.w(TAG, "trip fail", e) }
            val stepB = Step.Builder().setManeuver(mb.build()).setRoad(road)
            s.lanes.take(8).forEach { li ->
                try {
                    val dir = LaneDirection.create(shapeOf(li), li.valid)
                    stepB.addLane(Lane.Builder().addDirection(dir).build())
                } catch (_: Throwable) {}
            }
            val step = stepB.build()
            val d = s.distanceToManeuver.coerceIn(1.0, 999999.0)
            val dist = if (d >= 1000.0) Distance.create(d/1000.0, Distance.UNIT_KILOMETERS) else Distance.create(d, Distance.UNIT_METERS)
            val ri = RoutingInfo.Builder().setCurrentStep(step, dist).build()
            val navB = NavigationTemplate.Builder().setNavigationInfo(ri)
            try {
                val rm = if (s.remainingMeters > 50.0) s.remainingMeters else 100.0
                val rs = if (s.remainingSeconds > 10.0) s.remainingSeconds else 60.0
                val now = System.currentTimeMillis()
                val arr = if (s.arrivalEpochMs > now + 30000L) s.arrivalEpochMs else now + (rs*1000).toLong()
                val obj = if (rm >= 1000.0) Distance.create(rm/1000.0, Distance.UNIT_KILOMETERS) else Distance.create(rm, Distance.UNIT_METERS)
                navB.setDestinationTravelEstimate(TravelEstimate.Builder(obj, DateTimeWithZone.create(arr, TimeZone.getDefault())).build())
            } catch (e: Throwable) { Log.w(TAG, "est fail", e) }
            try {
                val strip = ActionStrip.Builder()
                strip.addAction(Action.Builder().setTitle("Голос").setOnClickListener {
                    try { val i = Intent(android.content.Intent.ACTION_VOICE_COMMAND); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); carContext.startActivity(i) } catch (_: Throwable) {}
                }.build())
                strip.addAction(Action.Builder().setTitle("Телефон").setOnClickListener { NavBus.setMapOnPhone(true) }.build())
                strip.addAction(Action.Builder().setTitle("Стоп").setOnClickListener { NavBus.requestStop() }.build())
                navB.setActionStrip(strip.build())
            } catch (e: Throwable) { Log.w(TAG, "act fail", e) }
            try {
                val ms = ActionStrip.Builder()
                ms.addAction(Action.Builder().setTitle("−").setOnClickListener {
                    camZoom = (camZoom - 1).coerceAtLeast(8.0); targetZoom = camZoom; dirty = true; invalidateOnMain()
                }.build())
                ms.addAction(Action.Builder().setTitle("+").setOnClickListener {
                    camZoom = (camZoom + 1).coerceAtMost(19.0); targetZoom = camZoom; dirty = true; invalidateOnMain()
                }.build())
                ms.addAction(Action.Builder().setTitle(if (targetPitch > 0.5f) "2D" else "3D").setOnClickListener {
                    targetPitch = if (targetPitch > 0.5f) 0f else 50f
                    dirty = true
                    invalidateOnMain()
                }.build())
                navB.setMapActionStrip(ms.build())
            } catch (e: Throwable) { Log.w(TAG, "map fail", e) }
            try { navB.setPanModeListener { inPanMode -> Log.d(TAG, "pan mode=$inPanMode") } } catch (e: Throwable) { Log.w(TAG, "pan fail", e) }
            return navB.build()
        } catch (e: Throwable) {
            Log.e(TAG, "buildNav crash", e)
            buildMapFallback()
        }
    }

    private fun carTypeOf(k: ManeuverKind): Int = when (k) {
        ManeuverKind.DEPART -> Maneuver.TYPE_DEPART
        ManeuverKind.STRAIGHT -> Maneuver.TYPE_STRAIGHT
        ManeuverKind.LEFT -> Maneuver.TYPE_TURN_NORMAL_LEFT
        ManeuverKind.RIGHT -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        ManeuverKind.SLIGHT_LEFT -> Maneuver.TYPE_TURN_SLIGHT_LEFT
        ManeuverKind.SLIGHT_RIGHT -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
        ManeuverKind.SHARP_LEFT -> Maneuver.TYPE_TURN_SHARP_LEFT
        ManeuverKind.SHARP_RIGHT -> Maneuver.TYPE_TURN_SHARP_RIGHT
        ManeuverKind.UTURN -> Maneuver.TYPE_U_TURN_LEFT
        ManeuverKind.ROUNDABOUT -> Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CW
        ManeuverKind.MERGE_LEFT -> Maneuver.TYPE_MERGE_LEFT
        ManeuverKind.MERGE_RIGHT -> Maneuver.TYPE_MERGE_RIGHT
        ManeuverKind.FORK_LEFT -> Maneuver.TYPE_FORK_LEFT
        ManeuverKind.FORK_RIGHT -> Maneuver.TYPE_FORK_RIGHT
        ManeuverKind.EXIT_LEFT -> Maneuver.TYPE_OFF_RAMP_NORMAL_LEFT
        ManeuverKind.EXIT_RIGHT -> Maneuver.TYPE_OFF_RAMP_NORMAL_RIGHT
        ManeuverKind.ARRIVE -> Maneuver.TYPE_DESTINATION
    }

    private fun shapeOf(lane: LaneInfo): Int {
        val ind = lane.indications.firstOrNull()?.lowercase() ?: "straight"
        return when {
            "sharp left" in ind -> LaneDirection.SHAPE_SHARP_LEFT
            "sharp right" in ind -> LaneDirection.SHAPE_SHARP_RIGHT
            "slight left" in ind -> LaneDirection.SHAPE_SLIGHT_LEFT
            "slight right" in ind -> LaneDirection.SHAPE_SLIGHT_RIGHT
            "left" in ind -> LaneDirection.SHAPE_NORMAL_LEFT
            "right" in ind -> LaneDirection.SHAPE_NORMAL_RIGHT
            "uturn" in ind -> LaneDirection.SHAPE_U_TURN_LEFT
            else -> LaneDirection.SHAPE_STRAIGHT
        }
    }


    private fun projectOnRoute(lat: Double, lon: Double): Double {
        if (routePts.size < 2 || routeCumDist.isEmpty()) return -1.0
        var bestDist = Double.MAX_VALUE
        var bestProg = 0.0
        var i = 0
        while (i < routePts.size - 1) {
            val a = routePts[i]; val b = routePts[i + 1]
            val dx = b.lon - a.lon; val dy = b.lat - a.lat
            val segLenSq = dx * dx + dy * dy
            if (segLenSq < 1e-18) { i++; continue }
            val t = (((lon - a.lon) * dx + (lat - a.lat) * dy) / segLenSq).coerceIn(0.0, 1.0)
            val pLat = a.lat + t * dy; val pLon = a.lon + t * dx
            val d = haversine(lat, lon, pLat, pLon)
            if (d < bestDist) {
                bestDist = d
                bestProg = routeCumDist[i] + (routeCumDist[i+1] - routeCumDist[i]) * t
            }
            i++
        }
        return bestProg
    }

    private fun positionAtProgress(progress: Double): LatLon? {
        if (routePts.size < 2 || routeCumDist.size < 2) return null
        val p = progress.coerceIn(0.0, routeTotal)
        var lo = 0; var hi = routeCumDist.size - 1
        while (lo < hi - 1) { val mid = (lo + hi) / 2; if (routeCumDist[mid] <= p) lo = mid else hi = mid }
        val segLen = routeCumDist[hi] - routeCumDist[lo]
        if (segLen < 0.01) return routePts[lo]
        val t = ((p - routeCumDist[lo]) / segLen).coerceIn(0.0, 1.0)
        val a = routePts[lo]; val b = routePts[hi]
        return LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    private fun tickProgress() {
        val now = System.currentTimeMillis()
        val dt = if (lastProgressMs == 0L) 0.0 else ((now - lastProgressMs) / 1000.0).coerceIn(0.0, 1.0)
        lastProgressMs = now
        val s = snap ?: return
        if (s.routePoints.size >= 2) {
            if (routePts !== s.routePoints) {
                routePts = s.routePoints
                val cum = DoubleArray(routePts.size)
                var i = 1
                while (i < routePts.size) {
                    cum[i] = cum[i-1] + haversine(routePts[i-1].lat, routePts[i-1].lon, routePts[i].lat, routePts[i].lon)
                    i++
                }
                routeCumDist = cum
                routeTotal = cum[cum.size - 1]
                if (routeTotal < 1.0) { currentProgress = 0.0; targetProgress = 0.0; return }
                currentProgress = 0.0
                targetProgress = 0.0
            }
            if (s.userLat != 0.0 && s.userLon != 0.0) {
                val proj = projectOnRoute(s.userLat, s.userLon)
                if (proj >= 0.0) {
                    targetProgress = proj
                    maneuverProgress = (proj + s.distanceToManeuver).coerceAtMost(routeTotal)
                }
            }
            val spdMs = (s.speedKmh / 3.6).toDouble()
            if (spdMs > 0.5 && routeTotal > 0.0) {
                currentProgress = (currentProgress + spdMs * dt).coerceIn(0.0, routeTotal)
            }
            val diff = targetProgress - currentProgress
            if (Math.abs(diff) > 100.0) currentProgress = targetProgress
            else if (Math.abs(diff) > 2.0) currentProgress += diff * 0.08
            currentProgress = currentProgress.coerceIn(0.0, routeTotal)
            if (followUser) {
                val pos = positionAtProgress(currentProgress)
                if (pos != null) { targetLat = pos.lat; targetLon = pos.lon }
            }
        }
    }
companion object { private const val TAG = "NavScreen" }
}


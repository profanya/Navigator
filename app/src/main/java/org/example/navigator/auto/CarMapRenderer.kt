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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import org.example.navigator.data.NavBus
import org.example.navigator.data.NavSnapshot
import org.example.navigator.data.ThemeManager
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

class CarMapRenderer(private val carContext: CarContext) : SurfaceCallback {
    private var mapView: MapView? = null
    private var textureView: TextureView? = null
    private var surfaceContainer: SurfaceContainer? = null
    private var mapLibreMap: MapLibreMap? = null
    @Volatile private var styleLoaded = false
    @Volatile private var viewAttached = false
    private val wm by lazy { carContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val routeSourceId = "car-route-source"
    private val userSourceId = "car-user-source"

    fun onCreate() {
        try { MapLibre.getInstance(carContext.applicationContext ?: carContext) } catch (e: Throwable) { Log.e(TAG, "MapLibre init", e) }
        try { carContext.getCarService(AppManager::class.java).setSurfaceCallback(this) } catch (e: Throwable) { Log.e(TAG, "setSurfaceCallback", e); return }

        // ВАЖНО: textureMode(true) создаёт TextureView, который можно скопировать на Surface
        val opts = MapLibreMapOptions.createFromAttributes(carContext).apply { textureMode(true) }
        val mv = MapView(carContext, opts).apply { setLayerType(View.LAYER_TYPE_HARDWARE, Paint()) }
        mapView = mv
        textureView = findTexture(mv)

        val params = WindowManager.LayoutParams(
            512, 512,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            android.graphics.PixelFormat.TRANSLUCENT
        )
        params.x = -10000; params.y = -10000
        try { wm.addView(mv, params); viewAttached = true } catch (e: Throwable) { Log.e(TAG, "addView", e); return }
        try { mv.onStart(); mv.onResume() } catch (e: Throwable) { Log.e(TAG, "lifecycle", e) }

        mv.getMapAsync { map ->
            mapLibreMap = map
            try {
                map.setStyle(ThemeManager.currentStyle()) {
                    setupLayers(map.style!!)
                    styleLoaded = true
                    updateMapLayers(NavBus.snapshot.value)
                }
            } catch (e: Throwable) { Log.e(TAG, "setStyle", e) }
        }
    }

    private fun findTexture(root: View): TextureView? {
        if (root is TextureView) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                findTexture(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun setupLayers(style: org.maplibre.android.maps.Style) {
        // Включаем здания на всех зумах
        style.layers.forEach { layer ->
            if (layer.id.contains("building", ignoreCase = true)) {
                layer.minZoom = 0f
                if (layer is org.maplibre.android.style.layers.FillLayer) {
                    layer.setProperties(PropertyFactory.fillOpacity(0.6f))
                }
            }
        }

        // Маршрут (синяя линия)
        if (style.getSource(routeSourceId) == null) {
            style.addSource(GeoJsonSource(routeSourceId, FeatureCollection.fromFeatures(emptyList())))
            style.addLayer(LineLayer("car-route-layer", routeSourceId).withProperties(
                PropertyFactory.lineColor("#1268CC"), PropertyFactory.lineWidth(8f),
                PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")
            ))
        }
        // Пользователь (синяя точка с обводкой)
        if (style.getSource(userSourceId) == null) {
            style.addSource(GeoJsonSource(userSourceId, FeatureCollection.fromFeatures(emptyList())))
            style.addLayer(CircleLayer("car-user-layer", userSourceId).withProperties(
                PropertyFactory.circleColor("#007AFF"), PropertyFactory.circleRadius(12f),
                PropertyFactory.circleStrokeWidth(4f), PropertyFactory.circleStrokeColor("#FFFFFF")
            ))
        }
    }

    fun updateMapLayers(s: NavSnapshot?) {
        val map = mapLibreMap ?: return
        val style = map.style ?: return
        if (s != null) {
            // Камера следует за пользователем с наклоном 45° (3D)
            if (s.userLat != 0.0 && s.userLon != 0.0) {
                val cam = map.cameraPosition
                if (cam.target?.latitude != s.userLat || cam.target?.longitude != s.userLon) {
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(s.userLat, s.userLon))
                        .zoom(17.0)
                        .tilt(45.0) // 3D-режим
                        .build()
                }
            }
            // Линия маршрута
            if (s.routePoints.size >= 2) {
                val line = LineString.fromLngLats(s.routePoints.map { Point.fromLngLat(it.lon, it.lat) })
                style.getSourceAs<GeoJsonSource>(routeSourceId)?.setGeoJson(Feature.fromGeometry(line))
            }
            // Позиция пользователя
            if (s.userLat != 0.0 && s.userLon != 0.0) {
                style.getSourceAs<GeoJsonSource>(userSourceId)?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(s.userLon, s.userLat)))
            }
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        surfaceContainer = container
        mapView?.let { mv ->
            try {
                val p = mv.layoutParams as WindowManager.LayoutParams
                if (p.width != container.width || p.height != container.height) {
                    p.width = container.width; p.height = container.height
                    wm.updateViewLayout(mv, p); mv.requestLayout()
                }
            } catch (_: Throwable) {}
        }
        drawOnSurface()
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) { surfaceContainer = null }

    fun drawOnSurface() {
        val sc = surfaceContainer ?: return
        val surface = sc.surface ?: return
        val bmp = textureView?.bitmap ?: return
        if (bmp.width < 2 || bmp.height < 2) return

        val canvas: Canvas = try {
            surface.lockCanvas(null)
        } catch (_: Throwable) { return }

        try {
            canvas.drawBitmap(bmp, null, Rect(0, 0, sc.width, sc.height), null)
        } finally {
            try { surface.unlockCanvasAndPost(canvas) } catch (_: Throwable) {}
        }
    }

    fun onDestroy() {
        try { mapView?.onPause() } catch (_: Throwable) {}
        try { mapView?.onStop() } catch (_: Throwable) {}
        try { mapView?.onDestroy() } catch (_: Throwable) {}
        if (viewAttached) try { mapView?.let { wm.removeView(it) } } catch (_: Throwable) {}
        mapView = null; textureView = null; viewAttached = false; styleLoaded = false
    }

    companion object { private const val TAG = "CarMapRenderer" }
}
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
package org.example.navigator.nav

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.example.navigator.MainActivity
import org.example.navigator.R
import org.example.navigator.data.LaneInfo
import org.example.navigator.data.ManeuverIcons
import org.example.navigator.data.NavBus
import org.example.navigator.data.NavSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Живое уведомление навигации.
 *
 * Если приложение NavLive (com.example.navlive) установлено — оно отвечает
 * за уведомление (Dynamic Island + Live Activity), а этот сервис
 * самоотключается, чтобы не было дублирования.
 *
 * Если NavLive НЕ установлен — сервис работает автономно.
 */
class NavService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    @Volatile private var lastSnap: NavSnapshot? = null
    @Volatile private var lastStateHash: Int = 0

    // Кэш Bitmap
    @Volatile private var cachedProgress: Bitmap? = null
    @Volatile private var cachedProgressVal: Float = -1f
    @Volatile private var cachedLanes: Bitmap? = null
    @Volatile private var cachedLanesKey: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (isIslandInstalled()) {
            Log.d(TAG, "NavLive installed — Navigator NavService disabled")
            // Даже не пытаемся поднять foreground — просто завершаемся
            stopSelf()
            return
        }
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isIslandInstalled()) {
            Log.d(TAG, "NavLive installed — NavService refusing to start")
            try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Throwable) {}
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                NavBus.requestStop()
                NavBus.publish(null)
                return START_NOT_STICKY
            }
            ACTION_MUTE -> {
                val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                val muted = !prefs.getBoolean(KEY_MUTED, false)
                prefs.edit().putBoolean(KEY_MUTED, muted).apply()
                lastSnap?.let { republish(it) }
                return START_STICKY
            }
        }

        try { startAsForeground(build(null)) }
        catch (e: Exception) { Log.e(TAG, "startForeground failed", e); stopSelf(); return START_NOT_STICKY }

        job?.cancel()
        job = scope.launch {
            NavBus.snapshot.collect { snap ->
                if (snap == null) {
                    stopFg(); stopSelf()
                } else {
                    lastSnap = snap
                    // Дебаунс по хешу состояния — не дёргаем notify без изменений
                    val h = stateHash(snap)
                    if (h == lastStateHash) return@collect
                    lastStateHash = h
                    try {
                        val nm = NotificationManagerCompat.from(this@NavService)
                        if (nm.areNotificationsEnabled()) nm.notify(NOTIF_ID, build(snap))
                    } catch (_: SecurityException) {}
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel(); scope.cancel()
        super.onDestroy()
    }

    // ─── Foreground helpers ─────────────────────────────────
    private fun startAsForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else startForeground(NOTIF_ID, n)
    }

    private fun stopFg() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
    }

    // ─── Канал ──────────────────────────────────────────────
    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        try {
            val old = nm.getNotificationChannel(CH)
            if (old != null && old.importance != NotificationManager.IMPORTANCE_HIGH) {
                nm.deleteNotificationChannel(CH)
            }
        } catch (_: Throwable) {}
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "Навигация", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Активная навигация"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                    enableLights(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setBypassDnd(false)
                }
            )
        }
    }

    // ─── Хеш состояния — дебаунс ────────────────────────────
    private fun stateHash(s: NavSnapshot): Int = listOf(
        s.instruction.hashCode(),
        s.distanceToManeuver.toInt(),
        s.remainingMeters.toInt(),
        s.remainingSeconds.toInt(),
        s.arrivalEpochMs,
        s.street.hashCode(),
        s.lanes.size,
        getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_MUTED, false),
    ).hashCode()

    private fun isIslandInstalled(): Boolean = try {
        packageManager.getApplicationInfo("com.example.navlive", 0); true
    } catch (_: Throwable) { false }

    private fun republish(s: NavSnapshot) {
        try {
            val nm = NotificationManagerCompat.from(this)
            if (nm.areNotificationsEnabled()) nm.notify(NOTIF_ID, build(s))
        } catch (_: SecurityException) {}
    }

    // ─── Минимальная нотификация (для раннего startForeground) ─
    private fun buildMinimal(): Notification {
        val small = R.drawable.ic_nav_notify
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(small)
            .setContentTitle("Навигация")
            .setOngoing(true).setSilent(true).setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .build()
    }

    // ─── Сборка уведомления ─────────────────────────────────
    private fun build(s: NavSnapshot?): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(this, 1,
            Intent(this, NavService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val mutePi = PendingIntent.getService(this, 2,
            Intent(this, NavService::class.java).setAction(ACTION_MUTE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val compactRv = RemoteViews(packageName, R.layout.notification_nav_compact).apply {
            setOnClickPendingIntent(R.id.nav_stop, stopPi)
            setOnClickPendingIntent(R.id.nav_mute, mutePi)
            setOnClickPendingIntent(R.id.nav_root, open)
        }
        val fullRv = RemoteViews(packageName, R.layout.notification_nav).apply {
            setOnClickPendingIntent(R.id.nav_stop, stopPi)
            setOnClickPendingIntent(R.id.nav_mute, mutePi)
            setOnClickPendingIntent(R.id.nav_root, open)
        }

        val iconRes = if (s != null) ManeuverIcons.resId(s.instruction) else R.drawable.ic_man_straight
        val distText = if (s != null) fmtDistShort(s.distanceToManeuver) else "…"
        val instrText = when {
            s == null -> "Подготовка маршрута"
            s.instruction.isNotBlank() -> s.instruction
            s.street.isNotBlank() -> s.street
            else -> "Продолжайте движение"
        }
        val remainText = if (s != null) fmtDistShort(s.remainingMeters) else "--"
        val etaText = if (s != null) fmtEta(s.arrivalEpochMs) else "--:--"
        val timeText = if (s != null) fmtTime(s.remainingSeconds) else "--"
        val progress = if (s != null && s.totalMeters > 0.0)
            (1.0 - s.remainingMeters / s.totalMeters).coerceIn(0.0, 1.0) else 0.0
        val progressBmp = progressBitmap(progress.toFloat())

        val muted = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_MUTED, false)
        val muteLabel = if (muted) "🔇" else "🔊"

        // Compact
        compactRv.setImageViewResource(R.id.nav_icon, iconRes)
        compactRv.setTextViewText(R.id.nav_distance, distText)
        compactRv.setTextViewText(R.id.nav_instruction, instrText)
        compactRv.setTextViewText(R.id.nav_remaining, remainText)
        compactRv.setTextViewText(R.id.nav_eta, etaText)
        compactRv.setTextViewText(R.id.nav_remaining_time, timeText)
        compactRv.setTextViewText(R.id.nav_mute, muteLabel)

        // Full
        fullRv.setImageViewResource(R.id.nav_icon, iconRes)
        fullRv.setTextViewText(R.id.nav_distance, distText)
        fullRv.setTextViewText(R.id.nav_instruction, instrText)
        fullRv.setTextViewText(R.id.nav_remaining, remainText)
        fullRv.setTextViewText(R.id.nav_eta, etaText)
        fullRv.setTextViewText(R.id.nav_remaining_time, timeText)
        fullRv.setTextViewText(R.id.nav_mute, muteLabel)
        fullRv.setImageViewBitmap(R.id.nav_progress, progressBmp)

        if (s != null && s.lanes.isNotEmpty()) {
            fullRv.setViewVisibility(R.id.nav_lanes, View.VISIBLE)
            fullRv.setImageViewBitmap(R.id.nav_lanes, lanesBitmap(s.lanes))
        } else {
            fullRv.setViewVisibility(R.id.nav_lanes, View.GONE)
        }

        val b = NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_nav_notify)
            .setContentIntent(open)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compactRv)
            .setCustomBigContentView(fullRv)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setGroup(GROUP_NAVIGATION).setGroupSummary(true).setSortKey("00000000")

        // Без .addAction — не хотим синюю кнопку "Остановить" (как в island)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return b.build()
    }

    // ─── Bitmap: progress (кэш) ─────────────────────────────
    private fun progressBitmap(progress: Float): Bitmap {
        val cached = cachedProgress
        if (cached != null && abs(progress - cachedProgressVal) < 0.005f) return cached
        cachedProgressVal = progress
        val W = 1200; val H = 40
        val bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val trackH = 10f; val trackTop = (H - trackH) / 2f; val trackR = trackH / 2f
        p.color = 0xFF2A2B2F.toInt()
        c.drawRoundRect(0f, trackTop, W.toFloat(), trackTop + trackH, trackR, trackR, p)
        val sx = (progress * W).coerceIn(0f, W.toFloat())
        if (sx > 2f) {
            p.color = 0xFF7BE03B.toInt()
            c.drawRoundRect(0f, trackTop, sx, trackTop + trackH, trackR, trackR, p)
        }
        val markerX = sx.coerceIn(trackR, W.toFloat() - trackR)
        val markerR = 16f
        p.color = 0x66000000.toInt(); c.drawCircle(markerX + 1.5f, H / 2f + 2f, markerR, p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(markerX, H / 2f, markerR, p)
        p.color = 0xFF2E7D32.toInt(); c.drawCircle(markerX, H / 2f, markerR - 4f, p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(markerX, H / 2f, 3f, p)
        cachedProgress = bm; return bm
    }

    // ─── Bitmap: lanes (кэш) ────────────────────────────────
    private fun lanesBitmap(lanes: List<LaneInfo>): Bitmap {
        val key = lanes.joinToString("|") { (it.indications.firstOrNull() ?: "") + it.valid }
        val cached = cachedLanes
        if (cached != null && key == cachedLanesKey) return cached
        cachedLanesKey = key
        val scale = if (lanes.size > 5) 0.72f else 1f
        val pillW = (44 * scale).toInt().coerceAtLeast(28)
        val pillH = (44 * scale).toInt().coerceAtLeast(28)
        val gap = if (lanes.size > 5) 3 else 6
        val capped = lanes.take(8)
        if (capped.isEmpty()) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val W = capped.size * pillW + (capped.size - 1) * gap
        val H = pillH
        val bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm); val p = Paint(Paint.ANTI_ALIAS_FLAG); val rect = RectF()
        capped.forEachIndexed { i, lane ->
            val left = (i * (pillW + gap)).toFloat()
            rect.set(left, 0f, left + pillW, pillH.toFloat())
            p.style = Paint.Style.FILL
            p.color = if (lane.valid) 0xFF2A2B2F.toInt() else 0xFF1D1E21.toInt()
            c.drawRoundRect(rect, 10f, 10f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f
            p.color = if (lane.valid) 0x33FFFFFF else 0x14FFFFFF
            c.drawRoundRect(rect, 10f, 10f, p)
            val arrowColor = if (lane.valid) 0xFFFFFFFF.toInt() else 0x66FFFFFF
            drawLaneArrow(c, left + pillW / 2f, pillH / 2f, lane.indications, arrowColor)
        }
        cachedLanes = bm; return bm
    }

    private fun drawLaneArrow(c: Canvas, cx: Float, cy: Float, indications: List<String>, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; strokeWidth = 4f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val ind = indications.firstOrNull() ?: "straight"
        val arrowH = 20f; val headSize = 7f
        p.style = Paint.Style.STROKE
        c.drawLine(cx, cy - arrowH / 2, cx, cy + arrowH / 2, p)
        p.style = Paint.Style.FILL
        val path = Path()
        when (ind) {
            "left", "sharp left", "slight left" -> {
                path.moveTo(cx - arrowH / 2 - 2, cy)
                path.lineTo(cx - arrowH / 2 + headSize, cy - headSize)
                path.lineTo(cx - arrowH / 2 + headSize, cy + headSize)
                path.close(); c.drawPath(path, p)
            }
            "right", "sharp right", "slight right" -> {
                path.moveTo(cx + arrowH / 2 + 2, cy)
                path.lineTo(cx + arrowH / 2 - headSize, cy - headSize)
                path.lineTo(cx + arrowH / 2 - headSize, cy + headSize)
                path.close(); c.drawPath(path, p)
            }
            else -> {
                path.moveTo(cx, cy - arrowH / 2 - 2)
                path.lineTo(cx - headSize, cy - arrowH / 2 + headSize)
                path.lineTo(cx + headSize, cy - arrowH / 2 + headSize)
                path.close(); c.drawPath(path, p)
            }
        }
    }

    private fun fmtDistShort(m: Double): String = when {
        m < 10 -> "Сейчас"
        m < 1000 -> "${m.toInt()} м"
        else -> { val k = m / 1000.0; if (k < 10) "%.1f км".format(k).replace('.', ',') else "${k.toInt()} км" }
    }
    private fun fmtTime(s: Double): String {
        val t = s.toInt(); val h = t / 3600; val m = (t % 3600) / 60
        return if (h > 0) "$h ч $m мин" else "$m мин"
    }
    private fun fmtEta(ms: Long): String =
        if (ms <= 0) "--:--"
        else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

    companion object {
        private const val TAG = "NavService"
        private const val CH = "nav_channel"
        private const val NOTIF_ID = 1001
        private const val ACTION_STOP = "org.example.navigator.STOP_NAV"
        private const val ACTION_MUTE = "org.example.navigator.MUTE_NAV"
        private const val GROUP_NAVIGATION = "org.example.navigator.NAV_GROUP"
        private const val PREFS = "nav_controls"
        private const val KEY_MUTED = "muted"

        fun start(ctx: Context) {
            val i = Intent(ctx, NavService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, NavService::class.java))
        }
    }
}
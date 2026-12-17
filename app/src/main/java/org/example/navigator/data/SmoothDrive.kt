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

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Движение по маршруту без телепортов: GPS может скакать,
 * позиция и дистанция догоняют его только с ограниченной скоростью.
 */
class MotionGlide {
    var progress: Double = 0.0
    var distance: Double = 0.0
    private var progressLocked = false
    private var distStep = ""
    private var progressGapSince = 0L
    private var distGapSince = 0L

    fun glideProgress(target: Double, speedMs: Double, dt: Double, now: Long, total: Double): Double {
        val safeDt = dt.coerceIn(0.0, 0.08)
        val capTotal = max(total, 0.0)
        val t = target.coerceIn(0.0, capTotal)
        if (!progressLocked) {
            if (t <= 1.0 && speedMs < 0.5) return progress
            progress = t
            progressLocked = true
            return progress
        }
        var p = progress
        if (speedMs > 0.35) p = (p + speedMs * safeDt).coerceAtMost(capTotal)
        val diff = t - p
        val ad = abs(diff)
        if (ad > 40.0) {
            if (progressGapSince == 0L) progressGapSince = now
        } else {
            progressGapSince = 0L
        }
        val held = if (progressGapSince == 0L) 0L else now - progressGapSince
        val cap = when {
            held > 4500L -> 48.0
            held > 1800L -> 22.0
            else -> max(speedMs * 0.9, 6.0)
        }
        val backCap = if (held > 1800L) cap else min(1.8, cap)
        p = (p + diff.coerceIn(-backCap * safeDt, cap * safeDt)).coerceIn(0.0, capTotal)
        progress = p
        return p
    }

    fun glideDistance(target: Double, speedMs: Double, dt: Double, now: Long, stepKey: String): Double {
        val safeDt = dt.coerceIn(0.0, 0.08)
        val raw = target.coerceAtLeast(0.0)
        if (distStep.isEmpty()) {
            distStep = stepKey
            distance = raw
            return distance
        }
        val changed = stepKey != distStep
        distStep = stepKey
        var d = distance
        if (!changed && speedMs > 0.35) d = (d - speedMs * safeDt).coerceAtLeast(0.0)
        val err = raw - d
        if (changed) {
            val k = 1.0 - exp(-safeDt / 0.34)
            d += err * k
        } else {
            val ad = abs(err)
            if (ad > 25.0) {
                if (distGapSince == 0L) distGapSince = now
            } else {
                distGapSince = 0L
            }
            val held = if (distGapSince == 0L) 0L else now - distGapSince
            val up = when {
                held > 2500L -> 36.0
                speedMs > 1.0 && err > 0.0 -> 1.4
                else -> max(speedMs, 8.0)
            }
            val down = when {
                held > 2500L -> 36.0
                else -> max(speedMs * 1.25, 9.0)
            }
            d += err.coerceIn(-down * safeDt, up * safeDt)
        }
        distance = d.coerceAtLeast(0.0)
        return distance
    }
}

/** Подсказка манёвра: «246 м», дальше «1,2 км». Без округления до целых километров. */
fun formatHintDistance(meters: Double): String {
    val m = meters.coerceAtLeast(0.0)
    return when {
        m < 20.0 -> "Сейчас"
        m < 1000.0 -> "${m.toInt()} м"
        m < 10000.0 -> "%.1f км".format(m / 1000.0).replace('.', ',')
        else -> "${(m / 1000.0).toInt()} км"
    }
}

fun lerpHeading(from: Float, to: Float, t: Float): Float {
    var diff = to - from
    while (diff > 180f) diff -= 360f
    while (diff < -180f) diff += 360f
    return (from + diff * t.coerceIn(0f, 1f) + 360f) % 360f
}

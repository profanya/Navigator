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

import org.example.navigator.R

enum class ManeuverKind {
    DEPART, STRAIGHT, LEFT, SLIGHT_LEFT, SHARP_LEFT,
    RIGHT, SLIGHT_RIGHT, SHARP_RIGHT,
    UTURN, ROUNDABOUT, EXIT_LEFT, EXIT_RIGHT,
    MERGE_LEFT, MERGE_RIGHT, FORK_LEFT, FORK_RIGHT, ARRIVE
}

object NavManeuver {

    /**
     * Единый парсер. Порядок проверок: сначала специфичное, потом общее.
     * Если в строке есть и "налево" и "направо" — берём то, что встречается РАНЬШЕ.
     */
    fun kindOf(instruction: String): ManeuverKind {
        val s = instruction.lowercase().trim()

        // ─── Терминальные состояния ───
        if (s.contains("прибыли") || s.contains("прибытие") ||
            s.contains("вы прибыли") || s.contains("пункт назначения")) return ManeuverKind.ARRIVE
        if (s.startsWith("начните") || s.contains("начало движения")) return ManeuverKind.DEPART

        // ─── Круговое и разворот ───
        if (s.contains("круговое") || s.contains("roundabout") || s.contains("развязк")) return ManeuverKind.ROUNDABOUT
        if (s.contains("разворот") || s.contains("u-turn") ||
            s.contains("uturn") || s.contains("u turn")) return ManeuverKind.UTURN

        // ─── Съезд (off-ramp) ───
        if (s.contains("съезд") || s.contains("съезжайте") || s.contains("off-ramp")) {
            return when {
                s.contains("налево") || s.contains("левее") -> ManeuverKind.EXIT_LEFT
                else -> ManeuverKind.EXIT_RIGHT
            }
        }

        // ─── Резкие/плавные (проверяются ДО простых "налево"/"направо") ───
        if (s.contains("резко налево") || s.contains("резко левее")) return ManeuverKind.SHARP_LEFT
        if (s.contains("резко направо") || s.contains("резко правее")) return ManeuverKind.SHARP_RIGHT
        if (s.contains("плавно налево") || s.contains("плавно левее")) return ManeuverKind.SLIGHT_LEFT
        if (s.contains("плавно направо") || s.contains("плавно правее")) return ManeuverKind.SLIGHT_RIGHT

        // ─── Держитесь / развилка (fork) ───
        if ((s.contains("держитесь") || s.contains("развилк")) && (s.contains("налево") || s.contains("левее"))) return ManeuverKind.FORK_LEFT
        if ((s.contains("держитесь") || s.contains("развилк")) && (s.contains("направо") || s.contains("правее"))) return ManeuverKind.FORK_RIGHT

        // ─── Вливайтесь (merge) ───
        if (s.contains("вливайтесь") || s.contains("merge")) {
            return if (s.contains("налево") || s.contains("слева")) ManeuverKind.MERGE_LEFT
                   else ManeuverKind.MERGE_RIGHT
        }

        // ─── Простой left / right — по первому вхождению ───
        val li = firstIndexOfAny(s, "налево", " лево", "левее", " left")
        val ri = firstIndexOfAny(s, "направо", " право", "правее", " right")
        val hasL = li >= 0
        val hasR = ri >= 0
        if (hasL && !hasR) return ManeuverKind.LEFT
        if (hasR && !hasL) return ManeuverKind.RIGHT
        if (hasL && hasR) return if (li < ri) ManeuverKind.LEFT else ManeuverKind.RIGHT

        // ─── Прямо / продолжайте ───
        if (s.contains("прямо") || s.contains("продолжайте") ||
            s.contains("straight") || s.contains("continue")) return ManeuverKind.STRAIGHT

        return ManeuverKind.STRAIGHT
    }

    private fun firstIndexOfAny(s: String, vararg needles: String): Int {
        var best = -1
        for (n in needles) {
            val i = s.indexOf(n)
            if (i >= 0 && (best < 0 || i < best)) best = i
        }
        return best
    }

    /** Иконка для Compose / RemoteViews. */
    fun resId(kind: ManeuverKind): Int = when (kind) {
        ManeuverKind.ROUNDABOUT   -> R.drawable.ic_man_round
        ManeuverKind.UTURN        -> R.drawable.ic_man_uturn
        ManeuverKind.SHARP_LEFT   -> R.drawable.ic_man_sharp_left
        ManeuverKind.SHARP_RIGHT  -> R.drawable.ic_man_sharp_right
        ManeuverKind.SLIGHT_LEFT  -> R.drawable.ic_man_slight_left
        ManeuverKind.SLIGHT_RIGHT -> R.drawable.ic_man_slight_right
        ManeuverKind.LEFT         -> R.drawable.ic_man_left
        ManeuverKind.RIGHT        -> R.drawable.ic_man_right
        ManeuverKind.ARRIVE       -> R.drawable.ic_man_arrive
        ManeuverKind.EXIT_LEFT    -> R.drawable.ic_man_slight_left
        ManeuverKind.EXIT_RIGHT   -> R.drawable.ic_man_slight_right
        ManeuverKind.MERGE_LEFT   -> R.drawable.ic_man_slight_left
        ManeuverKind.MERGE_RIGHT  -> R.drawable.ic_man_slight_right
        ManeuverKind.FORK_LEFT    -> R.drawable.ic_man_slight_left
        ManeuverKind.FORK_RIGHT   -> R.drawable.ic_man_slight_right
        ManeuverKind.DEPART       -> R.drawable.ic_man_straight
        ManeuverKind.STRAIGHT     -> R.drawable.ic_man_straight
    }

    /** Иконка для RemoteViews уведомления. */
    fun notifyIconId(kind: ManeuverKind): Int = resId(kind)
}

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
package org.example.navigator.navisland

object NavIslandContract {
    const val ISLAND_PACKAGE = "com.example.navlive"

    const val ACTION_UPDATE          = "dev.liveactivity.NAV_UPDATE"
    const val ACTION_STOP_FROM_NAV   = "dev.liveactivity.NAV_STOP_FROM_NAV"
    const val ACTION_NAV_FOREGROUND  = "dev.liveactivity.NAV_FOREGROUND"
    const val ACTION_NAV_BACKGROUND  = "dev.liveactivity.NAV_BACKGROUND"

    const val ACTION_MUTE_FROM_ISLAND = "dev.liveactivity.NAV_MUTE"
    const val ACTION_STOP_FROM_ISLAND = "dev.liveactivity.NAV_STOP"
    const val ACTION_MUTED_ACK        = "dev.liveactivity.NAV_MUTED_STATE"

    const val PREFS     = "nav_controls"
    const val KEY_MUTED = "muted"
}
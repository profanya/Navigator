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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Единый переключатель темы карты.
 * Тёмная — dark-matter (как сейчас).
 * Светлая — positron (белая, с серыми дорогами).
 * Оба стиля CartoCDN бесплатны, без ключа.
 */
object ThemeManager {
    const val DARK_STYLE  = "https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json"
    const val LIGHT_STYLE = "https://basemaps.cartocdn.com/gl/positron-gl-style/style.json"

    private val _isDark = MutableStateFlow(true)
    val isDark: StateFlow<Boolean> = _isDark.asStateFlow()

    fun setDark(dark: Boolean) { _isDark.value = dark }
    fun toggle()               { _isDark.value = !_isDark.value }
    fun currentStyle(): String = if (_isDark.value) DARK_STYLE else LIGHT_STYLE
}
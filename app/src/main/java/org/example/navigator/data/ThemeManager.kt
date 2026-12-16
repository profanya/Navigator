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
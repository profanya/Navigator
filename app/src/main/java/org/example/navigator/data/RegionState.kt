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

/** Глобальное состояние скачивания карты региона. */
object RegionState {
    private val _downloading = MutableStateFlow(false)
    val downloading: StateFlow<Boolean> = _downloading

    private val _done = MutableStateFlow(0)
    val done: StateFlow<Int> = _done

    private val _total = MutableStateFlow(0)
    val total: StateFlow<Int> = _total

    private val _finished = MutableStateFlow(false)
    val finished: StateFlow<Boolean> = _finished

    @Volatile var cancelled: Boolean = false

    fun start(total: Int) {
        _total.value = total; _done.value = 0
        _downloading.value = true; _finished.value = false
        cancelled = false
    }
    fun progress(done: Int) { _done.value = done }
    fun finish() {
        _downloading.value = false; _finished.value = true
    }
    fun cancel() { cancelled = true; _downloading.value = false }
}

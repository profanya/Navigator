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
package org.example.navigator.data.offline

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object OfflineState {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _done = MutableStateFlow(0)
    val done: StateFlow<Int> = _done.asStateFlow()

    private val _total = MutableStateFlow(0)
    val total: StateFlow<Int> = _total.asStateFlow()

    private val _phase = MutableStateFlow("")
    val phase: StateFlow<String> = _phase.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _finished = MutableStateFlow(false)
    val finished: StateFlow<Boolean> = _finished.asStateFlow()

    @Volatile var cancelled = false
        private set

    fun start(total: Int) {
        _running.value = true; _done.value = 0; _total.value = total
        _phase.value = "Подготовка…"; _error.value = null; _finished.value = false
        cancelled = false
    }
    fun setPhase(p: String) { _phase.value = p }
    fun progress(d: Int) { _done.value = d }
    fun finish() { _running.value = false; _finished.value = true; _phase.value = "Готово" }
    fun fail(msg: String) { _running.value = false; _error.value = msg; _phase.value = "Ошибка" }
    fun cancel() { cancelled = true; _running.value = false; _phase.value = "Отменено" }
}
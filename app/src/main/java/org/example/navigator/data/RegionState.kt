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

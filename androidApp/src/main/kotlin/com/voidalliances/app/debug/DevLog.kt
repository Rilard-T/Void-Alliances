package com.voidalliances.app.debug

import android.util.Log
import com.voidalliances.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Лёгкий in-memory лог для отладки на устройстве.
 *
 * В debug-сборках сообщения сохраняются в кольцевой буфер и показываются
 * в [com.voidalliances.app.ui.DebugLogOverlay]. В release-сборках буфер не
 * заполняется, а вызовы просто уходят в системный `Log`.
 */
object DevLog {

    private const val CAPACITY = 200

    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    fun log(tag: String, message: String, level: String = "D") {
        Log.println(levelToPriority(level), tag, message)
        if (!BuildConfig.DEBUG) return
        val line = "${System.currentTimeMillis()} [$level] $tag: $message"
        _entries.value = (_entries.value + line).takeLast(CAPACITY)
    }

    fun debug(tag: String, message: String) = log(tag, message, "D")
    fun info(tag: String, message: String) = log(tag, message, "I")
    fun warn(tag: String, message: String) = log(tag, message, "W")
    fun error(tag: String, message: String) = log(tag, message, "E")

    fun clear() {
        _entries.value = emptyList()
    }

    private fun levelToPriority(level: String): Int = when (level) {
        "V" -> Log.VERBOSE
        "D" -> Log.DEBUG
        "I" -> Log.INFO
        "W" -> Log.WARN
        "E" -> Log.ERROR
        else -> Log.DEBUG
    }
}

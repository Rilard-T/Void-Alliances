package com.voidalliances.app.debug

import android.content.Context
import android.os.Build
import android.util.Log
import com.voidalliances.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Лёгкий in-memory лог + локальный перехватчик крашей для отладки на устройстве.
 *
 * Сообщения сохраняются в кольцевой буфер и показываются в [com.voidalliances.app.ui.DebugLogOverlay].
 * [V67a] `installCrashHandler` сохраняет стектрейс необработанного исключения и версию сборки
 * в локальный файл `last_crash.log` до передачи краша системе.
 */
object DevLog {

    private const val CAPACITY = 200
    private const val CRASH_FILE_NAME = "last_crash.log"
    private const val MAX_CRASH_BYTES = 32 * 1024

    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    private val _lastCrash = MutableStateFlow<String?>(null)
    val lastCrash: StateFlow<String?> = _lastCrash.asStateFlow()

    @Volatile
    private var crashFile: File? = null

    @Volatile
    private var handlerInstalled = false

    fun installCrashHandler(context: Context) {
        val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
        crashFile = file
        _lastCrash.value = readCrashFile(file)
        if (handlerInstalled) return
        synchronized(this) {
            if (handlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    writeCrashFile(file, thread, throwable)
                }
                previous?.uncaughtException(thread, throwable)
            }
            handlerInstalled = true
        }
    }

    fun log(tag: String, message: String, level: String = "D") {
        Log.println(levelToPriority(level), tag, message)
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$ts [$level] $tag: $message"
        _entries.value = (_entries.value + line).takeLast(CAPACITY)
    }

    fun debug(tag: String, message: String) = log(tag, message, "D")
    fun info(tag: String, message: String) = log(tag, message, "I")
    fun warn(tag: String, message: String) = log(tag, message, "W")
    fun error(tag: String, message: String) = log(tag, message, "E")

    fun clear() {
        _entries.value = emptyList()
    }

    fun clearAll() {
        _entries.value = emptyList()
        _lastCrash.value = null
        runCatching { crashFile?.delete() }
    }

    fun refreshCrashLog() {
        val file = crashFile ?: return
        _lastCrash.value = readCrashFile(file)
    }

    fun buildExportText(): String = buildString {
        appendLine("Void Alliances: Starlight v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        val crash = _lastCrash.value
        if (!crash.isNullOrBlank()) {
            appendLine()
            appendLine("=== LAST CRASH ===")
            appendLine(crash.trim())
        }
        val lines = _entries.value
        appendLine()
        appendLine("=== DEBUG LOG (${lines.size}) ===")
        if (lines.isEmpty()) {
            appendLine("(empty)")
        } else {
            lines.forEach { appendLine(it) }
        }
    }

    private fun writeCrashFile(file: File, thread: Thread, throwable: Throwable) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val text = buildString {
            appendLine("Time: $stamp")
            appendLine("Build: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / API ${Build.VERSION.SDK_INT}")
            appendLine("Thread: ${thread.name}")
            appendLine(sw.toString())
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        val trimmed = if (bytes.size > MAX_CRASH_BYTES) bytes.copyOf(MAX_CRASH_BYTES) else bytes
        file.parentFile?.mkdirs()
        file.writeBytes(trimmed)
    }

    private fun readCrashFile(file: File): String? = runCatching {
        if (!file.isFile || file.length() <= 0L) null else file.readText(Charsets.UTF_8).take(MAX_CRASH_BYTES)
    }.getOrNull()

    private fun levelToPriority(level: String): Int = when (level) {
        "V" -> Log.VERBOSE
        "D" -> Log.DEBUG
        "I" -> Log.INFO
        "W" -> Log.WARN
        "E" -> Log.ERROR
        else -> Log.DEBUG
    }
}

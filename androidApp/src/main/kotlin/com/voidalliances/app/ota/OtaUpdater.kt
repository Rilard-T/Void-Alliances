package com.voidalliances.app.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.debug.DevLog
import com.voidalliances.core.ota.Sha256
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Full-APK OTA phase shown on the cold-start splash bar. */
enum class ApkOtaPhase { IDLE, CHECKING, AVAILABLE, DOWNLOADING, DOWNLOADED, NONE, ERROR }

/** Everything the splash bar needs to render the APK update flow. */
data class ApkOtaState(
    val phase: ApkOtaPhase = ApkOtaPhase.IDLE,
    val versionName: String = "",
    val versionCode: Int = 0,
    val progress: Float = 0f,
    val detail: String? = null,
)

/** Published by the `publish-ota` job next to the rolling release APK. */
@Serializable
data class ApkOtaManifest(
    val versionCode: Int,
    val versionName: String = "",
    val commit: String = "",
    val apkUrl: String = "",
    val sha256: String = "",
    val size: Long = -1,
)

/**
 * Full game update: compares the installed `versionCode` with the rolling
 * release metadata, streams the signed APK with byte progress, verifies its
 * SHA-256 and hands it to the system installer through [FileProvider].
 *
 * Asset hot-patching stays in [OtaAssets]; this object only ships new code.
 * Every failure leaves the running APK untouched.
 */
object OtaUpdater {

    private const val TAG = "OtaUpdater"
    private const val CHECK_TIMEOUT_MS = 2_800L
    private const val CONNECT_TIMEOUT_MS = 2_500
    private const val READ_TIMEOUT_MS = 2_500
    private const val DOWNLOAD_CONNECT_TIMEOUT_MS = 10_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 60_000
    private const val MAX_METADATA_BYTES = 64L * 1024
    private const val MAX_APK_BYTES = 300L * 1024 * 1024
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val UPDATE_DIR = "ota_update"
    private const val APK_NAME = "void-alliances-starlight.apk"

    const val DEFAULT_VERSION_URL: String =
        "https://github.com/Rilard-T/Void-Alliances/releases/latest/download/version.json"

    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(ApkOtaState())
    val state: StateFlow<ApkOtaState> = _state.asStateFlow()

    private val mutex = Mutex()

    @Volatile private var appContext: Context? = null
    @Volatile private var manifest: ApkOtaManifest? = null
    @Volatile private var downloadedApk: File? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    fun versionUrl(): String {
        val built = runCatching { BuildConfig.OTA_VERSION_URL }.getOrDefault("")
        return built.ifBlank { DEFAULT_VERSION_URL }
    }

    /** Fire-and-forget check used by the splash; a hard 2.8 s budget. */
    fun checkForUpdates(scope: CoroutineScope) {
        scope.launch { check() }
    }

    suspend fun check(): ApkOtaState = mutex.withLock {
        if (appContext == null) return ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "OTA не инициализирован")
        _state.update { it.copy(phase = ApkOtaPhase.CHECKING, progress = 0f, detail = null) }

        val remote = withTimeoutOrNull(CHECK_TIMEOUT_MS) { runCatching { fetchManifest() }.getOrNull() }
        val result = when {
            remote == null -> ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "Нет сети")
            remote.versionCode > BuildConfig.VERSION_CODE && remote.apkUrl.isNotBlank() -> {
                manifest = remote
                ApkOtaState(
                    phase = ApkOtaPhase.AVAILABLE,
                    versionName = remote.versionName.ifBlank { remote.versionCode.toString() },
                    versionCode = remote.versionCode,
                )
            }
            else -> ApkOtaState(phase = ApkOtaPhase.NONE, versionCode = remote.versionCode)
        }
        _state.value = result
        DevLog.info(TAG, "APK OTA check: ${result.phase} remote=${remote?.versionCode ?: -1} local=${BuildConfig.VERSION_CODE}")
        result
    }

    fun startDownload(scope: CoroutineScope) {
        scope.launch { download() }
    }

    suspend fun download(): ApkOtaState = mutex.withLock {
        val context = appContext ?: return ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "OTA не инициализирован")
        val remote = manifest ?: return ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "Нет данных о версии")
        _state.update {
            it.copy(phase = ApkOtaPhase.DOWNLOADING, progress = 0f, detail = "Подключение…")
        }

        val target = File(File(context.filesDir, UPDATE_DIR), APK_NAME)
        val result = withContext(Dispatchers.IO) {
            runCatching { downloadApk(remote, target) }
        }
        val state = result.fold(
            onSuccess = {
                downloadedApk = target
                ApkOtaState(
                    phase = ApkOtaPhase.DOWNLOADED,
                    versionName = remote.versionName.ifBlank { remote.versionCode.toString() },
                    versionCode = remote.versionCode,
                    progress = 1f,
                )
            },
            onFailure = { error ->
                runCatching { if (target.exists()) target.delete() }
                DevLog.warn(TAG, "APK OTA download failed: $error")
                ApkOtaState(
                    phase = ApkOtaPhase.ERROR,
                    versionName = remote.versionName,
                    versionCode = remote.versionCode,
                    progress = 0f,
                    detail = error.message ?: "Ошибка загрузки",
                )
            },
        )
        _state.value = state
        state
    }

    /**
     * Starts the system installer. When this app may not install packages yet,
     * opens the per-source permission screen instead and keeps the ready APK.
     */
    fun install(context: Context) {
        val apk = downloadedApk
        if (apk == null || !apk.exists()) {
            _state.update { it.copy(phase = ApkOtaPhase.ERROR, detail = "APK не найден") }
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settings) }
                .onFailure { DevLog.warn(TAG, "Cannot open unknown-sources settings: $it") }
            _state.update { it.copy(detail = "Разрешите установку из этого источника") }
            return
        }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        }.getOrElse { error ->
            DevLog.warn(TAG, "FileProvider failed: $error")
            _state.update { it.copy(phase = ApkOtaPhase.ERROR, detail = "Не удалось открыть установщик") }
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { error ->
                DevLog.warn(TAG, "Installer launch failed: $error")
                _state.update { it.copy(phase = ApkOtaPhase.ERROR, detail = "Установщик недоступен") }
            }
    }

    private fun fetchManifest(): ApkOtaManifest {
        val url = versionUrl()
        val text = readText(url)
        val remote = json.decodeFromString(ApkOtaManifest.serializer(), text)
        if (remote.versionCode <= 0) error("некорректный versionCode")
        return remote
    }

    private fun readText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "VoidAlliances-OTA/2")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                val out = java.io.ByteArrayOutputStream()
                while (out.size() < MAX_METADATA_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
                if (out.size() == 0) error("пустые метаданные")
                return out.toString(Charsets.UTF_8.name())
            }
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun downloadApk(remote: ApkOtaManifest, target: File) {
        target.parentFile?.mkdirs()
        val connection = (URL(remote.apkUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = DOWNLOAD_CONNECT_TIMEOUT_MS
            readTimeout = DOWNLOAD_READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "VoidAlliances-OTA/2")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("APK: HTTP $code")
            val declared = connection.contentLengthLong.takeIf { it > 0 } ?: remote.size
            if (declared > MAX_APK_BYTES) error("APK больше лимита")
            var total = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_APK_BYTES) error("APK больше лимита")
                        output.write(buffer, 0, read)
                        val fraction = if (declared > 0) (total.toFloat() / declared).coerceIn(0f, 1f) else 0f
                        _state.update {
                            val percent = (fraction * 100f).toInt()
                            it.copy(progress = fraction, detail = "Загрузка · $percent%")
                        }
                    }
                    output.flush()
                }
            }
            if (declared > 0 && total != declared) error("получено $total байт из $declared")
            val expected = Sha256.normalize(remote.sha256)
            if (expected != null) {
                val actual = Sha256.of(target) ?: error("не удалось вычислить SHA-256")
                if (actual != expected) error("SHA-256 не совпадает")
            }
            DevLog.info(TAG, "APK downloaded: bytes=$total, sha256=${remote.sha256}")
        } finally {
            runCatching { connection.disconnect() }
        }
    }
}

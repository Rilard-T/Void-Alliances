package com.voidalliances.app.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.debug.DevLog
import com.voidalliances.core.ota.Sha256
import kotlinx.coroutines.CancellationException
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** Full-APK OTA phase shown on the cold-start splash bar. */
enum class ApkOtaPhase { IDLE, CHECKING, AVAILABLE, DOWNLOADING, DOWNLOADED, NONE, ERROR }

/** Everything the splash bar needs to render the APK update flow. */
data class ApkOtaState(
    val phase: ApkOtaPhase = ApkOtaPhase.IDLE,
    val versionName: String = "",
    val versionCode: Int = 0,
    val progress: Float = 0f,
    val detail: String? = null,
    /**
     * Новая сборка подтверждена (`version.json` прочитан и версия выше).
     * Пока флаг стоит, стартовый гейт нельзя закрыть: `ERROR` после такого
     * подтверждения — это сбой загрузки, а не «нет сети», и вход блокируется.
     */
    val updateConfirmed: Boolean = false,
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

/** A check or download failure with a reason that is safe to show on screen. */
private class OtaFailure(message: String) : Exception(message)

/**
 * Full game update: compares the installed `versionCode` (and the commit hash
 * when both sides expose one) with the rolling release metadata, streams the
 * signed APK with byte progress, verifies its SHA-256 and hands it to the system
 * installer through [FileProvider].
 *
 * Asset hot-patching stays in [OtaAssets]; this object only ships new code.
 * Every failure leaves the running APK untouched.
 */
object OtaUpdater {

    private const val TAG = "OtaUpdater"

    /**
     * Budget for one metadata check. GitHub answers through a 302 redirect to
     * `objects.githubusercontent.com`, so the mobile network needs more than the
     * old 2.8 s: 5 s total with 4 s connect/read.
     */
    private const val CHECK_TIMEOUT_MS = 9_000L
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val CHECK_ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 900L
    private const val DOWNLOAD_CONNECT_TIMEOUT_MS = 15_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 60_000
    private const val MAX_REDIRECTS = 5
    private const val MAX_METADATA_BYTES = 64L * 1024
    private const val MAX_APK_BYTES = 300L * 1024 * 1024
    private const val APK_MIME = "application/vnd.android.package-archive"
    // [V27-10] Временный APK живёт в кэше: система может удалить его сама,
    // а сейв игрока в `filesDir` остаётся нетронутым. Один файл на всё
    // обновление перезаписывается, копии не накапливаются.
    private const val UPDATE_DIR = "ota_updates"
    /** Прежнее место загрузки (`filesDir/ota_update`): чистится на старте. */
    private const val LEGACY_UPDATE_DIR = "ota_update"
    private const val APK_NAME = "void-alliances-starlight.apk"
    private const val USER_AGENT = "VoidAlliances-OTA/2"

    /** Pinned to the rolling release tag: same URL the workflow uploads to. */
    const val DEFAULT_VERSION_URL: String =
        "https://github.com/Rilard-T/Void-Alliances/releases/download/latest/version.json"

    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(ApkOtaState())
    val state: StateFlow<ApkOtaState> = _state.asStateFlow()

    private val mutex = Mutex()

    @Volatile private var appContext: Context? = null
    @Volatile private var manifest: ApkOtaManifest? = null
    @Volatile private var downloadedApk: File? = null

    fun initialize(context: Context) {
        val app = context.applicationContext
        appContext = app
        // [V27-10] Стартовая уборка: установленный APK уже новее любого
        // скачанного файла, поэтому временные копии не нужны. Сейв игрока и
        // кэш 3D-ассетов лежат в других каталогах и не затрагиваются.
        runCatching { cleanupStaleApks(app) }
            .onFailure { DevLog.warn(TAG, "OTA cleanup failed: $it") }
    }

    /**
     * Удаляет скачанные `.apk` из `cacheDir/ota_updates` и старый каталог
     * `filesDir/ota_update`. Файл обновления нужен только до установки:
     * после перезапуска он всегда устарел.
     */
    private fun cleanupStaleApks(context: Context) {
        downloadedApk = null
        // Любой `.apk` в этих каталогах уже устарел: файл нужен только до установки.
        File(context.cacheDir, UPDATE_DIR).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }
            ?.forEach { runCatching { it.delete() } }
        val legacy = File(context.filesDir, LEGACY_UPDATE_DIR)
        legacy.listFiles()?.forEach { file -> runCatching { file.delete() } }
        runCatching { legacy.delete() }
    }

    /**
     * [V23-02] Адреса метаданных: сборка и второй layout релиза
     * (`releases/download/latest/...` ↔ `releases/latest/download/...`).
     * Если файла нет по одному адресу, проверка пробует второй.
     */
    fun versionUrls(): List<String> {
        val url = runCatching { BuildConfig.OTA_VERSION_URL }
            .getOrDefault("")
            .trim()
            .ifEmpty { DEFAULT_VERSION_URL }
        return listOf(
            url,
            url.replace("/releases/download/latest/", "/releases/latest/download/"),
        ).distinct()
    }

    fun versionUrl(): String = versionUrls().first()

    /** Short commit of this build, or null for a local build without a SHA. */
    fun localCommit(): String? =
        runCatching { BuildConfig.GIT_SHA }
            .getOrNull()
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() && it != "local" }
            ?.take(7)

    /** One-line build label for the Settings diagnostics block. */
    fun localBuildLabel(): String {
        val code = runCatching { BuildConfig.VERSION_CODE }.getOrDefault(0)
        val name = runCatching { BuildConfig.VERSION_NAME }.getOrDefault("?")
        val commit = localCommit() ?: "local"
        return "$name ($code) · $commit"
    }

    /** Fire-and-forget check used by the splash; a hard [CHECK_TIMEOUT_MS] budget. */
    fun checkForUpdates(scope: CoroutineScope) {
        scope.launch { check() }
    }

    suspend fun check(): ApkOtaState = mutex.withLock {
        if (appContext == null) {
            return@withLock publish(ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "OTA не инициализирован"))
        }
        // [V34-06] Подтверждённое обновление переживает повторную проверку:
        // сбой version.json не открывает вход в игру.
        val previous = _state.value
        val keepGate = previous.updateConfirmed || manifest != null
        _state.value = ApkOtaState(phase = ApkOtaPhase.CHECKING, detail = versionUrl())

        val result = try {
            // Network must leave the main thread: the splash scope runs on Main,
            // and a blocking socket there throws NetworkOnMainThreadException.
            val remote = withContext(Dispatchers.IO) { fetchManifestWithRetries() }
            decide(remote)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            // Причина и адрес видны сразу: таймаут, DNS, HTTP-код или JSON.
            val reason = "${describe(error)} · ${versionUrl()}"
            DevLog.warn(TAG, "APK OTA check failed: $reason")
            ApkOtaState(
                phase = ApkOtaPhase.ERROR,
                versionName = previous.versionName,
                versionCode = previous.versionCode,
                detail = reason,
                updateConfirmed = keepGate,
            )
        }
        DevLog.info(
            TAG,
            "APK OTA check: ${result.phase} remote=${result.versionCode} local=${BuildConfig.VERSION_CODE} (${result.detail ?: "-"})",
        )
        publish(result)
    }

    fun startDownload(scope: CoroutineScope) {
        scope.launch { download() }
    }

    /**
     * `ПОВТОРИТЬ` на стартовом гейте: если версия уже найдена, повторяем
     * загрузку, иначе заново проверяем `version.json`.
     */
    fun retry(scope: CoroutineScope) {
        scope.launch { if (manifest != null) download() else check() }
    }

    suspend fun download(): ApkOtaState = mutex.withLock {
        val context = appContext
            ?: return@withLock publish(ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "OTA не инициализирован"))
        val remote = manifest
            ?: return@withLock publish(ApkOtaState(phase = ApkOtaPhase.ERROR, detail = "Нет данных о версии"))
        _state.update {
            it.copy(phase = ApkOtaPhase.DOWNLOADING, progress = 0f, detail = "Подключение…")
        }

        val target = File(File(context.cacheDir, UPDATE_DIR), APK_NAME)
        val result = try {
            // Один файл на обновление: прошлая попытка перезаписывается.
            runCatching { if (target.exists()) target.delete() }
            withContext(Dispatchers.IO) { downloadApk(remote, target) }
            downloadedApk = target
            ApkOtaState(
                phase = ApkOtaPhase.DOWNLOADED,
                versionName = remote.versionName.ifBlank { remote.versionCode.toString() },
                versionCode = remote.versionCode,
                progress = 1f,
                detail = "SHA-256 подтверждён",
                // Сбой установщика после готового APK — тоже гейт, а не вход.
                updateConfirmed = true,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            runCatching { if (target.exists()) target.delete() }
            val reason = describe(error)
            DevLog.warn(TAG, "APK OTA download failed: $reason")
            ApkOtaState(
                phase = ApkOtaPhase.ERROR,
                versionName = remote.versionName,
                versionCode = remote.versionCode,
                progress = 0f,
                detail = reason,
                // Обновление уже найдено: сбой загрузки не открывает вход в игру.
                updateConfirmed = true,
            )
        }
        publish(result)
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

    private fun publish(state: ApkOtaState): ApkOtaState {
        _state.value = state
        return state
    }

    /**
     * A newer build is either a higher `versionCode` or the same `versionCode`
     * with a different commit (a CI re-run keeps the run number but changes the
     * SHA, so the old build would never see the new one otherwise).
     */
    private fun decide(remote: ApkOtaManifest): ApkOtaState {
        val remoteName = remote.versionName.ifBlank { remote.versionCode.toString() }
        val localCode = BuildConfig.VERSION_CODE
        val localCommit = localCommit()
        val remoteCommit = remote.commit.trim().lowercase().take(7)
        val higherCode = remote.versionCode > localCode
        val sameCodeOtherCommit = remote.versionCode == localCode &&
            localCommit != null &&
            remoteCommit.isNotBlank() &&
            remoteCommit != localCommit

        if (!higherCode && !sameCodeOtherCommit) {
            manifest = null
            val why = when {
                remote.versionCode < localCode ->
                    "удалённая сборка старше: local $localCode > remote ${remote.versionCode}"
                localCommit == null ->
                    "versionCode $localCode = ${remote.versionCode}, commit локальной сборки неизвестен"
                remoteCommit.isBlank() ->
                    "versionCode $localCode = ${remote.versionCode}, в version.json нет commit"
                else ->
                    "versionCode $localCode = ${remote.versionCode} · commit ${localCommit} = $remoteCommit"
            }
            return ApkOtaState(
                phase = ApkOtaPhase.NONE,
                versionName = remoteName,
                versionCode = remote.versionCode,
                detail = "Совпадение версии: $why",
            )
        }
        if (remote.apkUrl.isBlank()) throw OtaFailure("в version.json пустой apkUrl")
        if (Sha256.normalize(remote.sha256) == null) throw OtaFailure("в version.json нет корректного sha256")
        manifest = remote
        val why = if (higherCode) {
            "versionCode $localCode → ${remote.versionCode}"
        } else {
            "тот же versionCode ${remote.versionCode}, новый commit $remoteCommit"
        }
        return ApkOtaState(
            phase = ApkOtaPhase.AVAILABLE,
            versionName = remoteName,
            versionCode = remote.versionCode,
            detail = "Новая сборка: $why",
            updateConfirmed = true,
        )
    }

    /**
     * [V23-02] Две попытки проверки: на холодном старте сеть ещё поднимается,
     * и один `UnknownHostException` раньше выглядел как глухая ошибка связи.
     * Повтор идёт только при сетевой ошибке — на HTTP 404 и на разбор JSON
     * он не поможет.
     */
    private fun fetchManifestWithRetries(): ApkOtaManifest {
        val startedAt = System.currentTimeMillis()
        var last: Throwable = OtaFailure("проверка не выполнена")
        for (attempt in 1..CHECK_ATTEMPTS) {
            val spent = System.currentTimeMillis() - startedAt
            if (spent >= CHECK_TIMEOUT_MS) {
                throw OtaFailure("таймаут проверки (${CHECK_TIMEOUT_MS / 1000} с)")
            }
            try {
                return fetchManifest()
            } catch (error: Throwable) {
                last = error
                if (!isRetryable(error)) throw error
                DevLog.warn(TAG, "check attempt $attempt failed: ${describe(error)}")
            }
            if (attempt < CHECK_ATTEMPTS) Thread.sleep(RETRY_DELAY_MS)
        }
        throw last
    }

    /** Сетевые сбои имеют смысл повторить, а HTTP 4xx и JSON — нет. */
    private fun isRetryable(error: Throwable): Boolean {
        if (error is UnknownHostException || error is SocketTimeoutException) return true
        if (error is java.io.IOException) return true
        val message = error.message.orEmpty()
        return error is OtaFailure && !message.contains("HTTP 4") && !message.contains("не разобран")
    }

    /** Метаданные: первый адрес, при 404/403 — второй layout релиза. */
    private fun fetchManifest(): ApkOtaManifest {
        var lastError: Throwable? = null
        for (url in versionUrls()) {
            try {
                return fetchManifestAt(url)
            } catch (error: OtaFailure) {
                if (!isMissingMetadata(error)) throw error
                DevLog.warn(TAG, "version.json нет по адресу $url: ${error.message}")
                lastError = error
            }
        }
        throw lastError ?: OtaFailure("version.json: неизвестная ошибка")
    }

    private fun isMissingMetadata(error: OtaFailure): Boolean {
        val message = error.message.orEmpty()
        return message.contains("HTTP 404") || message.contains("HTTP 403")
    }

    private fun fetchManifestAt(url: String): ApkOtaManifest {
        val connection = openFollowingRedirects(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS, "version.json")
        val text = try {
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                val out = java.io.ByteArrayOutputStream()
                while (out.size() < MAX_METADATA_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
                if (out.size() == 0) throw OtaFailure("version.json пустой")
                out.toString(Charsets.UTF_8.name())
            }
        } finally {
            runCatching { connection.disconnect() }
        }
        val remote = try {
            json.decodeFromString(ApkOtaManifest.serializer(), text)
        } catch (error: Exception) {
            throw OtaFailure("version.json не разобран: ${error.message ?: "ошибка JSON"}")
        }
        if (remote.versionCode <= 0) throw OtaFailure("в version.json некорректный versionCode")
        return remote
    }

    private fun downloadApk(remote: ApkOtaManifest, target: File) {
        target.parentFile?.mkdirs()
        val connection = openFollowingRedirects(
            remote.apkUrl,
            DOWNLOAD_CONNECT_TIMEOUT_MS,
            DOWNLOAD_READ_TIMEOUT_MS,
            "APK",
        )
        try {
            val declared = connection.contentLengthLong.takeIf { it > 0 } ?: remote.size
            if (declared > MAX_APK_BYTES) throw OtaFailure("APK больше лимита (${declared} Б)")
            var total = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_APK_BYTES) throw OtaFailure("APK больше лимита")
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
            if (declared > 0 && total != declared) {
                throw OtaFailure("размер APK не совпадает: получено $total Б из $declared Б")
            }
            val expected = Sha256.normalize(remote.sha256)
                ?: throw OtaFailure("в version.json нет корректного sha256")
            val actual = Sha256.of(target) ?: throw OtaFailure("не удалось вычислить SHA-256")
            if (actual != expected) {
                throw OtaFailure(
                    "SHA-256 не совпадает: ожидалось ${expected.take(12)}…, получено ${actual.take(12)}…",
                )
            }
            DevLog.info(TAG, "APK downloaded: bytes=$total, sha256=$expected")
        } catch (error: java.io.IOException) {
            throw OtaFailure(describe(error).let { "загрузка APK: $it" })
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    /**
     * Opens [url] and follows HTTP redirects by hand (GitHub Releases answers with
     * a 302 to `objects.githubusercontent.com`). Manual hops also let us report
     * the real status code and a missing `Location` header.
     */
    private fun openFollowingRedirects(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        purpose: String,
    ): HttpURLConnection {
        var current = try {
            URL(url)
        } catch (error: Exception) {
            throw OtaFailure("$purpose: некорректный URL")
        }
        repeat(MAX_REDIRECTS) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                // Follow every hop ourselves so a cross-host redirect cannot fail.
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", USER_AGENT)
                // Кэш не должен отдавать старый 404 вместо свежего version.json.
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
            }
            val code = try {
                connection.responseCode
            } catch (error: Throwable) {
                runCatching { connection.disconnect() }
                throw error
            }
            if (code in 200..299) return connection
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                runCatching { connection.disconnect() }
                if (location.isNullOrBlank()) throw OtaFailure("$purpose: HTTP $code без Location")
                current = try {
                    URL(current, location)
                } catch (error: Exception) {
                    throw OtaFailure("$purpose: некорректный редирект")
                }
                return@repeat
            }
            runCatching { connection.errorStream?.close() }
            runCatching { connection.disconnect() }
            if (code == 404) throw OtaFailure("$purpose: HTTP 404 — файла нет в релизе latest")
            throw OtaFailure("$purpose: HTTP $code")
        }
        throw OtaFailure("$purpose: больше $MAX_REDIRECTS редиректов")
    }

    /** Turns an exception into a short reason for the Settings dialog. */
    private fun describe(error: Throwable): String = when (error) {
        is OtaFailure -> error.message ?: "ошибка"
        is SocketTimeoutException -> "таймаут сети (${READ_TIMEOUT_MS / 1000} с)"
        is UnknownHostException -> "нет сети: DNS не отвечает"
        is SecurityException -> "нет разрешения INTERNET"
        is java.io.IOException -> "сеть: ${error.message ?: error::class.simpleName}"
        else -> error.message ?: error::class.simpleName ?: "неизвестная ошибка"
    }
}

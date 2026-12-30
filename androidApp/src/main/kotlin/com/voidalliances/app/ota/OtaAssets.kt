package com.voidalliances.app.ota

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.render.AssetDataCache
import com.voidalliances.app.render.OtaAssetSource
import com.voidalliances.core.ota.OtaAssetCache
import com.voidalliances.core.ota.OtaCacheStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/** What the OTA block in the settings screen is currently doing. */
enum class OtaPhase { IDLE, CHECKING, DOWNLOADING, VERIFYING, UP_TO_DATE, UPDATED, FAILED, CLEARED, SKIPPED }

/** Everything the settings UI needs, refreshed from the cache and the downloader. */
data class OtaUiState(
    val manifestUrl: String = "",
    val version: Int = 0,
    val revision: String = "",
    val storedAssets: Int = 0,
    val declaredAssets: Int = 0,
    val storedBytes: Long = 0,
    val busy: Boolean = false,
    val phase: OtaPhase = OtaPhase.IDLE,
    val detail: String? = null,
    val progress: Float? = null,
    val filesCompleted: Int = 0,
    val filesTotal: Int = 0,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val currentAsset: String? = null,
) {
    val cacheEmpty: Boolean get() = version == 0 || storedAssets == 0
}

/**
 * Process-wide entry point for over-the-air 2D assets.
 *
 * The APK keeps shipping its textures/bridges; a validated cache in
 * `filesDir/ota_assets` shadows them file by file. Nothing here touches the UI
 * thread: manifest fetch and downloads run on [Dispatchers.IO] with timeouts,
 * and every failure simply leaves the bundled assets (or the previous valid
 * cache) in place.
 *
 * Renderers read through [AssetDataCache], which owns the CPU bitmap cache and
 * asks this object for a cached stream first.
 */
object OtaAssets : OtaAssetSource {

    private const val TAG = "OtaAssets"
    private const val PREFS = "ota_assets"
    private const val KEY_MANIFEST_URL = "manifest_url"

    /**
     * Placeholder manifest location. Point it at GitHub Releases, a CDN or any
     * static host; it can be overridden per build with the `otaManifestUrl`
     * Gradle property / `OTA_MANIFEST_URL` env var, or at runtime through
     * [setManifestUrl] (persisted in SharedPreferences).
     */
    const val DEFAULT_MANIFEST_URL: String =
        "https://github.com/Rilard-T/Void-Alliances/releases/latest/download/ota-manifest.json"

    private val _state = MutableStateFlow(OtaUiState())
    val state: StateFlow<OtaUiState> = _state.asStateFlow()

    private val syncMutex = Mutex()
    private val bridgeBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val statsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var cache: OtaAssetCache? = null

    @Volatile private var appContext: Context? = null

    @Volatile private var bridgeGeneration: Long = -1L

    /** Idempotent; safe to call from every entry point. */
    fun initialize(context: Context) {
        if (cache != null) return
        synchronized(this) {
            if (cache != null) return
            val app = context.applicationContext
            appContext = app
            cache = OtaAssetCache(File(app.filesDir, ASSET_DIR))
            AssetDataCache.installOtaSource(this)
            statsScope.launch { refreshStats(manifestUrl(app)) }
        }
    }

    /** Cached stream for [assetPath], or null to let the APK asset win. */
    override fun open(assetPath: String): InputStream? =
        runCatching { cache?.openStream(assetPath) }.getOrNull()

    /** Verified cached bytes (used for JSON content configs). */
    fun readCachedBytes(assetPath: String): ByteArray? =
        runCatching { cache?.readBytes(assetPath) }.getOrNull()

    /** Verified cached text config, or null when it is absent/not yet downloaded. */
    fun readCachedText(assetPath: String): String? =
        readCachedBytes(assetPath)?.decodeToString()

    /**
     * `bridges/bridge_<faction>.png` from the cache, decoded once per cache
     * generation. Null means "draw the APK drawable instead".
     */
    fun bridgeBitmap(factionKey: String): Bitmap? {
        val current = cache ?: return null
        synchronized(bridgeBitmaps) {
            if (bridgeGeneration != AssetDataCache.otaGeneration) {
                clearBridgeBitmapsLocked()
                bridgeGeneration = AssetDataCache.otaGeneration
            }
            bridgeBitmaps[factionKey]?.takeIf { !it.isRecycled }?.let { return it }
            val file = runCatching { current.verifiedFile("bridges/bridge_$factionKey.png") }.getOrNull()
                ?: return null
            val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                ?: return null
            bridgeBitmaps[factionKey] = bitmap
            return bitmap
        }
    }

    fun manifestUrl(context: Context): String {
        val override = runCatching {
            prefs(context).getString(KEY_MANIFEST_URL, null)
        }.getOrNull()
        if (!override.isNullOrBlank()) return override
        val built = runCatching { BuildConfig.OTA_MANIFEST_URL }.getOrDefault("")
        return built.ifBlank { DEFAULT_MANIFEST_URL }
    }

    /** Stores a custom manifest URL; blank restores the build default. */
    fun setManifestUrl(context: Context, url: String) {
        val normalized = url.trim()
        runCatching {
            prefs(context).edit().apply {
                if (normalized.isEmpty()) remove(KEY_MANIFEST_URL) else putString(KEY_MANIFEST_URL, normalized)
            }.apply()
        }
        _state.update { it.copy(manifestUrl = manifestUrl(context)) }
    }

    /** Fire-and-forget background check used at startup and by the settings button. */
    fun checkForUpdates(scope: CoroutineScope) {
        if (_state.value.cacheEmpty) {
            AssetDataCache.setInitialOtaSyncActive(true)
        }
        scope.launch { syncNow() }
    }

    /** Downloads pending assets; safe to call concurrently (serialised by a mutex). */
    suspend fun syncNow(): OtaSyncResult = syncMutex.withLock {
        val context = appContext
        val cache = cache
        if (context == null || cache == null) {
            AssetDataCache.setInitialOtaSyncActive(false)
            return OtaSyncResult.Failed("OTA-кэш не инициализирован")
        }
        val initialSync = _state.value.cacheEmpty ||
            (runCatching { cache.stats().storedAssets }.getOrDefault(0) == 0)
        if (initialSync) {
            AssetDataCache.setInitialOtaSyncActive(true)
        }
        try {
        val url = manifestUrl(context)
        _state.update {
            it.copy(
                manifestUrl = url,
                busy = true,
                phase = OtaPhase.CHECKING,
                detail = "Проверка манифеста…",
                progress = null,
                filesCompleted = 0,
                filesTotal = 0,
                downloadedBytes = 0,
                totalBytes = 0,
                currentAsset = null,
            )
        }

        val result = runCatching {
            OtaDownloader(cache, url).sync { progress ->
                _state.update { current ->
                    current.copy(
                        phase = OtaPhase.DOWNLOADING,
                        progress = progress.fraction,
                        filesCompleted = progress.completed,
                        filesTotal = progress.total,
                        downloadedBytes = progress.downloadedBytes,
                        totalBytes = progress.totalBytes,
                        currentAsset = progress.currentAsset,
                        detail = progress.currentAsset?.let { path ->
                            "Загрузка ${progress.completed.coerceAtLeast(1)}/${progress.total.coerceAtLeast(1)}: $path"
                        } ?: "Загрузка ${progress.completed}/${progress.total}",
                    )
                }
            }
        }.getOrElse { error ->
                            DevLog.warn(TAG, "OTA sync failed: $error")
            OtaSyncResult.Failed(error.message ?: "ошибка загрузки")
        }

        when (result) {
            is OtaSyncResult.Updated -> {
                onCacheChanged()
                _state.update {
                    it.copy(
                        busy = false,
                        phase = OtaPhase.UPDATED,
                        detail = "Обновлено: ревизия ${result.version}, файлов ${result.downloaded}; " +
                            "скачано ${result.bytes} из ${it.totalBytes.coerceAtLeast(result.bytes)} байт; SHA-256 OK",
                        progress = 1f,
                        filesCompleted = it.filesTotal,
                        downloadedBytes = result.bytes,
                        totalBytes = it.totalBytes.coerceAtLeast(result.bytes),
                        currentAsset = null,
                    )
                }
            }
            is OtaSyncResult.UpToDate -> _state.update {
                it.copy(
                    busy = false,
                    phase = OtaPhase.UP_TO_DATE,
                    detail = "Кэш актуален: ревизия ${result.version}",
                    progress = 1f,
                    currentAsset = null,
                )
            }
            is OtaSyncResult.Failed -> _state.update {
                it.copy(
                    busy = false,
                    phase = OtaPhase.FAILED,
                    detail = result.message,
                    progress = it.progress,
                    currentAsset = it.currentAsset,
                )
            }
        }
        refreshStats(url)
        result
        } finally {
            AssetDataCache.setInitialOtaSyncActive(false)
        }
    }

    /** Drops every downloaded asset and goes back to the bundled APK set. */
    fun resetCache(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val cache = cache ?: return@launch
            val error = runCatching { cache.reset() }.exceptionOrNull()
            if (error == null) {
                onCacheChanged()
                _state.update {
                    it.copy(
                        busy = false,
                        phase = OtaPhase.CLEARED,
                        detail = "Кэш очищен: используются встроенные ассеты",
                        progress = null,
                    )
                }
                appContext?.let { refreshStats(manifestUrl(it)) }
            } else {
                _state.update {
                    it.copy(busy = false, phase = OtaPhase.FAILED, detail = "Не удалось очистить кэш")
                }
                DevLog.warn(TAG, "OTA reset failed: $error")
            }
        }
    }

    /** Re-reads cache metadata (version, file count, size) into [state]. */
    suspend fun refresh() {
        val context = appContext ?: return
        refreshStats(manifestUrl(context))
    }

    private fun clearBridgeBitmapsLocked() {
        bridgeBitmaps.values.forEach { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        bridgeBitmaps.clear()
    }

    private suspend fun onCacheChanged() {
        // Bitmaps and GL textures are rebuilt lazily on the GL thread.
        AssetDataCache.notifyOtaChanged()
        synchronized(bridgeBitmaps) {
            clearBridgeBitmapsLocked()
            bridgeGeneration = AssetDataCache.otaGeneration
        }
    }

    private suspend fun refreshStats(url: String) {
        val stats = withContext(Dispatchers.IO) {
            runCatching { cache?.stats() }.getOrNull() ?: OtaCacheStats()
        }
        _state.update { current ->
            current.copy(
                manifestUrl = url,
                version = stats.version,
                revision = stats.revision,
                storedAssets = stats.storedAssets,
                declaredAssets = stats.declaredAssets,
                storedBytes = stats.storedBytes,
            )
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    const val ASSET_DIR = "ota_assets"
}

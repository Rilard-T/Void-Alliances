package com.voidalliances.app.ui

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.notifications.AttackNotificationScheduler
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import com.voidalliances.app.render.AssetDataCache
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.core.model.GameState
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.LocalGameServer
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // [V65h-1] Независимый IO-контур автосейва: не отменяется Compose-композицией
    // при сворачивании/перезапуске, гарантируя сброс атак, боёв и офлайн-догона на диск.
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveFileLock = Any()

    private lateinit var storageFile: File
    private var authoritativeServer: LocalAuthoritativeServer? = null
    private var gameTransport: LocalServerTransport? = null
    // [V67d] Единый 1000-мс источник серверного тика (живёт строго между onResume и onPause).
    private var autoTickScope: CoroutineScope? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // [V52] Фиксируем ландшафт до отрисовки первого кадра Compose: системный
        // сплэш и Key Art не мелькают портретной ориентацией при запуске.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        // [V67a] Устанавливаем лёгкий перехватчик крашей до инициализации сцен и рендера.
        DevLog.installCrashHandler(applicationContext)
        DevLog.info("App", "Start v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) API ${Build.VERSION.SDK_INT}")
        // Installs the OTA lookup before any texture is decoded, then checks for a
        // newer asset pack in the background. Offline simply keeps the APK set.
        OtaAssets.initialize(applicationContext)
        OtaUpdater.initialize(applicationContext)
        PlanetLightSettings.load(applicationContext)
        preloadScope.launch { TacticalAudioEngine.initialize() }
        OtaAssets.checkForUpdates(preloadScope)
        AssetDataCache.preloadAllAsync(applicationContext.assets, preloadScope)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        storageFile = File(filesDir, "void_alliances_save.json")
        val authoritative = LocalAuthoritativeServer(storageFile = storageFile)
        val playerId = authoritative.state.value.player.id
        // Приложение работает с локальным сервером без бэкенда: админ-команды
        // (ускорение времени, выдача ресурсов) должны работать в любом билде.
        val server = LocalGameServer(authoritative, adminEnabled = true, playerId = playerId)
        val transport = LocalServerTransport(server, playerId = playerId)
        authoritativeServer = authoritative
        gameTransport = transport

        // [V65h-1] Сразу закрепляем результат офлайн-догона и следим за ключевыми
        // мутациями (отправка/прибытие флотов, завершённые бои), форсированно
        // сбрасывая снимок в независимом `saveScope` с fsync.
        saveScope.launch {
            persistSnapshotAtomic(authoritative.state.value)
            var lastFleetsSig = fleetsSignature(authoritative.state.value)
            var lastBattlesCount = authoritative.state.value.battleReports.size
            authoritative.state.collect { snapshot ->
                val fleetsSig = fleetsSignature(snapshot)
                val battlesCount = snapshot.battleReports.size
                if (fleetsSig != lastFleetsSig || battlesCount != lastBattlesCount) {
                    lastFleetsSig = fleetsSig
                    lastBattlesCount = battlesCount
                    persistSnapshotAtomic(snapshot)
                }
            }
        }

        setContent {
            VoidAlliancesApp(game = transport)
        }
    }

    override fun onResume() {
        super.onResume()
        startAutoTickLoop()
    }

    override fun onPause() {
        stopAutoTickLoop()
        flushSaveSync()
        super.onPause()
    }

    override fun onStop() {
        stopAutoTickLoop()
        flushSaveSync()
        super.onStop()
    }

    override fun onDestroy() {
        stopAutoTickLoop()
        flushSaveSync()
        TacticalAudioEngine.release()
        preloadScope.cancel()
        saveScope.cancel()
        super.onDestroy()
    }

    private fun startAutoTickLoop() {
        val authoritative = authoritativeServer ?: return
        if (autoTickScope != null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        autoTickScope = scope
        authoritative.startAutoTick(scope, intervalMs = 1_000L)
    }

    private fun stopAutoTickLoop() {
        autoTickScope?.cancel()
        autoTickScope = null
    }

    /**
     * [V65h-1] Гарантированный синхронный сброс состояния на диск при `onPause` / `onStop`:
     * сначала коротко догоняем тик сервера (чтобы незафиксированный бой/прибытие
     * успели завершиться под mutex), затем атомарно пишем JSON через `.tmp` + `fd.sync()`.
     */
    private fun flushSaveSync() {
        val authoritative = authoritativeServer ?: return
        runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(750L) {
                    authoritative.getPlayerState()
                    authoritative.flushPersist()
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Tick before save failed: ${err.message}")
        }
        persistSnapshotAtomic(authoritative.state.value)
        AttackNotificationScheduler.syncIncomingRaids(applicationContext, authoritative.state.value)
    }

    private fun persistSnapshotAtomic(snapshot: GameState) {
        if (!::storageFile.isInitialized) return
        synchronized(saveFileLock) {
            runCatching {
                storageFile.parentFile?.mkdirs()
                val encoded = LocalAuthoritativeServer.DEFAULT_JSON
                    .encodeToString(GameState.serializer(), snapshot)
                    .toByteArray(Charsets.UTF_8)
                val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
                FileOutputStream(tmp).use { fos ->
                    fos.write(encoded)
                    fos.flush()
                    fos.fd.sync()
                }
                if (!tmp.renameTo(storageFile)) {
                    // Фолбэк для ФС, где rename поверх существующего файла запрещён.
                    FileOutputStream(storageFile).use { fos ->
                        fos.write(encoded)
                        fos.flush()
                        fos.fd.sync()
                    }
                    tmp.delete()
                }
            }.onFailure { err ->
                Log.e(TAG, "Atomic save failed: ${err.message}")
            }
        }
    }

    private fun fleetsSignature(state: GameState): Int {
        var hash = state.fleets.size * 31
        state.fleets.forEach { m ->
            hash = hash * 31 + m.missionId.hashCode()
            hash = hash * 31 + m.status.ordinal
            hash = hash * 31 + m.arrivalTime.hashCode()
        }
        return hash
    }

    private companion object {
        const val TAG = "MainActivitySave"
    }
}

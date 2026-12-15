package com.voidalliances.app.ui

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import com.voidalliances.app.render.AssetDataCache
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.LocalGameServer
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // [V52] Фиксируем ландшафт до отрисовки первого кадра Compose: системный
        // сплэш и Key Art не мелькают портретной ориентацией при запуске.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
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
        val storageFile = File(filesDir, "void_alliances_save.json")
        setContent {
            val game = remember {
                val authoritative = LocalAuthoritativeServer(storageFile = storageFile)
                val playerId = authoritative.state.value.player.id
                // Приложение работает с локальным сервером без бэкенда: админ-команды
                // (ускорение времени, выдача ресурсов) должны работать в любом билде.
                val server = LocalGameServer(authoritative, adminEnabled = true, playerId = playerId)
                LocalServerTransport(server, playerId = playerId)
            }
            VoidAlliancesApp(game = game)
        }
    }

    override fun onDestroy() {
        TacticalAudioEngine.release()
        preloadScope.cancel()
        super.onDestroy()
    }
}

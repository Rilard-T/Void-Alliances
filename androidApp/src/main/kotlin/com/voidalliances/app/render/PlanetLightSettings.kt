package com.voidalliances.app.render

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live, process-wide lighting settings shared by every planet renderer.
 *
 * The renderer reads [preset] and [emissive] on each frame, so changing them
 * from the settings dialog or the quick switcher takes effect immediately
 * without recreating the GL surface.
 */
object PlanetLightSettings {

    enum class Preset { DAY, SIDE, NIGHT, AUTO }

    @Volatile var preset: Preset = Preset.SIDE
    @Volatile var emissive: Float = 1.0f

    // Graphics / interface / sound / vibration toggles (persisted alongside).
    @Volatile var graphicsQuality: Int = 1 // 0 low, 1 medium, 2 high
    @Volatile var showMarkers: Boolean = true
    @Volatile var effectsEnabled: Boolean = true
    @Volatile var soundEnabled: Boolean = true
    @Volatile var vibrationEnabled: Boolean = true

    // [V71b] Локальные Android-уведомления о входящем налёте/штурме.
    private val _attackNotificationsFlow = MutableStateFlow(false)
    val attackNotificationsFlow: StateFlow<Boolean> = _attackNotificationsFlow.asStateFlow()
    @Volatile var attackNotificationsEnabled: Boolean = false

    // [T1] Профиль производительности 3D-рендера: «Плавный» (60/30) или «Эконом» (30/20).
    const val RENDER_PROFILE_SMOOTH = 0
    const val RENDER_PROFILE_ECONOMY = 1
    @Volatile var renderProfile: Int = RENDER_PROFILE_SMOOTH

    // [V67a] QA-переключатель «Пауза орбит (3D)» в DEV MENU (по умолчанию выключен).
    @Volatile var pauseOrbits3D: Boolean = false

    // [V67c] Переключатель «Термо / FPS монитор» в DEV MENU (по умолчанию выключен — 0 нагрузки).
    private val _showThermalMonitorFlow = MutableStateFlow(false)
    val showThermalMonitorFlow: StateFlow<Boolean> = _showThermalMonitorFlow.asStateFlow()
    @Volatile var showThermalMonitor: Boolean = false
        private set

    fun setShowThermalMonitor(enabled: Boolean) {
        showThermalMonitor = enabled
        _showThermalMonitorFlow.value = enabled
        if (!enabled) {
            RenderTelemetry.resetFpsCounter()
        }
    }

    const val KEY_UI_THEME = "ui_theme"
    const val DEFAULT_UI_THEME = "BY_SPECIES"
    private val _uiThemeFlow = MutableStateFlow(DEFAULT_UI_THEME)
    val uiThemeFlow: StateFlow<String> = _uiThemeFlow.asStateFlow()
    @Volatile var uiTheme: String = DEFAULT_UI_THEME

    private const val PREFS = "va_settings"
    private const val KEY_PRESET = "light_preset"
    private const val KEY_EMISSIVE = "emissive"
    private const val KEY_GFX = "gfx_quality"
    private const val KEY_RENDER_PROFILE = "render_profile"
    const val KEY_MARKERS = "show_markers"
    const val KEY_EFFECTS = "effects"
    const val KEY_SOUND = "sound"
    const val KEY_VIBRO = "vibration"
    const val KEY_ATTACK_NOTIFICATIONS = "attack_notifications"

    fun load(context: Context) {
        val p = prefs(context)
        preset = runCatching { Preset.valueOf(p.getString(KEY_PRESET, Preset.SIDE.name) ?: Preset.SIDE.name) }
            .getOrDefault(Preset.SIDE)
        emissive = p.getFloat(KEY_EMISSIVE, 1.0f)
        graphicsQuality = p.getInt(KEY_GFX, 1)
        renderProfile = p.getInt(KEY_RENDER_PROFILE, RENDER_PROFILE_SMOOTH).coerceIn(0, 1)
        showMarkers = p.getBoolean(KEY_MARKERS, true)
        effectsEnabled = p.getBoolean(KEY_EFFECTS, true)
        soundEnabled = p.getBoolean(KEY_SOUND, true)
        vibrationEnabled = p.getBoolean(KEY_VIBRO, true)
        attackNotificationsEnabled = p.getBoolean(KEY_ATTACK_NOTIFICATIONS, false)
        _attackNotificationsFlow.value = attackNotificationsEnabled
        val savedTheme = p.getString(KEY_UI_THEME, DEFAULT_UI_THEME) ?: DEFAULT_UI_THEME
        uiTheme = savedTheme
        _uiThemeFlow.value = savedTheme
    }

    fun saveUiTheme(context: Context, value: String) {
        uiTheme = value
        _uiThemeFlow.value = value
        prefs(context).edit().putString(KEY_UI_THEME, value).apply()
    }

    fun savePreset(context: Context, value: Preset) {
        preset = value
        prefs(context).edit().putString(KEY_PRESET, value.name).apply()
    }

    fun saveEmissive(context: Context, value: Float) {
        val v = value.coerceIn(0f, 3f)
        emissive = v
        prefs(context).edit().putFloat(KEY_EMISSIVE, v).apply()
    }

    fun saveToggle(context: Context, key: String, value: Boolean) {
        when (key) {
            KEY_MARKERS -> showMarkers = value
            KEY_EFFECTS -> effectsEnabled = value
            KEY_SOUND -> soundEnabled = value
            KEY_VIBRO -> vibrationEnabled = value
            KEY_ATTACK_NOTIFICATIONS -> {
                attackNotificationsEnabled = value
                _attackNotificationsFlow.value = value
            }
        }
        prefs(context).edit().putBoolean(key, value).apply()
    }

    fun saveRenderProfile(context: Context, value: Int) {
        renderProfile = value.coerceIn(0, 1)
        prefs(context).edit().putInt(KEY_RENDER_PROFILE, renderProfile).apply()
    }

    fun saveGraphicsQuality(context: Context, value: Int) {
        graphicsQuality = value.coerceIn(0, 2)
        prefs(context).edit().putInt(KEY_GFX, graphicsQuality).apply()
    }

    fun lightDir(): FloatArray = when (preset) {
        Preset.DAY -> floatArrayOf(0.35f, 0.92f, 0.18f)
        Preset.SIDE -> floatArrayOf(0.857f, 0.302f, 0.415f)
        Preset.NIGHT -> floatArrayOf(-0.35f, 0.18f, -0.92f)
        Preset.AUTO -> floatArrayOf(0.857f, 0.302f, 0.415f)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/**
 * [V67c] Сверхлёгкая телеметрия 3D-рендера для встроенного `Термо / FPS монитора`.
 * При выключенном [PlanetLightSettings.showThermalMonitor] счётчик кадров не работает
 * и не создаёт никаких аллокаций или циклов.
 */
object RenderTelemetry {
    private val _glActiveFlow = MutableStateFlow(false)
    /** [V70a-2] Реактивный флаг активности GL-цикла для мгновенного обновления `GL: ON/PAUSE`. */
    val glActiveFlow: StateFlow<Boolean> = _glActiveFlow.asStateFlow()
    @Volatile var glActive: Boolean = false
    @Volatile var measuredGlFps: Int = 0
    private var windowStartNs: Long = 0L
    private var windowFrames: Int = 0

    fun onLoopStateChanged(active: Boolean) {
        glActive = active
        _glActiveFlow.value = active
        if (!active) {
            resetFpsCounter()
        }
    }

    fun resetFpsCounter() {
        measuredGlFps = 0
        windowStartNs = 0L
        windowFrames = 0
    }

    fun recordGlFrame(nowNanos: Long) {
        if (!PlanetLightSettings.showThermalMonitor) return
        if (windowStartNs == 0L) {
            windowStartNs = nowNanos
            windowFrames = 1
            return
        }
        windowFrames++
        val elapsed = nowNanos - windowStartNs
        if (elapsed >= 1_000_000_000L) {
            measuredGlFps = ((windowFrames * 1_000_000_000L) / elapsed).toInt()
            windowFrames = 0
            windowStartNs = nowNanos
        }
    }
}
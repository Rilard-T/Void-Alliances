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

    const val KEY_UI_THEME = "ui_theme"
    const val DEFAULT_UI_THEME = "BY_SPECIES"
    private val _uiThemeFlow = MutableStateFlow(DEFAULT_UI_THEME)
    val uiThemeFlow: StateFlow<String> = _uiThemeFlow.asStateFlow()
    @Volatile var uiTheme: String = DEFAULT_UI_THEME

    private const val PREFS = "va_settings"
    private const val KEY_PRESET = "light_preset"
    private const val KEY_EMISSIVE = "emissive"
    private const val KEY_GFX = "gfx_quality"
    const val KEY_MARKERS = "show_markers"
    const val KEY_EFFECTS = "effects"
    const val KEY_SOUND = "sound"
    const val KEY_VIBRO = "vibration"

    fun load(context: Context) {
        val p = prefs(context)
        preset = runCatching { Preset.valueOf(p.getString(KEY_PRESET, Preset.SIDE.name) ?: Preset.SIDE.name) }
            .getOrDefault(Preset.SIDE)
        emissive = p.getFloat(KEY_EMISSIVE, 1.0f)
        graphicsQuality = p.getInt(KEY_GFX, 1)
        showMarkers = p.getBoolean(KEY_MARKERS, true)
        effectsEnabled = p.getBoolean(KEY_EFFECTS, true)
        soundEnabled = p.getBoolean(KEY_SOUND, true)
        vibrationEnabled = p.getBoolean(KEY_VIBRO, true)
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
        }
        prefs(context).edit().putBoolean(key, value).apply()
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
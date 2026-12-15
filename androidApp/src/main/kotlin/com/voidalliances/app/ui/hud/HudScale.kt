package com.voidalliances.app.ui.hud

import android.content.Context

/**
 * [V27-05] Пресеты масштаба HUD из окна `НАСТРОЙКИ → ИНТЕРФЕЙС И ЗВУК`.
 *
 * Три шага: `90% / 100% / 110%` с честным дефолтом `100%`. Значение хранится
 * в `SharedPreferences` и применяется к `HudOverlay` как множитель к базовому
 * масштабу `referenceHeight`. Старые пресеты `85% / 95% / 105%` один раз
 * мигрируют в `100%` при подъёме версии дефолтов.
 */
object HudScalePrefs {

    private const val PREFS = "void_alliances_hud"
    private const val KEY_HUD_SCALE = "hud_scale_percent"
    private const val KEY_MIGRATION_VERSION = "hud_scale_defaults_version"
    private const val MIGRATION_VERSION = 2

    /** Пресеты в порядке отображения: компактный, стандарт, крупный. */
    val PRESETS: List<Int> = listOf(90, 100, 110)

    const val DEFAULT: Int = 100

    /** Минимальный и максимальный допустимый процент: защита от битого сейва. */
    private const val MIN_PERCENT = 90
    private const val MAX_PERCENT = 110

    /** Старые сохранённые пресеты `85 / 95 / 105` сбрасываются в `100%`. */
    private val LEGACY_PRESETS = setOf(85, 95, 105)

    fun normalize(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    /** Множитель для `HudOverlay`: `100` → `1.00f`. */
    fun factor(percent: Int): Float = normalize(percent) / 100f

    fun load(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var percent = prefs.getInt(KEY_HUD_SCALE, DEFAULT)
        val storedVersion = prefs.getInt(KEY_MIGRATION_VERSION, 0)
        if (storedVersion < MIGRATION_VERSION) {
            if (percent in LEGACY_PRESETS) percent = DEFAULT
            percent = normalize(percent)
            prefs.edit()
                .putInt(KEY_HUD_SCALE, percent)
                .putInt(KEY_MIGRATION_VERSION, MIGRATION_VERSION)
                .apply()
        }
        return normalize(percent)
    }

    fun save(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_HUD_SCALE, normalize(percent))
            .putInt(KEY_MIGRATION_VERSION, MIGRATION_VERSION)
            .apply()
    }

    /** Подпись пресета для чипов настроек. */
    fun label(percent: Int): String = when (normalize(percent)) {
        MIN_PERCENT -> "КОМПАКТНЫЙ (90%)"
        MAX_PERCENT -> "КРУПНЫЙ (110%)"
        else -> "СТАНДАРТ (100%)"
    }
}

/**
 * [V41a] Тумблер HUD: новый каркас `V41` или прежний `LEGACY`.
 *
 * Хранится только в локальных `SharedPreferences`: `@Serializable`-сейвы игры
 * не меняются, поэтому старые сохранения загружаются как раньше. По умолчанию
 * включён `V41`; переключатель в `DEV`-меню меняет HUD без перезапуска.
 */
object HudChromePrefs {

    private const val PREFS = "void_alliances_hud"
    private const val KEY_USE_V41 = "use_hud_chrome_v41"

    const val DEFAULT: Boolean = true

    fun load(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_V41, DEFAULT)

    fun save(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USE_V41, enabled)
            .apply()
    }

    /** Подпись для переключателя в `DEV`-меню. */
    fun label(enabled: Boolean): String = if (enabled) "HUD: V41" else "HUD: LEGACY"
}

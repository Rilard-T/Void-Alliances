package com.voidalliances.app.ui.hud

import android.content.Context

/**
 * [V27-05] Пресеты масштаба HUD из окна `НАСТРОЙКИ → ИНТЕРФЕЙС И ЗВУК`.
 *
 * Три шага вместо слайдера: `85% / 95% / 105%`. Значение хранится в
 * `SharedPreferences` и применяется к `HudOverlay` как множитель к базовому
 * масштабу `referenceHeight`. Порог читаемости держит сам HUD: пресеты не
 * опускаются ниже `85%`, поэтому подписи остаются не меньше 10–11 sp, а
 * ключевые кнопки — не меньше 44 dp.
 */
object HudScalePrefs {

    private const val PREFS = "void_alliances_hud"
    private const val KEY_HUD_SCALE = "hud_scale_percent"

    /** Пресеты в порядке отображения: компактный, стандарт, крупный. */
    val PRESETS: List<Int> = listOf(85, 95, 105)

    const val DEFAULT: Int = 95

    /** Минимальный и максимальный допустимый процент: защита от битого сейва. */
    private const val MIN_PERCENT = 85
    private const val MAX_PERCENT = 105

    fun normalize(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    /** Множитель для `HudOverlay`: `95` → `0.95f`. */
    fun factor(percent: Int): Float = normalize(percent) / 100f

    fun load(context: Context): Int =
        normalize(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_HUD_SCALE, DEFAULT),
        )

    fun save(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_HUD_SCALE, normalize(percent))
            .apply()
    }

    /** Подпись пресета для чипов настроек. */
    fun label(percent: Int): String = when (normalize(percent)) {
        MIN_PERCENT -> "КОМПАКТНЫЙ (85%)"
        MAX_PERCENT -> "КРУПНЫЙ (105%)"
        else -> "СТАНДАРТ (95%)"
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

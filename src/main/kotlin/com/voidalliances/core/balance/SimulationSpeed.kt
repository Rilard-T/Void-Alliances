package com.voidalliances.core.balance

import kotlin.math.abs

/**
 * Пресеты скорости симуляции для кнопки ускорения в HUD.
 *
 * Вынесено в `core`, чтобы цикл переключения `1x → 5x → 20x → 60x → 1x`
 * и привязка произвольного `state.timeScale` к ближайшему пресету проверялись
 * юнит-тестами без Android-зависимостей.
 */
object SimulationSpeed {
    val PRESETS: List<Double> = listOf(1.0, 5.0, 20.0, 60.0)
    val LABELS: List<String> = listOf("1x", "5x", "20x", "60x")

    fun indexFor(timeScale: Double): Int =
        PRESETS.indices.minByOrNull { abs(PRESETS[it] - timeScale) } ?: 0

    fun labelFor(timeScale: Double): String = LABELS[indexFor(timeScale)]

    fun nextScale(currentTimeScale: Double): Double {
        val nextIndex = (indexFor(currentTimeScale) + 1) % PRESETS.size
        return PRESETS[nextIndex]
    }
}

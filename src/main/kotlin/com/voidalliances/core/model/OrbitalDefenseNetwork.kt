package com.voidalliances.core.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Детерминированная сеть орбитальных платформ `ORBITAL_DEFENSE`.
 *
 * Раньше уровень обороны раздувал одну модель на геостационарной точке.
 * Теперь уровень задаёт число компактных платформ, равномерно расставленных
 * по орбитальному контуру вокруг планеты: рост уровня читается по плотности
 * сети, а не по гигантскому мешу. Расчёт чистый и без `Math.random()`, поэтому
 * рендер и тесты получают одинаковые позиции.
 */
object OrbitalDefenseNetwork {

    /** Минимальный уровень, при котором появляется сеть. */
    const val MIN_LEVEL = 1

    /** Потолок числа платформ: больше не читается в `sensorLandscape`. */
    const val MAX_PLATFORMS = 6

    /** Одна платформа в локальных координатах планеты (радиус орбитального контура). */
    data class Platform(
        val angleRad: Double,
        val x: Float,
        val y: Float,
        val z: Float,
    )

    /**
     * Число платформ для уровня обороны.
     *
     * Плавная прогрессия держит сеть читаемой: 0 -> 0, 1–2 -> 1–2,
     * 3–5 -> 3, 6–8 -> 4, 9–11 -> 5, 12+ -> 6 ([MAX_PLATFORMS]).
     */
    fun platformCount(level: Int): Int {
        if (level < MIN_LEVEL) return 0
        return when {
            level >= 12 -> MAX_PLATFORMS
            level >= 9 -> 5
            level >= 6 -> 4
            level >= 3 -> 3
            else -> level.coerceAtMost(2)
        }
    }

    /**
     * Платформы уровня [level] на контуре радиуса [radius].
     *
     * Углы распределены равномерно, фаза зависит только от уровня, а высота
     * чередуется вверх/вниз, чтобы соседние батареи не сливались в одну линию.
     * Для уровня ниже [MIN_LEVEL] список пуст.
     */
    fun platforms(level: Int, radius: Float = 1f): List<Platform> {
        val count = platformCount(level)
        if (count == 0) return emptyList()
        val safeRadius = radius.coerceAtLeast(0f)
        val phase = level.coerceAtMost(MAX_PLATFORMS) * 0.37
        return (0 until count).map { index ->
            val angle = phase + index * 2.0 * PI / count
            Platform(
                angleRad = angle,
                x = (cos(angle) * safeRadius).toFloat(),
                y = if (index % 2 == 0) 0.05f else -0.05f,
                z = (sin(angle) * safeRadius).toFloat(),
            )
        }
    }
}

package com.voidalliances.core.model

import kotlin.math.cos
import kotlin.math.sin

/**
 * Орбитальное движение планет на карте системы.
 *
 * Вынесено в core, чтобы рендер и тесты считали одинаково и чтобы угол
 * гарантированно вычислялся в `Double`: раньше `now` (эпоха в мс, ~1.7e12)
 * приводился к `Float`, мантисса терялась, и планеты либо «стояли», либо
 * прыгали по орбите вместо плавного вращения.
 */
object OrbitalMotion {

    /** Угловая скорость орбит (рад/с): полный оборот ≈ 74 секунд (0.5x). */
    const val ANGULAR_SPEED = 1.0 / 12.0

    /** Фаза заворачивается каждые сутки, чтобы время не теряло точность. */
    const val WRAP_SECONDS = 86_400.0

    /** Игровое время в секундах внутри суточного цикла. */
    fun seconds(nowMs: Long): Double = (nowMs / 1000.0) % WRAP_SECONDS

    /** Радиус орбиты в единицах сцены (орбита 1 = 1.4). */
    fun radius(orbit: Int): Float = 1.4f + (orbit - 1).coerceAtLeast(0) * 0.75f

    /**
     * Неподвижный угол планеты на орбите для режима системы.
     *
     * В просмотре системы планеты не должны уезжать с орбит: позиция зависит
     * только от индекса и id, поэтому камера и фокус не дёргаются, пока игрок
     * рассматривает карту. Живое вращение остаётся только у флотов и аномалий.
     */
    fun staticAngleRad(index: Int, planetId: String): Double =
        index * 1.37 + planetId.hashCode() * 0.013

    /** Текущий угол планеты на орбите (радианы). */
    fun angleRad(index: Int, planetId: String, nowMs: Long): Double =
        staticAngleRad(index, planetId) + seconds(nowMs) * ANGULAR_SPEED

    /** Позиция планеты в плоскости орбит (x, y, z). */
    fun position(index: Int, planetId: String, orbit: Int, nowMs: Long): Triple<Float, Float, Float> {
        val angle = angleRad(index, planetId, nowMs)
        val r = radius(orbit)
        return Triple(
            (cos(angle) * r).toFloat(),
            (0.15 * sin(angle * 0.7 + index)).toFloat(),
            (sin(angle) * r).toFloat(),
        )
    }
}

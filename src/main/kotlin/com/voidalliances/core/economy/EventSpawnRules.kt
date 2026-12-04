package com.voidalliances.core.economy

import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.SpaceAnomaly
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Точка появления события в системе: орбита и угол на ней.
 *
 * Раньше события рисовались по индексу в списке, поэтому два события подряд
 * могли оказаться в одной точке. Теперь место фиксируется при спавне и
 * проверяется на минимальную дистанцию до других событий, планет и звезды.
 */
data class EventSpot(val orbit: Int, val angleRad: Double)

/**
 * Правила спавна PvE-событий.
 *
 * @see com.voidalliances.core.balance.BalanceConfig.EventRules для настраиваемых
 *   значений (частота, лимит, дистанция) на живом сервере.
 */
object EventSpawnRules {

    /** Не более стольких активных событий в одной системе. */
    const val MAX_ACTIVE_PER_SYSTEM = 5

    /** Минимальная дистанция между событиями и от планет (единицы карты). */
    const val MIN_DISTANCE = 1.1

    /** Масштаб орбит в единицах карты — совпадает с рендером (`1.4 + (orbit-1)*0.75`). */
    fun radiusOf(orbit: Int): Double = 1.4 + (orbit - 1).coerceAtLeast(0) * 0.75

    /** Сколько активных событий в системе на момент [now]. */
    fun countActive(systemId: String, anomalies: List<SpaceAnomaly>, now: Long): Int =
        anomalies.count { it.systemId == systemId && it.isActiveAt(now) }

    /** Есть ли свободный слот под новое событие. */
    fun canSpawn(
        systemId: String,
        anomalies: List<SpaceAnomaly>,
        now: Long,
        maxPerSystem: Int = MAX_ACTIVE_PER_SYSTEM
    ): Boolean = countActive(systemId, anomalies, now) < maxPerSystem.coerceAtLeast(1)

    /** Расстояние между двумя точками системы в плоскости орбит. */
    fun distance(a: EventSpot, b: EventSpot): Double {
        val r1 = radiusOf(a.orbit)
        val r2 = radiusOf(b.orbit)
        return hypot(r1 * cos(a.angleRad) - r2 * cos(b.angleRad), r1 * sin(a.angleRad) - r2 * sin(b.angleRad))
    }

    /**
     * Подбирает свободную точку в системе.
     *
     * Кандидаты детерминированно перебираются по сетке «орбита × угол» от
     * [seed], поэтому при одном и том же состоянии и seed результат повторяем
     * (это важно для тестов и для одинакового вида у всех клиентов).
     *
     * @return свободную точку или null, если в системе реально некуда ставить
     *   событие (все валидные позиции заняты).
     */
    fun pickSpot(
        systemId: String,
        planets: List<Planet>,
        anomalies: List<SpaceAnomaly>,
        now: Long,
        seed: Long,
        minDistance: Double = MIN_DISTANCE
    ): EventSpot? {
        val existing = anomalies
            .filter { it.systemId == systemId && it.isActiveAt(now) }
            .map { EventSpot(it.orbit, it.angleRad) }
        val planetSpots = planets
            .filter { it.systemId == systemId }
            .map { planet -> EventSpot(planet.orbit, planet.id.hashCode().toDouble() / Int.MAX_VALUE * Math.PI * 2) }

        val orbits = planets.filter { it.systemId == systemId }.map { it.orbit }.maxOrNull()?.plus(3) ?: 6
        val orbitRange = 2..orbits.coerceAtLeast(4)
        val angles = 12
        // Золотое сечение даёт «нерегулярные» углы без слипания соседних точек.
        val golden = 0.6180339887498949
        val startOrbit = (seed ushr 8).toInt().mod(orbitRange.count()) + orbitRange.first
        val startStep = (seed ushr 16).toInt().mod(angles)

        for (orbitOffset in 0 until orbitRange.count()) {
            val orbit = orbitRange.first + (startOrbit - orbitRange.first + orbitOffset).mod(orbitRange.count())
            for (angleOffset in 0 until angles) {
                val step = (startStep + angleOffset) % angles
                val angle = ((step.toDouble() / angles) + golden * orbitOffset + seed.mod(1000) / 1000.0) *
                    Math.PI * 2.0
                val candidate = EventSpot(orbit, normalizeAngle(angle))
                val clearOfEvents = existing.all { distance(candidate, it) >= minDistance }
                val clearOfPlanets = planetSpots.all { distance(candidate, it) >= minDistance * 0.75 }
                // От звезды (центр) держимся подальше: орбита >= 2 это гарантирует.
                if (clearOfEvents && clearOfPlanets) return candidate
            }
        }
        return null
    }

    private fun normalizeAngle(angle: Double): Double {
        val twoPi = Math.PI * 2.0
        var value = angle % twoPi
        if (value < 0) value += twoPi
        return value
    }
}

package com.voidalliances.core.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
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
     * рассматривает карту.
     */
    fun staticAngleRad(index: Int, planetId: String): Double =
        index * 1.37 + planetId.hashCode() * 0.013

    /** Приводит угол в радианах к диапазону `[0, 2*PI)`. */
    fun normalizeAngleRad(angle: Double): Double {
        val twoPi = 2.0 * PI
        var value = angle % twoPi
        if (value < 0.0) value += twoPi
        return value
    }

    /** Кратчайшее угловое расстояние между двумя углами в радианах `[0, PI]`. */
    fun angularDistanceRad(a: Double, b: Double): Double {
        val twoPi = 2.0 * PI
        val diff = abs(normalizeAngleRad(a) - normalizeAngleRad(b))
        return min(diff, twoPi - diff)
    }

    /**
     * [V63c-02] Детерминированный фазовый угол планеты на 3D-орбите системы:
     * единый источник правды для `core/` и `StarSystemRenderer.kt`.
     *
     * - Для 4 планет (`SOL`, `VEGA DRIFT`) ломает коллинеарный «парад планет»
     *   на паре `rank 0 / rank 1` (`0°` и `158°`), но сохраняет строгий разнос
     *   **180°** между `rank 2` и `rank 3` (`VESTA OUTPOST` ↔ `UMBRA REACH`, `58ee3cc`).
     * - Для 5+ планет (`ORION SPUR`) чередует противоположные сектора.
     */
    fun systemPlanetPhaseRad(planet: Planet, systemPlanets: List<Planet>): Double {
        val sorted = systemPlanets.sortedWith(compareBy<Planet> { it.orbit }.thenBy { it.id })
        val count = sorted.size.coerceAtLeast(1)
        val rank = sorted.indexOfFirst { it.id == planet.id }.takeIf { it >= 0 } ?: 0
        val sysHash = (planet.systemId.hashCode() and 0x7fffffff) % 100
        val baseOffset = 0.34 + (sysHash / 100.0) * 0.38
        val sectorAngle = when {
            count <= 1 -> 0.0
            count == 2 -> PI * rank
            count == 3 -> (2.0 * PI / 3.0) * rank
            count == 4 -> when (rank) {
                0 -> 0.0
                1 -> Math.toRadians(158.0)
                2 -> Math.toRadians(92.0)
                else -> Math.toRadians(272.0)
            }
            else -> {
                val slot = (rank / 2) + if (rank % 2 == 0) 0 else (count + 1) / 2
                slot * (2.0 * PI / count)
            }
        }
        val jitter = (((planet.id.hashCode() and 0x7fffffff) % 17) - 8) * 0.01
        return normalizeAngleRad(baseOffset + sectorAngle + jitter)
    }

    /**
     * Неподвижный угол сигнала/аномалии на карте системы (без орбитального
     * вращения). Если точка задана генератором событий ([angleRad] != 0),
     * используется именно она; для сидовых аномалий с дефолтным `0.0` берётся
     * детерминированный угол от индекса и id.
     */
    fun staticAnomalyAngleRad(index: Int, anomalyId: String, angleRad: Double = 0.0): Double =
        if (angleRad != 0.0) angleRad else staticAngleRad(index, anomalyId) + 0.85

    /** Статичный радиус сигнала/аномалии в единицах 3D-сцены системы. */
    fun staticAnomalyRadius(
        index: Int,
        orbit: Int,
        angleRad: Double = 0.0,
        orbitRadius: Double = 0.0,
    ): Float = when {
        orbitRadius > 0.0 -> orbitRadius.toFloat()
        angleRad != 0.0 -> radius(orbit)
        else -> 2.6f + index * 0.45f
    }

    /** Радиус условной границы звёздной системы для входа/выхода из варпа. */
    const val SYSTEM_EXIT_RADIUS_UNITS = 7.5

    /** Детерминированные 2D-координаты `(x, y)` планеты в системе (в плоскости орбит). */
    fun planetLocalCoords(index: Int, planetId: String, orbit: Int): Pair<Double, Double> {
        val r = radius(orbit).toDouble()
        val angle = staticAngleRad(index, planetId)
        return (cos(angle) * r) to (sin(angle) * r)
    }

    /** Детерминированные 2D-координаты `(x, y)` сигнала/аномалии в системе. */
    fun anomalyLocalCoords(index: Int, anomaly: SpaceAnomaly): Pair<Double, Double> {
        val r = staticAnomalyRadius(index, anomaly.orbit, anomaly.angleRad, anomaly.orbitRadius).toDouble()
        val angle = staticAnomalyAngleRad(index, anomaly.id, anomaly.angleRad)
        return (cos(angle) * r) to (sin(angle) * r)
    }

    /**
     * Угол точки входа в варп на границе системы по вектору от центральной
     * звезды текущей системы `(0, 0)` к целевой системе `(targetGx - currentGx, targetGy - currentGy)`.
     * При нулевом векторе берётся детерминированный угол от [seed] в `[0, 2*PI)`.
     */
    fun warpExitAngleRad(
        currentGx: Double,
        currentGy: Double,
        targetGx: Double,
        targetGy: Double,
        seed: Long = 0L,
    ): Double {
        val dx = targetGx - currentGx
        val dy = targetGy - currentGy
        if (dx * dx + dy * dy > 1e-12) {
            return kotlin.math.atan2(dy, dx)
        }
        var z = seed + -0x61c8864680b583ebL // 0x9e3779b97f4a7c15
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        val unit = (z ushr 1).toDouble() / Long.MAX_VALUE.toDouble()
        return unit * (2.0 * kotlin.math.PI)
    }

    /**
     * Координаты точки входа/выхода из варпа на границе системы [from] по
     * направлению к [to] (строго на периметре [SYSTEM_EXIT_RADIUS_UNITS]).
     */
    fun systemBoundaryCoords(from: StarSystem, to: StarSystem, seed: Long = 0L): Pair<Double, Double> {
        val angle = warpExitAngleRad(from.x, from.y, to.x, to.y, seed)
        return (cos(angle) * SYSTEM_EXIT_RADIUS_UNITS) to (sin(angle) * SYSTEM_EXIT_RADIUS_UNITS)
    }

    /** Статичная 3D-позиция сигнала/аномалии на карте системы `(x, y, z)`. */
    fun staticAnomalyPosition(index: Int, anomaly: SpaceAnomaly): Triple<Float, Float, Float> {
        val r = staticAnomalyRadius(index, anomaly.orbit, anomaly.angleRad, anomaly.orbitRadius)
        val angle = staticAnomalyAngleRad(index, anomaly.id, anomaly.angleRad)
        return Triple(
            (cos(angle) * r).toFloat(),
            0.35f,
            (sin(angle) * r).toFloat(),
        )
    }

    /** Статичная 3D-позиция сектора уже зачищенной аномалии для обратного маршрута флота. */
    fun staticClearedAnomalyPosition(anomalyId: String): Triple<Float, Float, Float> {
        val angle = (anomalyId.hashCode() and 0xff) * 0.05
        return Triple(
            (cos(angle) * 2.6).toFloat(),
            0.35f,
            (sin(angle) * 2.6).toFloat(),
        )
    }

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

    /**
     * Угловая скорость орбитального патруля стоящего у планеты флота/авианосца (рад/с).
     *
     * Полный оборот ≈ 78 с: припаркованный флот дрейфует медленнее планеты
     * ([ANGULAR_SPEED], ≈ 74 с), поэтому при 3D-зуме и обзоре системы корабли
     * не «пролетают» кадр, а степенно идут вместе с текущей планетой.
     */
    const val PATROL_ANGULAR_SPEED = 0.08

    /** Радиус орбитального патруля вокруг текущей планеты в единицах сцены системы. */
    const val DEFAULT_PATROL_ORBIT_RADIUS = 0.42f

    /** Поза (позиция и единичный вектор направления носа) орбитального патруля вокруг планеты. */
    data class PatrolPose(
        val x: Float,
        val y: Float,
        val z: Float,
        val forwardX: Float,
        val forwardY: Float,
        val forwardZ: Float,
    )

    /**
     * Детерминированный орбитальный патруль/дрейф вокруг [centerX]/[centerY]/[centerZ]
     * текущей планеты без `Math.random()`. Фаза зависит только от [entityId] и [nowMs].
     */
    fun patrolPose(
        centerX: Float,
        centerY: Float,
        centerZ: Float,
        entityId: String,
        nowMs: Long,
        orbitRadius: Float = DEFAULT_PATROL_ORBIT_RADIUS,
        angularSpeed: Double = PATROL_ANGULAR_SPEED,
    ): PatrolPose {
        val basePhase = ((entityId.hashCode() and 0x7fffffff) % 3600) * (2.0 * kotlin.math.PI / 3600.0)
        val angle = basePhase + seconds(nowMs) * angularSpeed
        val r = orbitRadius.coerceAtLeast(0.32f).toDouble()
        val bob = 0.055 * sin(angle * 2.0 + basePhase)
        val x = centerX + (cos(angle) * r).toFloat()
        val y = centerY + (0.09 + bob).toFloat()
        val z = centerZ + (sin(angle) * r).toFloat()

        val dx = -sin(angle) * r
        val dy = 0.11 * cos(angle * 2.0 + basePhase)
        val dz = cos(angle) * r
        val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6)
        return PatrolPose(
            x = x,
            y = y,
            z = z,
            forwardX = (dx / len).toFloat(),
            forwardY = (dy / len).toFloat(),
            forwardZ = (dz / len).toFloat(),
        )
    }
}

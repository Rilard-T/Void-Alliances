package com.voidalliances.core.render

import kotlin.math.hypot

/**
 * [V63g] Детерминированное разрешение приоритета тапа в 3D-системе между
 * планетами, компактными маркерами аномалий и 2D-бейджами флотов/подписей.
 */
object SystemTapResolver {

    /** Комфортный радиус тач-хитбокса аномалии под палец на мобильном экране, dp. */
    const val ANOMALY_TAP_COMFORT_DP: Float = 34f

    /** Ядро прямого тапа поверх ромба аномалии в Compose-слое, dp (сторона квадрата). */
    const val ANOMALY_HOLO_CORE_TAP_DP: Float = 36f

    /**
     * Бонус приоритета компактной аномалии при попадании в зону пересечения
     * с планетой или бейджем флота (эффективная дистанция ×0.82 -> +18% приоритет).
     */
    const val ANOMALY_PRIORITY_DISTANCE_SCALE: Float = 0.82f

    /**
     * Защита центрального ядра диска планеты (60% визуального радиуса):
     * прямой тап в саму планету сохраняет приоритет планеты, если точка тапа
     * не ближе к центру самой аномалии.
     */
    const val PLANET_CORE_PROTECT_FRACTION: Float = 0.60f

    data class PlanetCandidate(
        val index: Int,
        val x: Float,
        val y: Float,
        val visualRadiusPx: Float,
    )

    data class AnomalyCandidate(
        val index: Int,
        val x: Float,
        val y: Float,
    )

    sealed interface Resolution {
        data class PlanetHit(val index: Int) : Resolution
        data class AnomalyHit(val index: Int) : Resolution
        data object None : Resolution
    }

    /**
     * Выбирает цель тапа `(tapX, tapY)` среди видимых планет и аномалий.
     *
     * При пересечении зоны планеты и аномалии:
     * - если тап попал в центральное ядро диска планеты (`<= 0.60 * visualRadiusPx`),
     *   аномалия выигрывает только если точка тапа строго ближе к центру аномалии;
     * - иначе (внешний обод диска или комфортный запас) компактная аномалия
     *   получает приоритетный бонус (`anomalyDist * 0.82 <= planetDist`).
     */
    fun resolveSystemTap(
        tapX: Float,
        tapY: Float,
        planets: List<PlanetCandidate>,
        anomalies: List<AnomalyCandidate>,
        planetComfortPx: Float,
        anomalyComfortPx: Float,
    ): Resolution {
        var bestPlanet: PlanetCandidate? = null
        var bestPlanetDist = Float.MAX_VALUE
        var bestPlanetScore = Float.MAX_VALUE
        for (planet in planets) {
            val hitRadius = maxOf(planet.visualRadiusPx, planetComfortPx)
            if (hitRadius <= 0f) continue
            val dist = hypot(tapX - planet.x, tapY - planet.y)
            if (dist <= hitRadius) {
                val score = dist / hitRadius
                if (score < bestPlanetScore || (score == bestPlanetScore && dist < bestPlanetDist)) {
                    bestPlanetScore = score
                    bestPlanetDist = dist
                    bestPlanet = planet
                }
            }
        }

        var bestAnomaly: AnomalyCandidate? = null
        var bestAnomalyDist = Float.MAX_VALUE
        if (anomalyComfortPx > 0f) {
            for (anomaly in anomalies) {
                val dist = hypot(tapX - anomaly.x, tapY - anomaly.y)
                if (dist <= anomalyComfortPx && dist < bestAnomalyDist) {
                    bestAnomalyDist = dist
                    bestAnomaly = anomaly
                }
            }
        }

        val planetHit = bestPlanet
        val anomalyHit = bestAnomaly
        if (planetHit == null && anomalyHit == null) return Resolution.None
        if (planetHit == null) return Resolution.AnomalyHit(anomalyHit!!.index)
        if (anomalyHit == null) return Resolution.PlanetHit(planetHit.index)

        val inPlanetCore = planetHit.visualRadiusPx > 0f &&
            bestPlanetDist <= planetHit.visualRadiusPx * PLANET_CORE_PROTECT_FRACTION
        val preferAnomaly = if (inPlanetCore) {
            bestAnomalyDist <= bestPlanetDist
        } else {
            bestAnomalyDist * ANOMALY_PRIORITY_DISTANCE_SCALE <= bestPlanetDist
        }
        return if (preferAnomaly) {
            Resolution.AnomalyHit(anomalyHit.index)
        } else {
            Resolution.PlanetHit(planetHit.index)
        }
    }

    /**
     * Проверяет, следует ли при тапе по перекрывающему 2D-бейджу (флот/подпись планеты)
     * отдать приоритет ближайшей компактной аномалии.
     *
     * Возвращает индекс аномалии из [anomalies] или `-1`, если должен сработать сам бейдж.
     */
    fun pickAnomalyOverBadge(
        tapX: Float,
        tapY: Float,
        badgeCenterX: Float,
        badgeCenterY: Float,
        anomalies: List<AnomalyCandidate>,
        anomalyComfortPx: Float,
    ): Int {
        if (anomalyComfortPx <= 0f || anomalies.isEmpty()) return -1
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (anomaly in anomalies) {
            val dist = hypot(tapX - anomaly.x, tapY - anomaly.y)
            if (dist <= anomalyComfortPx && dist < bestDist) {
                bestDist = dist
                bestIdx = anomaly.index
            }
        }
        if (bestIdx < 0) return -1
        val badgeDist = hypot(tapX - badgeCenterX, tapY - badgeCenterY)
        return if (bestDist * ANOMALY_PRIORITY_DISTANCE_SCALE <= badgeDist) bestIdx else -1
    }
}

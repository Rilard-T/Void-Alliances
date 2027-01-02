package com.voidalliances.core.economy

import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.SpaceAnomaly
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Точка появления события в системе: ближайшая орбита, угол и точный безопасный радиус.
 *
 * [V64c-01]: `orbitRadius` хранит непрерывную координату в единицах сцены системы,
 * рассчитанную по Keep-Out Rings (вне короны звезды и орбит планет).
 */
data class EventSpot(
    val orbit: Int,
    val angleRad: Double,
    val orbitRadius: Double = EventSpawnRules.radiusOf(orbit),
)

/** Радиальный интервал `[start, end]` в единицах орбит звёздной системы. */
data class RadialBand(val start: Double, val end: Double) {
    val width: Double get() = (end - start).coerceAtLeast(0.0)
    val center: Double get() = (start + end) * 0.5
    fun contains(radius: Double): Boolean = radius >= start && radius <= end
}

/**
 * Геометрия запретных колец и допустимых полос спавна для одной звёздной системы.
 */
data class SystemKeepOutLayout(
    val starKeepOutRadius: Double,
    val planetRings: List<RadialBand>,
    val forbiddenRings: List<RadialBand>,
    val interOrbitalBands: List<RadialBand>,
    val outerBelt: RadialBand,
    val safeBands: List<RadialBand>,
    val maxPlanetRadius: Double,
    val maxAllowedRadius: Double,
)

/**
 * [V64c-01] Keep-Out Rings: геометрические правила безопасного размещения
 * и санитизации космических аномалий в звёздной системе.
 *
 * Все расчёты ведутся в единицах орбит `core/` (`OrbitalMotion.radius(orbit) = 1.4 + (orbit - 1) * 0.75`)
 * и на 100% детерминированы от `seed` / идентификаторов без `Math.random()`.
 */
object AnomalyKeepOutRings {

    /** Запретный радиус короны центральной звезды `[0, STAR_KEEP_OUT_RADIUS]`. */
    const val STAR_KEEP_OUT_RADIUS: Double = 1.25

    /** Базовый полукоридор вокруг орбиты каждой планеты (перекрывает тело, кольцо, патруль и пин). */
    const val PLANET_BASE_SAFE_MARGIN: Double = 0.48

    /** Дополнительный запас полукоридора для крупных газовых гигантов. */
    const val GAS_GIANT_EXTRA_MARGIN: Double = 0.07

    /** Минимальная ширина межорбитального свободного коридора для спавна аномалии. */
    const val MIN_CORRIDOR_WIDTH: Double = 0.36

    /** Минимальный отступ внешнего пояса от самой дальней орбиты планеты системы. */
    const val OUTER_MARGIN: Double = 0.60

    /** Максимальная ширина внешнего пояса, чтобы в компактных системах аномалии не улетали слишком далеко. */
    const val OUTER_BELT_MAX_SPAN: Double = 1.35

    /** Гарантированная минимальная ширина внешнего пояса даже в очень широких системах. */
    const val MIN_OUTER_BELT_WIDTH: Double = 0.36

    /** Разумный внешний радиус обзора камеры системы (строго внутри `SYSTEM_EXIT_RADIUS_UNITS = 7.5`). */
    const val MAX_SYSTEM_RADIUS: Double = 6.90

    /** Внутренний отступ от границы безопасной полосы, чтобы не прилипать к запретному кольцу. */
    const val BAND_EDGE_INSET: Double = 0.06

    /** Целевой минимальный угловой разнос между активными аномалиями системы (58°, внутри 55–60°). */
    val TARGET_MIN_ANGULAR_SEPARATION_RAD: Double = Math.toRadians(58.0)

    /** Резервный минимальный угловой разнос между активными аномалиями системы (45°). */
    val FALLBACK_MIN_ANGULAR_SEPARATION_RAD: Double = Math.toRadians(45.0)

    private const val TWO_PI: Double = PI * 2.0
    private const val MIN_NON_ZERO_ANGLE: Double = 1e-3
    private const val ANGLE_GRID_STEPS: Int = 72
    private const val ANGLE_COPRIME_STEP: Int = 29

    /** Полуширина запретного кольцевого коридора вокруг орбиты [planet]. */
    fun planetSafeMargin(planet: Planet): Double =
        PLANET_BASE_SAFE_MARGIN + if (planet.biome == Biome.GAS_GIANT) GAS_GIANT_EXTRA_MARGIN else 0.0

    /** Строит полную карту запретных колец и допустимых полос спавна для планет одной системы. */
    fun buildLayout(systemPlanets: List<Planet>): SystemKeepOutLayout {
        val planetRings = systemPlanets.map { planet ->
            val r = OrbitalMotion.radius(planet.orbit).toDouble()
            val margin = planetSafeMargin(planet)
            RadialBand((r - margin).coerceAtLeast(0.0), r + margin)
        }
        val rawForbidden = buildList {
            add(RadialBand(0.0, STAR_KEEP_OUT_RADIUS))
            addAll(planetRings)
        }.sortedBy { it.start }

        val merged = mutableListOf<RadialBand>()
        for (ring in rawForbidden) {
            val prev = merged.lastOrNull()
            if (prev == null || ring.start > prev.end + 1e-9) {
                merged += ring
            } else if (ring.end > prev.end) {
                merged[merged.lastIndex] = RadialBand(prev.start, ring.end)
            }
        }

        val interOrbital = mutableListOf<RadialBand>()
        for (i in 0 until merged.lastIndex) {
            val start = merged[i].end
            val end = merged[i + 1].start
            if (end - start >= MIN_CORRIDOR_WIDTH - 1e-9) {
                interOrbital += RadialBand(start, end)
            }
        }

        val maxPlanetRadius = systemPlanets.maxOfOrNull { OrbitalMotion.radius(it.orbit).toDouble() } ?: 0.0
        val lastForbiddenEnd = merged.last().end
        val outerStart = if (systemPlanets.isEmpty()) {
            STAR_KEEP_OUT_RADIUS
        } else {
            maxOf(lastForbiddenEnd, maxPlanetRadius + OUTER_MARGIN)
        }
        val preferredOuterEnd = minOf(MAX_SYSTEM_RADIUS, outerStart + OUTER_BELT_MAX_SPAN)
        val outerEnd = maxOf(preferredOuterEnd, outerStart + MIN_OUTER_BELT_WIDTH)
        val outerBelt = RadialBand(outerStart, outerEnd)
        val safeBands = interOrbital + outerBelt

        return SystemKeepOutLayout(
            starKeepOutRadius = STAR_KEEP_OUT_RADIUS,
            planetRings = planetRings,
            forbiddenRings = merged,
            interOrbitalBands = interOrbital,
            outerBelt = outerBelt,
            safeBands = safeBands,
            maxPlanetRadius = maxPlanetRadius,
            maxAllowedRadius = outerEnd,
        )
    }

    /** Возвращает `true`, если радиус [radius] строго вне короны звезды, запретных колец планет и в границах системы. */
    fun isRadiusSafe(radius: Double, layout: SystemKeepOutLayout): Boolean {
        if (!radius.isFinite() || radius <= layout.starKeepOutRadius) return false
        if (radius > layout.maxAllowedRadius) return false
        if (layout.forbiddenRings.any { radius >= it.start && radius <= it.end }) return false
        return layout.safeBands.any { radius >= it.start && radius <= it.end }
    }

    /** Кратчайшее угловое расстояние между двумя углами в радианах `[0, PI]`. */
    fun angularDistanceRad(a: Double, b: Double): Double {
        val diff = abs(normalizeAngle(a) - normalizeAngle(b))
        return min(diff, TWO_PI - diff)
    }

    /** Ближайший целочисленный индекс орбиты для радиуса [radius]. */
    fun nearestOrbit(radius: Double): Int =
        (((radius - 1.4) / 0.75).roundToInt() + 1).coerceAtLeast(1)

    /**
     * Подбирает детерминированную безопасную точку спавна аномалии в системе:
     * - радиус строго внутри одной из допустимых полос (`interOrbitalBands` или `outerBelt`);
     * - угловой разнос до активных аномалий `>= 58°` (фолбэк `>= 45°`, при перенасыщении — максимум разноса).
     */
    fun pickSafeSpot(
        systemId: String,
        planets: List<Planet>,
        anomalies: List<SpaceAnomaly>,
        now: Long,
        seed: Long,
        minDistance: Double = EventSpawnRules.MIN_DISTANCE,
    ): EventSpot {
        val systemPlanets = planets.filter { it.systemId == systemId }
        val layout = buildLayout(systemPlanets)
        val activeAnomalies = anomalies.filter { it.systemId == systemId && it.isActiveAt(now) }
        val existingCoords = activeAnomalies.mapIndexed { idx, anomaly ->
            effectiveRadius(anomaly, idx) to effectiveAngle(anomaly, idx)
        }
        val existingAngles = existingCoords.map { it.second }

        val bandOrder = orderSafeBands(layout.safeBands, existingCoords, seed)
        val angleCandidates = buildAngleCandidates(existingAngles, seed)

        // 1. Целевой порог углового разноса (58°) + 2D-дистанция >= minDistance
        findCandidate(angleCandidates, bandOrder, existingCoords, TARGET_MIN_ANGULAR_SEPARATION_RAD, minDistance, seed)
            ?.let { return it }

        // 2. Резервный порог углового разноса (45°) + 2D-дистанция >= minDistance
        findCandidate(angleCandidates, bandOrder, existingCoords, FALLBACK_MIN_ANGULAR_SEPARATION_RAD, minDistance, seed)
            ?.let { return it }

        // 3. Резервный порог углового разноса (45°) с максимальной 2D-дистанцией
        findCandidate(angleCandidates, bandOrder, existingCoords, FALLBACK_MIN_ANGULAR_SEPARATION_RAD, 0.0, seed)
            ?.let { return it }

        // 4. Перенасыщенная система: максимально удалённый по углу и 2D-дистанции кандидат в безопасной полосе
        val bestAngle = angleCandidates.maxByOrNull { angle ->
            minAngularDistance(angle, existingAngles)
        } ?: normalizeNonZeroAngle(unitFromSeed(seed) * TWO_PI)
        val chosenBand = bandOrder.first()
        val chosenRadius = sampleRadiusInBand(chosenBand, seed, variant = 0)
        return EventSpot(
            orbit = nearestOrbit(chosenRadius),
            angleRad = normalizeNonZeroAngle(bestAngle),
            orbitRadius = chosenRadius,
        )
    }

    /**
     * Мягкая детерминированная санитизация аномалий при загрузке старых сейвов и сида:
     * - аномалии, уже лежащие в безопасных полосах вне запретных колец, не смещаются (строгая идемпотентность);
     * - аномалии внутри короны звезды, на орбите планеты или за пределами системы мягко выталкиваются
     *   в ближайшую допустимую полосу с сохранением угла (или мягким разведением при угловом конфликте).
     */
    fun sanitizeAnomalies(
        planets: List<Planet>,
        anomalies: List<SpaceAnomaly>,
    ): List<SpaceAnomaly> {
        if (anomalies.isEmpty()) return anomalies
        val planetsBySystem = planets.groupBy { it.systemId }
        val layouts = HashMap<String, SystemKeepOutLayout>()
        val indexBySystem = HashMap<String, Int>()
        val placedAnglesBySystem = HashMap<String, MutableList<Double>>()

        return anomalies.map { anomaly ->
            val sysId = anomaly.systemId
            val idxInSystem = indexBySystem.getOrDefault(sysId, 0)
            indexBySystem[sysId] = idxInSystem + 1
            val layout = layouts.getOrPut(sysId) {
                buildLayout(planetsBySystem[sysId].orEmpty())
            }
            val placedAngles = placedAnglesBySystem.getOrPut(sysId) { mutableListOf() }

            val currentRadius = effectiveRadius(anomaly, idxInSystem)
            val currentAngle = effectiveAngle(anomaly, idxInSystem)

            if (isRadiusSafe(currentRadius, layout)) {
                placedAngles += currentAngle
                if (anomaly.orbitRadius > 0.0 && anomaly.angleRad != 0.0) {
                    anomaly
                } else {
                    val fixedAngle = normalizeNonZeroAngle(currentAngle)
                    anomaly.copy(
                        orbit = nearestOrbit(currentRadius),
                        angleRad = fixedAngle,
                        orbitRadius = currentRadius,
                    )
                }
            } else {
                val safeRadius = clampToNearestSafeBand(currentRadius, layout)
                val safeAngle = resolveSanitizedAngle(currentAngle, placedAngles)
                placedAngles += safeAngle
                anomaly.copy(
                    orbit = nearestOrbit(safeRadius),
                    angleRad = safeAngle,
                    orbitRadius = safeRadius,
                )
            }
        }
    }

    internal fun effectiveRadius(anomaly: SpaceAnomaly, indexInSystem: Int): Double =
        OrbitalMotion.staticAnomalyRadius(
            index = indexInSystem,
            orbit = anomaly.orbit,
            angleRad = anomaly.angleRad,
            orbitRadius = anomaly.orbitRadius,
        ).toDouble()

    internal fun effectiveAngle(anomaly: SpaceAnomaly, indexInSystem: Int): Double =
        normalizeAngle(OrbitalMotion.staticAnomalyAngleRad(indexInSystem, anomaly.id, anomaly.angleRad))

    private fun findCandidate(
        angleCandidates: List<Double>,
        bandOrder: List<RadialBand>,
        existingCoords: List<Pair<Double, Double>>,
        minAngularSepRad: Double,
        minDistance2D: Double,
        seed: Long,
    ): EventSpot? {
        val existingAngles = existingCoords.map { it.second }
        for ((angleIdx, rawAngle) in angleCandidates.withIndex()) {
            val angle = normalizeNonZeroAngle(rawAngle)
            if (existingAngles.isNotEmpty() && minAngularDistance(angle, existingAngles) < minAngularSepRad) {
                continue
            }
            for ((bandIdx, band) in bandOrder.withIndex()) {
                for (variant in 0 until 3) {
                    val r = sampleRadiusInBand(band, mix64(seed + bandIdx * 31L + angleIdx * 7L), variant)
                    val clear2D = minDistance2D <= 0.0 || existingCoords.all { (er, ea) ->
                        cartesianDistance(r, angle, er, ea) >= minDistance2D
                    }
                    if (clear2D) {
                        return EventSpot(
                            orbit = nearestOrbit(r),
                            angleRad = angle,
                            orbitRadius = r,
                        )
                    }
                }
            }
        }
        return null
    }

    private fun orderSafeBands(
        safeBands: List<RadialBand>,
        existingCoords: List<Pair<Double, Double>>,
        seed: Long,
    ): List<RadialBand> {
        if (safeBands.size <= 1) return safeBands
        val startOffset = ((mix64(seed) ushr 1) % safeBands.size.toLong()).toInt()
        val rotated = safeBands.indices.map { i -> safeBands[(startOffset + i) % safeBands.size] }
        return rotated.sortedBy { band ->
            existingCoords.count { (r, _) -> r >= band.start && r <= band.end }
        }
    }

    private fun buildAngleCandidates(existingAngles: List<Double>, seed: Long): List<Double> {
        val offset = unitFromSeed(mix64(seed xor 0x517cc1b727220a95L)) * (TWO_PI / ANGLE_GRID_STEPS)
        val startStep = ((mix64(seed xor 0x9e3779b97f4a7c15u.toLong()) ushr 1) % ANGLE_GRID_STEPS.toLong()).toInt()
        val result = ArrayList<Double>(ANGLE_GRID_STEPS + existingAngles.size)

        // При 1 активной аномалии ставим вторую на ±120° (от seed), чтобы первые 3 делили
        // круг по 120°, а 4–6-я ложились в середины дуг с идеальным разносом 60°.
        if (existingAngles.size == 1) {
            val base = normalizeAngle(existingAngles[0])
            val sign = if ((mix64(seed) and 1L) == 0L) 1.0 else -1.0
            result += normalizeAngle(base + sign * (TWO_PI / 3.0))
            result += normalizeAngle(base - sign * (TWO_PI / 3.0))
            result += normalizeAngle(base + PI)
        } else if (existingAngles.size >= 2) {
            // Середины крупнейших угловых дуг между уже активными аномалиями
            val sorted = existingAngles.map(::normalizeAngle).sorted()
            val gaps = sorted.indices.map { i ->
                val a = sorted[i]
                val b = if (i + 1 < sorted.size) sorted[i + 1] else sorted[0] + TWO_PI
                val span = b - a
                val mid = normalizeAngle(a + span * 0.5)
                span to mid
            }.sortedByDescending { it.first }
            for ((_, mid) in gaps) {
                result += mid
            }
        }

        // Затем — детерминированная сетка с взаимно-простым шагом для равномерного покрытия
        for (i in 0 until ANGLE_GRID_STEPS) {
            val step = (startStep + i * ANGLE_COPRIME_STEP) % ANGLE_GRID_STEPS
            result += normalizeAngle(offset + step.toDouble() / ANGLE_GRID_STEPS * TWO_PI)
        }
        return result
    }

    private fun sampleRadiusInBand(band: RadialBand, seed: Long, variant: Int): Double {
        val inset = minOf(BAND_EDGE_INSET, band.width * 0.25)
        val lo = band.start + inset
        val hi = band.end - inset
        if (hi <= lo + 1e-9) return band.center
        val baseT = 0.20 + unitFromSeed(mix64(seed)) * 0.60
        val t = when (variant) {
            0 -> baseT
            1 -> 0.50
            else -> 1.0 - baseT
        }
        return lo + (hi - lo) * t
    }

    private fun clampToNearestSafeBand(radius: Double, layout: SystemKeepOutLayout): Double {
        var bestRadius = layout.outerBelt.center
        var bestDist = Double.POSITIVE_INFINITY
        for (band in layout.safeBands) {
            val inset = minOf(BAND_EDGE_INSET, band.width * 0.25)
            val lo = band.start + inset
            val hi = band.end - inset
            val clamped = if (hi <= lo + 1e-9) band.center else radius.coerceIn(lo, hi)
            val dist = abs(clamped - radius)
            if (dist < bestDist - 1e-9) {
                bestDist = dist
                bestRadius = clamped
            }
        }
        return bestRadius
    }

    private fun resolveSanitizedAngle(preferredAngle: Double, placedAngles: List<Double>): Double {
        val base = normalizeNonZeroAngle(preferredAngle)
        if (placedAngles.isEmpty() || minAngularDistance(base, placedAngles) >= FALLBACK_MIN_ANGULAR_SEPARATION_RAD) {
            return base
        }
        val stepRad = Math.toRadians(5.0)
        for (k in 1..36) {
            val plus = normalizeNonZeroAngle(base + k * stepRad)
            if (minAngularDistance(plus, placedAngles) >= FALLBACK_MIN_ANGULAR_SEPARATION_RAD) return plus
            val minus = normalizeNonZeroAngle(base - k * stepRad)
            if (minAngularDistance(minus, placedAngles) >= FALLBACK_MIN_ANGULAR_SEPARATION_RAD) return minus
        }
        var bestAngle = base
        var bestMinDist = minAngularDistance(base, placedAngles)
        for (k in 1 until ANGLE_GRID_STEPS) {
            val cand = normalizeNonZeroAngle(base + k * stepRad)
            val d = minAngularDistance(cand, placedAngles)
            if (d > bestMinDist) {
                bestMinDist = d
                bestAngle = cand
            }
        }
        return bestAngle
    }

    private fun minAngularDistance(angle: Double, others: List<Double>): Double =
        others.minOfOrNull { angularDistanceRad(angle, it) } ?: PI

    private fun cartesianDistance(r1: Double, a1: Double, r2: Double, a2: Double): Double =
        hypot(r1 * cos(a1) - r2 * cos(a2), r1 * sin(a1) - r2 * sin(a2))

    private fun normalizeAngle(angle: Double): Double {
        var value = angle % TWO_PI
        if (value < 0.0) value += TWO_PI
        return value
    }

    private fun normalizeNonZeroAngle(angle: Double): Double {
        val norm = normalizeAngle(angle)
        return if (norm < MIN_NON_ZERO_ANGLE) MIN_NON_ZERO_ANGLE else norm
    }

    private fun mix64(input: Long): Long {
        var z = input + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    private fun unitFromSeed(seed: Long): Double =
        (mix64(seed) ushr 1).toDouble() / Long.MAX_VALUE.toDouble()
}

/**
 * Правила спавна PvE-событий.
 *
 * @see com.voidalliances.core.balance.BalanceConfig.EventRules для настраиваемых
 *   значений (частота, лимит, дистанция) на живом сервере.
 */
object EventSpawnRules {

    /** Не более стольких активных событий в одной системе. */
    const val MAX_ACTIVE_PER_SYSTEM = 2

    /** Минимальная дистанция между событиями (единицы карты). */
    const val MIN_DISTANCE = 1.1

    /** Масштаб орбит в единицах карты — совпадает с `OrbitalMotion.radius(orbit)` (`1.4 + (orbit-1)*0.75`). */
    fun radiusOf(orbit: Int): Double = 1.4 + (orbit - 1).coerceAtLeast(0) * 0.75

    /** Сколько активных событий в системе на момент [now]. */
    fun countActive(systemId: String, anomalies: List<SpaceAnomaly>, now: Long): Int =
        anomalies.count { it.systemId == systemId && it.isActiveAt(now) }

    /** Есть ли свободный слот под новое событие. */
    fun canSpawn(
        systemId: String,
        anomalies: List<SpaceAnomaly>,
        now: Long,
        maxPerSystem: Int = MAX_ACTIVE_PER_SYSTEM,
    ): Boolean = countActive(systemId, anomalies, now) < maxPerSystem.coerceAtLeast(1)

    /** Расстояние между двумя точками системы в плоскости орбит. */
    fun distance(a: EventSpot, b: EventSpot): Double {
        val r1 = if (a.orbitRadius > 0.0) a.orbitRadius else radiusOf(a.orbit)
        val r2 = if (b.orbitRadius > 0.0) b.orbitRadius else radiusOf(b.orbit)
        return hypot(r1 * cos(a.angleRad) - r2 * cos(b.angleRad), r1 * sin(a.angleRad) - r2 * sin(b.angleRad))
    }

    /**
     * Подбирает безопасную свободную точку в системе через [AnomalyKeepOutRings]:
     * строго вне короны звезды и запретных колец всех планет, с угловым разносом `45–60°`
     * и гарантированным детерминированным фолбэком во внешний пояс для плотных систем.
     */
    fun pickSpot(
        systemId: String,
        planets: List<Planet>,
        anomalies: List<SpaceAnomaly>,
        now: Long,
        seed: Long,
        minDistance: Double = MIN_DISTANCE,
    ): EventSpot? = AnomalyKeepOutRings.pickSafeSpot(
        systemId = systemId,
        planets = planets,
        anomalies = anomalies,
        now = now,
        seed = seed,
        minDistance = minDistance,
    )

    /**
     * [V66a-1] Детерминированный выбор типа аномалии по [StarClass] системы
     * и числу газовых гигантов в ней (Вариант A + GOFA-модель).
     */
    fun rollAnomalyType(
        starClass: com.voidalliances.core.model.StarClass,
        gasGiantsInSystem: Int,
        roll: Int,
    ): AnomalyType = com.voidalliances.core.model.GalaxyRules.pickAnomalyType(
        starClass = starClass,
        gasGiantsInSystem = gasGiantsInSystem,
        roll = roll
    )

    /** Повышен ли детерминированно шанс газовой аномалии в системе с гигантами. */
    fun gasAnomalyChance(starClass: com.voidalliances.core.model.StarClass, gasGiantsInSystem: Int): Double =
        com.voidalliances.core.model.GalaxyRules.gasAnomalyChance(starClass, gasGiantsInSystem)

    /**
     * [V71a] Награда газовой аномалии (~0.4 ч базовой часовой выработки GAS с полом HQ 1,
     * концентрированная в чистом GAS без MTL/CRY).
     */
    fun gasAnomalyReward(
        referenceHourly: com.voidalliances.core.model.Resources = com.voidalliances.core.model.Resources(
            metal = 1_200.0,
            gas = 900.0,
            crystals = 450.0
        ),
        config: com.voidalliances.core.balance.BalanceConfig = com.voidalliances.core.balance.BalanceConfig.default(),
    ): com.voidalliances.core.model.Resources {
        val gas = kotlin.math.floor(
            referenceHourly.gas.coerceAtLeast(config.rewardScaling.hq1FloorGas) *
                config.rewardScaling.peacefulAnomalyHours * 1.5
        ).coerceIn(180.0, config.rewardScaling.maxAnomalyGas)
        return com.voidalliances.core.model.Resources(metal = 0.0, gas = gas, crystals = 0.0)
    }
}

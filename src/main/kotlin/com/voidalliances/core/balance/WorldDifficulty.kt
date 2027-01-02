package com.voidalliances.core.balance

import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.StarSystem
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * [V71b] 3-слойная сложность мира по кольцам галактики и прогрессу игрока.
 *
 * - **Кольцо 1 (`SOL` и ближние соседи):** мягкий потолок (`Tier 1–2`, ниже/на уровне
 *   раннего игрока) — комфортный полигон и честное ощущение роста силы на `MK2`.
 * - **Кольцо 2 (среднее кольцо, пограничные системы, обычные цитадели):** зона тактики
 *   (`+15%…+35%` к типовому флоту текущего уровня игрока) — стимулирует разведку,
 *   контр-пик и полный ангар.
 * - **Кольцо 3 (фронтир, пульсары `Vela X-1` / `Cygni-PSR`, элитные цитадели, столицы ИИ):**
 *   цели-маяки (`+60%…+120%`) — долгосрочная мотивация для `Лаборатории 3`, `MK2/MK3`,
 *   технологий и союза.
 *
 * На 100% детерминировано от `seed` и состояния мира (без `Math.random()`).
 */
enum class DifficultyRing(val tier: Int, val displayName: String) {
    RING_1(1, "Кольцо 1 · Ядро"),
    RING_2(2, "Кольцо 2 · Граница"),
    RING_3(3, "Кольцо 3 · Фронтир")
}

object WorldDifficulty {

    /** Определяет кольцо сложности звёздной системы. */
    fun ringOf(
        system: StarSystem?,
        rules: BalanceConfig.WorldDifficultyRules = BalanceConfig.WorldDifficultyRules()
    ): DifficultyRing {
        if (system == null) return DifficultyRing.RING_1
        // Пульсары (Vela X-1, Cygni-PSR) и пиратские цитадели-чокпоинты — всегда цели-маяки Кольца 3.
        if (system.starClass == StarClass.PULSAR || system.checkpoint == HyperCheckpoint.PIRATE_CITADEL) {
            return DifficultyRing.RING_3
        }
        return ringOfCoordinates(system.x, system.y, rules)
    }

    /** Определяет кольцо сложности для галактических координат `(x, y)` (в т. ч. цитаделей межзвёздья). */
    fun ringOfCoordinates(
        x: Double,
        y: Double,
        rules: BalanceConfig.WorldDifficultyRules = BalanceConfig.WorldDifficultyRules()
    ): DifficultyRing {
        val distance = hypot(x, y)
        return when {
            distance <= rules.ring1MaxDistance -> DifficultyRing.RING_1
            distance <= rules.ring2MaxDistance -> DifficultyRing.RING_2
            else -> DifficultyRing.RING_3
        }
    }

    /** Кольцо сложности пиратской цитадели (элитные цитадели `powerTier >= 3` — всегда Кольцо 3). */
    fun ringOfCitadel(
        citadel: PirateCitadel,
        rules: BalanceConfig.WorldDifficultyRules = BalanceConfig.WorldDifficultyRules()
    ): DifficultyRing {
        if (citadel.powerTier >= 3) return DifficultyRing.RING_3
        val geo = ringOfCoordinates(citadel.gx, citadel.gy, rules)
        return if (citadel.powerTier == 2 && geo == DifficultyRing.RING_1) DifficultyRing.RING_2 else geo
    }

    /** Сводная боевая сила флота для единого масштабирования охраны по кольцам. */
    fun fleetPower(ships: Map<ShipType, Int>): Double =
        ships.entries.sumOf { (ship, count) ->
            if (count <= 0) 0.0 else shipUnitPower(ship) * count
        }

    /** Боевая сила одного корабля по каталогу (HP/щит + урон). */
    fun shipUnitPower(ship: ShipType): Double {
        val stats = ship.stats
        return (stats.hp + stats.shield) * 0.25 + stats.damage * 2.5
    }

    /**
     * Типовая боевая мощь флота игрока на текущем уровне развития (ШТАБ, тир флагмана, технологии).
     *
     * Не зависит от числа кораблей на конкретной орбите, чтобы снятие флота не
     * позволяло искусственно занижать охрану Колец 2–3.
     */
    fun typicalPlayerFleetPower(
        playerMaxHq: Int,
        highestFlagshipTier: ShipTier = ShipTier.MK1,
        completedTechs: Int = 0
    ): Double {
        val hq = playerMaxHq.coerceIn(1, 10)
        val tierOrdinal = maxOf(
            highestFlagshipTier.ordinal,
            when {
                hq >= 6 -> ShipTier.MK3.ordinal
                hq >= 4 -> ShipTier.MK2.ordinal
                else -> ShipTier.MK1.ordinal
            }
        )
        val tierBase = when (tierOrdinal) {
            0 -> 720.0
            1 -> 1_450.0
            else -> 2_200.0
        }
        val hqStep = (hq - 1).coerceAtMost(5) * when (tierOrdinal) {
            0 -> 45.0
            1 -> 65.0
            else -> 80.0
        }
        val techMultiplier = 1.0 + completedTechs.coerceIn(0, 12) * 0.015
        return (tierBase + hqStep) * techMultiplier
    }

    /** Типовая мощь игрока по полному снимку [GameState]. */
    fun typicalPlayerFleetPower(state: GameState): Double {
        val playerMaxHq = state.ownedPlanets().maxOfOrNull { it.hqLevel } ?: 1
        val highestTier = highestPlayerFlagshipTier(state)
        val completedTechs = state.techTree.completed.size
        return typicalPlayerFleetPower(playerMaxHq, highestTier, completedTechs)
    }

    private fun highestPlayerFlagshipTier(state: GameState): ShipTier {
        var best = ShipTier.MK1
        state.ownedPlanets().forEach { planet ->
            planet.stationedFleet.forEach { (ship, count) ->
                if (count > 0 && ship.hull == ShipClass.CARRIER && ship.tier.ordinal > best.ordinal) {
                    best = ship.tier
                }
            }
        }
        state.fleets.forEach { mission ->
            if (mission.ownerId == state.player.id) {
                mission.ships.forEach { (ship, count) ->
                    if (count > 0 && ship.hull == ShipClass.CARRIER && ship.tier.ordinal > best.ordinal) {
                        best = ship.tier
                    }
                }
            }
        }
        return best
    }

    /**
     * Детерминированный множитель силы охраны относительно типового флота игрока:
     * - Кольцо 1: `<= ring1MaxMultiplier` (мягкий потолок `0.62..0.88`, Tier 1–2);
     * - Кольцо 2: `[1.15, 1.35]` (`+15%…+35%`);
     * - Кольцо 3: `[1.60, 2.20]` (`+60%…+120%`, элитные цели сдвинуты к верхней половине).
     */
    fun targetMultiplier(
        ring: DifficultyRing,
        seed: Long,
        isElite: Boolean = false,
        rules: BalanceConfig.WorldDifficultyRules = BalanceConfig.WorldDifficultyRules()
    ): Double {
        val u = unitFromSeed(seed)
        return when (ring) {
            DifficultyRing.RING_1 -> {
                val lo = (rules.ring1MaxMultiplier * 0.68).coerceAtLeast(0.45)
                val hi = rules.ring1MaxMultiplier.coerceIn(lo, 1.0)
                lo + (hi - lo) * u
            }
            DifficultyRing.RING_2 -> {
                val lo = rules.ring2MinMultiplier
                val hi = maxOf(lo, rules.ring2MaxMultiplier)
                lo + (hi - lo) * u
            }
            DifficultyRing.RING_3 -> {
                val lo = rules.ring3MinMultiplier
                val hi = maxOf(lo, rules.ring3MaxMultiplier)
                val effectiveLo = if (isElite) lo + (hi - lo) * 0.40 else lo
                effectiveLo + (hi - effectiveLo) * u
            }
        }
    }

    /**
     * Результат подбора охраны и уровня риска (`1..3`) для космической аномалии.
     */
    data class AnomalyGuardProfile(
        val ring: DifficultyRing,
        val guardFleet: Map<ShipType, Int>,
        val defenseMultiplier: Double,
        val riskLevel: Int
    )

    /**
     * Подбирает детерминированный состав охраны аномалии по 3-слойным правилам колец.
     * Мирные аномалии (`ASTEROID_CACHE`, `GAS_ANOMALY`) всегда остаются без охраны с `riskLevel = 1`.
     */
    fun anomalyGuardProfile(
        type: AnomalyType,
        system: StarSystem?,
        playerBaselinePower: Double,
        seed: Long,
        rules: BalanceConfig.WorldDifficultyRules = BalanceConfig.WorldDifficultyRules()
    ): AnomalyGuardProfile {
        val ring = ringOf(system, rules)
        if (type == AnomalyType.ASTEROID_CACHE || type == AnomalyType.GAS_ANOMALY) {
            return AnomalyGuardProfile(
                ring = ring,
                guardFleet = emptyMap(),
                defenseMultiplier = 1.0,
                riskLevel = 1
            )
        }
        val isElite = system?.starClass == StarClass.PULSAR ||
            system?.checkpoint == HyperCheckpoint.PIRATE_CITADEL ||
            type == AnomalyType.PIRATE_AMBUSH
        val mult = targetMultiplier(ring, seed, isElite = isElite, rules = rules)
        val rawTarget = playerBaselinePower.coerceAtLeast(900.0) * mult
        // Кольцо 1 имеет мягкий абсолютный потолок, чтобы игрок на MK2 честно ощущал рост силы в ядре.
        val targetPower = when (ring) {
            DifficultyRing.RING_1 -> minOf(rawTarget, rules.ring1AbsolutePowerCap)
            else -> rawTarget
        }
        val includeCarrier = ring == DifficultyRing.RING_3 && (isElite || targetPower >= 2_400.0)
        val guard = buildGuardFleet(
            targetPower = targetPower,
            ring = ring,
            seed = seed,
            includeCarrier = includeCarrier
        )
        val defenseMult = when (ring) {
            DifficultyRing.RING_1 -> if (type == AnomalyType.PIRATE_AMBUSH) 1.35 else 1.65
            DifficultyRing.RING_2 -> 1.25
            DifficultyRing.RING_3 -> 1.15
        }
        val riskLevel = when (ring) {
            DifficultyRing.RING_1 -> if (type == AnomalyType.PIRATE_AMBUSH) 2 else 1
            DifficultyRing.RING_2 -> 2
            DifficultyRing.RING_3 -> 3
        }
        return AnomalyGuardProfile(
            ring = ring,
            guardFleet = guard,
            defenseMultiplier = defenseMult,
            riskLevel = riskLevel
        )
    }

    /** Подбирает детерминированный флот охраны пиратской цитадели с учётом кольца и прогресса игрока. */
    fun citadelGuardFleet(
        citadel: PirateCitadel,
        playerBaselinePower: Double,
        rules: BalanceConfig.WorldDifficultyRules = BalanceConfig.WorldDifficultyRules()
    ): Map<ShipType, Int> {
        val ring = ringOfCitadel(citadel, rules)
        val seed = citadel.id.hashCode().toLong() * 0x9E37_79B9L xor (citadel.powerTier.toLong() * 31337L)
        val isElite = citadel.powerTier >= 3
        val mult = targetMultiplier(ring, seed, isElite = isElite, rules = rules)
        val rawTarget = playerBaselinePower.coerceAtLeast(900.0) * mult
        val targetPower = if (ring == DifficultyRing.RING_1) {
            minOf(rawTarget, rules.ring1AbsolutePowerCap)
        } else {
            rawTarget
        }
        return buildGuardFleet(
            targetPower = targetPower,
            ring = ring,
            seed = seed,
            includeCarrier = ring == DifficultyRing.RING_3 || citadel.powerTier >= 3
        )
    }

    /**
     * Детерминированно собирает смешанный флот охраны, чей `fleetPower` точно
     * попадает в целевую мощность [targetPower] для заданного [ring].
     */
    fun buildGuardFleet(
        targetPower: Double,
        ring: DifficultyRing,
        seed: Long,
        includeCarrier: Boolean = false
    ): Map<ShipType, Int> {
        val safeTarget = targetPower.coerceAtLeast(350.0)
        // Тир корпусов по кольцу и масштабу цели (Кольцо 1 строго Tier 1–2, без MK3).
        val hullTier = when (ring) {
            DifficultyRing.RING_1 -> if (safeTarget >= 1_250.0) ShipTier.MK2 else ShipTier.MK1
            DifficultyRing.RING_2 -> when {
                safeTarget >= 6_500.0 -> ShipTier.MK3
                safeTarget >= 2_500.0 -> ShipTier.MK2
                else -> ShipTier.MK1
            }
            DifficultyRing.RING_3 -> when {
                safeTarget >= 5_500.0 -> ShipTier.MK3
                safeTarget >= 2_000.0 -> ShipTier.MK2
                else -> ShipTier.MK1
            }
        }
        val carrierTier = when (hullTier) {
            ShipTier.MK3 -> ShipTier.MK3
            ShipTier.MK2 -> ShipTier.MK2
            ShipTier.MK1 -> ShipTier.MK1
        }
        val interceptor = ShipType(ShipClass.INTERCEPTOR, hullTier)
        val fighter = ShipType(ShipClass.FIGHTER, hullTier)
        val bomber = ShipType(ShipClass.BOMBER, hullTier)
        val carrier = ShipType(ShipClass.CARRIER, carrierTier)

        val result = linkedMapOf<ShipType, Int>()
        var remaining = safeTarget

        fun add(ship: ShipType, count: Int) {
            if (count <= 0) return
            result[ship] = (result[ship] ?: 0) + count
            remaining -= shipUnitPower(ship) * count
        }

        if (includeCarrier && remaining >= shipUnitPower(carrier) * 1.45) {
            add(carrier, 1)
        }

        // Баланс классов варьируется детерминированно от seed, чтобы поощрять разведку и контр-пик.
        val variant = Math.floorMod(mix64(seed), 3L).toInt()
        val (bomberShare, fighterShare) = when (variant) {
            0 -> 0.30 to 0.45 // сбалансированный строй
            1 -> 0.42 to 0.33 // тяжёлый ударный строй (контрится перехватчиками)
            else -> 0.18 to 0.52 // истребительный заслон (контрится бомбардировщиками/истребителями)
        }

        val bomberBudget = if (ring == DifficultyRing.RING_1 && safeTarget < 900.0) 0.0 else remaining * bomberShare
        val bomberCount = (bomberBudget / shipUnitPower(bomber)).toInt().coerceAtLeast(0)
        add(bomber, bomberCount)

        val fighterBudget = remaining.coerceAtLeast(0.0) * (fighterShare / (1.0 - bomberShare).coerceAtLeast(0.2))
        val fighterCount = (fighterBudget / shipUnitPower(fighter)).toInt().coerceAtLeast(1)
        add(fighter, fighterCount)

        val intPower = shipUnitPower(interceptor)
        val interceptorCount = if (remaining > 0.0) {
            (remaining / intPower).roundToInt().coerceAtLeast(1)
        } else {
            if (result.values.sum() < 2) 1 else 0
        }
        add(interceptor, interceptorCount)

        // Финальная точная доводка MK1-перехватчиками при крупной остаточной дельте на высоких тирах,
        // чтобы итоговая сила держалась строго в заданном коридоре кольца.
        val fineInt = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val finePower = shipUnitPower(fineInt)
        while (remaining >= finePower * 0.75) {
            add(fineInt, 1)
        }

        return result.filterValues { it > 0 }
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

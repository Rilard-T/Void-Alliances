package com.voidalliances.core.economy

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BiomeYield
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipCatalog
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Все формулы экономики, таймеров и полётов в одном месте.
 *
 * Модуль чистый (без Android и без сети), поэтому его можно использовать
 * и на сервере, и в клиентском предиктивном UI. Авторитетным остаётся сервер:
 * клиентский расчёт — только отображение, сервер пересчитывает всё сам.
 */
object Economy {

    const val SECONDS_PER_HOUR = 3600.0

    /**
     * Множители добычи типа планеты: (metal, gas, crystals).
     *
     * Профильный ресурс типа получает [BalanceConfig.BiomeModifiers.profileMultiplier],
     * остальные — [BalanceConfig.BiomeModifiers.otherMultiplier]. Значения берутся из
     * конфига, поэтому DEV-консоль меняет их на живом сервере, а расчёт остаётся
     * детерминированным (никаких случайных добавок).
     */
    fun biomeProductionMultiplier(
        biome: Biome,
        config: BalanceConfig = BalanceConfig.default()
    ): Triple<Double, Double, Double> {
        val profile = config.biomes.profileMultiplier.coerceAtLeast(0.0)
        val other = config.biomes.otherMultiplier.coerceAtLeast(0.0)
        val balanced = config.biomes.balancedMultiplier.coerceAtLeast(0.0)
        // Газовый гигант не имеет твёрдой поверхности: только газ, без MTL/CRY.
        if (biome == Biome.GAS_GIANT) return Triple(0.0, profile, 0.0)
        return when (biome.yield) {
            BiomeYield.BALANCED -> Triple(balanced, balanced, balanced)
            BiomeYield.METAL -> Triple(profile, other, other)
            BiomeYield.GAS -> Triple(other, profile, other)
            BiomeYield.CRYSTALS -> Triple(other, other, profile)
        }
    }

    /**
     * Биомная совместимость фракции: стартовый биом получает бонус, тот же
     * профиль ресурса — нейтральную надбавку, чужой профиль — штраф.
     * Множитель одинаков для всех ресурсов и входит в реальную добычу.
     */
    fun biomeAffinityMultiplier(biome: Biome, faction: Faction): Double = when {
        biome == faction.startBiome -> 1.08
        biome.yield == faction.startBiome.yield -> 1.04
        else -> 0.92
    }

    /** Радиус сканирования в условных единицах (базовый + за уровень сканера). */
    fun scanRadiusUnits(scannerLevel: Int): Double = scanRadiusUnits(scannerLevel, BalanceConfig.default())

    /** Радиус сканирования с учётом конфига баланса и технологий. */
    fun scanRadiusUnits(
        scannerLevel: Int,
        config: BalanceConfig,
        techTree: TechTreeState = TechTreeState(),
    ): Double {
        val base = 5.0 + config.buildings.scannerRadiusPerLevel * scannerLevel.coerceAtLeast(0)
        return base * TechTree.scannerRangeMultiplier(techTree)
    }

    /** Сканер ур.1+ раскрывает состав гарнизона/флота цели. */
    fun revealsFleetComposition(scannerLevel: Int): Boolean = scannerLevel.coerceAtLeast(0) >= 1

    /** Сканер ур.2+ раскрывает ресурсы и детали аномалий. */
    fun revealsAnomalyDetails(scannerLevel: Int): Boolean = scannerLevel.coerceAtLeast(0) >= 2

    /** Сканер ур.2+ раскрывает точную награду аномалии. */
    fun revealsReward(scannerLevel: Int): Boolean = scannerLevel.coerceAtLeast(0) >= 2

    /** Прибавка скорости верфи за уровень лаборатории. */
    const val TECH_LAB_BUILD_SPEED_PER_LEVEL = 0.1

    /** Прибавка скорости стройки зданий за уровень лаборатории. */
    const val TECH_LAB_UPGRADE_SPEED_PER_LEVEL = 0.05

    /** +10% к скорости верфи за каждый уровень лаборатории. */
    fun techLabBuildSpeedBonus(techLabLevel: Int): Double =
        TECH_LAB_BUILD_SPEED_PER_LEVEL * techLabLevel.coerceAtLeast(0)

    /** +5% к скорости стройки зданий за каждый уровень лаборатории. */
    fun techLabUpgradeSpeedBonus(techLabLevel: Int): Double =
        TECH_LAB_UPGRADE_SPEED_PER_LEVEL * techLabLevel.coerceAtLeast(0)

    /** Скорость строительства кораблей с бонусом TECH_LAB. */
    fun shipBuildSeconds(ship: ShipType, techLabLevel: Int = 0): Long {
        val base = ShipCatalog.buildSeconds(ship.hull, ship.tier)
        val bonus = 1.0 + techLabBuildSpeedBonus(techLabLevel)
        return (base.toDouble() / bonus).toLong().coerceAtLeast(1L)
    }

    /**
     * Бонус HQ к добыче: +5% за каждый уровень HQ на планете.
     * Множитель = 1 + 0.05 * hqLevel.
     */
    const val HQ_PRODUCTION_BONUS_PER_LEVEL = 0.05

    /**
     * Бонус HQ к скорости стройки: +4% за уровень.
     * Длительность = baseSeconds * growth^level / (1 + 0.04 * hqLevel).
     */
    const val HQ_BUILD_SPEED_BONUS_PER_LEVEL = 0.04

    /** Базовая вместимость склада по каждому ресурсу (без склада). */
    const val STORAGE_BASE_CAPACITY = 40_000.0

    /** Прибавка к вместимости за уровень склада (до HQ-множителя). */
    const val STORAGE_CAPACITY_PER_LEVEL = 25_000.0

    /** Цена ускорения: 3 voidCore за каждую начатую минуту. */
    const val SPEEDUP_CORES_PER_MINUTE = 3L

    /** Минимальная цена ускорения, даже если осталось меньше минуты. */
    const val MIN_SPEEDUP_CORES = 1L

    /** Стоимость уровней 1–3 = baseCost * 1.55^currentLevel; с 4+ ступени рост 1.72×. */
    const val UPGRADE_COST_GROWTH = 1.55

    /** Крутой множитель роста стоимости для зданий уровня 4+ (HQ 4+ / мид- и лейт-гейм). */
    const val UPGRADE_COST_GROWTH_MID_LATE = 1.72

    /** Время следующего уровня = baseSeconds * 1.45^currentLevel. */
    const val UPGRADE_TIME_GROWTH = 1.45

    const val MIN_UPGRADE_SECONDS = 5L

    /** Добыча в час на один уровень здания (до всех множителей). */
    private val baseProductionPerHour: Map<BuildingType, Double> = mapOf(
        BuildingType.METAL_MINE to 1_200.0,
        BuildingType.GAS_EXTRACTOR to 900.0,
        BuildingType.CRYSTAL_SYNTHESIZER to 450.0
    )

    /** Базовая стоимость постройки уровня 1 (до роста 1.55^level). */
    private val upgradeBaseCost: Map<BuildingType, Resources> = mapOf(
        BuildingType.HQ to Resources(metal = 1_200.0, gas = 600.0, crystals = 120.0),
        BuildingType.METAL_MINE to Resources(metal = 300.0, gas = 120.0, crystals = 20.0),
        BuildingType.GAS_EXTRACTOR to Resources(metal = 360.0, gas = 160.0, crystals = 30.0),
        BuildingType.CRYSTAL_SYNTHESIZER to Resources(metal = 500.0, gas = 240.0, crystals = 60.0),
        BuildingType.STORAGE to Resources(metal = 400.0, gas = 100.0, crystals = 10.0),
        BuildingType.SHIPYARD to Resources(metal = 800.0, gas = 400.0, crystals = 80.0),
        BuildingType.BARRACKS to Resources(metal = 500.0, gas = 200.0, crystals = 20.0),
        BuildingType.SCANNER to Resources(metal = 600.0, gas = 500.0, crystals = 150.0),
        BuildingType.TECH_LAB to Resources(metal = 1_000.0, gas = 800.0, crystals = 250.0),
        BuildingType.TRADE_HUB to Resources(metal = 700.0, gas = 600.0, crystals = 100.0),
        BuildingType.ORBITAL_DEFENSE to Resources(metal = 900.0, gas = 300.0, crystals = 200.0)
    )

    /** Базовое время постройки уровня 1 в секундах (до роста и бонуса HQ). */
    private val upgradeBaseSeconds: Map<BuildingType, Long> = mapOf(
        BuildingType.HQ to 180L,
        BuildingType.METAL_MINE to 40L,
        BuildingType.GAS_EXTRACTOR to 50L,
        BuildingType.CRYSTAL_SYNTHESIZER to 70L,
        BuildingType.STORAGE to 45L,
        BuildingType.SHIPYARD to 120L,
        BuildingType.BARRACKS to 80L,
        BuildingType.SCANNER to 100L,
        BuildingType.TECH_LAB to 160L,
        BuildingType.TRADE_HUB to 110L,
        BuildingType.ORBITAL_DEFENSE to 140L
    )

    /**
     * Базовая добыча одного здания в час с учётом уровня и бонуса HQ.
     * Используется описаниями построек, чтобы UI показывал те же числа,
     * что и серверный расчёт (биом/фракция/планетарный бонус добавляются сверху).
     */
    fun productionPerHour(type: BuildingType, level: Int, hqLevel: Int = 0): Double {
        val base = baseProductionPerHour[type] ?: return 0.0
        return base * level.coerceAtLeast(0) * (1.0 + HQ_PRODUCTION_BONUS_PER_LEVEL * hqLevel.coerceAtLeast(0))
    }

    /**
     * Добыча ресурсов в секунду для планеты.
     *
     * Формула на каждое здание-добытчик:
     *   basePerHour * level * (1 + planetBonus) * (1 + 0.05 * hqLevel) * factionProduction / 3600
     *
     * VESPERA получает +8% (FactionBonus.productionMultiplier), все остальные — 1.0.
     * Timestamp у результата нулевой: это скорость, а не накопленный объём.
     */
    fun productionPerSecond(
        planet: Planet,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default(),
        techTree: TechTreeState = TechTreeState(),
    ): Resources {
        val hqMultiplier = 1.0 + HQ_PRODUCTION_BONUS_PER_LEVEL * planet.hqLevel.coerceAtLeast(0)
        val factionMultiplier = FactionBonus.productionMultiplier(faction)
        val affinityMultiplier = biomeAffinityMultiplier(planet.biome, faction)
        val bonus = planet.resourceBonus
        val biomeMultiplier = biomeProductionMultiplier(planet.biome, config)

        fun rate(type: BuildingType, planetBonus: Double, resourceMultiplier: Double): Double {
            val base = baseProductionPerHour[type] ?: return 0.0
            // Повреждённые при захвате здания работают вполсилы.
            val levels = planet.slots.filter { it.type == type }.sumOf { it.effectiveLevel.coerceAtLeast(0) }
            if (levels <= 0) return 0.0
            val bonusMult = (1.0 + planetBonus).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val resMult = resourceMultiplier.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            return (base * levels * bonusMult * hqMultiplier * factionMultiplier * affinityMultiplier * resMult /
                SECONDS_PER_HOUR).coerceAtLeast(0.0)
        }

        return Resources(
            metal = rate(
                BuildingType.METAL_MINE,
                bonus.metalPercent,
                biomeMultiplier.first * config.production.metalMultiplier * TechTree.metalProductionMultiplier(techTree)
            ),
            gas = rate(
                BuildingType.GAS_EXTRACTOR,
                bonus.gasPercent,
                biomeMultiplier.second * config.production.gasMultiplier * TechTree.gasProductionMultiplier(techTree)
            ),
            crystals = rate(
                BuildingType.CRYSTAL_SYNTHESIZER,
                bonus.crystalsPercent,
                biomeMultiplier.third * config.production.crystalsMultiplier * TechTree.crystalsProductionMultiplier(techTree)
            )
        )
    }

    /**
     * Вместимость склада по каждому из трёх ресурсов.
     *
     * capacity = (20 000 + 15 000 * storageLevel) * (1 + 0.05 * hqLevel)
     *
     * Склад один на все ресурсы: упрощение, принятое для читаемости баланса.
     */
    fun storageCapacity(planet: Planet): Double {
        val storageLevel = planet.slots
            .filter { it.type == BuildingType.STORAGE }
            .sumOf { it.effectiveLevel }
        return storageCapacityFor(storageLevel, planet.hqLevel)
    }

    /** Вместимость склада по суммарному уровню складов и уровню HQ. */
    fun storageCapacityFor(storageLevel: Int, hqLevel: Int): Double {
        val hqMultiplier = 1.0 + HQ_PRODUCTION_BONUS_PER_LEVEL * hqLevel.coerceAtLeast(0)
        return (STORAGE_BASE_CAPACITY + STORAGE_CAPACITY_PER_LEVEL * storageLevel.coerceAtLeast(0)) * hqMultiplier
    }

    /**
     * Стоимость следующего уровня здания.
     *
     * Старт (`HQ 1–3`, `currentLevel = 0..2`) сохраняет доступный рост `1.55×`,
     * а начиная с 4-го целевого уровня (`currentLevel >= 3`) включается крутая
     * кривая `1.72×` за ступень из [BalanceConfig.CostCurveRules].
     */
    fun upgradeCost(
        type: BuildingType,
        currentLevel: Int,
        config: BalanceConfig = BalanceConfig.default(),
    ): Resources {
        val base = upgradeBaseCost.getValue(type)
        val lvl = currentLevel.coerceAtLeast(0)
        val curve = config.costCurve
        val early = curve.earlyUpgradeGrowth.coerceAtLeast(1.1)
        val late = curve.midLateUpgradeGrowth.coerceAtLeast(1.1)
        val steepAt = curve.steepStartCurrentLevel.coerceAtLeast(1)
        val factor = if (lvl < steepAt) {
            early.pow(lvl.toDouble())
        } else {
            // Переход на крутой шаг: уровень steepAt-1 (например 2 -> целевой ур.3)
            // ещё по ранней кривой, а каждый следующий шаг (целевой 4+) умножается на late.
            early.pow((steepAt - 1).toDouble()) * late.pow((lvl - (steepAt - 1)).toDouble())
        }
        return Resources(
            metal = ceil(base.metal * factor),
            gas = ceil(base.gas * factor),
            crystals = ceil(base.crystals * factor)
        )
    }

    /**
     * [V71a] Удельный топливный вес одного корабля для межзвёздных перелётов.
     */
    fun shipFuelWeight(ship: ShipType): Double {
        val hullWeight = when (ship.hull) {
            ShipClass.INTERCEPTOR -> 1.0
            ShipClass.FIGHTER -> 1.8
            ShipClass.BOMBER -> 2.5
            ShipClass.CARGO -> 3.0
            ShipClass.CARRIER -> 6.0
        }
        val tierMult = when (ship.tier) {
            ShipTier.MK1 -> 1.0
            ShipTier.MK2 -> 1.6
            ShipTier.MK3 -> 2.4
        }
        return hullWeight * tierMult
    }

    /**
     * [V71a] Расход газа `GAS` на межзвёздный вылет.
     *
     * Внутрисистемные полёты, возврат и аварийный варп всегда стоят `0 GAS`
     * (вызывающий проверяет `originSystemId != targetSystemId`).
     * При активном коридоре двух варп-маяков действует скидка `25%`.
     */
    fun interSystemFuelCost(
        ships: Map<ShipType, Int>,
        distanceUnits: Double,
        dualBeaconActive: Boolean = false,
        balanceConfig: BalanceConfig = BalanceConfig.default(),
    ): Double {
        val totalWeight = ships.entries.sumOf { (ship, count) ->
            if (count <= 0) 0.0 else shipFuelWeight(ship) * count
        }
        if (totalWeight <= 0.0 || !distanceUnits.isFinite() || distanceUnits <= 0.0) return 0.0
        val rules = balanceConfig.fuel
        val baseGas = (totalWeight * (distanceUnits / 10.0) * rules.gasPerWeightPer10Units)
            .coerceAtLeast(rules.minInterSystemGas)
        val discounted = if (dualBeaconActive) {
            baseGas * (1.0 - rules.dualBeaconDiscount.coerceIn(0.0, 0.9))
        } else {
            baseGas
        }
        return ceil(discounted).coerceAtLeast(0.0)
    }

    /**
     * [V71a] Возврат `50%` потраченного `GAS` при отмене межзвёздной миссии
     * до входа в варп-прыжок (в первой фазе полёта, до `WarpJumpWindow.LEG_FRACTION`).
     */
    fun cancelFuelRefund(
        fuelGasSpent: Double,
        departureTime: Long,
        arrivalTime: Long,
        now: Long,
        balanceConfig: BalanceConfig = BalanceConfig.default(),
    ): Double {
        if (fuelGasSpent <= Resources.EPSILON) return 0.0
        val duration = (arrivalTime - departureTime).coerceAtLeast(1L)
        val progress = ((now - departureTime).toDouble() / duration.toDouble()).coerceIn(0.0, 1.0)
        if (progress >= WarpJumpWindow.LEG_FRACTION) return 0.0
        val share = balanceConfig.fuel.preJumpCancelRefundShare.coerceIn(0.0, 1.0)
        return floor(fuelGasSpent * share).coerceAtLeast(0.0)
    }

    /**
     * [V71a] Опорная часовая добыча империи с безопасным полом на `HQ 1`.
     * Используется анти-инфляционными генераторами аномалий, цитаделей и контрактов.
     */
    fun referenceHourlyIncome(
        state: GameState,
        config: BalanceConfig = state.balanceConfig,
    ): Resources {
        var metal = 0.0
        var gas = 0.0
        var crystals = 0.0
        state.ownedPlanets().forEach { planet ->
            val rate = productionPerSecond(planet, state.player.faction, config, state.techTree)
            metal += rate.metal * SECONDS_PER_HOUR
            gas += rate.gas * SECONDS_PER_HOUR
            crystals += rate.crystals * SECONDS_PER_HOUR
        }
        val floorRules = config.rewardScaling
        return Resources(
            metal = maxOf(metal, floorRules.hq1FloorMetal),
            gas = maxOf(gas, floorRules.hq1FloorGas),
            crystals = maxOf(crystals, floorRules.hq1FloorCrystals)
        )
    }

    /**
     * [V71a] Анти-инфляционная награда аномалии/цитадели в долях часовой выработки империи.
     */
    fun scaledAnomalyReward(
        hours: Double,
        referenceHourly: Resources,
        config: BalanceConfig = BalanceConfig.default(),
        metalWeight: Double = 1.0,
        gasWeight: Double = 1.0,
        crystalWeight: Double = 1.0,
    ): Resources {
        val safeHours = hours.coerceAtLeast(0.0)
        val caps = config.rewardScaling
        return Resources(
            metal = floor(referenceHourly.metal * safeHours * metalWeight.coerceAtLeast(0.0))
                .coerceIn(0.0, caps.maxAnomalyMetal),
            gas = floor(referenceHourly.gas * safeHours * gasWeight.coerceAtLeast(0.0))
                .coerceIn(0.0, caps.maxAnomalyGas),
            crystals = floor(referenceHourly.crystals * safeHours * crystalWeight.coerceAtLeast(0.0))
                .coerceIn(0.0, caps.maxAnomalyCrystals)
        )
    }

    /**
     * Длительность стройки в секундах.
     *   baseSeconds * 1.45^currentLevel / (1 + 0.04 * hqLevel)
     * Бонус HQ применяется к текущему уровню HQ (для самого HQ — к его уровню).
     * Минимум 5 секунд, чтобы UI успевал показать прогресс.
     */
    fun upgradeDurationSeconds(
        type: BuildingType,
        currentLevel: Int,
        hqLevel: Int,
        techLabLevel: Int = 0,
        techTree: TechTreeState = TechTreeState(),
    ): Long {
        val baseSeconds = upgradeBaseSeconds.getValue(type)
        val growth = UPGRADE_TIME_GROWTH.pow(currentLevel.coerceAtLeast(0).toDouble())
        val hqBonus = 1.0 + HQ_BUILD_SPEED_BONUS_PER_LEVEL * hqLevel.coerceAtLeast(0)
        val techBonus = 1.0 + techLabUpgradeSpeedBonus(techLabLevel)
        val techResearchBonus = TechTree.buildSpeedMultiplier(techTree).coerceAtLeast(1e-6)
        val divisor = (hqBonus * techBonus * techResearchBonus).coerceAtLeast(1e-6)
        return (baseSeconds * growth / divisor).toLong().coerceAtLeast(MIN_UPGRADE_SECONDS)
    }

    /**
     * Цена мгновенного завершения таймера в voidCores по единой формуле [BalanceConfig.SpeedupRules].
     */
    fun speedUpCoreCost(
        remainingMs: Long,
        rules: BalanceConfig.SpeedupRules = BalanceConfig.SpeedupRules(),
        kind: SpeedupKind = SpeedupKind.STANDARD,
    ): Long = rules.costForMs(remainingMs, kind)

    /** Стоимость постройки [count] кораблей. */
    fun shipCost(ship: ShipType, count: Int): Resources =
        ShipCatalog.cost(ship.hull, ship.tier) * count.coerceAtLeast(0).toDouble()

    fun shipBuildSeconds(ship: ShipType): Long = ShipCatalog.buildSeconds(ship.hull, ship.tier)

    /** Стоимость постройки [count] орбитальных турелей на уровне [level]. */
    fun orbitalDefenseCost(level: Int, count: Int): Resources =
        upgradeCost(BuildingType.ORBITAL_DEFENSE, level.coerceAtLeast(0)) * count.coerceAtLeast(0).toDouble()

    /** Время постройки [count] орбитальных турелей на уровне [level]. */
    fun orbitalDefenseBuildSeconds(
        level: Int,
        count: Int,
        techTree: TechTreeState = TechTreeState(),
    ): Long {
        val safeCount = count.coerceAtLeast(0)
        if (safeCount == 0) return 0L
        val safeLevel = level.coerceAtLeast(0)
        return upgradeDurationSeconds(BuildingType.ORBITAL_DEFENSE, safeLevel, safeLevel, techTree = techTree) * safeCount.toLong()
    }

    /** Шаг между соседними орбитами внутри одной системы (условные единицы карты). */
    const val ORBIT_SPACING_UNITS = 2.0

    /** Минимальная дистанция: даже соседние орбиты требуют времени полёта. */
    const val MIN_DISTANCE_UNITS = 4.0

    /**
     * Минимальное время полёта: 12 секунд. Короткий манёвр вокруг планеты
     * не телепортируется, но и не растягивается до минут.
     */
    const val MIN_TRAVEL_SECONDS = 12L

    /** Исторический потолок ускоренного маршрута (оставлен для совместимости и UI). */
    const val MAX_ANOMALY_TRAVEL_SECONDS = 90L

    /** Базовый множитель скорости перелёта, синхронный с `BalanceConfig.default().missions.travelSpeedMultiplier`. */
    const val DEFAULT_TRAVEL_SPEED_MULTIPLIER = 2.5

    /** Дистанция-заглушка, если системы нет в GameState (старый сейв без координат). */
    const val UNKNOWN_SYSTEM_DISTANCE_UNITS = 25.0

    /**
     * Реальная дистанция между двумя точками галактики.
     *
     *  - внутри одной системы: |Δорбит| * ORBIT_SPACING_UNITS, не меньше MIN;
     *  - между системами: евклидово расстояние по координатам [StarSystem].
     *
     * Функция симметрична: порядок аргументов не меняет результат.
     */
    fun distanceUnits(from: StarSystem, fromOrbit: Int, to: StarSystem, toOrbit: Int): Double {
        if (from.id == to.id) {
            return (abs(toOrbit - fromOrbit) * ORBIT_SPACING_UNITS).coerceAtLeast(MIN_DISTANCE_UNITS)
        }
        return hypot(to.x - from.x, to.y - from.y).coerceAtLeast(MIN_DISTANCE_UNITS)
    }

    /**
     * Реальная дистанция внутри системы по 2D-координатам `(x, y)` источника и цели.
     * Учитывает как разницу орбит, так и расположение объектов с разных сторон звезды.
     */
    fun intraSystemDistanceUnits(
        originCoords: Pair<Double, Double>,
        targetCoords: Pair<Double, Double>,
    ): Double {
        val planar = hypot(targetCoords.first - originCoords.first, targetCoords.second - originCoords.second)
        return (planar * ORBIT_SPACING_UNITS).coerceAtLeast(MIN_DISTANCE_UNITS)
    }

    /**
     * Полная дистанция между двумя системами с учётом трёх участков:
     * 1) путь внутри исходной системы от [originCoords] до точки варп-выхода на границе;
     * 2) межсистемный варп по галактическим координатам `(gx, gy)` ([StarSystem.x], [StarSystem.y]);
     * 3) подлёт в целевой системе от границы варп-выхода до [targetCoords].
     */
    fun interSystemDistanceUnits(
        from: StarSystem,
        originCoords: Pair<Double, Double>,
        to: StarSystem,
        targetCoords: Pair<Double, Double>,
    ): Double {
        if (from.id == to.id) return intraSystemDistanceUnits(originCoords, targetCoords)
        val exitCoords = OrbitalMotion.systemBoundaryCoords(from, to)
        val entryCoords = OrbitalMotion.systemBoundaryCoords(to, from)
        val exitLeg = hypot(exitCoords.first - originCoords.first, exitCoords.second - originCoords.second) * 0.5
        val entryLeg = hypot(targetCoords.first - entryCoords.first, targetCoords.second - entryCoords.second) * 0.5
        val warpDistance = hypot(to.x - from.x, to.y - from.y)
        return (exitLeg + warpDistance + entryLeg).coerceAtLeast(MIN_DISTANCE_UNITS)
    }

    /** Универсальный расчёт реальной дистанции с учётом системных и межсистемных координат. */
    fun distanceUnits(
        from: StarSystem,
        originCoords: Pair<Double, Double>,
        to: StarSystem,
        targetCoords: Pair<Double, Double>,
    ): Double = interSystemDistanceUnits(from, originCoords, to, targetCoords)

    /**
     * Время полёта флота в секундах.
     *
     * Скорость флота = скорость самого медленного корабля (бутылочное горлышко),
     * увеличенная фракционным бонусом VESPERA и живым коэффициентом [BalanceConfig.MissionRulesConfig.travelSpeedMultiplier].
     * Tier-множитель скорости уже учтён в `ShipType.stats`.
     *
     *   seconds = distance / (slowestSpeed * factionMult * travelSpeedMultiplier) * 3600
     */
    fun travelSeconds(
        distanceUnits: Double,
        ships: Map<ShipType, Int>,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default(),
        techTree: TechTreeState = TechTreeState(),
    ): Long {
        val activeShips = ships.filterValues { it > 0 }
        if (activeShips.isEmpty()) return 0L
        val slowest = activeShips.keys.minOf { it.stats.speed }
        val speedMult = config.missions.travelSpeedMultiplier
            .takeIf { it.isFinite() && it > 0.0 }
            ?: DEFAULT_TRAVEL_SPEED_MULTIPLIER
        val minSeconds = config.missions.minTravelSeconds.coerceAtLeast(1L)
        if (!distanceUnits.isFinite() || distanceUnits <= 0.0) return minSeconds
        val effectiveSpeed = slowest *
            FactionBonus.speedMultiplier(faction) *
            speedMult *
            TechTree.flightSpeedMultiplier(techTree)
        if (!effectiveSpeed.isFinite() || effectiveSpeed <= 0.0) return minSeconds
        return (distanceUnits / effectiveSpeed * SECONDS_PER_HOUR).toLong()
            .coerceAtLeast(minSeconds)
    }

    /**
     * Время полёта на PvE-аномалию и в разведку.
     *
     * Считается той же честной формулой от дистанции и скорости самого
     * медленного корабля, что и обычный полёт: без искусственного потолка,
     * который уравнивал бы быстрый перехватчик и медленный транспорт.
     */
    fun anomalyTravelSeconds(
        distanceUnits: Double,
        ships: Map<ShipType, Int>,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default(),
        techTree: TechTreeState = TechTreeState(),
    ): Long {
        if (ships.values.none { it > 0 }) return 0L
        return travelSeconds(distanceUnits, ships, faction, config, techTree)
    }

    /** Бонус к скорости полёта от tier корабля (для UI-предпросмотра). */
    fun tierSpeedMultiplier(tier: ShipTier): Double = tier.speedMultiplier
}

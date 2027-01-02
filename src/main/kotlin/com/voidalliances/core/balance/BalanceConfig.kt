package com.voidalliances.core.balance

import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.ceil

/** Тип операции для расчёта стоимости ускорения в VC. */
enum class SpeedupKind {
    /** Стройки, верфь, казармы, орбитальная оборона, исследования. */
    STANDARD,

    /** Капитальный ремонт повреждённого флагмана (×1.5, потолок 35 VC). */
    FLAGSHIP_REPAIR,

    /** Досрочный ФОРСАЖ миссии на орбите (минимум 2 VC при > 60 с, потолок 25 VC). */
    MISSION
}

/** Ступень мягкого урона зданиям планеты по итогам штурма или налёта. */
enum class BattleDamageTier {
    /** Лёгкий налёт или отбитая атака: 5–10%. */
    LIGHT,

    /** Тяжёлый бой или прорыв части секторов: 15–20%. */
    HEAVY,

    /** Полное поражение обороны, захват или глубокий рейд: 30–40%. */
    DECISIVE
}

/**
 * Структурированные параметры баланса, загружаемые сервером.
 *
 * Все поля имеют безопасные значения по умолчанию, поэтому отсутствие файла
 * конфига не ломает сервер, а старые JSON-пресеты (без новых секций) читаются
 * как есть — kotlinx.serialization подставит дефолты для отсутствующих ключей.
 *
 * Конфиг можно менять на живом сервере (`LocalAuthoritativeServer.applyBalance`),
 * сбрасывать к дефолту и экспортировать в JSON из DEV-консоли.
 */
@Serializable
data class BalanceConfig(
    val resourceCaps: ResourceCaps = ResourceCaps(),
    val capture: CaptureRules = CaptureRules(),
    val economy: EconomyRules = EconomyRules(),
    val buildings: BuildingBonuses = BuildingBonuses(),
    val levels: LevelRules = LevelRules(),
    val biomes: BiomeModifiers = BiomeModifiers(),
    val missions: MissionRulesConfig = MissionRulesConfig(),
    val flagship: FlagshipRules = FlagshipRules(),
    val flagshipLimit: FlagshipLimitRules = FlagshipLimitRules(),
    val flagshipVeteran: FlagshipVeteranRules = FlagshipVeteranRules(),
    val flagshipRepair: FlagshipRepairRules = FlagshipRepairRules(),
    val speedup: SpeedupRules = SpeedupRules(),
    val battleDamage: BattleDamageRules = BattleDamageRules(),
    val events: EventRules = EventRules(),
    val production: ProductionRules = ProductionRules(),
    val raids: RaidRules = RaidRules(),
    val rookie: RookieShieldRules = RookieShieldRules(),
    val offline: OfflineRules = OfflineRules(),
    val allianceAi: AllianceAiRules = AllianceAiRules(),
    val flagshipTemplates: FlagshipTemplateRules = FlagshipTemplateRules(),
    val homeDefense: HomeDefenseRules = HomeDefenseRules(),
    val cargoRoutes: CargoRouteRules = CargoRouteRules(),
    val warpBeacons: WarpBeaconRules = WarpBeaconRules(),
    val pirateCitadels: PirateCitadelRules = PirateCitadelRules(),
    val prologue: PrologueRules = PrologueRules(),
    val dailyContracts: DailyContractRules = DailyContractRules(),
    val aiEmpire: AiEmpireRules = AiEmpireRules(),
    val salvageHold: SalvageHoldRules = SalvageHoldRules(),
    val fuel: InterSystemFuelRules = InterSystemFuelRules(),
    val rewardScaling: RewardScalingRules = RewardScalingRules(),
    val costCurve: CostCurveRules = CostCurveRules(),
    val worldDifficulty: WorldDifficultyRules = WorldDifficultyRules()
) {
    @Serializable
    data class ResourceCaps(
        val metal: Double = 1_000_000.0,
        val gas: Double = 1_000_000.0,
        val crystals: Double = 1_000_000.0
    )

    @Serializable
    data class CaptureRules(
        val minimumHqLevel: Int = 3,
        val requiresCombatCore: Boolean = true
    )

    @Serializable
    data class EconomyRules(
        val maxRealDeltaMs: Long = 600_000L,
        val defaultTimeScale: Double = 1.0
    )

    /**
     * Потолки уровней построек.
     *
     * Штаб и обычные здания растут раздельно: темп игры остаётся компактным и
     * не уходит в 20+ уровней. Уже сохранённые сейвы с более высоким уровнем
     * не понижаются — блокируется только следующая прокачка.
     */
    @Serializable
    data class LevelRules(
        /** Максимальный уровень штаба (`HQ`). */
        val maxHqLevel: Int = 15,
        /** Максимальный уровень обычных построек (не выше [BuildingType.MAX_BUILDING_LEVEL]). */
        val maxBuildingLevel: Int = 12,
        /** Независимый потолок орбитальной платформы газового гиганта (HQ там нет). */
        val orbitalPlatformMaxLevel: Int = 8
    ) {
        fun buildingCap(): Int =
            maxBuildingLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)

        fun hqCap(): Int = maxHqLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)

        /** Потолок уровня для конкретного типа здания. */
        fun maxLevelFor(type: BuildingType): Int =
            if (type == BuildingType.HQ) hqCap() else buildingCap()
    }

    @Serializable
    data class BuildingBonuses(
        val techLabBuildSpeedPercentPerLevel: Double = 0.1,
        val scannerRadiusPerLevel: Double = 2.0,
        val tradeHubIncomePercentPerLevel: Double = 0.15
    )

    /**
     * Множители добычи типа планеты.
     *
     * Профильный ресурс типа ([com.voidalliances.core.model.Biome.yield]) получает
     * [profileMultiplier], остальные два — [otherMultiplier]. Дефолты — осторожные
     * +10% / −10%; старые JSON-пресеты с полями metal/gas/crystals просто
     * игнорируются (Json настроен с `ignoreUnknownKeys`).
     */
    @Serializable
    data class BiomeModifiers(
        /** Сильный профильный ресурс биома (4–5 звёзд). */
        val profileMultiplier: Double = 1.35,
        /** Слабые непрофильные ресурсы биома (1–2 звезды). */
        val otherMultiplier: Double = 0.70,
        /** Сбалансированный биом стартовой планеты (ровные ~3 звезды). */
        val balancedMultiplier: Double = 1.05
    )

    /**
     * Тайминги процедур на орбите и параметры перелётов по типу миссии.
     *
     * Динамичный темп в духе GoFA: короткая орбитальная процедура (15–30 с)
     * без зависания флота на орбите по 4–5 минут и ускоренные межсистемные
     * перелёты, настраиваемые из живого [BalanceConfig].
     */
    @Serializable
    data class MissionRulesConfig(
        val attackOrbitMs: Long = 30_000L,
        val spyOrbitMs: Long = 15_000L,
        val transportOrbitMs: Long = 20_000L,
        val deployOrbitMs: Long = 15_000L,
        val colonizeOrbitMs: Long = 30_000L,
        val anomalyOrbitMs: Long = 20_000L,
        /** Максимальное время полёта разведки: старые сейвы сжимаются до него. */
        val spyMaxTravelMs: Long = 180_000L,
        /** Глобальный множитель скорости перелёта между планетами и системами. */
        val travelSpeedMultiplier: Double = 2.5,
        /** Минимальная длительность перелёта в секундах (короткий, но заметный полёт). */
        val minTravelSeconds: Long = 12L,
        /** Потолок длительности полёта на разведку и PvE-аномалии в секундах. */
        val maxAnomalyTravelSeconds: Long = 90L
    ) {
        fun orbitMs(type: MissionType): Long = when (type) {
            MissionType.ATTACK -> attackOrbitMs
            MissionType.SPY -> spyOrbitMs
            MissionType.TRANSPORT -> transportOrbitMs
            MissionType.DEPLOY -> deployOrbitMs
            MissionType.COLONIZE -> colonizeOrbitMs
        }
    }

    /** Вместимость ангара флагмана по тирам, место каждого класса и лимит флагманов. */
    @Serializable
    data class FlagshipRules(
        val mk1Slots: Int = 8,
        val mk2Slots: Int = 12,
        val mk3Slots: Int = 18,
        val interceptorSlots: Int = 1,
        val fighterSlots: Int = 2,
        val bomberSlots: Int = 3,
        /** Базовый лимит флагманов при первой колонии. */
        val maxFlagshipsBase: Int = 1,
        /** Прирост лимита флагманов за каждую следующую колонию. */
        val extraFlagshipsPerColony: Int = 1,
        /** Жёсткий потолок флагманов на империю. */
        val maxFlagshipsAbsolute: Int = 12
    ) {
        fun capacitySlots(tier: ShipTier): Int = when (tier) {
            ShipTier.MK1 -> mk1Slots
            ShipTier.MK2 -> mk2Slots
            ShipTier.MK3 -> mk3Slots
        }.coerceAtLeast(1)

        fun classSlots(hull: ShipClass): Int = when (hull) {
            ShipClass.INTERCEPTOR -> interceptorSlots
            ShipClass.FIGHTER -> fighterSlots
            ShipClass.BOMBER -> bomberSlots
            ShipClass.CARRIER, ShipClass.CARGO -> 0
        }.coerceAtLeast(0)

        /** Допустимое число флагманов (авианосцев) для империи с [colonyCount] колониями. */
        fun maxFlagshipsForEmpire(colonyCount: Int): Int {
            if (colonyCount <= 0) return 0
            val base = maxFlagshipsBase.coerceAtLeast(1)
            val extra = extraFlagshipsPerColony.coerceAtLeast(0)
            val absMax = maxFlagshipsAbsolute.coerceAtLeast(base)
            return (base + (colonyCount - 1) * extra).coerceIn(1, absMax)
        }
    }

    /**
     * Глобальный лимит носителей на империю (один профиль).
     *
     * Лимит зависит не от числа колоний, а от максимального уровня ШТАБА
     * среди колоний игрока: 1–2 → 1, 3–4 → 2, 5–6 → 3, 7+ → 4. Исследованная
     * технология флота ([TechEffect.FLIGHT_SPEED]) даёт +1 к лимиту, но не
     * больше [absoluteMax]. Все поля имеют безопасные дефолты.
     */
    @Serializable
    data class FlagshipLimitRules(
        val hq1To2: Int = 1,
        val hq3To4: Int = 2,
        val hq5To6: Int = 3,
        val hq7Plus: Int = 4,
        /** Бонус за исследованную технологию командования/флота. */
        val commandTechBonus: Int = 1,
        /** Жёсткий потолок носителей на империю. */
        val absoluteMax: Int = 5
    ) {
        /** Базовый лимит по максимальному уровню ШТАБА среди колоний. */
        fun baseLimit(maxHqLevel: Int): Int = when {
            maxHqLevel >= 7 -> hq7Plus
            maxHqLevel >= 5 -> hq5To6
            maxHqLevel >= 3 -> hq3To4
            else -> hq1To2
        }.coerceAtLeast(1)

        /** Итоговый лимит с бонусом технологии, не выше [absoluteMax]. */
        fun limitFor(maxHqLevel: Int, hasCommandTech: Boolean): Int {
            val base = baseLimit(maxHqLevel)
            val bonus = if (hasCommandTech) commandTechBonus.coerceAtLeast(0) else 0
            return (base + bonus).coerceAtMost(absoluteMax.coerceAtLeast(base))
        }

        /** [V66a-2] Лимит от Уровня Командира: плавный рост 1..[absoluteMax]. */
        fun commanderLimitFor(commanderLevel: Int): Int = when {
            commanderLevel >= 12 -> absoluteMax.coerceAtLeast(1)
            commanderLevel >= 8 -> 4
            commanderLevel >= 5 -> 3
            commanderLevel >= 3 -> 2
            else -> 1
        }.coerceIn(1, absoluteMax.coerceAtLeast(1))

        /** [V68] Единый лимит Флагманов: уважает потолок Уровня Командира без обхода через HQ/tech. */
        fun combinedLimitFor(maxHqLevel: Int, hasCommandTech: Boolean, commanderLevel: Int): Int =
            commanderLimitFor(commanderLevel)
    }

    /**
     * Утилитарное ветеранство флагмана: 4 ранга по накопленному опыту.
     *
     * Бонусы только прикладные (ремонт, варп, лут, потери эскорта). Прямых
     * бафов HP или урона нет. Пороги опыта и проценты можно менять на живом
     * сервере; все поля имеют безопасные дефолты.
     */
    @Serializable
    data class FlagshipVeteranRules(
        val rank0Xp: Int = 0,
        val rank1Xp: Int = 100,
        val rank2Xp: Int = 300,
        val rank3Xp: Int = 650,
        val rank1RepairBonus: Double = 0.10,
        val rank2RepairBonus: Double = 0.20,
        val rank3RepairBonus: Double = 0.30,
        val rank1WarpBonus: Double = 0.10,
        val rank2WarpBonus: Double = 0.18,
        val rank3WarpBonus: Double = 0.25,
        val rank1LootBonus: Double = 0.15,
        val rank2LootBonus: Double = 0.30,
        val rank3LootBonus: Double = 0.45,
        val rank2EscortSave: Double = 0.15,
        val rank3EscortSave: Double = 0.25,
        val xpBattleWin: Int = 35,
        val xpPlanetCapture: Int = 60,
        val xpEmergencyWarp: Int = 15
    ) {
        /** Порог опыта каждого ранга (индекс — ранг 0..3). */
        fun thresholds(): List<Int> = listOf(rank0Xp, rank1Xp, rank2Xp, rank3Xp)
    }

    /**
     * Мягкий ступенчатый урон зданиям планеты по итогам штурма.
     *
     * Ни одно здание не сносится в ноль: 5–10% — лёгкий налёт или отбитая
     * атака, 15–20% — тяжёлый бой и прорыв части секторов, 30–40% — полное
     * поражение обороны / захват. Проценты считаются детерминированно от seed
     * в [com.voidalliances.core.combat.GroundAssault].
     */
    @Serializable
    data class BattleDamageRules(
        val lightMinPercent: Int = 5,
        val lightMaxPercent: Int = 10,
        val heavyMinPercent: Int = 15,
        val heavyMaxPercent: Int = 20,
        val decisiveMinPercent: Int = 30,
        val decisiveMaxPercent: Int = 40
    ) {
        fun percentRange(tier: BattleDamageTier): IntRange = when (tier) {
            BattleDamageTier.LIGHT -> lightMinPercent..lightMaxPercent
            BattleDamageTier.HEAVY -> heavyMinPercent..heavyMaxPercent
            BattleDamageTier.DECISIVE -> decisiveMinPercent..decisiveMaxPercent
        }
    }

    /**
     * Стоимость и длительность ремонта повреждённого аварийным варпом флагмана.
     *
     * Ремонт оплачивается со склада планеты, на которой стоит носитель, и
     * блокирует новые боевые вылеты до завершения таймера.
     */
    @Serializable
    data class FlagshipRepairRules(
        val mk1Metal: Double = 1_200.0,
        val mk1Gas: Double = 800.0,
        val mk1Crystals: Double = 150.0,
        val mk1DurationMs: Long = 12L * 60_000L,
        val mk2Metal: Double = 2_400.0,
        val mk2Gas: Double = 1_600.0,
        val mk2Crystals: Double = 320.0,
        val mk2DurationMs: Long = 24L * 60_000L,
        val mk3Metal: Double = 4_200.0,
        val mk3Gas: Double = 2_800.0,
        val mk3Crystals: Double = 600.0,
        val mk3DurationMs: Long = 40L * 60_000L,
        /** Урон, с которым носитель выходит из аварийного варпа. */
        val emergencyDamagePercent: Int = 100
    ) {
        fun cost(tier: ShipTier): Resources = when (tier) {
            ShipTier.MK1 -> Resources(metal = mk1Metal, gas = mk1Gas, crystals = mk1Crystals)
            ShipTier.MK2 -> Resources(metal = mk2Metal, gas = mk2Gas, crystals = mk2Crystals)
            ShipTier.MK3 -> Resources(metal = mk3Metal, gas = mk3Gas, crystals = mk3Crystals)
        }

        fun durationMs(tier: ShipTier): Long = when (tier) {
            ShipTier.MK1 -> mk1DurationMs
            ShipTier.MK2 -> mk2DurationMs
            ShipTier.MK3 -> mk3DurationMs
        }.coerceAtLeast(1_000L)
    }

    /**
     * Единая динамическая формула расчёта стоимости ускорения в `VC` по остатку времени:
     *  - `<= 60 с` и полная длительность `> 2 мин` -> `0 VC` (бесплатный дожим);
     *  - `61..300 с` (1–5 мин) -> `1 VC`;
     *  - `301..900 с` (5–15 мин) -> `2 VC`;
     *  - свыше 15 мин -> `ceil(remainingSec / 900.0)` (+4 VC/час с округлением вверх), потолок `25 VC`;
     *  - капитальный ремонт флагмана: множитель `×1.5` вверх, потолок `35 VC` (`<= 60 с` тоже `0 VC`);
     *  - досрочный ФОРСАЖ миссии: минимум `2 VC` при `> 60 с`, потолок `25 VC`.
     */
    @Serializable
    data class SpeedupRules(
        val freeThresholdSeconds: Long = 60L,
        val tier1MaxSeconds: Long = 300L,
        val tier2MaxSeconds: Long = 900L,
        val stepSecondsAfterTier2: Long = 900L,
        val maxStandardCost: Long = 25L,
        val flagshipRepairMultiplier: Double = 1.5,
        val maxFlagshipRepairCost: Long = 35L,
        val minMissionCost: Long = 2L,
        val maxMissionCost: Long = 25L,
        /** [V65g] Бесплатный дожим `0 VC` только для строек длиннее 2 минут. */
        val freeMinTotalDurationMs: Long = 120_000L
    ) {
        fun baseUncappedCostSeconds(remainingSec: Long): Long {
            if (remainingSec <= freeThresholdSeconds) return 0L
            if (remainingSec <= tier1MaxSeconds) return 1L
            if (remainingSec <= tier2MaxSeconds) return 2L
            val step = stepSecondsAfterTier2.coerceAtLeast(1L)
            return 2L + ceil((remainingSec - tier2MaxSeconds).toDouble() / step.toDouble()).toLong()
        }

        fun costForSeconds(remainingSec: Long, kind: SpeedupKind = SpeedupKind.STANDARD): Long =
            costForSeconds(remainingSec, kind, totalDurationMs = null)

        /**
         * [V65g] Бесплатное завершение за последние `freeThresholdSeconds`
         * разрешено только стройкам/апгрейдам с исходной длительностью строго
         * больше [freeMinTotalDurationMs] (2 минуты). Короткие стройки `<= 2 мин`
         * всегда стоят минимум `1 VC`. `totalDurationMs == null` сохраняет
         * прежнее поведение для старых/UI-вызовов без знания длительности.
         */
        fun costForSeconds(
            remainingSec: Long,
            kind: SpeedupKind,
            totalDurationMs: Long?
        ): Long {
            val freeAllowed = totalDurationMs == null || totalDurationMs > freeMinTotalDurationMs
            if (remainingSec <= freeThresholdSeconds && freeAllowed) return 0L
            val effectiveSec = if (remainingSec <= freeThresholdSeconds) {
                freeThresholdSeconds + 1L
            } else {
                remainingSec
            }
            val base = baseUncappedCostSeconds(effectiveSec)
            return when (kind) {
                SpeedupKind.STANDARD -> base.coerceAtMost(maxStandardCost)
                SpeedupKind.FLAGSHIP_REPAIR -> ceil(base.toDouble() * flagshipRepairMultiplier)
                    .toLong()
                    .coerceAtMost(maxFlagshipRepairCost)
                SpeedupKind.MISSION -> maxOf(base, minMissionCost).coerceAtMost(maxMissionCost)
            }
        }

        fun costForMs(
            remainingMs: Long,
            kind: SpeedupKind = SpeedupKind.STANDARD,
            totalDurationMs: Long? = null
        ): Long {
            if (remainingMs <= 0L) return 0L
            // [V11-06] Таймер в HUD показывает целые секунды с отбрасыванием
            // дробной части, поэтому цена считается от того же числа: иначе
            // «01:00» на экране стоила 1 VC (округление вверх до 61 с).
            val remainingSec = remainingMs / 1000L
            return costForSeconds(remainingSec, kind, totalDurationMs)
        }
    }

    /**
     * Лимит сохранённых шаблонов предзагрузки флагмана на профиль.
     *
     * База — [baseTemplates] шаблона. ШТАБ от 4 уровня добавляет [hq4Bonus],
     * ШТАБ от 7 уровня — ещё [hq7Bonus]. Итог не выше [absoluteMax].
     * Все поля имеют безопасные дефолты для старых JSON-пресетов.
     */
    @Serializable
    data class FlagshipTemplateRules(
        val baseTemplates: Int = 3,
        val hq4Bonus: Int = 1,
        val hq7Bonus: Int = 1,
        val absoluteMax: Int = 5,
        /** Потолок длины имени шаблона. */
        val maxNameLength: Int = 24
    ) {
        /** Лимит шаблонов по максимальному уровню ШТАБА среди колоний игрока. */
        fun limitFor(maxHqLevel: Int): Int {
            var limit = baseTemplates.coerceAtLeast(1)
            if (maxHqLevel >= 4) limit += hq4Bonus.coerceAtLeast(0)
            if (maxHqLevel >= 7) limit += hq7Bonus.coerceAtLeast(0)
            return limit.coerceAtMost(absoluteMax.coerceAtLeast(1))
        }
    }

    /**
     * Защита домашней системы, несгораемый буфер склада и щит после налёта.
     *
     * Домашняя (стартовая) система игрока не теряет колонии: при штурме
     * владелец не меняется, разрешён только ограниченный грабёж склада
     * ([homeLootShare]) и лёгкий урон постройкам ([homeStructureDamagePercent]).
     *
     * Буфер склада защищает часть ресурсов от любого налёта: доля растёт от
     * уровня Склада ([stockBufferPerStorageLevel]) и ШТАБА ([stockBufferPerHqLevel])
     * и не выше [maxStockBufferShare]. Поэтому склад никогда не обнуляется.
     *
     * После успешного налёта на планете включается защитный щит
     * (`Planet.raidShieldUntilMs`): первый налёт — [raidShieldDurationMs],
     * повторный в окне [raidShieldRepeatWindowMs] — [raidShieldRepeatDurationMs],
     * дальше — [raidShieldMaxDurationMs].
     */
    @Serializable
    data class HomeDefenseRules(
        val homeSystemProtected: Boolean = true,
        /** Доля доступных излишков склада, которую можно вывезти из домашней системы. */
        val homeLootShare: Double = 0.10,
        /** Лёгкий урон постройкам домашней планеты, проценты. */
        val homeStructureDamagePercent: Int = 5,
        val stockBufferPerStorageLevel: Double = 0.02,
        val stockBufferPerHqLevel: Double = 0.01,
        val maxStockBufferShare: Double = 0.30,
        val raidShieldDurationMs: Long = 4L * 3_600_000L,
        val raidShieldRepeatDurationMs: Long = 8L * 3_600_000L,
        val raidShieldMaxDurationMs: Long = 12L * 3_600_000L,
        val raidShieldRepeatWindowMs: Long = 24L * 3_600_000L
    )

    /**
     * Лимит авто-маршрутов грузовых транспортов на профиль.
     *
     * База — [baseRoutes]. ШТАБ от 3 уровня даёт [hq3Bonus], от 5 — [hq5Bonus],
     * от 7 — [hq7Bonus]. Исследованная логистическая или торговая технология
     * ([logisticsTechIds]) добавляет [techBonus]. Итог не выше [absoluteMax].
     * [minIntervalMs] задаёт минимальный интервал между повторными запусками
     * одного маршрута, чтобы тик не спамил миссиями.
     */
    @Serializable
    data class CargoRouteRules(
        val baseRoutes: Int = 2,
        val hq3Bonus: Int = 1,
        val hq5Bonus: Int = 1,
        val hq7Bonus: Int = 1,
        val techBonus: Int = 1,
        val absoluteMax: Int = 6,
        val minIntervalMs: Long = 60_000L,
        val logisticsTechIds: List<String> = listOf(
            "LOGISTICS_1",
            "LOGISTICS_2",
            "LOGISTICS_3",
            "PLASMA_DRIVES",
            "XYLAR_PROPULSION"
        )
    ) {
        /** Лимит маршрутов по максимальному ШТАБУ и наличию логистической технологии. */
        fun limitFor(maxHqLevel: Int, hasLogisticsTech: Boolean): Int {
            var limit = baseRoutes.coerceAtLeast(1)
            if (maxHqLevel >= 3) limit += hq3Bonus.coerceAtLeast(0)
            if (maxHqLevel >= 5) limit += hq5Bonus.coerceAtLeast(0)
            if (maxHqLevel >= 7) limit += hq7Bonus.coerceAtLeast(0)
            if (hasLogisticsTech) limit += techBonus.coerceAtLeast(0)
            return limit.coerceAtMost(absoluteMax.coerceAtLeast(1))
        }
    }

    /**
     * Варп-маяки звёздных систем.
     *
     * Один маяк на систему. Маяк строит игрок со склада колонии в этой системе
     * при ШТАБЕ не ниже [requiredHqLevel]. Ускорение межсистемного перелёта
     * ([travelTimeFactor], 0.62 = −38%) работает строго тогда, когда рабочие
     * маяки есть в ОБЕИХ системах — отправления и назначения. Это не
     * мгновенные врата, а короткий варп-коридор.
     *
     * При прорыве обороны налётом маяк получает [raidDamage] целостности и
     * перестаёт работать ниже [operationalIntegrityFloor]. Ремонт возвращает
     * [repairIntegrity] и стоит [repairCostShare] от базовой цены.
     */
    @Serializable
    data class WarpBeaconRules(
        val maxPerSystem: Int = 1,
        val requiredHqLevel: Int = 4,
        val costMetal: Double = 12_000.0,
        val costGas: Double = 8_000.0,
        val costCrystals: Double = 2_400.0,
        val travelTimeFactor: Double = 0.62,
        val operationalIntegrityFloor: Int = 50,
        val maxIntegrity: Int = 100,
        val raidDamage: Int = 35,
        val repairIntegrity: Int = 50,
        val repairCostShare: Double = 0.35
    )

    /**
     * Временные пиратские цитадели в межзвёздном пространстве.
     *
     * Цитадели рождаются детерминированно от seed и временного окна
     * [spawnWindowMs]: одновременно живут [minActive]..[maxActive] целей с
     * таймером жизни [ttlMinMs]..[ttlMaxMs]. Раскрывает цель Сканер колонии
     * ([requiredScannerLevel]) с кулдауном [scanCooldownMs].
     *
     * Награда при штурме — богатые трофеи CRY, немного VC в рамках суточного
     * баланса и повышенный опыт флагмана ([flagshipXpBonus]).
     */
    @Serializable
    data class PirateCitadelRules(
        val minActive: Int = 2,
        val maxActive: Int = 3,
        val spawnWindowMs: Long = 6L * 3_600_000L,
        val ttlMinMs: Long = 6L * 3_600_000L,
        val ttlMaxMs: Long = 12L * 3_600_000L,
        val scanCooldownMs: Long = 180_000L,
        val requiredScannerLevel: Int = 1,
        val rewardMetalBase: Double = 2_400.0,
        val rewardGasBase: Double = 1_800.0,
        val rewardCrystalBase: Double = 900.0,
        val rewardVcBase: Long = 4L,
        val rewardVcCap: Long = 12L,
        val flagshipXpBonus: Int = 60
    )

    /**
     * [V71a] Явная таблица грузового трюма `CARGO` и трофейного отсека всех корпусов
     * по тирам `MK1 / MK2 / MK3` (суммарные единицы `MTL + GAS + CRY`).
     *
     * Инвариант `QA-12`: для обычной логистики трюм есть ТОЛЬКО у `CARGO`
     * (`3000 / 7500 / 15000`); у `CARRIER` и боевого эскорта `cargoCapacity == 0`.
     * Трофейный отсек (`salvageHold`) у флагмана всегда строго меньше трюма `CARGO`
     * своего тира (`1200 < 3000`, `3000 < 7500`, `6000 < 15000`).
     */
    @Serializable
    data class SalvageHoldRules(
        val cargoMk1: Double = 3_000.0,
        val cargoMk2: Double = 7_500.0,
        val cargoMk3: Double = 15_000.0,
        val carrierMk1: Double = 1_200.0,
        val carrierMk2: Double = 3_000.0,
        val carrierMk3: Double = 6_000.0,
        val fighterMk1: Double = 350.0,
        val fighterMk2: Double = 800.0,
        val fighterMk3: Double = 1_600.0,
        val interceptorMk1: Double = 250.0,
        val interceptorMk2: Double = 550.0,
        val interceptorMk3: Double = 1_100.0,
        val bomberMk1: Double = 150.0,
        val bomberMk2: Double = 350.0,
        val bomberMk3: Double = 750.0,
        /** Прибавка к трюму и трофейному отсеку за каждый уровень технологии «Логистика». */
        val logisticsBonusPerLevel: Double = 0.15
    ) {
        fun cargoHoldFor(tier: ShipTier): Double = when (tier) {
            ShipTier.MK1 -> cargoMk1
            ShipTier.MK2 -> cargoMk2
            ShipTier.MK3 -> cargoMk3
        }.coerceAtLeast(0.0)

        fun salvageHoldFor(hull: ShipClass, tier: ShipTier): Double = when (hull) {
            ShipClass.CARGO -> cargoHoldFor(tier)
            ShipClass.CARRIER -> when (tier) {
                ShipTier.MK1 -> carrierMk1
                ShipTier.MK2 -> carrierMk2
                ShipTier.MK3 -> carrierMk3
            }
            ShipClass.FIGHTER -> when (tier) {
                ShipTier.MK1 -> fighterMk1
                ShipTier.MK2 -> fighterMk2
                ShipTier.MK3 -> fighterMk3
            }
            ShipClass.INTERCEPTOR -> when (tier) {
                ShipTier.MK1 -> interceptorMk1
                ShipTier.MK2 -> interceptorMk2
                ShipTier.MK3 -> interceptorMk3
            }
            ShipClass.BOMBER -> when (tier) {
                ShipTier.MK1 -> bomberMk1
                ShipTier.MK2 -> bomberMk2
                ShipTier.MK3 -> bomberMk3
            }
        }.coerceAtLeast(0.0)

        fun logisticsMultiplier(logisticsLevel: Int): Double =
            1.0 + logisticsBonusPerLevel.coerceAtLeast(0.0) * logisticsLevel.coerceAtLeast(0)
    }

    /**
     * [V71a] Топливо `GAS` на межзвёздные вылеты.
     *
     * Внутрисистемные полёты, возврат (`RETURNING`) и аварийный варп всегда бесплатны (`0 GAS`).
     * Активный коридор двух варп-маяков даёт скидку `25%`, а отмена до варп-прыжка возвращает `50%`.
     */
    @Serializable
    data class InterSystemFuelRules(
        val gasPerWeightPer10Units: Double = 9.5,
        val minInterSystemGas: Double = 25.0,
        val dualBeaconDiscount: Double = 0.25,
        val preJumpCancelRefundShare: Double = 0.50
    )

    /**
     * [V71a/V71c] Анти-инфляционная привязка наград аномалий, цитаделей и ежедневных контрактов
     * к базовой часовой добыче империи с безопасным полом на `HQ 1`.
     */
    @Serializable
    data class RewardScalingRules(
        val peacefulAnomalyHours: Double = 0.4,
        val combatAnomalyHours: Double = 0.80,
        val pulsarCitadelHours: Double = 2.0,
        val dailyTaskHours: Double = 0.65,
        val dailySeriesHours: Double = 1.20,
        val hq1FloorMetal: Double = 1_200.0,
        val hq1FloorGas: Double = 900.0,
        val hq1FloorCrystals: Double = 450.0,
        val maxAnomalyMetal: Double = 15_000.0,
        val maxAnomalyGas: Double = 11_000.0,
        val maxAnomalyCrystals: Double = 5_500.0
    )

    /**
     * [V71a/V71c] Двухступенчатая кривая цен построек:
     * быстрый старт `HQ 1–3` (`1.55×`), затем крутой рост `1.95×` за ступень для уровней `4+`.
     */
    @Serializable
    data class CostCurveRules(
        val earlyUpgradeGrowth: Double = 1.55,
        val midLateUpgradeGrowth: Double = 1.95,
        val steepStartCurrentLevel: Int = 3
    )

    /** Пассивная генерация событий и активный поиск сканером. */
    @Serializable
    data class EventRules(
        /** Как часто сервер проверяет пассивный спавн (мс). */
        val passiveCheckMs: Long = 90_000L,
        /** Вероятность спавна на одну проверку (0..1). */
        val passiveChance: Double = 0.18,
        /** Не более стольких активных событий в одной системе. */
        val maxActivePerSystem: Int = 2,
        /** Кулдаун сканера на систему (мс). */
        val scannerCooldownMs: Long = 600_000L,
        /** Время жизни события (мс). */
        val ttlMs: Long = 6L * 60L * 60L * 1000L,
        /** Минимальная дистанция между событиями (в единицах карты). */
        val minDistance: Double = 1.1
    )

    /**
     * Параметры пиратских налётов и защиты новичка.
     *
     * Все значения — константы баланса, которые сервер передаёт в
     * [com.voidalliances.core.raid.RaidResolver] и [com.voidalliances.core.raid.RookieShield].
     */
    @Serializable
    data class RaidRules(
        /** Налёты не чаще одного раза в 12 часов офлайна. */
        val intervalMs: Long = 12 * 3_600_000L,
        /** Шанс налёта на каждом интервале (0..1), детерминированно по seed. */
        val chance: Double = 0.35,
        /** Доля доступных излишков склада при непрорванной обороне. */
        val lootShare: Double = 0.15,
        /** Доля доступных излишков склада, если оборона прорвана. */
        val lootShareBroken: Double = 0.25,
        /** Несгораемый остаток каждого ресурса от текущего запаса склада. */
        val protectedStockShare: Double = 0.20,
        /** Процентная скидка на долю вывоза за каждый уровень ORBITAL_DEFENSE. */
        val turretDiscountPerLevel: Double = 0.05,
        /** Минимальная доля вывоза: успешный грабёж не уходит в 0%. */
        val minLootShare: Double = 0.03,
        /** Предупреждение до прибытия налёта (окно реакции игрока). */
        val warningLeadMs: Long = 30 * 60_000L,
        /** Потолок налётов за одну офлайн-сессию. */
        val maxPerOfflineSession: Int = 2,
        /** Окно догона налётов после отсутствия игрока. */
        val catchUpWindowMs: Long = 48 * 3_600_000L
    )

    /** Защита новичка «Б + В»: HQ <= 3 или возраст аккаунта < 24 часов. */
    @Serializable
    data class RookieShieldRules(
        val maxHqLevel: Int = 3,
        val durationMs: Long = 24 * 3_600_000L
    )

    /**
     * Лёгкая ИИ-симуляция альянсов: заявки, чат, поддержка.
     *
     * Все интервалы — окна детерминированного расписания: ИИ действует
     * не непрерывно, а в окне `createdAt + k * intervalMs`, поэтому
     * офлайн-догон не создаёт лавину сообщений.
     */
    @Serializable
    data class AllianceAiRules(
        /** Потолок участников альянса (ИИ и люди вместе). */
        val maxMembers: Int = 12,
        /** Как часто ИИ-кандидат может подать заявку (мс). */
        val applicationIntervalMs: Long = 5 * 60_000L,
        /** Шанс заявки в окне (0..1). */
        val applicationChance: Double = 0.4,
        /** Через сколько лидер решает по заявке (мс). */
        val applicationDecisionMs: Long = 3 * 60_000L,
        /** Через сколько заявка истекает без решения (мс). */
        val applicationExpireMs: Long = 90 * 60_000L,
        /** Окно коротких реплик в чате (мс). */
        val chatIntervalMs: Long = 4 * 60_000L,
        /** Шанс реплики в окне (0..1). */
        val chatChance: Double = 0.55,
        /** Антиспам-кулдаун между сообщениями (мс). */
        val chatCooldownMs: Long = 2 * 60_000L,
        /** Лимит длины одного сообщения ИИ. */
        val maxChatLength: Int = 120,
        /** Сколько сообщений хранит чат альянса. */
        val maxMessages: Int = 120,
        /** Сколько последних окон догоняем после долгого отсутствия. */
        val maxCatchUpWindows: Int = 4,
        /** Сколько десанта добавляет один ИИ-союзник в поддержке. */
        val supportTroops: Int = 10,
        /** Не более стольких ИИ-союзников поддерживают один налёт. */
        val maxSupportPerRaid: Int = 2,
        /** Кулдаун между поддержками разных налётов (мс). */
        val supportCooldownMs: Long = 30 * 60_000L
    )

    /** Офлайн-догон времени чанками. */
    @Serializable
    data class OfflineRules(
        /** Размер одного расчётного чанка (он же потолок dt за один advance). */
        val chunkMs: Long = 10 * 60_000L,
        /** Сколько времени сервер догоняет после долгого отсутствия (сейв старее — старее). */
        val maxCatchUpMs: Long = 24 * 3_600_000L
    )

    /** Множители добычи ресурсов (биомные модификаторы применяются поверх). */
    @Serializable
    data class ProductionRules(
        val metalMultiplier: Double = 1.0,
        val gasMultiplier: Double = 1.0,
        val crystalsMultiplier: Double = 1.0
    )

    /**
     * Правила ежедневных контрактов (Daily Contracts): 3–5 коротких задач
     * в UTC-сутки и главный дневной бонус серии за выполнение порога (3 из 4).
     *
     * Суммарный суточный приток бесплатных `VC` (~5 VC/день) остаётся в рамках
     * общего суточного потолка вместе с фракционными контрактами (~22–25 VC).
     */
    @Serializable
    data class DailyContractRules(
        val dayDurationMs: Long = 86_400_000L,
        val tasksPerDay: Int = 4,
        val seriesThreshold: Int = 3,
        val taskBaseMetal: Double = 45.0,
        val taskBaseGas: Double = 30.0,
        val taskBaseCrystals: Double = 15.0,
        val vcTaskCount: Int = 2,
        val taskVoidCores: Int = 1,
        val seriesBonusMetal: Double = 140.0,
        val seriesBonusGas: Double = 95.0,
        val seriesBonusCrystals: Double = 50.0,
        val seriesBonusVoidCores: Int = 3
    )

    /**
     * [V69a] Правила живой симуляции ИИ-альянсов на 24-системной карте:
     * 30-минутный пульс, фазы/тиры баз, анти-снежный ком, локальные стычки
     * и честная напряжённость границ с игроком без офлайн-грифинга.
     */
    @Serializable
    data class AiEmpireRules(
        val pulseIntervalMs: Long = 30L * 60_000L,
        val maxOfflinePulses: Int = 2,
        val growthStepsMax: Int = 2,
        val strongholdAgeHours: Int = 6,
        val capitalAgeHours: Int = 24,
        val strongholdPlayerHq: Int = 3,
        val capitalPlayerHq: Int = 5,
        val maxBasesPerAlliance: Int = 10,
        val expansionLeadMargin: Int = 1,
        val skirmishChance: Double = 0.50,
        val maxActiveSkirmishes: Int = 2,
        val captureCooldownMs: Long = 2L * 3_600_000L,
        val captureRatio: Double = 1.35,
        val winRatio: Double = 1.10,
        val playerRaidMinTension: Int = 50,
        val playerRaidCooldownMs: Long = 12L * 3_600_000L,
        val playerRaidMinCommanderLevel: Int = 3,
        val playerRaidPowerMultiplier: Double = 1.20,
        val maxActivePlayerRaids: Int = 1,
        val tensionAttackDelta: Int = 10,
        val tensionCaptureDelta: Int = 15,
        val tensionSpyDelta: Int = 8,
        val tensionDeclineDelta: Int = 2,
        val tensionContractDelta: Int = 5,
        val tensionDecayPerDay: Int = 2,
        /** [V71b] Порог числа колоний игрока для штурма на захват (игрок не падает ниже 2). */
        val captureMinPlayerColonies: Int = 3,
        /** [V71b] Минимальный максимальный HQ игрока для штурма на захват ИИ. */
        val captureMinPlayerHq: Int = 4,
        /** [V71b] Честное время марша штурмового флота ИИ на захват (мин. 45 мин при 1x). */
        val captureAssaultLeadMinMs: Long = 45L * 60_000L,
        /** [V71b] Честное время марша штурмового флота ИИ на захват (макс. 90 мин при 1x). */
        val captureAssaultLeadMaxMs: Long = 90L * 60_000L,
        /** [V71b] Щит передышки после любой попытки захвата ИИ (мин. 8 ч). */
        val postAssaultShieldMinMs: Long = 8L * 3_600_000L,
        /** [V71b] Щит передышки после успешного захвата ИИ (макс. 12 ч). */
        val postAssaultShieldMaxMs: Long = 12L * 3_600_000L,
        /** [V71b] Максимум новых ИИ-атак, планируемых за один длительный офлайн. */
        val maxOfflinePlannedAttacks: Int = 1
    )

    /**
     * [V71b] 3-слойная сложность мира по кольцам галактики и прогрессу игрока.
     */
    @Serializable
    data class WorldDifficultyRules(
        val ring1MaxDistance: Double = 26.0,
        val ring2MaxDistance: Double = 46.0,
        val ring1MaxMultiplier: Double = 0.88,
        val ring1AbsolutePowerCap: Double = 1_450.0,
        val ring2MinMultiplier: Double = 1.15,
        val ring2MaxMultiplier: Double = 1.35,
        val ring3MinMultiplier: Double = 1.60,
        val ring3MaxMultiplier: Double = 2.20
    )

    /** Нормализованная копия: отрицательные/нулевые значения заменяются дефолтом. */
    fun sanitized(): BalanceConfig {
        val d = BalanceConfig()
        fun positive(value: Long, fallback: Long) = if (value > 0L) value else fallback
        fun nonNegative(value: Double) = if (value >= 0.0 && value.isFinite()) value else 1.0
        // Множители добычи держим в осторожном коридоре: опечатка в пресете
        // не должна ни обнулить добычу, ни раздуть её в разы.
        fun cautiousMultiplier(value: Double, fallback: Double) =
            if (value.isFinite() && value > 0.0) value.coerceIn(0.5, 2.0) else fallback
        val safeMinTravel = if (missions.minTravelSeconds > 0L) {
            missions.minTravelSeconds.coerceIn(5L, 600L)
        } else {
            d.missions.minTravelSeconds
        }
        val safeMaxAnomalyTravel = if (missions.maxAnomalyTravelSeconds >= safeMinTravel) {
            missions.maxAnomalyTravelSeconds.coerceIn(safeMinTravel, 1800L)
        } else {
            maxOf(safeMinTravel, d.missions.maxAnomalyTravelSeconds)
        }
        val safeTravelSpeedMult = if (missions.travelSpeedMultiplier.isFinite() && missions.travelSpeedMultiplier > 0.0) {
            missions.travelSpeedMultiplier.coerceIn(0.25, 10.0)
        } else {
            d.missions.travelSpeedMultiplier
        }
        return copy(
            missions = missions.copy(
                attackOrbitMs = positive(missions.attackOrbitMs, d.missions.attackOrbitMs),
                spyOrbitMs = positive(missions.spyOrbitMs, d.missions.spyOrbitMs),
                transportOrbitMs = positive(missions.transportOrbitMs, d.missions.transportOrbitMs),
                deployOrbitMs = positive(missions.deployOrbitMs, d.missions.deployOrbitMs),
                colonizeOrbitMs = positive(missions.colonizeOrbitMs, d.missions.colonizeOrbitMs),
                anomalyOrbitMs = positive(missions.anomalyOrbitMs, d.missions.anomalyOrbitMs),
                spyMaxTravelMs = positive(missions.spyMaxTravelMs, d.missions.spyMaxTravelMs),
                travelSpeedMultiplier = safeTravelSpeedMult,
                minTravelSeconds = safeMinTravel,
                maxAnomalyTravelSeconds = safeMaxAnomalyTravel
            ),
            levels = levels.copy(
                maxHqLevel = levels.maxHqLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                maxBuildingLevel = levels.maxBuildingLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                orbitalPlatformMaxLevel = levels.orbitalPlatformMaxLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)
            ),
            biomes = biomes.copy(
                profileMultiplier = cautiousMultiplier(biomes.profileMultiplier, d.biomes.profileMultiplier),
                otherMultiplier = cautiousMultiplier(biomes.otherMultiplier, d.biomes.otherMultiplier),
                balancedMultiplier = cautiousMultiplier(biomes.balancedMultiplier, d.biomes.balancedMultiplier)
            ),
            battleDamage = battleDamage.copy(
                lightMinPercent = battleDamage.lightMinPercent.coerceIn(1, 60),
                lightMaxPercent = battleDamage.lightMaxPercent.coerceIn(1, 60),
                heavyMinPercent = battleDamage.heavyMinPercent.coerceIn(1, 60),
                heavyMaxPercent = battleDamage.heavyMaxPercent.coerceIn(1, 60),
                decisiveMinPercent = battleDamage.decisiveMinPercent.coerceIn(1, 60),
                decisiveMaxPercent = battleDamage.decisiveMaxPercent.coerceIn(1, 60)
            ),
            flagshipRepair = flagshipRepair.copy(
                mk1Metal = flagshipRepair.mk1Metal.coerceAtLeast(0.0),
                mk1Gas = flagshipRepair.mk1Gas.coerceAtLeast(0.0),
                mk1Crystals = flagshipRepair.mk1Crystals.coerceAtLeast(0.0),
                mk1DurationMs = positive(flagshipRepair.mk1DurationMs, d.flagshipRepair.mk1DurationMs),
                mk2Metal = flagshipRepair.mk2Metal.coerceAtLeast(0.0),
                mk2Gas = flagshipRepair.mk2Gas.coerceAtLeast(0.0),
                mk2Crystals = flagshipRepair.mk2Crystals.coerceAtLeast(0.0),
                mk2DurationMs = positive(flagshipRepair.mk2DurationMs, d.flagshipRepair.mk2DurationMs),
                mk3Metal = flagshipRepair.mk3Metal.coerceAtLeast(0.0),
                mk3Gas = flagshipRepair.mk3Gas.coerceAtLeast(0.0),
                mk3Crystals = flagshipRepair.mk3Crystals.coerceAtLeast(0.0),
                mk3DurationMs = positive(flagshipRepair.mk3DurationMs, d.flagshipRepair.mk3DurationMs),
                emergencyDamagePercent = flagshipRepair.emergencyDamagePercent.coerceIn(1, 100)
            ),
            speedup = speedup.copy(
                freeThresholdSeconds = speedup.freeThresholdSeconds.coerceIn(0L, 300L),
                tier1MaxSeconds = speedup.tier1MaxSeconds.coerceAtLeast(speedup.freeThresholdSeconds.coerceIn(0L, 300L)),
                tier2MaxSeconds = speedup.tier2MaxSeconds.coerceAtLeast(speedup.tier1MaxSeconds),
                stepSecondsAfterTier2 = positive(speedup.stepSecondsAfterTier2, d.speedup.stepSecondsAfterTier2),
                maxStandardCost = speedup.maxStandardCost.coerceAtLeast(1L),
                flagshipRepairMultiplier = if (speedup.flagshipRepairMultiplier.isFinite() && speedup.flagshipRepairMultiplier >= 1.0) {
                    speedup.flagshipRepairMultiplier.coerceAtMost(5.0)
                } else {
                    d.speedup.flagshipRepairMultiplier
                },
                maxFlagshipRepairCost = speedup.maxFlagshipRepairCost.coerceAtLeast(1L),
                minMissionCost = speedup.minMissionCost.coerceAtLeast(1L),
                maxMissionCost = speedup.maxMissionCost.coerceAtLeast(speedup.minMissionCost.coerceAtLeast(1L))
            ),
            flagship = flagship.copy(
                mk1Slots = flagship.mk1Slots.coerceAtLeast(1),
                mk2Slots = flagship.mk2Slots.coerceAtLeast(1),
                mk3Slots = flagship.mk3Slots.coerceAtLeast(1),
                maxFlagshipsBase = flagship.maxFlagshipsBase.coerceAtLeast(1),
                extraFlagshipsPerColony = flagship.extraFlagshipsPerColony.coerceAtLeast(0),
                maxFlagshipsAbsolute = flagship.maxFlagshipsAbsolute.coerceAtLeast(flagship.maxFlagshipsBase.coerceAtLeast(1))
            ),
            events = events.copy(
                passiveCheckMs = positive(events.passiveCheckMs, d.events.passiveCheckMs),
                passiveChance = events.passiveChance.coerceIn(0.0, 1.0),
                maxActivePerSystem = events.maxActivePerSystem.coerceIn(1, 20),
                scannerCooldownMs = positive(events.scannerCooldownMs, d.events.scannerCooldownMs),
                ttlMs = positive(events.ttlMs, d.events.ttlMs),
                minDistance = if (events.minDistance > 0.0) events.minDistance else d.events.minDistance
            ),
            production = production.copy(
                metalMultiplier = nonNegative(production.metalMultiplier),
                gasMultiplier = nonNegative(production.gasMultiplier),
                crystalsMultiplier = nonNegative(production.crystalsMultiplier)
            ),
            raids = raids.copy(
                intervalMs = positive(raids.intervalMs, d.raids.intervalMs),
                chance = raids.chance.coerceIn(0.0, 1.0),
                lootShare = raids.lootShare.coerceIn(0.0, 1.0),
                lootShareBroken = raids.lootShareBroken.coerceIn(0.0, 1.0),
                protectedStockShare = raids.protectedStockShare.coerceIn(0.0, 1.0),
                turretDiscountPerLevel = raids.turretDiscountPerLevel.coerceIn(0.0, 1.0),
                minLootShare = raids.minLootShare.coerceIn(0.0, 1.0),
                warningLeadMs = positive(raids.warningLeadMs, d.raids.warningLeadMs),
                maxPerOfflineSession = raids.maxPerOfflineSession.coerceIn(1, 20),
                catchUpWindowMs = positive(raids.catchUpWindowMs, d.raids.catchUpWindowMs)
            ),
            rookie = rookie.copy(
                maxHqLevel = rookie.maxHqLevel.coerceAtLeast(0),
                durationMs = positive(rookie.durationMs, d.rookie.durationMs)
            ),
            offline = offline.copy(
                chunkMs = positive(offline.chunkMs, d.offline.chunkMs),
                maxCatchUpMs = positive(offline.maxCatchUpMs, d.offline.maxCatchUpMs)
            ),
            allianceAi = allianceAi.copy(
                maxMembers = allianceAi.maxMembers.coerceIn(2, 64),
                applicationIntervalMs = positive(
                    allianceAi.applicationIntervalMs,
                    d.allianceAi.applicationIntervalMs
                ),
                applicationChance = allianceAi.applicationChance.coerceIn(0.0, 1.0),
                applicationDecisionMs = positive(
                    allianceAi.applicationDecisionMs,
                    d.allianceAi.applicationDecisionMs
                ),
                applicationExpireMs = positive(
                    allianceAi.applicationExpireMs,
                    d.allianceAi.applicationExpireMs
                ),
                chatIntervalMs = positive(allianceAi.chatIntervalMs, d.allianceAi.chatIntervalMs),
                chatChance = allianceAi.chatChance.coerceIn(0.0, 1.0),
                chatCooldownMs = nonNegativeMs(allianceAi.chatCooldownMs),
                maxChatLength = allianceAi.maxChatLength.coerceIn(1, 500),
                maxMessages = allianceAi.maxMessages.coerceIn(10, 500),
                maxCatchUpWindows = allianceAi.maxCatchUpWindows.coerceIn(1, 8),
                supportTroops = allianceAi.supportTroops.coerceIn(0, 500),
                maxSupportPerRaid = allianceAi.maxSupportPerRaid.coerceIn(0, 8),
                supportCooldownMs = nonNegativeMs(allianceAi.supportCooldownMs)
            ),
            flagshipTemplates = flagshipTemplates.copy(
                baseTemplates = flagshipTemplates.baseTemplates.coerceIn(1, 20),
                hq4Bonus = flagshipTemplates.hq4Bonus.coerceIn(0, 4),
                hq7Bonus = flagshipTemplates.hq7Bonus.coerceIn(0, 4),
                absoluteMax = flagshipTemplates.absoluteMax.coerceIn(1, 20),
                maxNameLength = flagshipTemplates.maxNameLength.coerceIn(4, 48)
            ),
            homeDefense = homeDefense.copy(
                homeLootShare = homeDefense.homeLootShare.coerceIn(0.0, 1.0),
                homeStructureDamagePercent = homeDefense.homeStructureDamagePercent.coerceIn(0, 40),
                stockBufferPerStorageLevel = homeDefense.stockBufferPerStorageLevel.coerceIn(0.0, 0.5),
                stockBufferPerHqLevel = homeDefense.stockBufferPerHqLevel.coerceIn(0.0, 0.5),
                maxStockBufferShare = homeDefense.maxStockBufferShare.coerceIn(0.0, 0.9),
                raidShieldDurationMs = positive(homeDefense.raidShieldDurationMs, d.homeDefense.raidShieldDurationMs),
                raidShieldRepeatDurationMs = positive(
                    homeDefense.raidShieldRepeatDurationMs,
                    d.homeDefense.raidShieldRepeatDurationMs
                ),
                raidShieldMaxDurationMs = positive(
                    homeDefense.raidShieldMaxDurationMs,
                    d.homeDefense.raidShieldMaxDurationMs
                ),
                raidShieldRepeatWindowMs = positive(
                    homeDefense.raidShieldRepeatWindowMs,
                    d.homeDefense.raidShieldRepeatWindowMs
                )
            ),
            dailyContracts = run {
                val safeTasks = dailyContracts.tasksPerDay.coerceIn(1, 7)
                dailyContracts.copy(
                    dayDurationMs = positive(dailyContracts.dayDurationMs, d.dailyContracts.dayDurationMs),
                    tasksPerDay = safeTasks,
                    seriesThreshold = dailyContracts.seriesThreshold.coerceIn(1, safeTasks),
                    taskBaseMetal = dailyContracts.taskBaseMetal.coerceAtLeast(0.0),
                    taskBaseGas = dailyContracts.taskBaseGas.coerceAtLeast(0.0),
                    taskBaseCrystals = dailyContracts.taskBaseCrystals.coerceAtLeast(0.0),
                    vcTaskCount = dailyContracts.vcTaskCount.coerceIn(0, safeTasks),
                    taskVoidCores = dailyContracts.taskVoidCores.coerceIn(0, 10),
                    seriesBonusMetal = dailyContracts.seriesBonusMetal.coerceAtLeast(0.0),
                    seriesBonusGas = dailyContracts.seriesBonusGas.coerceAtLeast(0.0),
                    seriesBonusCrystals = dailyContracts.seriesBonusCrystals.coerceAtLeast(0.0),
                    seriesBonusVoidCores = dailyContracts.seriesBonusVoidCores.coerceIn(0, 20)
                )
            },
            aiEmpire = aiEmpire.copy(
                pulseIntervalMs = positive(aiEmpire.pulseIntervalMs, d.aiEmpire.pulseIntervalMs),
                maxOfflinePulses = aiEmpire.maxOfflinePulses.coerceIn(0, 6),
                growthStepsMax = aiEmpire.growthStepsMax.coerceIn(1, 6),
                strongholdAgeHours = aiEmpire.strongholdAgeHours.coerceIn(1, 240),
                capitalAgeHours = aiEmpire.capitalAgeHours.coerceAtLeast(aiEmpire.strongholdAgeHours.coerceIn(1, 240)),
                strongholdPlayerHq = aiEmpire.strongholdPlayerHq.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                capitalPlayerHq = aiEmpire.capitalPlayerHq.coerceIn(
                    aiEmpire.strongholdPlayerHq.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                    BuildingType.MAX_BUILDING_LEVEL
                ),
                maxBasesPerAlliance = aiEmpire.maxBasesPerAlliance.coerceIn(2, 24),
                expansionLeadMargin = aiEmpire.expansionLeadMargin.coerceIn(0, 6),
                skirmishChance = if (aiEmpire.skirmishChance.isFinite()) aiEmpire.skirmishChance.coerceIn(0.0, 1.0) else d.aiEmpire.skirmishChance,
                maxActiveSkirmishes = aiEmpire.maxActiveSkirmishes.coerceIn(0, 6),
                captureCooldownMs = nonNegativeMs(aiEmpire.captureCooldownMs),
                captureRatio = if (aiEmpire.captureRatio.isFinite()) aiEmpire.captureRatio.coerceIn(1.0, 5.0) else d.aiEmpire.captureRatio,
                winRatio = if (aiEmpire.winRatio.isFinite()) aiEmpire.winRatio.coerceIn(1.0, 5.0) else d.aiEmpire.winRatio,
                playerRaidMinTension = aiEmpire.playerRaidMinTension.coerceIn(10, 100),
                playerRaidCooldownMs = positive(aiEmpire.playerRaidCooldownMs, d.aiEmpire.playerRaidCooldownMs),
                playerRaidMinCommanderLevel = aiEmpire.playerRaidMinCommanderLevel.coerceIn(1, 20),
                playerRaidPowerMultiplier = if (aiEmpire.playerRaidPowerMultiplier.isFinite()) {
                    aiEmpire.playerRaidPowerMultiplier.coerceIn(0.5, 2.0)
                } else {
                    d.aiEmpire.playerRaidPowerMultiplier
                },
                maxActivePlayerRaids = aiEmpire.maxActivePlayerRaids.coerceIn(0, 3),
                tensionAttackDelta = aiEmpire.tensionAttackDelta.coerceIn(0, 50),
                tensionCaptureDelta = aiEmpire.tensionCaptureDelta.coerceIn(0, 50),
                tensionSpyDelta = aiEmpire.tensionSpyDelta.coerceIn(0, 50),
                tensionDeclineDelta = aiEmpire.tensionDeclineDelta.coerceIn(0, 25),
                tensionContractDelta = aiEmpire.tensionContractDelta.coerceIn(0, 50),
                tensionDecayPerDay = aiEmpire.tensionDecayPerDay.coerceIn(0, 25),
                captureMinPlayerColonies = aiEmpire.captureMinPlayerColonies.coerceIn(2, 20),
                captureMinPlayerHq = aiEmpire.captureMinPlayerHq.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                captureAssaultLeadMinMs = positive(aiEmpire.captureAssaultLeadMinMs, d.aiEmpire.captureAssaultLeadMinMs),
                captureAssaultLeadMaxMs = maxOf(
                    positive(aiEmpire.captureAssaultLeadMinMs, d.aiEmpire.captureAssaultLeadMinMs),
                    positive(aiEmpire.captureAssaultLeadMaxMs, d.aiEmpire.captureAssaultLeadMaxMs)
                ),
                postAssaultShieldMinMs = positive(aiEmpire.postAssaultShieldMinMs, d.aiEmpire.postAssaultShieldMinMs),
                postAssaultShieldMaxMs = maxOf(
                    positive(aiEmpire.postAssaultShieldMinMs, d.aiEmpire.postAssaultShieldMinMs),
                    positive(aiEmpire.postAssaultShieldMaxMs, d.aiEmpire.postAssaultShieldMaxMs)
                ),
                maxOfflinePlannedAttacks = aiEmpire.maxOfflinePlannedAttacks.coerceIn(0, 3)
            ),
            worldDifficulty = run {
                val r1Dist = if (worldDifficulty.ring1MaxDistance.isFinite() && worldDifficulty.ring1MaxDistance > 0.0) {
                    worldDifficulty.ring1MaxDistance.coerceIn(5.0, 100.0)
                } else {
                    d.worldDifficulty.ring1MaxDistance
                }
                val r2Dist = if (worldDifficulty.ring2MaxDistance.isFinite() && worldDifficulty.ring2MaxDistance > r1Dist) {
                    worldDifficulty.ring2MaxDistance.coerceIn(r1Dist + 1.0, 150.0)
                } else {
                    maxOf(r1Dist + 10.0, d.worldDifficulty.ring2MaxDistance)
                }
                val r2Min = if (worldDifficulty.ring2MinMultiplier.isFinite()) {
                    worldDifficulty.ring2MinMultiplier.coerceIn(1.0, 2.5)
                } else {
                    d.worldDifficulty.ring2MinMultiplier
                }
                val r2Max = if (worldDifficulty.ring2MaxMultiplier.isFinite()) {
                    worldDifficulty.ring2MaxMultiplier.coerceIn(r2Min, 3.0)
                } else {
                    maxOf(r2Min, d.worldDifficulty.ring2MaxMultiplier)
                }
                val r3Min = if (worldDifficulty.ring3MinMultiplier.isFinite()) {
                    worldDifficulty.ring3MinMultiplier.coerceIn(1.2, 4.0)
                } else {
                    d.worldDifficulty.ring3MinMultiplier
                }
                val r3Max = if (worldDifficulty.ring3MaxMultiplier.isFinite()) {
                    worldDifficulty.ring3MaxMultiplier.coerceIn(r3Min, 5.0)
                } else {
                    maxOf(r3Min, d.worldDifficulty.ring3MaxMultiplier)
                }
                worldDifficulty.copy(
                    ring1MaxDistance = r1Dist,
                    ring2MaxDistance = r2Dist,
                    ring1MaxMultiplier = if (worldDifficulty.ring1MaxMultiplier.isFinite()) {
                        worldDifficulty.ring1MaxMultiplier.coerceIn(0.4, 1.0)
                    } else {
                        d.worldDifficulty.ring1MaxMultiplier
                    },
                    ring1AbsolutePowerCap = if (worldDifficulty.ring1AbsolutePowerCap.isFinite()) {
                        worldDifficulty.ring1AbsolutePowerCap.coerceIn(400.0, 5_000.0)
                    } else {
                        d.worldDifficulty.ring1AbsolutePowerCap
                    },
                    ring2MinMultiplier = r2Min,
                    ring2MaxMultiplier = r2Max,
                    ring3MinMultiplier = r3Min,
                    ring3MaxMultiplier = r3Max
                )
            },
            salvageHold = salvageHold.copy(
                cargoMk1 = salvageHold.cargoMk1.coerceAtLeast(100.0),
                cargoMk2 = salvageHold.cargoMk2.coerceAtLeast(100.0),
                cargoMk3 = salvageHold.cargoMk3.coerceAtLeast(100.0),
                carrierMk1 = salvageHold.carrierMk1.coerceAtLeast(0.0),
                carrierMk2 = salvageHold.carrierMk2.coerceAtLeast(0.0),
                carrierMk3 = salvageHold.carrierMk3.coerceAtLeast(0.0),
                fighterMk1 = salvageHold.fighterMk1.coerceAtLeast(0.0),
                fighterMk2 = salvageHold.fighterMk2.coerceAtLeast(0.0),
                fighterMk3 = salvageHold.fighterMk3.coerceAtLeast(0.0),
                interceptorMk1 = salvageHold.interceptorMk1.coerceAtLeast(0.0),
                interceptorMk2 = salvageHold.interceptorMk2.coerceAtLeast(0.0),
                interceptorMk3 = salvageHold.interceptorMk3.coerceAtLeast(0.0),
                bomberMk1 = salvageHold.bomberMk1.coerceAtLeast(0.0),
                bomberMk2 = salvageHold.bomberMk2.coerceAtLeast(0.0),
                bomberMk3 = salvageHold.bomberMk3.coerceAtLeast(0.0),
                logisticsBonusPerLevel = if (salvageHold.logisticsBonusPerLevel.isFinite()) {
                    salvageHold.logisticsBonusPerLevel.coerceIn(0.0, 1.0)
                } else {
                    d.salvageHold.logisticsBonusPerLevel
                }
            ),
            fuel = fuel.copy(
                gasPerWeightPer10Units = if (fuel.gasPerWeightPer10Units.isFinite()) {
                    fuel.gasPerWeightPer10Units.coerceIn(0.0, 100.0)
                } else {
                    d.fuel.gasPerWeightPer10Units
                },
                minInterSystemGas = if (fuel.minInterSystemGas.isFinite()) {
                    fuel.minInterSystemGas.coerceIn(0.0, 1_000.0)
                } else {
                    d.fuel.minInterSystemGas
                },
                dualBeaconDiscount = if (fuel.dualBeaconDiscount.isFinite()) {
                    fuel.dualBeaconDiscount.coerceIn(0.0, 0.9)
                } else {
                    d.fuel.dualBeaconDiscount
                },
                preJumpCancelRefundShare = if (fuel.preJumpCancelRefundShare.isFinite()) {
                    fuel.preJumpCancelRefundShare.coerceIn(0.0, 1.0)
                } else {
                    d.fuel.preJumpCancelRefundShare
                }
            ),
            rewardScaling = rewardScaling.copy(
                peacefulAnomalyHours = if (rewardScaling.peacefulAnomalyHours.isFinite()) {
                    rewardScaling.peacefulAnomalyHours.coerceIn(0.05, 5.0)
                } else {
                    d.rewardScaling.peacefulAnomalyHours
                },
                combatAnomalyHours = if (rewardScaling.combatAnomalyHours.isFinite()) {
                    rewardScaling.combatAnomalyHours.coerceIn(0.1, 10.0)
                } else {
                    d.rewardScaling.combatAnomalyHours
                },
                pulsarCitadelHours = if (rewardScaling.pulsarCitadelHours.isFinite()) {
                    rewardScaling.pulsarCitadelHours.coerceIn(0.2, 12.0)
                } else {
                    d.rewardScaling.pulsarCitadelHours
                },
                dailyTaskHours = if (rewardScaling.dailyTaskHours.isFinite()) {
                    rewardScaling.dailyTaskHours.coerceIn(0.1, 5.0)
                } else {
                    d.rewardScaling.dailyTaskHours
                },
                dailySeriesHours = if (rewardScaling.dailySeriesHours.isFinite()) {
                    rewardScaling.dailySeriesHours.coerceIn(0.2, 8.0)
                } else {
                    d.rewardScaling.dailySeriesHours
                },
                hq1FloorMetal = rewardScaling.hq1FloorMetal.coerceAtLeast(100.0),
                hq1FloorGas = rewardScaling.hq1FloorGas.coerceAtLeast(100.0),
                hq1FloorCrystals = rewardScaling.hq1FloorCrystals.coerceAtLeast(50.0),
                maxAnomalyMetal = rewardScaling.maxAnomalyMetal.coerceAtLeast(1_000.0),
                maxAnomalyGas = rewardScaling.maxAnomalyGas.coerceAtLeast(1_000.0),
                maxAnomalyCrystals = rewardScaling.maxAnomalyCrystals.coerceAtLeast(500.0)
            ),
            costCurve = costCurve.copy(
                earlyUpgradeGrowth = if (costCurve.earlyUpgradeGrowth.isFinite()) {
                    costCurve.earlyUpgradeGrowth.coerceIn(1.1, 3.0)
                } else {
                    d.costCurve.earlyUpgradeGrowth
                },
                midLateUpgradeGrowth = if (costCurve.midLateUpgradeGrowth.isFinite()) {
                    costCurve.midLateUpgradeGrowth.coerceIn(1.1, 3.0)
                } else {
                    d.costCurve.midLateUpgradeGrowth
                },
                steepStartCurrentLevel = costCurve.steepStartCurrentLevel.coerceIn(1, 10)
            )
        )
    }

    /** Кулдаун может быть нулевым: 0 — без паузы. */
    private fun nonNegativeMs(value: Long): Long = if (value >= 0L) value else 0L

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun default(): BalanceConfig = BalanceConfig()

        /** Разбор JSON-пресета; при любой ошибке возвращает дефолт (никогда не бросает). */
        fun parseOrNull(text: String): BalanceConfig? {
            if (text.isBlank()) return null
            return runCatching { json.decodeFromString<BalanceConfig>(text).sanitized() }.getOrNull()
        }

        fun load(path: String? = null): BalanceConfig {
            val candidate = path?.let { File(it) }
            if (candidate == null || !candidate.exists() || !candidate.isFile) return default()
            return parseOrNull(candidate.readText()) ?: default()
        }
    }
}

/**
 * Опциональный 7-шаговый пролог-трекер: заголовки, описания и небольшие
 * награды в `MTL` / `GAS` / `CRY` (плюс `VC` на финальном шаге).
 *
 * Правила не блокируют игру: шаг только описывает механику, а награду игрок
 * забирает сам. Список имеет дефолт, поэтому старые JSON-пресеты читаются
 * без ошибок.
 */
@Serializable
data class PrologueRules(
    val steps: List<Step> = defaultSteps()
) {
    @Serializable
    data class Step(
        val id: String = "",
        val title: String = "",
        val description: String = "",
        val rewardMetal: Double = 0.0,
        val rewardGas: Double = 0.0,
        val rewardCrystals: Double = 0.0,
        val rewardVoidCores: Long = 0L
    ) {
        /** Награда на склад колонии (VC начисляется отдельно в профиль). */
        val reward: Resources
            get() = Resources(metal = rewardMetal, gas = rewardGas, crystals = rewardCrystals)
    }

    companion object {
        /** Id финального шага с дополнительной наградой в VC. */
        const val FINAL_STEP_ID = "hq_upgrade"

        fun defaultSteps(): List<Step> = listOf(
            Step(
                id = "mine_upgrade",
                title = "ДОБЫЧА",
                description = "Улучшите шахту MTL, GAS или CRY до уровня 2.",
                rewardMetal = 110.0,
                rewardGas = 45.0,
                rewardCrystals = 30.0
            ),
            Step(
                id = "shipyard_built",
                title = "ВЕРФЬ",
                description = "Постройте или улучшите Верфь.",
                rewardMetal = 145.0,
                rewardGas = 60.0,
                rewardCrystals = 45.0
            ),
            Step(
                id = "barracks_marines",
                title = "КАЗАРМА",
                description = "Постройте Казарму и держите не менее 5 единиц десанта.",
                rewardMetal = 85.0,
                rewardGas = 65.0,
                rewardCrystals = 35.0
            ),
            Step(
                id = "first_ship",
                title = "ПЕРВЫЙ КОРАБЛЬ",
                description = "Постройте хотя бы один корабль в Верфи.",
                rewardMetal = 130.0,
                rewardGas = 85.0,
                rewardCrystals = 60.0
            ),
            Step(
                id = "research_started",
                title = "ИССЛЕДОВАНИЕ",
                description = "Запустите или завершите технологию в дереве технологий.",
                rewardMetal = 75.0,
                rewardGas = 100.0,
                rewardCrystals = 70.0
            ),
            Step(
                id = "expedition_sent",
                title = "РАЗВЕДКА",
                description = "Отправьте флот в разведку, к аномалии или в перелёт.",
                rewardMetal = 115.0,
                rewardGas = 75.0,
                rewardCrystals = 100.0
            ),
            Step(
                id = "hq_upgrade",
                title = "ШТАБ",
                description = "Улучшите ШТАБ до уровня 2 или выполните контракт связного.",
                rewardMetal = 180.0,
                rewardGas = 145.0,
                rewardCrystals = 145.0,
                rewardVoidCores = 3L
            )
        )
    }
}

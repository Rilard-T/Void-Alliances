package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.raid.RaidIntel
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Человекочитаемый эффект здания: что оно делает сейчас и что даст
 * следующий уровень.
 *
 * Значения берутся из тех же констант/формул [Economy], что и серверный
 * расчёт, поэтому описание не может «разойтись» с реальным балансом
 * (раньше сканер и лаборатория показывали только уровень без процентов).
 */
data class BuildingEffect(
    /** Что делает здание. */
    val description: String,
    /** Эффект текущего уровня. */
    val current: String,
    /** Эффект следующего уровня (для максимального совпадает с текущим). */
    val next: String,
)

object BuildingEffects {

    fun describe(
        type: BuildingType,
        level: Int,
        hqLevel: Int,
        techLabLevel: Int = 0,
        config: BalanceConfig = BalanceConfig.default(),
        tradeHubLevel: Int = level,
    ): BuildingEffect = when (type) {
        BuildingType.HQ -> {
            val now = Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * level
            val next = Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * (level + 1)
            val buildNow = Economy.HQ_BUILD_SPEED_BONUS_PER_LEVEL * level
            val buildNext = Economy.HQ_BUILD_SPEED_BONUS_PER_LEVEL * (level + 1)
            BuildingEffect(
                description = "Штаб задаёт потолок уровней зданий и ускоряет всю планету",
                current = "+${percent(now)} добычи и склада, +${percent(buildNow)} скорости стройки",
                next = "+${percent(next)} добычи и склада, +${percent(buildNext)} скорости стройки",
            )
        }

        BuildingType.METAL_MINE, BuildingType.GAS_EXTRACTOR, BuildingType.CRYSTAL_SYNTHESIZER -> {
            val name = when (type) {
                BuildingType.METAL_MINE -> "металла"
                BuildingType.GAS_EXTRACTOR -> "газа"
                else -> "кристаллов"
            }
            BuildingEffect(
                description = "Добыча $name; бонус биома и фракции добавляются сверху",
                current = "${perHour(type, level, hqLevel)} $name/ч",
                next = "${perHour(type, level + 1, hqLevel)} $name/ч",
            )
        }

        BuildingType.STORAGE -> {
            val now = Economy.storageCapacityFor(level, hqLevel)
            val next = Economy.storageCapacityFor(level + 1, hqLevel)
            BuildingEffect(
                description = "Увеличивает вместимость склада по каждому ресурсу",
                current = "склад ${amount(now)} ед.",
                next = "склад ${amount(next)} ед.",
            )
        }

        BuildingType.SHIPYARD -> {
            val nowTier = shipTierForLevel(level)
            val nextTier = shipTierForLevel(level + 1)
            BuildingEffect(
                description = "Открывает тяжёлые корпуса и ускоряет сборку флота",
                current = "доступно: $nowTier",
                next = "доступно: $nextTier",
            )
        }

        BuildingType.BARRACKS -> {
            val nowTier = troopTierForLevel(level)
            val nextTier = troopTierForLevel(level + 1)
            BuildingEffect(
                description = "Открывает тяжёлый десант для штурма планет",
                current = "доступно: $nowTier",
                next = "доступно: $nextTier",
            )
        }

        BuildingType.SCANNER -> {
            val now = Economy.scanRadiusUnits(level, config)
            val next = Economy.scanRadiusUnits(level + 1, config)
            val reveal = when {
                Economy.revealsAnomalyDetails(level) -> "виден состав, ресурсы и награды"
                Economy.revealsFleetComposition(level) -> "виден состав гарнизона и флота"
                else -> "виден только факт наличия цели"
            }
            val revealNext = when {
                Economy.revealsAnomalyDetails(level + 1) -> "виден состав, ресурсы и награды"
                Economy.revealsFleetComposition(level + 1) -> "виден состав гарнизона и флота"
                else -> "виден только факт наличия цели"
            }
            // Ступень разведки налётов берётся из [RaidIntel], поэтому описание
            // показывает те же пороги: таймер со сканера 2, сила и состав — с 4.
            val raidNow = RaidIntel.intelSummary(RaidIntel.tierFor(level))
            val raidNext = RaidIntel.intelSummary(RaidIntel.tierFor(level + 1))
            val raidMilestone = RaidIntel.nextUnlock(level)
            BuildingEffect(
                description = "Радиус обзора и раскрытие разведданных ($reveal)",
                current = "радиус ${radius(now)} (+${radius(config.buildings.scannerRadiusPerLevel)}/ур.) · " +
                    "налёты: $raidNow",
                next = buildString {
                    append("радиус ${radius(next)}; $revealNext · налёты: $raidNext")
                    raidMilestone?.let { append(" · далее: $it") }
                },
            )
        }

        BuildingType.TECH_LAB -> {
            val buildNow = Economy.techLabBuildSpeedBonus(level)
            val buildNext = Economy.techLabBuildSpeedBonus(level + 1)
            val timeNow = Economy.techLabUpgradeSpeedBonus(level)
            val timeNext = Economy.techLabUpgradeSpeedBonus(level + 1)
            BuildingEffect(
                description = "Ускоряет производство флота и стройку зданий",
                current = "+${percent(buildNow)} к скорости верфи, +${percent(timeNow)} к стройке",
                next = "+${percent(buildNext)} к скорости верфи, +${percent(timeNext)} к стройке",
            )
        }

        BuildingType.TRADE_HUB -> {
            BuildingEffect(
                description = "Пассивный доход SC (кредиты) и бонус транспортных рейсов",
                current = "+${tradeHubLevel} SC/с, рейс +${amount(150.0 * tradeHubLevel.coerceAtLeast(1))} MTL / ${amount(75.0 * tradeHubLevel.coerceAtLeast(1))} GAS",
                next = "+${tradeHubLevel + 1} SC/с, рейс +${amount(150.0 * (tradeHubLevel + 1))} MTL / ${amount(75.0 * (tradeHubLevel + 1))} GAS",
            )
        }

        BuildingType.ORBITAL_DEFENSE -> BuildingEffect(
            description = "Планетарная ПВО: усиливает оборону колонии, ведёт огонь по штурмующему флоту и снижает потери от налётов",
            current = "батарей ПВО: $level · защита орбиты и от налётов",
            next = "батарей ПВО: ${level + 1} · выше плотность огня и защита",
        )
    }

    private fun perHour(type: BuildingType, level: Int, hqLevel: Int): String =
        amount(Economy.productionPerHour(type, level, hqLevel))

    private fun shipTierForLevel(level: Int): String = when {
        level >= 3 -> "MK1 + MK2 + MK3"
        level >= 2 -> "MK1 + MK2"
        level >= 1 -> "MK1"
        else -> "нет"
    }

    private fun troopTierForLevel(level: Int): String = when {
        level >= 3 -> "Пехота + Мех + Осадный танк"
        level >= 2 -> "Пехота + Мех"
        level >= 1 -> "Пехота"
        else -> "нет"
    }

    private fun percent(value: Double): String =
        "${(value * 100.0).roundToLong()}%"

    private fun radius(value: Double): String =
        String.format(Locale.US, "%.1f", value)

    private fun amount(value: Double): String = when {
        value >= 1_000_000 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
        value >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
        else -> value.roundToLong().toString()
    }
}

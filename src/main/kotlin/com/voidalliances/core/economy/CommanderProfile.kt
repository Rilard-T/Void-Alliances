package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.CombatRules
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.tech.TechTreeState
import java.util.Locale
import kotlin.math.roundToLong

/** Одна строка бонуса в профиле командира. */
data class CommanderBonus(
    val label: String,
    val value: String,
    val detail: String = "",
)

/** Краткая сводка по колонии для списка планет империи. */
data class ColonySummary(
    val planetId: String,
    val name: String,
    val systemId: String,
    val systemName: String,
    val biomeName: String,
    val hqLevel: Int,
    val production: Resources,
    val resources: Resources,
    val fleetCount: Int,
    val garrisonCount: Int,
    val isUpgrading: Boolean,
    /** Уровень лаборатории именно на этой планете. */
    val techLabLevel: Int = 0,
    /**
     * Уровень сканера на этой планете: от него зависит ступень разведданных
     * о налётах ([com.voidalliances.core.raid.RaidIntel]).
     */
    val scannerLevel: Int = 0,
    /**
     * Бонусы зданий этой планеты. Они действуют строго локально:
     * лаборатория на Helios не ускоряет верфь на другой колонии.
     */
    val bonuses: List<CommanderBonus> = emptyList(),
)

/**
 * Сводный профиль командира: все модификаторы, собранные из фракции, зданий
 * и прогресса, плюс список колоний империи.
 *
 * Считается только из [GameState] и тех же формул [Economy]/[CombatRules],
 * что и сервер, поэтому UI не дублирует баланс и не может показать
 * проценты, которых нет в игре.
 */
data class CommanderProfile(
    val factionName: String,
    val rank: String,
    val colonyCount: Int,
    val totalResources: Resources,
    val productionPerSecond: Resources,
    val bonuses: List<CommanderBonus>,
    val colonies: List<ColonySummary>,
)

fun GameState.commanderProfile(config: BalanceConfig = balanceConfig): CommanderProfile {
    val owned = ownedPlanets()
    val tradeHubLevels = owned.sumOf { planet ->
        planet.slots.filter { it.type == BuildingType.TRADE_HUB }.sumOf { it.level }
    }
    val topHq = owned.maxOfOrNull { it.hqLevel } ?: 0
    val totalShips = owned.sumOf { planet -> planet.stationedFleet.values.sum() }
    val totalTroops = owned.sumOf { planet -> planet.garrison.values.sum() }
    val captureUnlocked = topHq >= config.capture.minimumHqLevel

    val bonuses = buildList {
        // Бонусы зданий здесь НЕ суммируются по империи: они считаются по
        // каждой планете отдельно (см. ColonySummary.bonuses) и действуют
        // только там, где здание реально построено.
        add(
            CommanderBonus(
                label = "ЛОГИСТИКА · ТОРГОВЛЯ",
                value = "+$tradeHubLevels SC/с",
                detail = "пассивный доход торговых узлов империи"
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · ДОБЫЧА",
                value = formatMultiplierPercent(FactionBonus.productionMultiplier(player.faction)),
                detail = player.faction.displayNameRu
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · ПОЛЁТ",
                value = formatMultiplierPercent(FactionBonus.speedMultiplier(player.faction)),
                detail = "влияет на время миссий"
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · ЩИТ / БРОНЯ",
                value = formatMultiplierPercent(FactionBonus.shieldMultiplier(player.faction)),
                detail = "модификатор обороны в бою"
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · УРОН",
                value = formatMultiplierPercent(FactionBonus.damageMultiplier(player.faction)),
                detail = "модификатор оружия в бою"
            )
        )
        add(
            CommanderBonus(
                label = "БОЙ · УКЛОНЕНИЕ",
                value = "+${percent(CombatRules.evasionChance(player.faction))}",
                detail = "шанс полностью уйти от залпа"
            )
        )
        add(
            CommanderBonus(
                label = "ШТУРМ · ЗАХВАТ",
                value = if (captureUnlocked) "открыт" else "HQ ${config.capture.minimumHqLevel}+",
                detail = "порог протектората: HQ ${config.capture.minimumHqLevel}"
            )
        )
        add(
            CommanderBonus(
                label = "ФЛОТ И ДЕСАНТ",
                value = "$totalShips кор. / $totalTroops ед.",
                detail = "суммарно по всем колониям"
            )
        )
    }

    val systems = systems.associateBy { it.id }
    val colonies = owned.map { planet ->
        ColonySummary(
            planetId = planet.id,
            name = planet.name,
            systemId = planet.systemId,
            systemName = systems[planet.systemId]?.name ?: planet.systemId,
            biomeName = planet.biome.displayName,
            hqLevel = planet.hqLevel,
            production = Economy.productionPerSecond(planet, player.faction, config, techTree),
            resources = planet.resources,
            fleetCount = planet.stationedFleet.values.sum(),
            garrisonCount = planet.garrison.values.sum(),
            isUpgrading = planet.slots.any { it.isUpgrading } || planet.hasProductionInProgress,
            techLabLevel = planet.techLabLevel,
            scannerLevel = planet.scannerLevel,
            bonuses = planetBonuses(planet, config, techTree),
        )
    }

    return CommanderProfile(
        factionName = player.faction.displayNameRu,
        rank = rankOf(topHq),
        colonyCount = owned.size,
        totalResources = empireResources(),
        productionPerSecond = empireProductionPerSecond(config),
        bonuses = bonuses,
        colonies = colonies,
    )
}

/**
 * Бонусы построек одной планеты.
 *
 * Все они применяются только к этой планете: лаборатория ускоряет верфь и
 * стройку там, где стоит, сканер раскрывает цели для полётов с этой планеты,
 * а HQ усиливает её добычу/склад/стройку.
 */
private fun planetBonuses(
    planet: Planet,
    config: BalanceConfig,
    techTree: TechTreeState = TechTreeState(),
): List<CommanderBonus> = buildList {
    if (planet.scannerLevel > 0) {
        add(
            CommanderBonus(
                label = "СКАНЕР · ОБЗОР",
                value = "${formatUnits(Economy.scanRadiusUnits(planet.scannerLevel, config, techTree))} ед.",
                detail = "уровень ${planet.scannerLevel} · только полёты с этой планеты"
            )
        )
    }
    if (planet.techLabLevel > 0) {
        add(
            CommanderBonus(
                label = "ЛАБОРАТОРИЯ · ВЕРФЬ",
                value = "+${percent(Economy.techLabBuildSpeedBonus(planet.techLabLevel))}",
                detail = "уровень ${planet.techLabLevel} · только эта планета"
            )
        )
        add(
            CommanderBonus(
                label = "ЛАБОРАТОРИЯ · СТРОЙКА",
                value = "+${percent(Economy.techLabUpgradeSpeedBonus(planet.techLabLevel))}",
                detail = "только эта планета"
            )
        )
    }
    if (planet.hqLevel > 0) {
        add(
            CommanderBonus(
                label = "ШТАБ · ДОБЫЧА",
                value = "+${percent(Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * planet.hqLevel)}",
                detail = "HQ ${planet.hqLevel} · только эта планета"
            )
        )
        add(
            CommanderBonus(
                label = "ШТАБ · СТРОЙКА",
                value = "+${percent(Economy.HQ_BUILD_SPEED_BONUS_PER_LEVEL * planet.hqLevel)}",
                detail = "только стройки на этой планете"
            )
        )
    }
}

/** Удобный доступ к производству колонии (для UI). */
fun Planet.productionPerSecond(faction: com.voidalliances.core.model.Faction): Resources =
    Economy.productionPerSecond(this, faction)

private fun rankOf(hq: Int): String = when {
    hq <= 1 -> "Кадет"
    hq <= 3 -> "Лейтенант"
    hq <= 5 -> "Капитан"
    hq <= 8 -> "Командор"
    else -> "Адмирал"
}

private fun percent(value: Double): String = "${(value * 100.0).roundToLong()}%"

private fun formatUnits(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun formatMultiplier(value: Double): String = String.format(Locale.US, "%.2f", value)

/** [V67b] Форматирует множитель фракции (`1.0`, `1.15`, `1.07`) как чистый процент (`+0%`, `+15%`, `+7%`). */
private fun formatMultiplierPercent(multiplier: Double): String {
    val pct = ((multiplier - 1.0) * 100.0).roundToLong()
    return if (pct >= 0L) "+$pct%" else "$pct%"
}

package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.CombatRules
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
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

fun GameState.commanderProfile(config: BalanceConfig = BalanceConfig.default()): CommanderProfile {
    val owned = ownedPlanets()
    val bestScanner = owned.maxOfOrNull { it.scannerLevel } ?: 0
    val bestLab = owned
        .flatMap { planet -> planet.slots.filter { it.type == BuildingType.TECH_LAB }.map { it.level } }
        .maxOrNull() ?: 0
    val tradeHubLevels = owned.sumOf { planet ->
        planet.slots.filter { it.type == BuildingType.TRADE_HUB }.sumOf { it.level }
    }
    val topHq = owned.maxOfOrNull { it.hqLevel } ?: 0
    val totalShips = owned.sumOf { planet -> planet.stationedFleet.values.sum() }
    val totalTroops = owned.sumOf { planet -> planet.garrison.values.sum() }
    val captureUnlocked = topHq >= config.capture.minimumHqLevel

    val bonuses = buildList {
        add(
            CommanderBonus(
                label = "СКАНЕР · ОБЗОР",
                value = "${formatUnits(Economy.scanRadiusUnits(bestScanner, config))} ед.",
                detail = "уровень $bestScanner; +${formatUnits(config.buildings.scannerRadiusPerLevel)} ед. за уровень"
            )
        )
        add(
            CommanderBonus(
                label = "СКАНЕР · РАСКРЫТИЕ",
                value = when {
                    Economy.revealsAnomalyDetails(bestScanner) -> "полное"
                    Economy.revealsFleetComposition(bestScanner) -> "состав флота"
                    else -> "базовое"
                },
                detail = "ур.1 — состав гарнизона, ур.2 — ресурсы и награды"
            )
        )
        add(
            CommanderBonus(
                label = "ЛАБОРАТОРИЯ · ВЕРФЬ",
                value = "+${percent(Economy.techLabBuildSpeedBonus(bestLab))}",
                detail = "ускоряет сборку кораблей (уровень $bestLab)"
            )
        )
        add(
            CommanderBonus(
                label = "ЛАБОРАТОРИЯ · СТРОЙКА",
                value = "+${percent(Economy.techLabUpgradeSpeedBonus(bestLab))}",
                detail = "ускоряет возведение зданий"
            )
        )
        add(
            CommanderBonus(
                label = "ШТАБ · ДОБЫЧА",
                value = "+${percent(Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * topHq)}",
                detail = "и столько же к вместимости склада (HQ $topHq)"
            )
        )
        add(
            CommanderBonus(
                label = "ШТАБ · СТРОЙКА",
                value = "+${percent(Economy.HQ_BUILD_SPEED_BONUS_PER_LEVEL * topHq)}",
                detail = "сокращает время всех строек на планете"
            )
        )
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
                value = "×${formatMultiplier(FactionBonus.productionMultiplier(player.faction))}",
                detail = player.faction.displayName
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · ПОЛЁТ",
                value = "×${formatMultiplier(FactionBonus.speedMultiplier(player.faction))}",
                detail = "влияет на время миссий"
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · ЩИТ / БРОНЯ",
                value = "×${formatMultiplier(FactionBonus.shieldMultiplier(player.faction))}",
                detail = "модификатор обороны в бою"
            )
        )
        add(
            CommanderBonus(
                label = "ФРАКЦИЯ · УРОН",
                value = "×${formatMultiplier(FactionBonus.damageMultiplier(player.faction))}",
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
            production = Economy.productionPerSecond(planet, player.faction),
            resources = planet.resources,
            fleetCount = planet.stationedFleet.values.sum(),
            garrisonCount = planet.garrison.values.sum(),
            isUpgrading = planet.slots.any { it.isUpgrading } || planet.hasProductionInProgress,
        )
    }

    return CommanderProfile(
        factionName = player.faction.displayName,
        rank = rankOf(topHq),
        colonyCount = owned.size,
        totalResources = empireResources(),
        productionPerSecond = empireProductionPerSecond(),
        bonuses = bonuses,
        colonies = colonies,
    )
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

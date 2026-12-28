package com.voidalliances.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voidalliances.app.ui.hud.EmpireAlertLevel
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.contracts.ContractStatus
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import java.util.Locale
import kotlin.math.roundToInt

/**
 * [V46] Единый верхний/нижний запас от верхнего бара и блока `ОПЕРАЦИИ`:
 * `HudOverlay` уже добавляет `24 dp` по периметру для угловых слотов.
 */
internal data class HudSafeInsets(
    val safeTopBelowBar: Dp,
    val hudTopInsetBelowBar: Dp,
    val safeBottomAboveOps: Dp,
    val hudBottomInsetAboveOps: Dp,
)

internal fun computeHudSafeInsets(config: HudTunerConfig): HudSafeInsets {
    val safeTopBelowBar = (config.topMarginDp +
        maxOf(
            config.topBarHeightDp,
            config.resTrapezoidHeightDp,
            config.topButtonsSizeDp,
        ) + 8f).dp
    val hudTopInsetBelowBar = (safeTopBelowBar - 24.dp).coerceAtLeast(0.dp)
    val safeBottomAboveOps = (config.bottomMarginDp + 4f +
        config.opsChipHeightDp +
        (-config.opsOffsetY).coerceAtLeast(0f) + 8f).dp
    val hudBottomInsetAboveOps = (safeBottomAboveOps - 24.dp).coerceAtLeast(0.dp)
    return HudSafeInsets(
        safeTopBelowBar = safeTopBelowBar,
        hudTopInsetBelowBar = hudTopInsetBelowBar,
        safeBottomAboveOps = safeBottomAboveOps,
        hudBottomInsetAboveOps = hudBottomInsetAboveOps,
    )
}

internal fun computeEmpireAlertLevel(
    ownedPlanets: List<Planet>,
    ownedPlanetIds: Set<String>,
    activeRaids: List<ActiveRaid>,
    now: Long,
): EmpireAlertLevel {
    val hasDamage = ownedPlanets.any { p ->
        p.slots.any { it.type != null && it.integrity < 100 }
    }
    val hasRaid = activeRaids.any {
        it.arrivesAt > now && it.targetPlanetId in ownedPlanetIds
    }
    return when {
        hasDamage || hasRaid -> EmpireAlertLevel.RED
        ownedPlanets.any { p ->
            val cap = Economy.storageCapacity(p).coerceAtLeast(1.0)
            maxOf(p.resources.metal, p.resources.gas, p.resources.crystals) >= cap * 0.95
        } -> EmpireAlertLevel.AMBER
        else -> EmpireAlertLevel.NONE
    }
}

internal fun computeProductionTooltipText(
    scale: MapScale,
    ownPlanet: Planet?,
    ownedPlanets: List<Planet>,
    faction: Faction,
    balanceConfig: BalanceConfig,
    techTree: TechTreeState,
): String? {
    fun rateStr(perHour: Double): String = when {
        perHour >= 1000.0 -> formatAmount(perHour)
        perHour >= 10.0 -> String.format(Locale.US, "%.0f", perHour)
        perHour > 0.0 -> String.format(Locale.US, "%.1f", perHour)
        else -> "0"
    }
    fun fillPct(p: Planet): Int {
        val cap = Economy.storageCapacity(p).coerceAtLeast(1.0)
        return ((maxOf(p.resources.metal, p.resources.gas, p.resources.crystals) / cap) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }
    return if (scale == MapScale.BASE && ownPlanet != null) {
        val prod = Economy.productionPerSecond(ownPlanet, faction, balanceConfig, techTree)
        val pct = fillPct(ownPlanet)
        "+${rateStr(prod.metal * 3600.0)}/ч MTL · +${rateStr(prod.gas * 3600.0)}/ч GAS · +${rateStr(prod.crystals * 3600.0)}/ч CRY · Склад $pct%"
    } else if (ownedPlanets.isNotEmpty()) {
        var sumM = 0.0
        var sumG = 0.0
        var sumC = 0.0
        var maxPct = 0
        ownedPlanets.forEach { p ->
            val prod = Economy.productionPerSecond(p, faction, balanceConfig, techTree)
            sumM += prod.metal
            sumG += prod.gas
            sumC += prod.crystals
            val pct = fillPct(p)
            if (pct > maxPct) maxPct = pct
        }
        "+${rateStr(sumM * 3600.0)}/ч MTL · +${rateStr(sumG * 3600.0)}/ч GAS · +${rateStr(sumC * 3600.0)}/ч CRY · Склад $maxPct%"
    } else {
        null
    }
}

internal fun computeScaleHeaderLabel(
    scale: MapScale,
    activeSystemName: String,
    ownPlanetName: String?,
    galaxyDemoEnabled: Boolean,
    systemsCount: Int,
): String = when (scale) {
    // [V25-04] В демо-режиме в капсуле — реальное число демо-систем,
    // а не размер обычного сейва игрока.
    MapScale.GALAXY -> {
        val sysCount = if (galaxyDemoEnabled) GALAXY_DEMO_SYSTEM_COUNT else systemsCount
        "ГАЛАКТИКА · $sysCount ${ruPlural(sysCount, "СИСТЕМА", "СИСТЕМЫ", "СИСТЕМ")}"
    }
    MapScale.SYSTEM -> "СИСТЕМА · ${activeSystemName.uppercase()}"
    MapScale.BASE -> "БАЗА · ${(ownPlanetName ?: "—").uppercase()}"
}

/** [QA-08 / V64b] Сколько контрактов можно взять + готовых ежедневных наград. */
internal fun computeAvailableContractsCount(state: GameState): Int {
    val factionOffered = state.contracts.offers.count { it.status == ContractStatus.OFFERED }
    val dailyBoard = state.dailyContractBoard
    val readyDailyCount = dailyBoard.tasks.count { it.isCompleted && !it.claimed } +
        if (dailyBoard.canClaimSeriesBonus) 1 else 0
    return factionOffered + readyDailyCount
}

/** [QA-08] Сколько технологий доступно к исследованию прямо сейчас. */
internal fun computeAvailableTechCount(state: GameState): Int {
    val hudTechLabLevel = TechTree.empireTechLabLevel(
        state.planets,
        state.player.id,
    )
    return TechTree.technologies.count { tech ->
        TechTree.canResearch(
            state.techTree,
            tech.id,
            hudTechLabLevel,
            state.player.faction,
        )
    }
}

/** [V41] Живой счётчик карточки `ФЛОТ` в нижнем доке. */
internal fun computeHudFleetCount(
    fleets: List<FleetMission>,
    ownedPlanets: List<Planet>,
    playerId: String,
): String? {
    val activeMissions = fleets.count { it.ownerId == playerId }
    val readyFlagships = ownedPlanets.sumOf { planet ->
        planet.stationedFleet.entries
            .filter { it.key.hull == ShipClass.CARRIER && it.value > 0 }
            .sumOf { it.value }
    }
    return (activeMissions + readyFlagships).takeIf { it > 0 }?.toString()
}

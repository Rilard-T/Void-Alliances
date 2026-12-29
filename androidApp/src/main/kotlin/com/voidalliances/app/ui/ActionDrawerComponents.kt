package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Казна империи: именно эти числа списываются при любой постройке,
 * поэтому они же показываются рядом с ценами.
 */
@Composable
fun PlanetStock(resources: Resources, accent: Color) {
    VisorText(
        "СКЛАД ПЛАНЕТЫ: ${formatAmount(resources.metal)} MTL · ${formatAmount(resources.gas)} GAS · ${formatAmount(resources.crystals)} CRY",
        style = VisorType.micro,
        color = accent,
    )
}

/**
 * [V62d-4] Локализованное название цели миссии. Старые сейвы и события могли
 * сохранить сырой `ASTEROID_CACHE` / `anomaly_cache`, поэтому сначала
 * сопоставляем тип аномалии, затем имя планеты.
 */
fun localizedMissionTargetName(state: GameState?, mission: FleetMission): String? {
    val anomalyId = mission.targetAnomalyId
    if (anomalyId != null) {
        state?.anomaly(anomalyId)?.type?.displayName?.let { return it }
        val byId = AnomalyType.entries.firstOrNull {
            anomalyId.contains(it.name, ignoreCase = true)
        } ?: when {
            anomalyId.contains("cache", ignoreCase = true) -> AnomalyType.ASTEROID_CACHE
            anomalyId.contains("derelict", ignoreCase = true) -> AnomalyType.DERELICT_CRUISER
            anomalyId.contains("ambush", ignoreCase = true) ||
                anomalyId.contains("pirate", ignoreCase = true) -> AnomalyType.PIRATE_AMBUSH
            else -> null
        }
        if (byId != null) return byId.displayName
    }
    val raw = mission.targetName?.takeIf { it.isNotBlank() }
    if (raw != null) {
        AnomalyType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?.let { return it.displayName }
        if ('_' !in raw) return raw
    }
    mission.targetPlanetId?.let { id -> state?.planet(id)?.name?.let { return it } }
    return null
}

/** Короткое русское название постройки для чипов и строк списка. */
/** Цвет иконки здания по роли: ресурсы, экономика/наука, военка/оборона. */
fun buildingRoleColor(type: BuildingType): Color = when (type) {
    BuildingType.METAL_MINE -> VisorColors.Metal
    BuildingType.GAS_EXTRACTOR -> VisorColors.Gas
    BuildingType.CRYSTAL_SYNTHESIZER -> VisorColors.Crystals
    BuildingType.HQ, BuildingType.STORAGE, BuildingType.TECH_LAB, BuildingType.TRADE_HUB -> VisorColors.AccentHighlight
    BuildingType.SHIPYARD, BuildingType.BARRACKS, BuildingType.ORBITAL_DEFENSE, BuildingType.SCANNER -> VisorColors.RivalAccent
}

/** Цвет бейджа вердикта боя из [com.voidalliances.core.combat.CombatOddsVerdict]. */
fun combatVerdictColor(verdict: com.voidalliances.core.combat.CombatOddsVerdict): Color = when (verdict) {
    com.voidalliances.core.combat.CombatOddsVerdict.OVERWHELMING -> VisorColors.Gas
    com.voidalliances.core.combat.CombatOddsVerdict.ADVANTAGE -> VisorColors.AccentHighlight
    com.voidalliances.core.combat.CombatOddsVerdict.EVEN -> VisorColors.Warning
    com.voidalliances.core.combat.CombatOddsVerdict.RISKY, com.voidalliances.core.combat.CombatOddsVerdict.CRITICAL -> VisorColors.Danger
}

fun shortName(type: BuildingType): String = when (type) {
    BuildingType.HQ -> "ШТАБ"
    BuildingType.METAL_MINE -> "МЕТАЛЛ"
    BuildingType.GAS_EXTRACTOR -> "ГАЗ"
    BuildingType.CRYSTAL_SYNTHESIZER -> "КРИСТАЛЛЫ"
    BuildingType.STORAGE -> "СКЛАД"
    BuildingType.SHIPYARD -> "ВЕРФЬ"
    BuildingType.BARRACKS -> "КАЗАРМЫ"
    BuildingType.SCANNER -> "СКАНЕР"
    BuildingType.TECH_LAB -> "ЛАБОРАТОРИЯ"
    BuildingType.TRADE_HUB -> "ТОРГОВЛЯ"
    BuildingType.ORBITAL_DEFENSE -> "ОБОРОНА"
}

package com.voidalliances.app.ui

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun ActionDrawer(
    visible: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(animationSpec = tween(220), initialOffsetX = { it }) + fadeIn(tween(180)),
        exit = slideOutHorizontally(animationSpec = tween(180), targetOffsetX = { it }) + fadeOut(tween(140)),
        modifier = modifier,
    ) {
        Column(
            Modifier
                .width(300.dp)
                .fillMaxHeight()
                .background(VisorColors.Panel.copy(alpha = 0.85f))
                .border(1.dp, accent.copy(alpha = 0.6f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorButton(
                    label = "[ X ]",
                    accent = VisorColors.TextDim,
                    onClick = onClose,
                    modifier = Modifier.width(56.dp).height(22.dp),
                )
            }
            content()
        }
    }
}

@Composable
fun SlotActionContent(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    voidCores: Long,
    accent: Color,
    onStartUpgrade: (BuildingType) -> Unit,
    onSpeedUp: () -> Unit,
    onBuildShip: (ShipType) -> Unit = {},
    onSpeedUpShipOrder: (String) -> Unit = {},
) {
    VisorText(
        if (slot.isOrbitalSlot) "ORBITAL SLOT" else "SLOT ${"%02d".format(slot.slotId)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    VisorText(
        slot.type?.displayName?.uppercase(Locale.US)
            ?: if (slot.isOrbitalSlot) "ORBITAL DEFENSE SITE" else "EMPTY SITE",
        style = VisorType.label,
        color = VisorColors.TextPrimary,
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    if (slot.isUpgrading) {
        VisorText("СТРОЙКА ИДЁТ", style = VisorType.micro, color = VisorColors.TextDim)
        slot.upgradeCompletesAt?.let { complete ->
            VisorText("Осталось: ${formatDuration(complete - now)}", style = VisorType.label, color = VisorColors.VesperaAccent)
            val remaining = (complete - now).coerceAtLeast(0L)
            val cost = Economy.speedUpCoreCost(remaining)
            VisorButton(
                label = "FINISH · $cost VC",
                accent = accent,
                enabled = voidCores >= cost,
                onClick = onSpeedUp,
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
    } else if (slot.type != null) {
        VisorText("Уровень: ${slot.level}", style = VisorType.body, color = VisorColors.TextPrimary)
        val targetLevel = slot.level + 1
        val blockedByHq = slot.type != BuildingType.HQ && targetLevel > planet.hqLevel
        val cost = Economy.upgradeCost(slot.type, slot.level)
        val seconds = Economy.upgradeDurationSeconds(slot.type, slot.level, planet.hqLevel)
        val hasRes = planet.resources.covers(cost)
        VisorText(
            "Стоимость: ${formatAmount(cost.metal)} M · ${formatAmount(cost.gas)} G · ${formatAmount(cost.crystals)} C",
            style = VisorType.micro,
            color = if (hasRes) VisorColors.TextDim else VisorColors.ProgressAttack,
        )
        VisorText("Время: ${formatDuration(seconds * 1000L)}", style = VisorType.micro, color = VisorColors.TextDim)
        if (blockedByHq) {
            VisorText("ТРЕБУЕТСЯ ШТАБ (HQ) УР. $targetLevel", style = VisorType.micro, color = VisorColors.VesperaAccent)
        }
        VisorButton(
            label = if (targetLevel > BuildingType.MAX_BUILDING_LEVEL) "MAX LEVEL" else "UPGRADE · LVL $targetLevel",
            accent = accent,
            enabled = !blockedByHq && hasRes && targetLevel <= BuildingType.MAX_BUILDING_LEVEL,
            onClick = { onStartUpgrade(slot.type) },
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )
    } else {
        VisorText("ВЫБЕРИТЕ ПОСТРОЙКУ", style = VisorType.micro, color = VisorColors.TextDim)
        val types = if (slot.isOrbitalSlot) {
            listOf(BuildingType.ORBITAL_DEFENSE)
        } else {
            BuildingType.entries.filter {
                it != BuildingType.ORBITAL_DEFENSE && (it != BuildingType.HQ || planet.hqLevel == 0)
            }
        }
        types.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { type ->
                    VisorButton(
                        label = shortName(type),
                        accent = accent,
                        onClick = { onStartUpgrade(type) },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    // Верфь: производство боевых и транспортных кораблей + очередь с таймером.
    if (slot.type == BuildingType.SHIPYARD && slot.level >= 1) {
        val maxYardLevel = planet.slots
            .filter { it.type == BuildingType.SHIPYARD }
            .maxOfOrNull { it.level } ?: slot.level
        var selectedTier by remember { mutableStateOf(ShipTier.MK1) }

        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("ВЕРФЬ // ПРОИЗВОДСТВО КОРАБЛЕЙ", style = VisorType.label, color = accent)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ShipTier.entries.forEach { tier ->
                val active = tier == selectedTier
                val reqLevel = tier.ordinal + 1
                val unlocked = maxYardLevel >= reqLevel
                Box(
                    Modifier
                        .weight(1f)
                        .height(20.dp)
                        .background(
                            if (active) accent.copy(alpha = 0.18f) else Color.Transparent,
                            RoundedCornerShape(2.dp),
                        )
                        .border(
                            1.dp,
                            if (active) accent else VisorColors.Hairline,
                            RoundedCornerShape(2.dp),
                        )
                        .pointerInput(tier) { detectTapGestures { selectedTier = tier } },
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "${tier.name}${if (!unlocked) " L$reqLevel" else ""}",
                        style = VisorType.micro,
                        color = if (active) accent else if (unlocked) VisorColors.TextPrimary else VisorColors.TextDim,
                    )
                }
            }
        }

        val reqYardLevel = selectedTier.ordinal + 1
        val tierUnlocked = maxYardLevel >= reqYardLevel
        val buildableClasses = listOf(
            ShipClass.INTERCEPTOR,
            ShipClass.FIGHTER,
            ShipClass.BOMBER,
            ShipClass.CARRIER,
            ShipClass.CARGO,
        )
        buildableClasses.forEach { hull ->
            val shipType = ShipType(hull, selectedTier)
            val cost = Economy.shipCost(shipType, 1)
            val buildSec = Economy.shipBuildSeconds(shipType)
            val canAfford = planet.resources.covers(cost)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "${hull.displayName.uppercase(Locale.US)} ${selectedTier.name}",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                    )
                    VisorButton(
                        label = if (!tierUnlocked) "YARD L$reqYardLevel" else "СТРОИТЬ",
                        accent = accent,
                        enabled = tierUnlocked && canAfford,
                        onClick = { onBuildShip(shipType) },
                        modifier = Modifier.width(84.dp).height(20.dp),
                    )
                }
                VisorText(
                    "${formatAmount(cost.metal)} M · ${formatAmount(cost.gas)} G · ${formatAmount(cost.crystals)} C · ${formatDuration(buildSec * 1000L)}",
                    style = VisorType.micro,
                    color = if (canAfford) VisorColors.TextDim else VisorColors.ProgressAttack,
                )
            }
        }

        if (planet.shipBuildQueue.isNotEmpty()) {
            VisorText("ОЧЕРЕДЬ ВЕРФИ", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.shipBuildQueue.forEach { order ->
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val coreCost = Economy.speedUpCoreCost(rem)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "${order.shipType.hull.displayName} ×${order.remainingCount} · ${formatDuration(rem)}",
                        style = VisorType.micro,
                        color = VisorColors.VesperaAccent,
                    )
                    VisorButton(
                        label = "${coreCost}VC",
                        accent = accent,
                        enabled = voidCores >= coreCost,
                        onClick = { onSpeedUpShipOrder(order.orderId) },
                        modifier = Modifier.width(54.dp).height(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun PlanetActionContent(
    planet: Planet,
    faction: Faction,
    now: Long,
    lastBattleId: String?,
    accent: Color = VisorColors.AegisAccent,
    onOpenReplay: (String) -> Unit,
    onLaunchTestBattle: () -> Unit = {},
) {
    VisorText(planet.name.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
    VisorText("ORBIT ${planet.orbit} · HQ ${planet.hqLevel}", style = VisorType.micro, color = VisorColors.TextDim)
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    VisorText(
        "MTL ${formatAmount(planet.resources.metal)} · GAS ${formatAmount(planet.resources.gas)} · CRY ${formatAmount(planet.resources.crystals)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    val production = Economy.productionPerSecond(planet, faction)
    VisorText(
        "PROD/s ${formatAmount(production.metal)} / ${formatAmount(production.gas)} / ${formatAmount(production.crystals)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    val fleetCount = planet.stationedFleet.values.sum()
    val garrisonCount = planet.garrison.values.sum()
    VisorText("FLEET $fleetCount · GARRISON $garrisonCount", style = VisorType.micro, color = VisorColors.TextDim)
    if (planet.stationedFleet.isNotEmpty()) {
        planet.stationedFleet.entries.forEach { (ship, count) ->
            VisorText("· ${ship.hull.displayName} (${ship.tier.name}): $count", style = VisorType.micro, color = VisorColors.TextPrimary)
        }
    } else {
        VisorText("Стройте корабли в слоте Верфи (SHIPYARD)", style = VisorType.micro, color = VisorColors.TextDim)
    }
    if (planet.shipBuildQueue.isNotEmpty() || planet.troopBuildQueue.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        VisorText("ПРОИЗВОДСТВО", style = VisorType.micro, color = VisorColors.TextPrimary)
        planet.shipBuildQueue.forEach { order ->
            VisorText(
                "${order.shipType.id} × ${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                style = VisorType.micro,
                color = VisorColors.VesperaAccent,
            )
        }
        planet.troopBuildQueue.forEach { order ->
            VisorText(
                "${order.troopType.displayName} × ${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                style = VisorType.micro,
                color = VisorColors.VesperaAccent,
            )
        }
    }
    if (lastBattleId != null) {
        Spacer(Modifier.height(4.dp))
        VisorButton(
            label = "LAST BATTLE · REPLAY",
            accent = VisorColors.ProgressDefender,
            onClick = { onOpenReplay(lastBattleId) },
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )
    }
    Spacer(Modifier.height(4.dp))
    VisorButton(
        label = "ТЕСТ 3D-БОЯ (3 ФРАКЦИИ)",
        accent = VisorColors.VesperaAccent,
        onClick = onLaunchTestBattle,
        modifier = Modifier.fillMaxWidth().height(24.dp),
    )
}

@Composable
fun RemotePlanetActionContent(
    state: GameState,
    originPlanet: Planet,
    targetPlanet: Planet,
    accent: Color,
    onLaunchMission: (MissionType, Map<ShipType, Int>) -> Unit,
    onClose: () -> Unit,
) {
    val owner = targetPlanet.ownerId?.let { state.playerById(it) }
    val underProtectorate = owner != null && targetPlanet.hqLevel < 3
    val fromSys = state.system(originPlanet.systemId)
    val toSys = state.system(targetPlanet.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(fromSys, originPlanet.orbit, toSys, targetPlanet.orbit)
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    val scoutShip = originPlanet.stationedFleet.entries.firstOrNull { it.value > 0 }?.key
    val scoutFleet = if (scoutShip != null) mapOf(scoutShip to 1) else emptyMap()
    val combatFleet = originPlanet.stationedFleet.filterValues { it > 0 }

    VisorText(targetPlanet.name.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
    VisorText(
        "${targetPlanet.biome.displayName.uppercase(Locale.US)} · ORBIT ${targetPlanet.orbit} · HQ ${targetPlanet.hqLevel}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    VisorText(
        "ВЛАДЕЛЕЦ: ${owner?.nickname ?: "NPC / НЕЙТРАЛ"}",
        style = VisorType.micro,
        color = if (underProtectorate) VisorColors.VesperaAccent else VisorColors.TextDim,
    )
    if (underProtectorate) {
        VisorText("PROTECTORATE: АТАКА ЗАБЛОКИРОВАНА, РАЗВЕДКА ДОСТУПНА", style = VisorType.micro, color = VisorColors.VesperaAccent, maxLines = 2)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    if (scoutFleet.isNotEmpty()) {
        val eta = Economy.travelSeconds(distance, scoutFleet, state.player.faction) * 1000L
        VisorText("ВРЕМЯ РАЗВЕДКИ: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
    } else {
        VisorText("НЕТ КОРАБЛЕЙ НА ${originPlanet.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
    }

    VisorButton(
        label = "РАЗВЕДКА (SPY)",
        accent = accent,
        enabled = scoutFleet.isNotEmpty(),
        onClick = { onLaunchMission(MissionType.SPY, scoutFleet) },
        modifier = Modifier.fillMaxWidth().height(24.dp),
    )
    VisorButton(
        label = "ТРАНСПОРТ",
        accent = accent,
        enabled = scoutFleet.isNotEmpty(),
        onClick = { onLaunchMission(MissionType.TRANSPORT, scoutFleet) },
        modifier = Modifier.fillMaxWidth().height(24.dp),
    )
    VisorButton(
        label = if (underProtectorate) "АТАКА (ПРОТЕКТОРАТ)" else "ОТПРАВИТЬ ФЛОТ (АТАКА)",
        accent = VisorColors.ProgressAttack,
        enabled = combatFleet.isNotEmpty(),
        onClick = { onLaunchMission(MissionType.ATTACK, combatFleet) },
        modifier = Modifier.fillMaxWidth().height(24.dp),
    )
}

@Composable
fun AnomalyActionContent(
    state: GameState,
    originPlanet: Planet,
    anomaly: SpaceAnomaly,
    now: Long,
    accent: Color,
    onRaid: (Map<ShipType, Int>) -> Unit,
    onClose: () -> Unit,
) {
    val combatFleet = originPlanet.stationedFleet.filterValues { it > 0 }
    val fromSys = state.system(originPlanet.systemId)
    val toSys = state.system(anomaly.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(fromSys, originPlanet.orbit, toSys, 0)
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    val activeMission = state.fleets.firstOrNull {
        it.targetAnomalyId == anomaly.id && it.status == com.voidalliances.core.model.MissionStatus.IN_TRANSIT
    }

    VisorText(anomaly.type.displayName.uppercase(Locale.US), style = VisorType.label, color = VisorColors.VesperaAccent)
    VisorText("ИСТЕКАЕТ: ${formatDuration(anomaly.expiresAt - now)}", style = VisorType.micro, color = VisorColors.TextDim)
    VisorText("ОХРАНА (${anomaly.guardFaction.name}): ${anomaly.guardFleet.values.sum()} КОР.", style = VisorType.micro, color = VisorColors.ProgressAttack)
    VisorText(
        "НАГРАДА: ${formatAmount(anomaly.rewardResources.metal)} MTL · ${formatAmount(anomaly.rewardResources.gas)} GAS · ${formatAmount(anomaly.rewardResources.crystals)} CRY · ${anomaly.guaranteedVoidCores} VC",
        style = VisorType.micro,
        color = VisorColors.TextPrimary,
        maxLines = 2,
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    if (activeMission != null) {
        VisorText(
            "ФЛОТ В ПУТИ: ${formatDuration(activeMission.arrivalTime - now)}",
            style = VisorType.label,
            color = VisorColors.VesperaAccent,
        )
    }
    if (combatFleet.isNotEmpty()) {
        val eta = Economy.anomalyTravelSeconds(distance, combatFleet, state.player.faction) * 1000L
        VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
    } else {
        VisorText("НЕТ СВОБОДНОГО ФЛОТА НА ${originPlanet.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
    }
    VisorButton(
        label = "БОЕВОЙ ВЫЛЕТ (PvE)",
        accent = accent,
        enabled = combatFleet.isNotEmpty(),
        onClick = { onRaid(combatFleet) },
        modifier = Modifier.fillMaxWidth().height(26.dp),
    )
}

fun shortName(type: BuildingType): String = when (type) {
    BuildingType.HQ -> "HQ"
    BuildingType.METAL_MINE -> "MINE"
    BuildingType.GAS_EXTRACTOR -> "GAS"
    BuildingType.CRYSTAL_SYNTHESIZER -> "CRYST"
    BuildingType.STORAGE -> "STORE"
    BuildingType.SHIPYARD -> "YARD"
    BuildingType.BARRACKS -> "BAR"
    BuildingType.SCANNER -> "SCAN"
    BuildingType.TECH_LAB -> "LAB"
    BuildingType.TRADE_HUB -> "TRADE"
    BuildingType.ORBITAL_DEFENSE -> "DEF"
}

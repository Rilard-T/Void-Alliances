package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun PlanetActionDetails(
    planet: Planet,
    faction: Faction,
    accent: Color,
    localResources: Resources,
    balanceConfig: BalanceConfig,
    techTree: TechTreeState,
    warpBeacon: WarpBeaconState?,
    warpBeaconRules: BalanceConfig.WarpBeaconRules,
    onBuildWarpBeacon: (() -> Unit)?,
    onRepairWarpBeacon: (() -> Unit)?,
    damagedSlots: List<BuildingSlot>,
    damagedCount: Int,
    orbitalDefenseLevel: Int,
    onRepairAll: (() -> Unit)?,
    onRepairSlot: ((Int) -> Unit)?,
) {
    val production = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
    val storageCap = Economy.storageCapacity(planet)
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // [V40-04] Правая метка `ЛИМИТ` остаётся внутри панели на 800x360:
            // левая подпись забирает свободную ширину и режется, а не выдавливает соседа.
            VisorText(
                "СКЛАД И ДОБЫЧА В ЧАС",
                style = VisorType.micro,
                color = accent,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            VisorText("ЛИМИТ ${formatAmount(storageCap)}", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 1)
        }
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            HudResourceReadout(VisorIcons.ResourceMetal, localResources.metal, VisorColors.Metal, 11.dp)
            HudResourceReadout(VisorIcons.ResourceGas, localResources.gas, VisorColors.Gas, 11.dp)
            HudResourceReadout(VisorIcons.ResourceCrystal, localResources.crystals, VisorColors.Crystals, 11.dp)
        }
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.ResourceMetal, tint = VisorColors.Metal, size = 10.dp)
                VisorText("+${formatAmount(production.metal * Economy.SECONDS_PER_HOUR)}/ч", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.ResourceGas, tint = VisorColors.Gas, size = 10.dp)
                VisorText("+${formatAmount(production.gas * Economy.SECONDS_PER_HOUR)}/ч", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.ResourceCrystal, tint = VisorColors.Crystals, size = 10.dp)
                VisorText("+${formatAmount(production.crystals * Economy.SECONDS_PER_HOUR)}/ч", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
        }
        PlanetRatingBlock(
            planet = planet,
            faction = faction,
            config = balanceConfig,
            modifier = Modifier.fillMaxWidth()
        )
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = accent, size = 12.dp)
            VisorText(
                if (orbitalDefenseLevel > 0) "ОРБИТАЛЬНАЯ ОБОРОНА (ПВО) · УР. $orbitalDefenseLevel"
                else "ОРБИТАЛЬНАЯ ОБОРОНА (ПВО) · НЕТ",
                style = VisorType.micro,
                color = if (orbitalDefenseLevel > 0) VisorColors.TextPrimary else VisorColors.TextDim,
            )
        }
    }
    // Варп-маяк системы: статус, цена постройки или ремонта со склада колонии.
    run {
        val beaconCost = WarpBeaconOps.buildCost(warpBeaconRules)
        val beaconRepairCost = WarpBeaconOps.repairCost(warpBeaconRules)
        val status = WarpBeaconOps.statusLabel(warpBeacon, warpBeaconRules)
        val statusColor = when {
            warpBeacon == null -> VisorColors.TextDim
            warpBeacon.isOperational(warpBeaconRules.operationalIntegrityFloor) -> VisorColors.AccentHighlight
            else -> VisorColors.Warning
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
                .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = statusColor, size = 12.dp)
                VisorText(
                    "ВАРП-МАЯК",
                    style = VisorType.label,
                    color = accent,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                VisorBadge(text = status, color = statusColor)
            }
            when {
                warpBeacon == null -> {
                    VisorText(
                        "Нужен ШТАБ ур. ${warpBeaconRules.requiredHqLevel} и ${formatAmount(beaconCost.metal)} MTL · " +
                            "${formatAmount(beaconCost.gas)} GAS · ${formatAmount(beaconCost.crystals)} CRY",
                        style = VisorType.micro,
                        color = if (localResources.covers(beaconCost)) VisorColors.TextDim else VisorColors.Danger,
                        maxLines = 3,
                    )
                    if (onBuildWarpBeacon != null) {
                        VisorPrimaryButton(
                            label = "ПОСТРОИТЬ МАЯК",
                            accent = accent,
                            enabled = localResources.covers(beaconCost) && planet.hqLevel >= warpBeaconRules.requiredHqLevel,
                            onClick = onBuildWarpBeacon,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                        )
                    }
                }
                warpBeacon.integrity < warpBeaconRules.maxIntegrity -> {
                    VisorText(
                        "Ремонт: ${formatAmount(beaconRepairCost.metal)} MTL · " +
                            "${formatAmount(beaconRepairCost.gas)} GAS · ${formatAmount(beaconRepairCost.crystals)} CRY",
                        style = VisorType.micro,
                        color = if (localResources.covers(beaconRepairCost)) VisorColors.TextDim else VisorColors.Danger,
                        maxLines = 3,
                    )
                    if (onRepairWarpBeacon != null) {
                        VisorPrimaryButton(
                            label = "РЕМОНТ МАЯКА",
                            accent = VisorColors.Warning,
                            enabled = localResources.covers(beaconRepairCost),
                            onClick = onRepairWarpBeacon,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                        )
                    }
                }
                else -> {
                    VisorText(
                        "Ускоряет межсистемный перелёт при маяках в обеих системах",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 2,
                    )
                }
            }
        }
    }
    // [UX-05] Целостность построек: спокойный статус при 100%, иначе список повреждений с ремонтом.
    if (damagedCount == 0) {
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            VisorIcon(VisorIcons.Wrench, tint = VisorColors.Gas, size = 12.dp)
            VisorText("Все постройки целы (100%)", style = VisorType.micro, color = VisorColors.Gas)
        }
    } else {
        val allRepairCost = CaptureDamage.repairAllCost(planet)
        val canRepairAll = localResources.covers(allRepairCost) && onRepairAll != null
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(drawerCardRadius()))
                .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(drawerCardRadius()))
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.AlertDamage, tint = VisorColors.Warning, size = 12.dp)
                VisorText(
                    "ЦЕЛОСТНОСТЬ ПОСТРОЕК · ПОВР. $damagedCount",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    modifier = Modifier.weight(1f),
                )
            }
            damagedSlots.forEach { slot ->
                val type = slot.type ?: return@forEach
                val slotCost = CaptureDamage.repairCostOf(slot)
                val badgeColor = if (slot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                    VisorColors.Danger
                } else {
                    VisorColors.Warning
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(drawerCardRadius()))
                        .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(drawerCardRadius()))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.buildingIcon(type), tint = badgeColor, size = 12.dp)
                        VisorText(
                            "${shortName(type)} УР.${slot.level}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        VisorBadge(text = "${slot.integrity}%", color = badgeColor)
                    }
                    if (slotCost != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                "${formatAmount(slotCost.metal)} MTL · ${formatAmount(slotCost.gas)} GAS · ${formatAmount(slotCost.crystals)} CRY",
                                style = VisorType.micro,
                                color = if (localResources.covers(slotCost)) VisorColors.TextDim else VisorColors.Danger,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            if (onRepairSlot != null) {
                                VisorSecondaryButton(
                                    label = "РЕМОНТИРОВАТЬ",
                                    accent = VisorColors.Warning,
                                    enabled = localResources.covers(slotCost),
                                    onClick = { onRepairSlot(slot.slotId) },
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (damagedCount > 1 && onRepairAll != null) {
                VisorText(
                    "Все разом: ${formatAmount(allRepairCost.metal)} MTL · ${formatAmount(allRepairCost.gas)} GAS · ${formatAmount(allRepairCost.crystals)} CRY",
                    style = VisorType.micro,
                    color = if (localResources.covers(allRepairCost)) VisorColors.TextPrimary else VisorColors.Danger,
                    maxLines = 2,
                )
                VisorPrimaryButton(
                    label = "РЕМОНТ ВСЕХ ($damagedCount)",
                    accent = VisorColors.Warning,
                    enabled = canRepairAll,
                    onClick = onRepairAll,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            }
        }
    }
}

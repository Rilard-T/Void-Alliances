package com.voidalliances.app.ui

import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun RemoteDeadEndActions(
    accent: Color,
    selectedOrigin: Planet,
    onOpenShipyard: ((planetId: String) -> Unit)?,
    onOpenFleet: (() -> Unit)?,
) {
    if (onOpenShipyard != null || onOpenFleet != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (onOpenShipyard != null) {
                VisorSecondaryButton(
                    label = "К ВЕРФИ",
                    accent = accent,
                    onClick = { onOpenShipyard(selectedOrigin.id) },
                    modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                )
            }
            if (onOpenFleet != null) {
                VisorSecondaryButton(
                    label = "ФЛОТ",
                    accent = VisorColors.AccentPrimary,
                    onClick = onOpenFleet,
                    modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                )
            }
        }
    }
}

@Composable
internal fun RemoteOriginChips(
    accent: Color,
    selectableOrigins: List<Planet>,
    selectedOrigin: Planet,
    selectedOriginId: String,
    isOwnTarget: Boolean,
    tabIndex: Int,
    onOriginSelected: (Planet) -> Unit,
) {
    if (selectableOrigins.size > 1) {
        VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
        // [V65h-2] Полные имена планет без обрезки (`KEPLER DRIF`) —
        // чипы идут вертикально на всю ширину панели.
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            selectableOrigins.forEach { origin ->
                val originShipCount = when {
                    (isOwnTarget && tabIndex == 1) || (!isOwnTarget && tabIndex == 2) ->
                        FleetLoadout.transportShips(origin.stationedFleet).values.sum()
                    !isOwnTarget && tabIndex == 1 ->
                        FleetLoadout.combatShips(origin.stationedFleet)
                            .filterKeys { it.hull != ShipClass.CARRIER }
                            .values.sum()
                    else -> FleetLoadout.combatShips(origin.stationedFleet).values.sum()
                }
                VisorChip(
                    label = "${origin.name.uppercase(Locale.US)} · $originShipCount",
                    selected = origin.id == selectedOrigin.id,
                    accent = accent,
                    onClick = {
                        if (origin.id != selectedOriginId) {
                            onOriginSelected(origin)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            }
        }
    }
}

@Composable
internal fun RemoteFlagshipSection(
    combatAvailable: Map<ShipType, Int>,
    flagship: ShipType?,
    selectedOrigin: Planet,
    onFlagshipChange: (String, ShipType) -> Unit,
    selectedShips: Map<ShipType, Int>,
    onSelectedShipsChange: (Map<ShipType, Int>) -> Unit,
) {
    val flagshipCandidates = FleetLoadout.flagshipCandidates(combatAvailable)
    if (flagshipCandidates.isEmpty()) {
        VisorText(
            "На орбите выбранной колонии нет флагмана",
            style = VisorType.micro,
            color = VisorColors.ProgressAttack,
            maxLines = 2,
        )
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(drawerCardRadius()))
                .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(drawerCardRadius()))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorBadge(text = "★ НОСИТЕЛЬ · ФЛАГМАН", color = VisorColors.VoidCores)
            VisorText(
                flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        if (flagshipCandidates.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                flagshipCandidates.forEach { ship ->
                    VisorChip(
                        label = "${ship.hull.displayName} ${ship.tier.name}",
                        selected = ship == flagship,
                        accent = VisorColors.VoidCores,
                        onClick = {
                            onFlagshipChange(selectedOrigin.id, ship)
                            if ((selectedShips[ship] ?: 0) < 1) {
                                onSelectedShipsChange(selectedShips.toMutableMap().apply { put(ship, 1) })
                            }
                        },
                        modifier = Modifier.heightIn(min = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun RemoteTroopsSection(
    accent: Color,
    troopCapacity: Double,
    selectedTroops: Map<TroopType, Int>,
    selectedShips: Map<ShipType, Int>,
    selectedOrigin: Planet,
    originOptions: List<Planet>,
    flagships: Map<String, ShipType>,
    templates: List<FlagshipLoadoutTemplate>,
    onApplyTemplate: (planetId: String, flagship: ShipType, template: FlagshipLoadoutTemplate) -> Unit,
    onSaveTemplate: (String, Map<TroopType, Int>) -> Unit,
    onRelocateCarrier: ((originPlanetId: String, targetPlanetId: String, flagship: ShipType) -> Unit)?,
    updateTroops: (Map<TroopType, Int>) -> Unit,
) {
    if (troopCapacity > 0) {
        val capacityUnits = troopCapacity.toInt()
        val usedWeight = selectedTroops.entries.sumOf { (troop, count) ->
            MissionRules.troopWeight(troop) * count
        }
        val totalOnboard = selectedTroops.values.sum()
        val totalGarrison = selectedOrigin.garrison.values.sum()
        val freeOnPlanet = (totalGarrison - totalOnboard).coerceAtLeast(0)
        val freeCapacityWeight = (capacityUnits - usedWeight).coerceAtLeast(0)
        VisorPanelShell(
            accent = VisorColors.Gas,
            containerAlpha = 0.85f,
            contentPadding = PaddingValues(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(imageVector = VisorIcons.Helmet, tint = VisorColors.Gas, size = 13.dp)
                VisorText(
                    "ДЕСАНТ НА БОРТУ ФЛАГМАНА",
                    style = VisorType.micro,
                    color = VisorColors.Gas,
                    modifier = Modifier.weight(1f),
                )
                VisorBadge(text = "$usedWeight / $capacityUnits", color = VisorColors.Gas)
            }
            // Шаблоны предзагрузки: тап подставляет десант шаблона в один тап.
            val selectedFlagship = FleetLoadout.resolveFlagship(selectedShips, flagships[selectedOrigin.id])
            if (templates.isNotEmpty() && selectedFlagship != null) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    templates.forEach { template ->
                        VisorChip(
                            label = template.name,
                            selected = false,
                            onClick = {
                                updateTroops(template.troops)
                                onApplyTemplate(selectedOrigin.id, selectedFlagship, template)
                            },
                            accent = VisorColors.Gas,
                        )
                    }
                    VisorSecondaryButton(
                        label = "СОХР. ШАБЛОН",
                        accent = VisorColors.Gas,
                        onClick = { onSaveTemplate("ДЕСАНТ ${templates.size + 1}", selectedTroops) },
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 22.dp),
                    )
                }
            }
            // [V63k] Если на колонии вылета не хватает десанта под шаблон или вместимость,
            // показываем колонии империи со свободным десантом и быструю переброску носителя (DEPLOY).
            val otherTroopColonies = originOptions
                .filter { it.id != selectedOrigin.id && it.garrison.values.sum() > 0 }
                .sortedWith(compareByDescending<Planet> { it.garrison.values.sum() }.thenBy { it.name })
            val templateMissingTroops = templates.any { tpl ->
                tpl.troops.any { (troop, needed) -> needed > (selectedOrigin.garrison[troop] ?: 0) }
            }
            if (otherTroopColonies.isNotEmpty() &&
                (totalGarrison == 0 || freeOnPlanet == 0 || templateMissingTroops || totalGarrison < capacityUnits)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.Void.copy(alpha = 0.60f), RoundedCornerShape(4.dp))
                        .border(1.dp, VisorColors.Gas.copy(alpha = 0.40f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    VisorText(
                        "СВОБОДНЫЙ ДЕСАНТ В ИМПЕРИИ: " + otherTroopColonies.joinToString(" · ") {
                            "${it.name.uppercase(Locale.US)} (${it.garrison.values.sum()})"
                        },
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                    if (selectedFlagship != null && onRelocateCarrier != null) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            otherTroopColonies.forEach { colony ->
                                val count = colony.garrison.values.sum()
                                VisorSecondaryButton(
                                    label = "НОСИТЕЛЬ → ${shortLabel(colony.name.uppercase(Locale.US), 12)} ($count)",
                                    accent = VisorColors.Gas,
                                    onClick = { onRelocateCarrier(selectedOrigin.id, colony.id, selectedFlagship) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (totalOnboard == 0 && totalGarrison == 0) {
                VisorText(
                    "Десант обучается в Казарме",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
            } else {
                VisorStatWell(modifier = Modifier.fillMaxWidth()) {
                    VisorIcon(imageVector = VisorIcons.Helmet, tint = VisorColors.Gas, size = 11.dp)
                    VisorText(
                        "НА БОРТУ: $totalOnboard / $capacityUnits · НА ПЛАНЕТЕ: $freeOnPlanet",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                    )
                }
                VisorProgressBar(
                    fraction = if (capacityUnits > 0) usedWeight.toFloat() / capacityUnits.toFloat() else 0f,
                    fillColor = if (usedWeight <= capacityUnits) VisorColors.Gas else VisorColors.ProgressAttack,
                    height = 5.dp,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    VisorSecondaryButton(
                        label = "ПОГРУЗИТЬ ВСЁ",
                        accent = VisorColors.Gas,
                        enabled = freeOnPlanet > 0 && freeCapacityWeight > 0,
                        onClick = {
                            updateTroops(
                                FleetLoadout.suggestedLoad(selectedShips, selectedOrigin.garrison),
                            )
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                    if (totalOnboard > 0) {
                        VisorSecondaryButton(
                            label = "СНЯТЬ",
                            accent = VisorColors.TextSecondary,
                            onClick = { updateTroops(emptyMap()) },
                            modifier = Modifier.heightIn(min = 24.dp),
                        )
                    }
                }
                FleetLoadout.LOAD_ORDER.forEach { troop ->
                    val availableTroops = selectedOrigin.garrison[troop] ?: 0
                    val sel = selectedTroops[troop] ?: 0
                    if (availableTroops <= 0 && sel <= 0) return@forEach
                    val weight = MissionRules.troopWeight(troop)
                    val usedByOthers = (usedWeight - sel * weight).coerceAtLeast(0)
                    val maxCount = DropStepper.maxCount(troop, availableTroops, usedByOthers, capacityUnits)
                    val remainingOnPlanet = (availableTroops - sel).coerceAtLeast(0)
                    // [V62e-3] Строка десанта — тот же компактный степпер
                    // `FleetStepperRow` с удобными кнопками `− / + / ВСЕ`.
                    FleetStepperRow {
                        VisorIcon(
                            imageVector = VisorIcons.troopIcon(troop),
                            tint = if (sel > 0) VisorColors.Gas else VisorColors.TextSecondary,
                            size = 13.dp,
                        )
                        VisorText(
                            "${troop.displayName}: $sel (СВОБ. $remainingOnPlanet)",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            VisorSecondaryButton(
                                label = "−",
                                accent = accent,
                                enabled = sel > 0,
                                onClick = {
                                    val next = (sel - 1).coerceAtLeast(0)
                                    updateTroops(
                                        if (next == 0) selectedTroops - troop else selectedTroops + (troop to next),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                            )
                            VisorSecondaryButton(
                                label = "+",
                                accent = VisorColors.Gas,
                                enabled = sel < maxCount,
                                onClick = {
                                    updateTroops(selectedTroops + (troop to (sel + 1).coerceAtMost(maxCount)))
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                            )
                            VisorSecondaryButton(
                                label = "ВСЕ",
                                accent = VisorColors.Gas,
                                enabled = sel < maxCount,
                                onClick = {
                                    updateTroops(selectedTroops + (troop to maxCount))
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 52.dp).heightIn(min = 34.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

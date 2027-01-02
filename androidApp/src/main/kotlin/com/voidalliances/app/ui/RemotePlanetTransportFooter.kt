package com.voidalliances.app.ui

import com.voidalliances.core.combat.CombatOddsEstimate
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
internal fun RemoteTransportSection(
    state: GameState,
    targetPlanet: Planet,
    selectedOrigin: Planet,
    accent: Color,
    selectedFleet: Map<ShipType, Int>,
    selectedShips: Map<ShipType, Int>,
    onSelectedShipsChange: (Map<ShipType, Int>) -> Unit,
    transportAvailable: Map<ShipType, Int>,
    transportsInTransit: Int,
    cargoMetal: Double,
    cargoGas: Double,
    cargoCrystal: Double,
    onCargoMetalChange: (Double) -> Unit,
    onCargoGasChange: (Double) -> Unit,
    onCargoCrystalChange: (Double) -> Unit,
    cargoSelected: Double,
    cargoCapacity: Double,
    cargoFree: Double,
    interSystemFuelGas: Double = 0.0,
    fuelInsufficient: Boolean = false,
    dualBeaconActive: Boolean = false,
    deadEndActions: @Composable () -> Unit,
) {
    VisorText("СНАБЖЕНИЕ / ТРАНСПОРТ", style = VisorType.label, color = VisorColors.VesperaSecondary)
    VisorText(
        "Грузы MTL / GAS / CRY и снабжение колоний. Транспорт не входит в боевой строй.",
        style = VisorType.micro,
        color = VisorColors.TextDim,
        maxLines = 2,
    )
    if (transportAvailable.isEmpty()) {
        VisorText(
            if (transportsInTransit > 0) "0 СВОБОДНЫХ ТРАНСПОРТОВ — ДОЖДИТЕСЬ ВОЗВРАТА"
            else "НЕТ ТРАНСПОРТОВ НА ОРБИТЕ — ЗАКАЖИТЕ НА ВЕРФИ",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        deadEndActions()
    } else {
        transportAvailable.forEach { (ship, maxCount) ->
            FleetShipSelectorRow(
                ship = ship,
                selectedCount = selectedShips[ship] ?: 0,
                maxCount = maxCount,
                isFlagship = false,
                accent = VisorColors.VesperaSecondary,
                stats = listOf(
                    VisorIcons.CargoContainer to FleetLoadout.cargoCapacity(mapOf(ship to 1)),
                    VisorIcons.StatSpeed to ship.stats.speed,
                ),
                onUpdateCount = { next ->
                    onSelectedShipsChange(if (next == 0) selectedShips - ship else selectedShips + (ship to next))
                },
            )
        }
    }
    PlanetStock(selectedOrigin.resources, accent)
    VisorText(
        "В ТРЮМЕ: ${formatAmount(cargoSelected)} / ${formatAmount(cargoCapacity)} · СВОБОДНО ${formatAmount(cargoFree)}",
        style = VisorType.micro,
        color = if (cargoFree <= 0.0 && cargoCapacity > 0) VisorColors.VesperaSecondary else VisorColors.TextDim,
    )
    VisorProgressBar(
        fraction = if (cargoCapacity > 0.0) (cargoSelected / cargoCapacity).toFloat() else 0f,
        fillColor = VisorColors.VesperaSecondary,
        height = 5.dp,
    )
    CargoStepperRow(
        label = "MTL",
        color = VisorColors.Metal,
        value = cargoMetal,
        step = 100.0,
        canAdd = cargoFree > 0.0 && selectedOrigin.resources.metal > cargoMetal,
        maxAddable = minOf(selectedOrigin.resources.metal, cargoMetal + cargoFree),
        onChange = onCargoMetalChange,
        accent = accent,
    )
    CargoStepperRow(
        label = "GAS",
        color = VisorColors.Gas,
        value = cargoGas,
        step = 100.0,
        canAdd = cargoFree > 0.0 && selectedOrigin.resources.gas > cargoGas,
        maxAddable = minOf(selectedOrigin.resources.gas, cargoGas + cargoFree),
        onChange = onCargoGasChange,
        accent = accent,
    )
    CargoStepperRow(
        label = "CRY",
        color = VisorColors.Crystals,
        value = cargoCrystal,
        step = 50.0,
        canAdd = cargoFree > 0.0 && selectedOrigin.resources.crystals > cargoCrystal,
        maxAddable = minOf(selectedOrigin.resources.crystals, cargoCrystal + cargoFree),
        onChange = onCargoCrystalChange,
        accent = accent,
    )
    // Тот же прогноз, что и в «ФЛОТ → ТРАНСПОРТ»: перелёт, разгрузка и возврат.
    val transportTimings = FleetLoadout.transportRunTimings(
        state = state,
        originPlanetId = selectedOrigin.id,
        targetPlanetId = targetPlanet.id,
        ships = selectedFleet,
    )
    if (transportTimings != null) {
        VisorText(
            transportTimingLine(transportTimings),
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        VisorText(
            transportCycleLine(transportTimings, state.timeScale),
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
            maxLines = 2,
        )
    }
    if (interSystemFuelGas > 0.5) {
        val beaconTag = if (dualBeaconActive) " (−25% маяки)" else ""
        VisorText(
            "Топливо: ${formatAmount(interSystemFuelGas)} GAS$beaconTag",
            style = VisorType.micro,
            color = if (fuelInsufficient) VisorColors.Danger else VisorColors.Gas,
            maxLines = 2,
        )
    }
}

@Composable
internal fun RemoteDeploySection(
    accent: Color,
    flagship: ShipType?,
    escortAvailable: Map<ShipType, Int>,
    selectedShips: Map<ShipType, Int>,
    onSelectedShipsChange: (Map<ShipType, Int>) -> Unit,
    eta: Long,
    interSystemFuelGas: Double = 0.0,
    fuelInsufficient: Boolean = false,
    dualBeaconActive: Boolean = false,
    flagshipSection: @Composable () -> Unit,
    deadEndActions: @Composable () -> Unit,
    troopsSection: @Composable () -> Unit,
) {
    VisorText("ПЕРЕБРОСКА ФЛОТА НА СВОЮ КОЛОНИЮ", style = VisorType.label, color = accent)
    VisorText(
        "КОРАБЛИ И ДЕСАНТ ПЕРЕХОДЯТ НА ОРБИТУ ЦЕЛИ · БЕЗ БОЯ",
        style = VisorType.micro,
        color = VisorColors.TextDim,
        maxLines = 2,
    )
    flagshipSection()
    if (flagship == null) {
        deadEndActions()
    }
    if (escortAvailable.isEmpty()) {
        if (flagship != null) {
            VisorText(
                "НЕТ ЭСКОРТА НА ОРБИТЕ · НОСИТЕЛЬ УЖЕ В ШАПКЕ ФЛОТА",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
    } else {
        escortAvailable.forEach { (ship, _) ->
            FleetShipSelectorRow(
                ship = ship,
                selectedCount = selectedShips[ship] ?: 0,
                maxCount = FleetLoadout.escortSelectionMax(
                    ship = ship,
                    available = escortAvailable,
                    selected = selectedShips,
                    flagship = flagship,
                ),
                isFlagship = false,
                accent = accent,
                stats = emptyList(),
                onUpdateCount = { next ->
                    onSelectedShipsChange(if (next == 0) selectedShips - ship else selectedShips + (ship to next))
                },
            )
        }
    }
    VisorText("ВРЕМЯ ПЕРЕЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
    if (interSystemFuelGas > 0.5) {
        val beaconTag = if (dualBeaconActive) " (−25% маяки)" else ""
        VisorText(
            "Топливо: ${formatAmount(interSystemFuelGas)} GAS$beaconTag",
            style = VisorType.micro,
            color = if (fuelInsufficient) VisorColors.Danger else VisorColors.Gas,
            maxLines = 2,
        )
    }
    troopsSection()
}

@Composable
internal fun RemoteFooterBar(
    accent: Color,
    isOwnTarget: Boolean,
    tabIndex: Int,
    isGasGiantTarget: Boolean,
    targetPlanet: Planet,
    selectedOrigin: Planet,
    selectedFleet: Map<ShipType, Int>,
    selectedTroops: Map<TroopType, Int>,
    combatSelectedFleet: Map<ShipType, Int>,
    spyFleet: Map<ShipType, Int>,
    cargoMetal: Double,
    cargoGas: Double,
    cargoCrystal: Double,
    planetCombatOdds: CombatOddsEstimate?,
    blockReason: String?,
    samePlanetBlocked: Boolean,
    canLaunch: Boolean,
    fuelInsufficient: Boolean = false,
    onLaunchMission: (Planet, MissionType, Map<ShipType, Int>, Map<TroopType, Int>, Resources) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        // [V65d-1 / V66b-2] Живой вердикт боя над кнопкой отправки с защитой от утечки без разведки.
        if (!isOwnTarget && tabIndex == 0 && planetCombatOdds != null) {
            if (planetCombatOdds.requiresRecon) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.Warning.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                        .border(0.8.dp, VisorColors.Warning.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorBadge(text = "РАЗВЕДКА", color = VisorColors.Warning)
                    VisorText(
                        "Прогноз недоступен без разведки",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                val verdictColor = combatVerdictColor(planetCombatOdds.verdict)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(verdictColor.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                        .border(0.8.dp, verdictColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = planetCombatOdds.verdict.label, color = verdictColor)
                        VisorText(
                            planetCombatOdds.advice,
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    planetCombatOdds.tacticalHint?.let { hint ->
                        VisorText(
                            hint,
                            style = VisorType.micro,
                            color = VisorColors.AccentHighlight,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (blockReason != null) {
            VisorText(
                blockReason,
                style = VisorType.micro,
                color = if (fuelInsufficient) VisorColors.Danger else VisorColors.VesperaSecondary,
                maxLines = 2,
            )
        }
        val launchLabel = when {
            isOwnTarget -> if (tabIndex == 0) "ПЕРЕБРОСКА" else "ТРАНСПОРТ"
            tabIndex == 1 -> "РАЗВЕДКА"
            tabIndex == 2 -> "ТРАНСПОРТ"
            isGasGiantTarget -> "РАЗВЕРНУТЬ ПЛАТФОРМУ"
            targetPlanet.ownerId == null -> "КОЛОНИЗАЦИЯ"
            else -> "ОТПРАВИТЬ ФЛОТ • АТАКА"
        }
        VisorPrimaryButton(
            label = launchLabel,
            accent = accent,
            enabled = blockReason == null && if (!isOwnTarget && tabIndex == 1) {
                !samePlanetBlocked && spyFleet.isNotEmpty()
            } else {
                canLaunch
            },
            onClick = {
                when {
                    isOwnTarget && tabIndex == 0 -> onLaunchMission(
                        selectedOrigin, MissionType.DEPLOY, selectedFleet, selectedTroops,
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    isOwnTarget -> onLaunchMission(
                        selectedOrigin, MissionType.TRANSPORT, selectedFleet, emptyMap(),
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    tabIndex == 1 -> onLaunchMission(
                        selectedOrigin, MissionType.SPY, spyFleet, emptyMap(), Resources(),
                    )
                    tabIndex == 2 -> onLaunchMission(
                        selectedOrigin,
                        MissionType.TRANSPORT,
                        selectedFleet,
                        emptyMap(),
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    targetPlanet.ownerId == null && !isGasGiantTarget -> onLaunchMission(
                        selectedOrigin, MissionType.COLONIZE, selectedFleet, selectedTroops,
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    else -> onLaunchMission(
                        selectedOrigin, MissionType.ATTACK, combatSelectedFleet,
                        if (isGasGiantTarget) emptyMap() else selectedTroops, Resources(),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
        )
    }
}

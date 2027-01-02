package com.voidalliances.app.ui

import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetIntelView
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ScoutFreshness
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import java.util.Locale

internal fun triggerQuickScout(
    selectedOrigin: Planet,
    selectableOrigins: List<Planet>,
    onQuickScout: ((Planet, Map<ShipType, Int>) -> Unit)?,
    onLaunchMission: (Planet, MissionType, Map<ShipType, Int>, Map<TroopType, Int>, Resources) -> Unit,
    onReconNotice: ((String) -> Unit)?,
    liveTargetPlanet: Planet,
    onSetTabIndex: (Int) -> Unit,
) {
    val candidateOrigins = listOf(selectedOrigin) + selectableOrigins.filter { it.id != selectedOrigin.id }
    val match = candidateOrigins.firstNotNullOfOrNull { origin ->
        val scouts = FleetLoadout.combatShips(origin.stationedFleet)
            .filterKeys { it.hull != ShipClass.CARRIER }
            .filterValues { it > 0 }
        val fastest = scouts.entries
            .sortedWith(compareByDescending<Map.Entry<ShipType, Int>> { it.key.stats.speed }.thenBy { it.key.id })
            .firstOrNull()?.key
        fastest?.let { origin to it }
    }
    if (match != null) {
        val (scoutOrigin, scoutShip) = match
        val shipsMap = mapOf(scoutShip to 1)
        if (onQuickScout != null) {
            onQuickScout(scoutOrigin, shipsMap)
        } else {
            onLaunchMission(scoutOrigin, MissionType.SPY, shipsMap, emptyMap(), Resources())
        }
        onReconNotice?.invoke("Разведчик вылетел с ${scoutOrigin.name} на ${liveTargetPlanet.name}")
    } else {
        onSetTabIndex(1)
        onReconNotice?.invoke("Нет свободного корабля для разведки — выберите колонию или закажите на верфи")
    }
}

@Composable
internal fun RemoteTacticalIntelCard(
    isOwnTarget: Boolean,
    isColonizeTarget: Boolean,
    intelView: PlanetIntelView?,
    isHostileTarget: Boolean,
    isFriendlyTarget: Boolean,
    triggerQuickScout: () -> Unit,
) {
    if (!isOwnTarget && !isColonizeTarget && intelView != null) {
        if (isHostileTarget) {
            val (freshLabel, freshColor) = when (intelView.freshness) {
                ScoutFreshness.FRESH -> intelView.badgeText to VisorColors.Gas
                ScoutFreshness.AGING -> "${intelView.ageHours}ч назад" to VisorColors.Warning
                ScoutFreshness.STALE -> "Данные устарели" to VisorColors.TextSecondary
                ScoutFreshness.NONE -> "Нет разведданных" to VisorColors.Warning
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(drawerCardRadius()))
                    .border(1.dp, freshColor.copy(alpha = 0.50f), RoundedCornerShape(drawerCardRadius()))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorBadge(text = freshLabel, color = freshColor)
                    Spacer(Modifier.weight(1f))
                    VisorSecondaryButton(
                        label = "РАЗВЕДАТЬ",
                        accent = VisorColors.AccentHighlight,
                        onClick = triggerQuickScout,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 24.dp),
                    )
                }
                if (!intelView.exactDefenseVisible && !intelView.telemetryStale) {
                    VisorText(
                        "Скрыто — отправьте разведчика",
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 2,
                    )
                } else {
                    val fleetSum = intelView.visibleFleet?.values?.sum() ?: 0
                    val turretLvl = intelView.visibleTurretLevel ?: 0
                    val garrisonSum = intelView.visibleGarrison?.values?.sum() ?: 0
                    VisorText(
                        "Флот: $fleetSum · Турели: ур. $turretLvl · Гарнизон: $garrisonSum",
                        style = VisorType.micro,
                        color = if (intelView.telemetryStale) VisorColors.TextSecondary else VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                    if (intelView.telemetryStale) {
                        VisorText(
                            "Данные могли устареть — обновите разведку",
                            style = VisorType.micro,
                            color = VisorColors.Warning,
                            maxLines = 2,
                        )
                    }
                }
            }
        } else if (isFriendlyTarget) {
            val fleetSum = intelView.visibleFleet?.values?.sum() ?: 0
            val turretLvl = intelView.visibleTurretLevel ?: 0
            val garrisonSum = intelView.visibleGarrison?.values?.sum() ?: 0
            VisorStatWell(Modifier.fillMaxWidth()) {
                VisorBadge(text = "СОЮЗНИК", color = VisorColors.Gas)
                VisorText(
                    "Флот: $fleetSum · Турели: ур. $turretLvl · Гарнизон: $garrisonSum",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun RemoteStrikeSection(
    accent: Color,
    isColonizeTarget: Boolean,
    isGasGiantTarget: Boolean,
    isOwnTarget: Boolean,
    targetPlanet: Planet,
    selectedOrigin: Planet,
    ownedColoniesCount: Int,
    colonyLimit: Int,
    colonyLimitReached: Boolean,
    commanderLevel: Int,
    eta: Long,
    availableShips: Map<ShipType, Int>,
    flagship: ShipType?,
    escortAvailable: Map<ShipType, Int>,
    selectedShips: Map<ShipType, Int>,
    onSelectedShipsChange: (Map<ShipType, Int>) -> Unit,
    transportAvailable: Map<ShipType, Int>,
    fleetPower: Double,
    troopCapacity: Double,
    isInterSystem: Boolean,
    combatSelectedFleet: Map<ShipType, Int>,
    selectedTroops: Map<TroopType, Int>,
    interSystemFuelGas: Double = 0.0,
    fuelInsufficient: Boolean = false,
    dualBeaconActive: Boolean = false,
    tacticalIntelCard: @Composable () -> Unit,
    deadEndActions: @Composable () -> Unit,
    flagshipSection: @Composable () -> Unit,
    troopsSection: @Composable () -> Unit,
) {
    VisorText(
        if (isColonizeTarget) "ЭКСПЕДИЦИЯ · КОЛОНИЗАЦИЯ" else "БОЕВОЙ СТРОЙ · ШТУРМ",
        style = VisorType.label,
        color = accent,
    )
    tacticalIntelCard()
    // [QA-10] Страховка перед необратимым штурмом или подсказка для колонизации.
    VisorText(
        if (isColonizeTarget) "Колонизация: нужен носитель или транспорт"
        else "ⓘ Поражение: флагман уходит в аварийный варп на ремонт",
        style = VisorType.micro,
        color = VisorColors.TextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    if (isColonizeTarget) {
        VisorStatWell(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                VisorText(
                    "Без затрат ресурсов · Колоний: $ownedColoniesCount / $colonyLimit",
                    style = VisorType.micro,
                    color = if (colonyLimitReached) VisorColors.Warning else VisorColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (colonyLimitReached) {
                    VisorText(
                        "Достигнут лимит колоний — повысьте Уровень Командира (ур. $commanderLevel)",
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    VisorText(
                        "Время полёта: ${formatDuration(eta)}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    if (availableShips.isEmpty()) {
        VisorText(
            "НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}",
            style = VisorType.micro,
            color = VisorColors.ProgressAttack,
        )
        deadEndActions()
    } else {
        flagshipSection()
        if (flagship == null && (!isColonizeTarget || isInterSystem || transportAvailable.isEmpty())) {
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
                    isFlagship = ship == flagship,
                    accent = accent,
                    stats = emptyList(),
                    onUpdateCount = { next ->
                        onSelectedShipsChange(if (next == 0) selectedShips - ship else selectedShips + (ship to next))
                    },
                )
            }
        }
        if (isColonizeTarget && !isInterSystem && transportAvailable.isNotEmpty()) {
            transportAvailable.forEach { (ship, maxCount) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedShips[ship] ?: 0,
                    maxCount = maxCount,
                    isFlagship = false,
                    accent = accent,
                    stats = emptyList(),
                    onUpdateCount = { next ->
                        onSelectedShipsChange(if (next == 0) selectedShips - ship else selectedShips + (ship to next))
                    },
                )
            }
        }
    }
    VisorText("УДАРНАЯ МОЩЬ: ${formatAmount(fleetPower)}", style = VisorType.micro, color = VisorColors.TextDim)
    VisorText(
        "ДЕСАНТ (НОСИТЕЛЬ): ${formatAmount(troopCapacity)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    if (!isColonizeTarget) {
        VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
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
    if (!isGasGiantTarget && !isOwnTarget && targetPlanet.ownerId != null && combatSelectedFleet.isNotEmpty() && selectedTroops.isEmpty()) {
        VisorText(
            "Без десанта орбита будет зачищена, но планета не захвачена.",
            style = VisorType.micro,
            color = VisorColors.ProgressAttack,
            maxLines = 2,
        )
    }
    if (!isGasGiantTarget && selectedOrigin.garrison.values.any { it > 0 } && troopCapacity <= 0.0) {
        VisorText(
            "Десант перевозит только носитель. Транспорт — только для грузов.",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
    }
    // Для газового гиганта наземная вкладка десанта скрыта: захват орбитальный.
    if (!isGasGiantTarget) {
        troopsSection()
    }
}

@Composable
internal fun RemoteSpySection(
    accent: Color,
    selectedOrigin: Planet,
    freeScoutAvailable: Map<ShipType, Int>,
    selectedSpyShips: Map<ShipType, Int>,
    onSelectedSpyShipsChange: (Map<ShipType, Int>) -> Unit,
    hangarScoutCandidate: Pair<ShipType, ShipType>?,
    onUnloadOneFromFlagship: ((planetId: String, flagship: ShipType, ship: ShipType) -> Unit)?,
    spyEta: Long,
    interSystemFuelGas: Double = 0.0,
    fuelInsufficient: Boolean = false,
    dualBeaconActive: Boolean = false,
    intelView: PlanetIntelView?,
    state: GameState,
    targetPlanet: Planet,
    now: Long,
    deadEndActions: @Composable () -> Unit,
) {
    VisorText("РАЗВЕДКА ПЛАНЕТЫ", style = VisorType.label, color = accent)
    // Разведка не требует штурмового флагмана: достаточно любого боевого корабля.
    VisorText(
        "Носитель не требуется. Достаточно одного корабля.",
        style = VisorType.micro,
        color = VisorColors.XylarAccent,
        maxLines = 2,
    )
    if (freeScoutAvailable.isEmpty()) {
        VisorText(
            "НЕТ СВОБОДНЫХ КОРАБЛЕЙ ДЛЯ РАЗВЕДКИ НА ${selectedOrigin.name.uppercase(Locale.US)}",
            style = VisorType.micro,
            color = VisorColors.VesperaSecondary,
            maxLines = 2,
        )
        if (hangarScoutCandidate != null && onUnloadOneFromFlagship != null) {
            val (carrierShip, scoutShip) = hangarScoutCandidate
            VisorSecondaryButton(
                label = "ВЫГРУЗИТЬ 1 ИЗ ФЛАГМАНА",
                accent = VisorColors.AccentHighlight,
                onClick = { onUnloadOneFromFlagship(selectedOrigin.id, carrierShip, scoutShip) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
            )
        }
        deadEndActions()
    } else {
        freeScoutAvailable.forEach { (ship, maxCount) ->
            FleetShipSelectorRow(
                ship = ship,
                selectedCount = selectedSpyShips[ship] ?: 0,
                maxCount = maxCount,
                isFlagship = false,
                accent = accent,
                stats = listOf(VisorIcons.StatSpeed to ship.stats.speed),
                onUpdateCount = { next ->
                    onSelectedSpyShipsChange(if (next == 0) selectedSpyShips - ship else selectedSpyShips + (ship to next))
                },
            )
        }
    }
    VisorText("ВРЕМЯ РАЗВЕДКИ: ${formatDuration(spyEta)}", style = VisorType.micro, color = VisorColors.TextDim)
    if (interSystemFuelGas > 0.5) {
        val beaconTag = if (dualBeaconActive) " (−25% маяки)" else ""
        VisorText(
            "Топливо: ${formatAmount(interSystemFuelGas)} GAS$beaconTag",
            style = VisorType.micro,
            color = if (fuelInsufficient) VisorColors.Danger else VisorColors.Gas,
            maxLines = 2,
        )
    }
    val intelReport = intelView?.report
    if (intelView != null && intelReport != null) {
        VisorText(
            "${intelView.badgeText.uppercase(Locale.US)} · ШТАБ ${intelView.hqLevel} · " +
                "ТУРЕЛИ УР. ${intelView.visibleTurretLevel ?: 0} · " +
                "ГАРНИЗОН ${intelView.visibleGarrison?.values?.sum() ?: 0} · " +
                "ФЛОТ ${intelView.visibleFleet?.values?.sum() ?: 0}",
            style = VisorType.micro,
            color = if (intelView.telemetryStale) VisorColors.Warning else VisorColors.TextDim,
            maxLines = 3,
        )
    } else {
        val spyReport = state.spyReports[targetPlanet.id]
        if (spyReport != null) {
            val ageMinutes = spyReport.ageMs(now) / 60_000L
            VisorText(
                "ПОСЛЕДНИЕ ДАННЫЕ: ШТАБ ${spyReport.hqLevel} · ГАРНИЗОН ${spyReport.garrison.values.sum()} · " +
                    "ФЛОТ ${spyReport.stationedFleet.values.sum()} · ${ageMinutes} МИН НАЗАД",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 3,
            )
        } else {
            VisorText(
                "Нет разведданных — отправьте разведчика",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }
}

internal fun remotePlanetBlockReason(
    samePlanetBlocked: Boolean,
    availableShipsEmpty: Boolean,
    selectedOrigin: Planet,
    isOwnTarget: Boolean,
    tabIndex: Int,
    selectedFleetEmpty: Boolean,
    transportSelectedFleetEmpty: Boolean,
    spyFleetEmpty: Boolean,
    targetOwnerIdNull: Boolean,
    isGasGiantTarget: Boolean,
    colonyLimitReached: Boolean,
    ownedColoniesCount: Int,
    colonyLimit: Int,
    hasColonizeHull: Boolean,
    needsCarrierForColonize: Boolean,
    hasFlagship: Boolean,
    underProtectorate: Boolean,
    minCaptureHq: Int,
    combatSelectedFleetEmpty: Boolean,
    fuelInsufficient: Boolean = false,
    interSystemFuelGas: Double = 0.0,
): String? = when {
    samePlanetBlocked -> "ЗАБЛОКИРОВАНО: НУЖНА ДРУГАЯ КОЛОНИЯ-ИСТОЧНИК"
    availableShipsEmpty -> "ЗАБЛОКИРОВАНО: НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}"
    fuelInsufficient -> "Недостаточно газа для межзвёздного прыжка: нужно ${interSystemFuelGas.toLong()} GAS"
    isOwnTarget -> when (tabIndex) {
        0 -> if (selectedFleetEmpty) "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ ПЕРЕБРОСКИ" else null
        else -> when {
            transportSelectedFleetEmpty ->
                "ВЫБЕРИТЕ ТРАНСПОРТ · БЕЗ ТРАНСПОРТА ГРУЗ НЕ ПЕРЕВЕЗТИ"
            selectedFleetEmpty -> "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ ПЕРЕБРОСКИ"
            else -> null
        }
    }
    tabIndex == 1 -> if (spyFleetEmpty) "ВЫБЕРИТЕ КОРАБЛЬ ДЛЯ РАЗВЕДКИ" else null
    tabIndex == 2 -> when {
        transportSelectedFleetEmpty -> "ВЫБЕРИТЕ ТРАНСПОРТ · БЕЗ ТРАНСПОРТА ГРУЗ НЕ ПЕРЕВЕЗТИ"
        selectedFleetEmpty -> "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ ПЕРЕБРОСКИ"
        else -> null
    }
    targetOwnerIdNull && !isGasGiantTarget -> when {
        colonyLimitReached ->
            "ДОСТИГНУТ ЛИМИТ КОЛОНИЙ ($ownedColoniesCount / $colonyLimit) · ПОВЫСЬТЕ УРОВЕНЬ КОМАНДИРА"
        selectedFleetEmpty -> "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ КОЛОНИЗАЦИИ"
        !hasColonizeHull -> "ДЛЯ КОЛОНИЗАЦИИ НУЖЕН НОСИТЕЛЬ ИЛИ ТРАНСПОРТ"
        needsCarrierForColonize && !hasFlagship -> "ДЛЯ МЕЖСИСТЕМНОЙ КОЛОНИЗАЦИИ И ДЕСАНТА НУЖЕН НОСИТЕЛЬ"
        else -> null
    }
    underProtectorate -> "АТАКА ЗАБЛОКИРОВАНА: ВАШ ШТАБ НИЖЕ УР. $minCaptureHq"
    combatSelectedFleetEmpty -> "ВЫБЕРИТЕ БОЕВОЙ СТРОЙ"
    !hasFlagship -> "АТАКА ЗАБЛОКИРОВАНА: НУЖЕН НОСИТЕЛЬ-ФЛАГМАН"
    else -> null
}

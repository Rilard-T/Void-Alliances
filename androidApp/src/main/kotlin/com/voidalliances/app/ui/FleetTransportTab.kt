package com.voidalliances.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopSummary
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.progression.CommanderProgression
import java.util.Locale

/**
 * [V65d-2] Рабочая панель «ФЛОТ → ТРАНСПОРТ» с честной вместимостью ползунков,
 * автоматическим подбором минимально необходимого числа транспортов и закреплённой
 * (sticky) нижней панелью с временем полёта и кнопками отправки / автомаршрута.
 */
@Composable
internal fun TransportTabWorkspace(
    summaries: List<FleetTroopSummary>,
    transportSummaries: List<FleetTroopSummary>,
    ownedPlanets: List<Planet>,
    transportMissions: List<FleetMission>,
    cargoRoutes: List<CargoAutoRoute>,
    cargoRouteLimit: Int,
    state: GameState,
    now: Long,
    accent: Color,
    preferredOriginId: String?,
    preferredTargetId: String?,
    onSelectOrigin: (String) -> Unit,
    onToggleCargoRoute: (routeId: String, enabled: Boolean) -> Unit,
    onDeleteCargoRoute: (routeId: String) -> Unit,
    onLaunchTransport: (String, String, Map<ShipType, Int>, Resources) -> Unit,
    onCreateCargoRoute: (CargoAutoRoute) -> Unit,
    /** [V65h-2] Переход в Верфь для заказа нового транспорта. */
    onOpenShipyard: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val activeOriginSummary = remember(transportSummaries, preferredOriginId) {
        transportSummaries.firstOrNull { it.planetId == preferredOriginId }
            ?: transportSummaries.firstOrNull()
    }
    val originId = activeOriginSummary?.planetId
    val cargoShips = remember(activeOriginSummary) {
        activeOriginSummary?.let { FleetLoadout.transportShips(it.ships) }.orEmpty()
    }
    val totalTransports = remember(cargoShips) { cargoShips.values.sum() }
    val totalHold = remember(cargoShips) { FleetLoadout.cargoCapacity(cargoShips) }
    val resources = originId?.let { state.planet(it)?.resources } ?: Resources.ZERO
    val targets = remember(ownedPlanets, originId) {
        ownedPlanets.filter { it.id != originId }
    }

    var targetId by remember(originId, preferredTargetId, targets.map { it.id }) {
        val candidate = preferredTargetId?.takeIf { id -> targets.any { it.id == id } }
            ?: targets.firstOrNull()?.id
        mutableStateOf(candidate)
    }
    // Ручное число транспортов, если игрок явно выставил больше минимально требуемого (либо 0 при пустом грузе).
    var manualTransportCount by remember(originId) { mutableStateOf<Int?>(null) }
    var metal by remember(originId) { mutableStateOf(0.0) }
    var gas by remember(originId) { mutableStateOf(0.0) }
    var crystals by remember(originId) { mutableStateOf(0.0) }
    // [V66b-2] Двусторонний автомаршрут A <-> B: обратный груз B -> A и резерв склада (0..50%).
    var returnCargoEnabled by remember(originId, targetId) { mutableStateOf(false) }
    var returnMetal by remember(originId, targetId) { mutableStateOf(0.0) }
    var returnGas by remember(originId, targetId) { mutableStateOf(0.0) }
    var returnCrystals by remember(originId, targetId) { mutableStateOf(0.0) }
    var reservePercent by remember(originId) { mutableStateOf(0) }
    val effectiveRouteLimit = maxOf(
        cargoRouteLimit,
        CommanderProgression.maxAutoRoutesForLevel(CommanderProgression.level(state)),
    )

    // Держим черновик груза в пределах реального склада и суммарного трюма доступных транспортов базы.
    val baseClampedCargo = FleetLoadout.clampCargo(
        Resources(metal = metal, gas = gas, crystals = crystals),
        resources,
        totalHold,
    )
    val hasCargo = baseClampedCargo.totalUnits > Resources.EPSILON
    val minRequiredTransports = remember(cargoShips, baseClampedCargo.totalUnits, totalTransports) {
        minTransportsNeeded(cargoShips, baseClampedCargo.totalUnits)
    }
    // Если груз набран — автоматически берём как минимум minRequiredTransports (либо больше, если задано вручную).
    val sendCount = when (val manual = manualTransportCount) {
        null -> if (totalTransports > 0) minRequiredTransports.coerceIn(1, totalTransports) else 0
        else -> if (hasCargo) {
            maxOf(manual, minRequiredTransports).coerceIn(1, totalTransports)
        } else {
            manual.coerceIn(0, totalTransports)
        }
    }
    val sendShips = remember(cargoShips, sendCount) { takeTransportShips(cargoShips, sendCount) }
    val selectedCapacity = remember(sendShips) { FleetLoadout.cargoCapacity(sendShips) }
    val cargo = FleetLoadout.clampCargo(baseClampedCargo, resources, selectedCapacity)
    val emptyRun = cargo.totalUnits <= Resources.EPSILON

    fun updateCargo(nextRequested: Resources) {
        // Сдвиг ползунка или степпера честно ограничен вместимостью всех доступных транспортов базы (totalHold)
        // и автоматически подставляет минимально необходимое число транспортов (не сбрасывая ручной выбор, если он больше).
        val fitted = FleetLoadout.clampCargo(nextRequested, resources, totalHold)
        metal = fitted.metal
        gas = fitted.gas
        crystals = fitted.crystals
        if (fitted.totalUnits > Resources.EPSILON) {
            val needed = minTransportsNeeded(cargoShips, fitted.totalUnits)
            val currentManual = manualTransportCount
            if (currentManual != null && currentManual < needed) {
                manualTransportCount = null
            }
        }
    }

    fun resetDraft() {
        manualTransportCount = null
        metal = 0.0
        gas = 0.0
        crystals = 0.0
        returnCargoEnabled = false
        returnMetal = 0.0
        returnGas = 0.0
        returnCrystals = 0.0
        reservePercent = 0
    }

    val selectedTarget = targetId?.takeIf { id -> targets.any { it.id == id } }
    val targetResources = selectedTarget?.let { state.planet(it)?.resources } ?: Resources.ZERO
    val returnCapacity = if (selectedCapacity > 0.0) selectedCapacity else totalHold
    val clampedReturnCargo = FleetLoadout.clampCargo(
        Resources(metal = returnMetal, gas = returnGas, crystals = returnCrystals),
        Resources(
            metal = maxOf(targetResources.metal, returnCapacity),
            gas = maxOf(targetResources.gas, returnCapacity),
            crystals = maxOf(targetResources.crystals, returnCapacity),
        ),
        returnCapacity,
    )
    val timings = if (originId != null && selectedTarget != null && sendCount > 0) {
        FleetLoadout.transportRunTimings(state, originId, selectedTarget, sendShips)
    } else {
        null
    }
    val canLaunch = originId != null && selectedTarget != null && sendCount > 0 && selectedCapacity > 0.0
    val routeLimitReached = cargoRoutes.size >= effectiveRouteLimit
    val canCreateRoute = canLaunch && !emptyRun && !routeLimitReached

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .scrollEdgeFade(),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            item(key = "cargo-overview-row") {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= 560.dp) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(Modifier.weight(1f)) {
                                CargoAutoRoutesBlock(
                                    routes = cargoRoutes,
                                    limit = effectiveRouteLimit,
                                    state = state,
                                    accent = accent,
                                    onToggle = onToggleCargoRoute,
                                    onDelete = onDeleteCargoRoute,
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                ActiveTransportRuns(
                                    missions = transportMissions,
                                    state = state,
                                    now = now,
                                    accent = accent,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CargoAutoRoutesBlock(
                                routes = cargoRoutes,
                                limit = effectiveRouteLimit,
                                state = state,
                                accent = accent,
                                onToggle = onToggleCargoRoute,
                                onDelete = onDeleteCargoRoute,
                            )
                            ActiveTransportRuns(
                                missions = transportMissions,
                                state = state,
                                now = now,
                                accent = accent,
                            )
                        }
                    }
                }
            }

            if (transportSummaries.isEmpty()) {
                val transportsInTransit = transportMissions
                    .sumOf { mission -> FleetLoadout.transportShips(mission.ships).values.sum() }
                if (transportMissions.isNotEmpty()) {
                    // [V65h-2] Все транспорты в пути: показываем развёрнутые карточки активных рейсов
                    // вместо пустого экрана и явную кнопку перехода в Верфь.
                    item(key = "cargo-in-transit-header") {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            HudGlyph(HudIcons.Box, 15.dp, VisorColors.TextSecondary)
                            VisorText(
                                "СВОБОДНЫХ ТРАНСПОРТОВ НЕТ · В ПУТИ $transportsInTransit · ЗАКАЖИТЕ НОВЫЙ НА ВЕРФИ",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    items(transportMissions, key = { "cargo-run-${it.missionId}" }) { mission ->
                        TransportInTransitCard(mission = mission, state = state, now = now, accent = accent)
                    }
                    item(key = "cargo-open-shipyard") {
                        val yardPlanetId = transportMissions
                            .firstOrNull { state.planet(it.originPlanetId)?.ownerId == state.player.id }
                            ?.originPlanetId
                            ?: ownedPlanets.firstOrNull { p ->
                                p.slots.any { it.type == com.voidalliances.core.model.BuildingType.SHIPYARD }
                            }?.id
                            ?: ownedPlanets.firstOrNull()?.id
                        VisorPrimaryButton(
                            label = "ЗАКАЗАТЬ ТРАНСПОРТ НА ВЕРФИ",
                            accent = accent,
                            enabled = onOpenShipyard != null && yardPlanetId != null,
                            onClick = { yardPlanetId?.let { onOpenShipyard?.invoke(it) } },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
                        )
                    }
                } else {
                    item(key = "cargo-empty") {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            HudGlyph(HudIcons.Box, 15.dp, HudColors.TextSecondary)
                            VisorText(
                                when {
                                    summaries.isEmpty() -> "Нет подконтрольных колоний"
                                    else -> "На орбитах колоний нет грузовых транспортов — закажите транспорт на верфи"
                                },
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (onOpenShipyard != null && ownedPlanets.isNotEmpty()) {
                            VisorPrimaryButton(
                                label = "ЗАКАЗАТЬ ТРАНСПОРТ НА ВЕРФИ",
                                accent = accent,
                                enabled = true,
                                onClick = { onOpenShipyard(ownedPlanets.first().id) },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 30.dp),
                            )
                        }
                    }
                }
            } else if (activeOriginSummary != null) {
                item(key = "cargo-planner-${activeOriginSummary.planetId}") {
                    VisorPanelShell(
                        accent = VisorColors.AccentPrimary,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    ) {
                        // Маршрут: колония-отправитель -> колония назначения + число транспортов.
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                "ОТКУДА:",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                            )
                            Row(
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                transportSummaries.forEach { donor ->
                                    val donorCount = FleetLoadout.transportShips(donor.ships).values.sum()
                                    VisorChip(
                                        label = "${shortLabel(donor.planetName.uppercase(Locale.US), 16)} ($donorCount)",
                                        selected = donor.planetId == activeOriginSummary.planetId,
                                        accent = VisorColors.AccentPrimary,
                                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                                        onClick = { onSelectOrigin(donor.planetId) },
                                        modifier = Modifier.heightIn(min = 24.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                "КУДА:",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                            )
                            if (targets.isEmpty()) {
                                VisorText(
                                    "Нет других колоний для отправки рейса",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                )
                            } else {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    targets.forEach { target ->
                                        VisorChip(
                                            label = shortLabel(target.name.uppercase(Locale.US), 18),
                                            selected = target.id == selectedTarget,
                                            accent = VisorColors.AccentPrimary,
                                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                                            onClick = { targetId = target.id },
                                            modifier = Modifier.heightIn(min = 24.dp),
                                        )
                                    }
                                }
                            }
                        }

                        FleetStepperRow {
                            HudGlyph(icon = HudIcons.Box, size = 14.dp, tint = HudColors.Accent)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                VisorText(
                                    "Транспортов в рейс: $sendCount из $totalTransports" +
                                        if (manualTransportCount == null) " (автоподбор по грузу)" else "",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                                VisorText(
                                    "Загрузка трюма: ${wholeAmount(cargo.totalUnits)} / ${wholeAmount(selectedCapacity)} (доступно на базе ${wholeAmount(totalHold)})",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                )
                            }
                            VisorSecondaryButton(
                                label = "−",
                                enabled = sendCount > 0,
                                onClick = {
                                    val nextCount = (sendCount - 1).coerceAtLeast(0)
                                    manualTransportCount = nextCount
                                    val nextCap = FleetLoadout.cargoCapacity(takeTransportShips(cargoShips, nextCount))
                                    val clamped = FleetLoadout.clampCargo(
                                        Resources(metal = metal, gas = gas, crystals = crystals),
                                        resources,
                                        nextCap,
                                    )
                                    metal = clamped.metal
                                    gas = clamped.gas
                                    crystals = clamped.crystals
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 34.dp).heightIn(min = 28.dp),
                            )
                            VisorSecondaryButton(
                                label = "+",
                                enabled = sendCount < totalTransports,
                                onClick = { manualTransportCount = (sendCount + 1).coerceAtMost(totalTransports) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 34.dp).heightIn(min = 28.dp),
                            )
                            VisorSecondaryButton(
                                label = "АВТО",
                                enabled = manualTransportCount != null,
                                onClick = { manualTransportCount = null },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 28.dp),
                            )
                            VisorSecondaryButton(
                                label = "ВСЕ",
                                enabled = sendCount < totalTransports,
                                onClick = { manualTransportCount = totalTransports },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.widthIn(min = 44.dp).heightIn(min = 28.dp),
                            )
                        }

                        VisorProgressBar(
                            fraction = if (selectedCapacity > 0.0) {
                                (cargo.totalUnits / selectedCapacity).toFloat().coerceIn(0f, 1f)
                            } else {
                                0f
                            },
                            fillColor = VisorColors.AccentHighlight,
                            height = 4.dp,
                        )

                        TransportOutboundCargoBlock(
                            cargo = cargo,
                            resources = resources,
                            totalHold = totalHold,
                            onUpdateCargo = { updateCargo(it) },
                        )

                        // [V66b-2] Опциональный обратный груз (B -> A) для двустороннего автомаршрута A <-> B.
                        TransportReturnAndReserveBlock(
                            returnCargoEnabled = returnCargoEnabled,
                            onToggleReturnCargo = {
                                returnCargoEnabled = !returnCargoEnabled
                                if (!returnCargoEnabled) {
                                    returnMetal = 0.0
                                    returnGas = 0.0
                                    returnCrystals = 0.0
                                }
                            },
                            clampedReturnCargo = clampedReturnCargo,
                            returnCapacity = returnCapacity,
                            targetResources = targetResources,
                            onReturnMetalChange = { returnMetal = it },
                            onReturnGasChange = { returnGas = it },
                            onReturnCrystalChange = { returnCrystals = it },
                            reservePercent = reservePercent,
                            onReserveChange = { reservePercent = it },
                        )
                    }
                }
            }
        }

        // [V65d-2] Закреплённая (sticky) нижняя панель с расчётным временем полёта и кнопками запуска.
        TransportStickyFooter(
            transportSummaries = transportSummaries,
            selectedTarget = selectedTarget,
            sendCount = sendCount,
            timings = timings,
            emptyRun = emptyRun,
            canLaunch = canLaunch,
            cargo = cargo,
            selectedCapacity = selectedCapacity,
            totalTransports = totalTransports,
            accent = accent,
            routeLimitReached = routeLimitReached,
            cargoRoutes = cargoRoutes,
            effectiveRouteLimit = effectiveRouteLimit,
            canCreateRoute = canCreateRoute,
            onCreateRoute = {
                if (originId != null && selectedTarget != null && canCreateRoute) {
                    onCreateCargoRoute(
                        CargoAutoRoute(
                            fromPlanetId = originId,
                            toPlanetId = selectedTarget,
                            metalAmount = cargo.metal,
                            gasAmount = cargo.gas,
                            crystalAmount = cargo.crystals,
                            returnMetalAmount = if (returnCargoEnabled) clampedReturnCargo.metal else 0.0,
                            returnGasAmount = if (returnCargoEnabled) clampedReturnCargo.gas else 0.0,
                            returnCrystalAmount = if (returnCargoEnabled) clampedReturnCargo.crystals else 0.0,
                            reservePercent = reservePercent,
                        ),
                    )
                    resetDraft()
                }
            },
            onSend = {
                if (originId != null && selectedTarget != null && canLaunch) {
                    onLaunchTransport(originId, selectedTarget, sendShips, cargo)
                    resetDraft()
                }
            },
        )
    }
}

/** Минимальное число доступных транспортов на орбите для перевозки [cargoUnits] единиц груза. */
private fun minTransportsNeeded(ships: Map<ShipType, Int>, cargoUnits: Double): Int {
    val total = ships.values.sum()
    if (total <= 0) return 0
    if (cargoUnits <= Resources.EPSILON) return 1
    for (count in 1..total) {
        val cap = FleetLoadout.cargoCapacity(takeTransportShips(ships, count))
        if (cap + Resources.EPSILON >= cargoUnits) return count
    }
    return total
}

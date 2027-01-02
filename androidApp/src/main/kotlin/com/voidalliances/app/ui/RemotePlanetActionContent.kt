package com.voidalliances.app.ui

import com.voidalliances.core.combat.CombatOddsRules
import com.voidalliances.core.combat.CombatOddsEstimate
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ScoutFreshness
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun RemotePlanetActionContent(
    state: GameState,
    originPlanet: Planet,
    originOptions: List<Planet> = listOf(originPlanet),
    targetPlanet: Planet,
    accent: Color,
    twoColumns: Boolean = false,
    // Общий план «Флот и десант» по планетам-источникам: id планеты -> десант.
    troopPlans: Map<String, Map<TroopType, Int>> = emptyMap(),
    onTroopPlanChange: (String, Map<TroopType, Int>) -> Unit = { _, _ -> },
    // Выбранный флагман по планетам-источникам: id планеты -> носитель.
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipChange: (String, ShipType) -> Unit = { _, _ -> },
    /** Шаблоны предзагрузки флагмана: тап в окне штурма применяет состав. */
    templates: List<FlagshipLoadoutTemplate> = emptyList(),
    onApplyTemplate: (planetId: String, flagship: ShipType, template: FlagshipLoadoutTemplate) -> Unit =
        { _, _, _ -> },
    onSaveTemplate: (String, Map<TroopType, Int>) -> Unit = { _, _ -> },
    onLaunchMission: (Planet, MissionType, Map<ShipType, Int>, Map<TroopType, Int>, Resources) -> Unit,
    onClose: () -> Unit,
    /** [17a] Стартовая вкладка: своя колония — 0 ПЕРЕБРОСКА / 1 ТРАНСПОРТ. */
    initialTabIndex: Int = 0,
    onOpenShipyard: ((planetId: String) -> Unit)? = null,
    onOpenFleet: (() -> Unit)? = null,
    /** [V63k] Быстрое перебазирование носителя на тыловую колонию с десантом (через DEPLOY). */
    onRelocateCarrier: ((originPlanetId: String, targetPlanetId: String, flagship: ShipType) -> Unit)? = null,
    /** [V65d-1] Перелистывание планет текущей системы стрелками `<` / `>` в шапке. */
    onSwitchTarget: ((Planet) -> Unit)? = null,
    /** [V66b-2] Текущее игровое время для расчёта свежести разведки и активных аномалий. */
    now: Long = state.serverTimestamp,
    /** [V66b-2] 1-тап отправка разведчика без закрытия карточки и без смены вкладки. */
    onQuickScout: ((Planet, Map<ShipType, Int>) -> Unit)? = null,
    /** [V66b-2] Короткое уведомление `VisorToast` после 1-тап разведки. */
    onReconNotice: ((String) -> Unit)? = null,
    /** [V66b-2] Переход фокуса с газового гиганта на активную газовую аномалию в системе. */
    onFocusAnomaly: ((SpaceAnomaly) -> Unit)? = null,
    /** [V67b] 1-тап выгрузка 1 лёгкого корабля из ангара флагмана на орбиту этой колонии. */
    onUnloadOneFromFlagship: ((planetId: String, flagship: ShipType, ship: ShipType) -> Unit)? = null,
) {
    val targetInfo = rememberRemoteTargetInfo(state = state, targetPlanet = targetPlanet, now = now)
    val ownedPlanetIds = targetInfo.ownedPlanetIds
    val liveTargetPlanet = targetInfo.liveTargetPlanet
    val isOwnTarget = targetInfo.isOwnTarget
    val isGasGiantTarget = targetInfo.isGasGiantTarget
    val isPulsarDebrisTarget = targetInfo.isPulsarDebrisTarget
    val isColonizeTarget = targetInfo.isColonizeTarget
    val owner = targetInfo.owner
    val intelView = targetInfo.intelView
    val isFriendlyTarget = targetInfo.isFriendlyTarget
    val isHostileTarget = targetInfo.isHostileTarget
    val commanderLevel = targetInfo.commanderLevel
    val colonyLimit = targetInfo.colonyLimit
    val ownedColoniesCount = targetInfo.ownedColoniesCount
    val colonyLimitReached = targetInfo.colonyLimitReached
    val minCaptureHq = targetInfo.minCaptureHq
    val underProtectorate = targetInfo.underProtectorate

    // [V66b-2] GOFA-модель: газовый гигант — чистая компактная инфо-карточка без штурма, колонизации и слотов.
    if (isGasGiantTarget) {
        RemoteGasGiantTargetContent(
            state = state, liveTargetPlanet = liveTargetPlanet, now = now,
            onSwitchTarget = onSwitchTarget, onFocusAnomaly = onFocusAnomaly,
        )
        return
    }

    // [V66c] Пульсарные системы — честные рейдовые зоны без колонизации, штурма и застройки.
    if (isPulsarDebrisTarget) {
        RemotePulsarTargetContent(
            state = state, liveTargetPlanet = liveTargetPlanet, now = now,
            onSwitchTarget = onSwitchTarget, onFocusAnomaly = onFocusAnomaly,
        )
        return
    }
    // При переброске на свою планету исключаем саму цель из источников вылета.
    val selectableOrigins = if (isOwnTarget) {
        originOptions.filter { it.id != targetPlanet.id }.ifEmpty { originOptions }
    } else {
        originOptions
    }
    var selectedOriginId by remember(targetPlanet.id, originPlanet.id) {
        mutableStateOf(
            FleetLoadout.resolveReadyOrigin(
                state = state,
                originOptions = originOptions,
                fallbackOrigin = originPlanet,
                targetSystemId = targetPlanet.systemId,
                excludePlanetId = if (isOwnTarget) targetPlanet.id else null,
                preferTransports = isOwnTarget && initialTabIndex == 1,
            ).id,
        )
    }
    val selectedOrigin = FleetLoadout.resolveOrigin(
        originOptions = originOptions,
        selectedOriginId = selectedOriginId,
        fallbackOrigin = originPlanet,
        excludePlanetId = if (isOwnTarget) targetPlanet.id else null,
    )

    val fromSys = state.system(selectedOrigin.systemId)
    val toSys = state.system(targetPlanet.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(
            from = fromSys,
            originCoords = state.planetLocalCoords(selectedOrigin),
            to = toSys,
            targetCoords = state.planetLocalCoords(targetPlanet),
        )
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    var selectedShips by remember(targetPlanet.id) { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }
    var selectedTroops by remember(targetPlanet.id) { mutableStateOf<Map<TroopType, Int>>(emptyMap()) }
    var cargoMetal by remember(targetPlanet.id) { mutableStateOf(0.0) }
    var cargoGas by remember(targetPlanet.id) { mutableStateOf(0.0) }
    var cargoCrystal by remember(targetPlanet.id) { mutableStateOf(0.0) }

    fun applyOriginDraft(origin: Planet) {
        val draft = FleetLoadout.draftForOrigin(
            origin = origin,
            savedTroopPlan = troopPlans[origin.id].orEmpty(),
            savedFlagship = flagships[origin.id],
            includeFlagship = !isOwnTarget,
        )
        selectedShips = draft.selectedShips
        selectedTroops = draft.selectedTroops
        cargoMetal = draft.cargo.metal
        cargoGas = draft.cargo.gas
        cargoCrystal = draft.cargo.crystals
        if (draft.flagship != null && draft.flagship != flagships[origin.id]) {
            onFlagshipChange(origin.id, draft.flagship)
        }
    }

    // Правка десанта здесь сразу уходит в общий план: при следующем
    // открытии окна состав подставится сам, и им же пользуется раздел
    // «Флот и десант».
    val updateTroops: (Map<TroopType, Int>) -> Unit = { next ->
        val normalized = FleetLoadout.planForMission(
            ships = selectedShips,
            garrison = selectedOrigin.garrison,
            planned = next,
        )
        selectedTroops = normalized
        onTroopPlanChange(selectedOrigin.id, normalized)
    }

    LaunchedEffect(targetPlanet.id, selectedOrigin.id) {
        applyOriginDraft(selectedOrigin)
    }

    // Корабли или гарнизон изменились (потери, возврат флота): подрезаем выбранный
    // флот и десант по живому состоянию выбранной планеты-источника.
    val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
    LaunchedEffect(selectedOrigin.id, selectedOrigin.garrison, selectedShips) {
        if (selectedTroops.isNotEmpty()) {
            val normalized = FleetLoadout.planForMission(
                ships = selectedShips,
                garrison = selectedOrigin.garrison,
                planned = selectedTroops,
            )
            if (normalized != selectedTroops) selectedTroops = normalized
        }
    }

    // Флагман: носитель на орбите выбранной планеты. Выбор нормализуется по
    // живому флоту: если выбранный корабль погиб или ушёл с орбиты, план
    // переезжает на старший доступный носитель.
    val flagship = FleetLoadout.resolveFlagship(availableShips, flagships[selectedOrigin.id])
    LaunchedEffect(selectedOrigin.id, flagship) {
        if (flagship != null && flagship != flagships[selectedOrigin.id]) {
            onFlagshipChange(selectedOrigin.id, flagship)
        }
    }
    // [V40-03] Загруженный ангар флагмана: эти эскорты уже списаны с орбиты
    // в `flagshipLoads`, но летят вместе с носителем. Считаем их доступными
    // и сразу подставляем в счётчики, а не сбрасываем в 0.
    val loadedEscorts = state.flagshipLoads
        .firstOrNull { it.planetId == selectedOrigin.id && it.flagship == flagship }
        ?.escorts.orEmpty()
        .filterKeys { FlagshipHangar.isHangarCapable(it) }
        .filterValues { it > 0 }
    LaunchedEffect(selectedOrigin.id, flagship, loadedEscorts) {
        if (flagship != null) {
            var next = selectedShips
            var changed = false
            if ((next[flagship] ?: 0) < 1) {
                next = next + (flagship to 1)
                changed = true
            }
            loadedEscorts.forEach { (ship, count) ->
                if ((next[ship] ?: 0) < count) {
                    next = next + (ship to count)
                    changed = true
                }
            }
            if (changed) selectedShips = next
        }
    }
    // Живые счётчики кораблей: орбита планеты + загруженный ангар флагмана.
    val countersShips = availableShips.toMutableMap().apply {
        loadedEscorts.forEach { (ship, count) -> put(ship, (get(ship) ?: 0) + count) }
    }
    LaunchedEffect(selectedOrigin.id, countersShips, flagship, loadedEscorts) {
        val clampedShips = FleetLoadout.clampEscortSelection(
            selected = selectedShips,
            available = countersShips,
            flagship = flagship,
            required = loadedEscorts,
        )
        if (clampedShips != selectedShips) {
            selectedShips = clampedShips
        }
    }
    val selectedFleet = selectedShips.filterValues { it > 0 }
    val systemPlanets = remember(state.planets, liveTargetPlanet.systemId) {
        state.planets.filter { it.systemId == liveTargetPlanet.systemId }.sortedBy { it.orbit }
    }
    val combatAvailable = FleetLoadout.combatShips(availableShips)
    val transportAvailable = FleetLoadout.transportShips(availableShips)
    val transportsInTransit = remember(state.fleets, state.player.id) {
        state.fleets
            .filter { it.ownerId == state.player.id && it.missionType == MissionType.TRANSPORT }
            .sumOf { mission -> FleetLoadout.transportShips(mission.ships).values.sum() }
    }
    val combatSelectedFleet = FleetLoadout.combatShips(selectedFleet)
    val transportSelectedFleet = FleetLoadout.transportShips(selectedFleet)
    // [V65d-1 / V66b-2 / V67c] Живая оценка шансов боя (`CombatOddsRules`) в `remember`.
    val defenderFaction = owner?.faction ?: Faction.PIRATES
    val effectiveFreshness = if (isFriendlyTarget) ScoutFreshness.FRESH else (intelView?.freshness ?: ScoutFreshness.NONE)
    val planetCombatOdds: CombatOddsEstimate? = remember(
        isOwnTarget,
        isColonizeTarget,
        liveTargetPlanet,
        combatSelectedFleet,
        selectedTroops,
        state.player.faction,
        defenderFaction,
        state.techTree,
        effectiveFreshness,
    ) {
        when {
            isOwnTarget || isColonizeTarget || combatSelectedFleet.isEmpty() -> null
            else -> CombatOddsRules.estimatePlanetAssault(
                planet = liveTargetPlanet,
                attackerShips = combatSelectedFleet,
                attackerTroops = selectedTroops,
                attackerFaction = state.player.faction,
                defenderFaction = defenderFaction,
                attackerTech = state.techTree,
                scoutFreshness = effectiveFreshness,
            )
        }
    }
    // [QA-02] Носитель не участвует в выборе счётчиков `− / + / MAX` ни в одном
    // режиме вылета: он закреплён в шапке ядра флота (штурм, аномалия, переброска).
    val escortAvailable = combatAvailable.filterKeys { it.hull != ShipClass.CARRIER }
        .toMutableMap()
        .apply {
            loadedEscorts.forEach { (ship, count) ->
                if (ship.hull != ShipClass.CARRIER) put(ship, (get(ship) ?: 0) + count)
            }
        }
    // [V67b] Разведка летит без носителя, поэтому считает СТРОГО свободные корабли
    // на орбите (`stationedFleet`), не смешивая с эскортом внутри `flagshipLoads`.
    val freeScoutAvailable = combatAvailable.filterKeys { it.hull != ShipClass.CARRIER }
    var selectedSpyShips by remember(targetPlanet.id, selectedOrigin.id) {
        val fastest = freeScoutAvailable.keys
            .sortedWith(compareByDescending<ShipType> { it.stats.speed }.thenBy { it.id })
            .firstOrNull()
        mutableStateOf<Map<ShipType, Int>>(if (fastest != null) mapOf(fastest to 1) else emptyMap())
    }
    LaunchedEffect(selectedOrigin.id, freeScoutAvailable) {
        val clamped = selectedSpyShips
            .mapNotNull { (ship, count) ->
                val max = freeScoutAvailable[ship] ?: 0
                val kept = count.coerceIn(0, max)
                if (kept > 0) ship to kept else null
            }
            .toMap()
        val next = if (clamped.isEmpty() && freeScoutAvailable.isNotEmpty()) {
            val fastest = freeScoutAvailable.keys
                .sortedWith(compareByDescending<ShipType> { it.stats.speed }.thenBy { it.id })
                .first()
            mapOf(fastest to 1)
        } else {
            clamped
        }
        if (next != selectedSpyShips) selectedSpyShips = next
    }
    // [V67b] Кандидат на 1-тап выгрузку из ангара Флагмана на орбите выбранной колонии.
    val hangarScoutCandidate: Pair<ShipType, ShipType>? = remember(state.flagshipLoads, selectedOrigin.id) {
        state.flagshipLoads
            .filter { it.planetId == selectedOrigin.id }
            .flatMap { load ->
                load.escorts.entries
                    .filter { (ship, count) ->
                        count > 0 && (ship.hull == ShipClass.INTERCEPTOR || ship.hull == ShipClass.FIGHTER)
                    }
                    .map { (ship, _) -> load.flagship to ship }
            }
            .sortedWith(
                compareBy<Pair<ShipType, ShipType>> { it.second.hull != ShipClass.INTERCEPTOR }
                    .thenByDescending { it.second.stats.speed }
                    .thenBy { it.second.id }
            )
            .firstOrNull()
    }
    val spyFleet = selectedSpyShips
        .filterValues { it > 0 }
        .filterKeys { (freeScoutAvailable[it] ?: 0) > 0 }
    val samePlanetBlocked = isOwnTarget && selectedOrigin.id == targetPlanet.id
    val canLaunch = !samePlanetBlocked && availableShips.isNotEmpty() && selectedFleet.isNotEmpty()
    val hasFlagship = MissionRules.hasFlagship(combatSelectedFleet)
    val isInterSystem = selectedOrigin.systemId != targetPlanet.systemId
    val hasSelectedTroops = selectedTroops.values.any { it > 0 }
    val needsCarrierForColonize = isInterSystem || hasSelectedTroops
    val hasColonizeHull = selectedFleet.keys.any { it.hull == ShipClass.CARRIER || it.hull == ShipClass.CARGO }

    val fleetPower = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.damage * count }
    val cargoCapacity = FleetLoadout.cargoCapacity(selectedFleet, state.techTree, state.balanceConfig)
    val troopCapacity = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
    LaunchedEffect(selectedOrigin.id, cargoCapacity, selectedOrigin.resources) {
        val clamped = FleetLoadout.clampCargo(
            requested = Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
            available = selectedOrigin.resources,
            capacity = cargoCapacity,
        )
        if (clamped.metal != cargoMetal) cargoMetal = clamped.metal
        if (clamped.gas != cargoGas) cargoGas = clamped.gas
        if (clamped.crystals != cargoCrystal) cargoCrystal = clamped.crystals
    }
    val eta = if (selectedFleet.isNotEmpty()) Economy.travelSeconds(distance, selectedFleet, state.player.faction, state.balanceConfig, state.techTree) * 1000L else 0L
    val spyEta = if (selectedFleet.isNotEmpty()) Economy.anomalyTravelSeconds(distance, selectedFleet, state.player.faction, state.balanceConfig, state.techTree) * 1000L else 0L
    val cargoSelected = cargoMetal + cargoGas + cargoCrystal
    val cargoFree = (cargoCapacity - cargoSelected).coerceAtLeast(0.0)
    val dualBeaconActive = isInterSystem && com.voidalliances.core.fleet.WarpBeaconOps.isDualCorridorActive(
        state = state,
        fromSystemId = selectedOrigin.systemId,
        toSystemId = targetPlanet.systemId,
        rules = state.balanceConfig.warpBeacons,
    )

    // Вкладки однозначные: для своей колонии строго ПЕРЕБРОСКА ФЛОТА и ТРАНСПОРТ.
    var tabIndex by remember(liveTargetPlanet.id, initialTabIndex) {
        mutableStateOf(initialTabIndex.coerceIn(0, if (isOwnTarget) 1 else 2))
    }
    LaunchedEffect(isOwnTarget) {
        if (isOwnTarget && tabIndex > 1) tabIndex = 0
    }
    val activeLaunchFleet = when {
        !isOwnTarget && tabIndex == 1 -> spyFleet
        !isOwnTarget && tabIndex == 0 && !isColonizeTarget -> combatSelectedFleet
        else -> selectedFleet
    }
    val interSystemFuelGas = if (isInterSystem && activeLaunchFleet.isNotEmpty()) {
        Economy.interSystemFuelCost(
            ships = activeLaunchFleet,
            distanceUnits = distance,
            dualBeaconActive = dualBeaconActive,
            balanceConfig = state.balanceConfig,
        )
    } else {
        0.0
    }
    val isTransportTab = (isOwnTarget && tabIndex == 1) || (!isOwnTarget && tabIndex == 2)
    val availableGasForFuel = if (isTransportTab) {
        (selectedOrigin.resources.gas - cargoGas).coerceAtLeast(0.0)
    } else {
        selectedOrigin.resources.gas
    }
    val fuelInsufficient = interSystemFuelGas > Resources.EPSILON &&
        availableGasForFuel < interSystemFuelGas - Resources.EPSILON
    val bodyScroll = rememberScrollState()
    LaunchedEffect(tabIndex, liveTargetPlanet.id) {
        bodyScroll.scrollTo(0)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // [V65d-1] Компактная шапка цели: стрелки < / > текущей системы и 2 строки метаданных.
        RemoteTargetHeader(
            state = state, liveTargetPlanet = liveTargetPlanet, isOwnTarget = isOwnTarget,
            isGasGiantTarget = isGasGiantTarget, owner = owner, underProtectorate = underProtectorate,
            systemPlanets = systemPlanets, onSwitchTarget = onSwitchTarget,
        )
        VisorTabStrip(
            tabs = if (isOwnTarget) {
                listOf("ПЕРЕБРОСКА ФЛОТА" to null, "ТРАНСПОРТ" to null)
            } else {
                listOf(
                    when {
                        isGasGiantTarget -> "ЗАХВАТ ОРБИТЫ"
                        isColonizeTarget -> "КОЛОНИЗАЦИЯ"
                        else -> "ШТУРМ"
                    } to null,
                    "РАЗВЕДКА" to null,
                    "ТРАНСПОРТ" to null,
                )
            },
            selectedIndex = tabIndex.coerceAtMost(if (isOwnTarget) 1 else 2),
            accent = accent,
            onSelect = { tabIndex = it },
            height = 20.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .scrollEdgeFade(height = 8.dp)
                .verticalScroll(bodyScroll)
                .padding(top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            RemoteOriginChips(
                accent = accent,
                selectableOrigins = selectableOrigins,
                selectedOrigin = selectedOrigin,
                selectedOriginId = selectedOriginId,
                isOwnTarget = isOwnTarget,
                tabIndex = tabIndex,
                onOriginSelected = { origin ->
                    selectedOriginId = origin.id
                    applyOriginDraft(origin)
                },
            )
            val deadEndActions: @Composable () -> Unit = {
                RemoteDeadEndActions(
                    accent = accent, selectedOrigin = selectedOrigin, onOpenShipyard = onOpenShipyard,
                    onOpenFleet = onOpenFleet,
                )
            }
            val flagshipSection: @Composable () -> Unit = {
                RemoteFlagshipSection(
                    combatAvailable = combatAvailable, flagship = flagship, selectedOrigin = selectedOrigin,
                    onFlagshipChange = onFlagshipChange, selectedShips = selectedShips,
                    onSelectedShipsChange = { selectedShips = it },
                )
            }
            val troopsSection: @Composable () -> Unit = {
                RemoteTroopsSection(
                    accent = accent, troopCapacity = troopCapacity, selectedTroops = selectedTroops,
                    selectedShips = selectedShips, selectedOrigin = selectedOrigin, originOptions = originOptions,
                    flagships = flagships, templates = templates, onApplyTemplate = onApplyTemplate,
                    onSaveTemplate = onSaveTemplate, onRelocateCarrier = onRelocateCarrier,
                    updateTroops = updateTroops,
                )
            }
            val triggerQuickScout: () -> Unit = {
                triggerQuickScout(
                    selectedOrigin = selectedOrigin, selectableOrigins = selectableOrigins,
                    onQuickScout = onQuickScout, onLaunchMission = onLaunchMission, onReconNotice = onReconNotice,
                    liveTargetPlanet = liveTargetPlanet, onSetTabIndex = { tabIndex = it },
                )
            }
            val tacticalIntelCard: @Composable () -> Unit = {
                RemoteTacticalIntelCard(
                    isOwnTarget = isOwnTarget, isColonizeTarget = isColonizeTarget, intelView = intelView,
                    isHostileTarget = isHostileTarget, isFriendlyTarget = isFriendlyTarget,
                    triggerQuickScout = triggerQuickScout,
                )
            }
            val strikeSection: @Composable () -> Unit = {
                RemoteStrikeSection(
                    accent = accent, isColonizeTarget = isColonizeTarget, isGasGiantTarget = isGasGiantTarget,
                    isOwnTarget = isOwnTarget, targetPlanet = targetPlanet, selectedOrigin = selectedOrigin,
                    ownedColoniesCount = ownedColoniesCount, colonyLimit = colonyLimit,
                    colonyLimitReached = colonyLimitReached, commanderLevel = commanderLevel, eta = eta,
                    availableShips = availableShips, flagship = flagship, escortAvailable = escortAvailable,
                    selectedShips = selectedShips, onSelectedShipsChange = { selectedShips = it },
                    transportAvailable = transportAvailable, fleetPower = fleetPower, troopCapacity = troopCapacity,
                    isInterSystem = isInterSystem, combatSelectedFleet = combatSelectedFleet,
                    selectedTroops = selectedTroops, interSystemFuelGas = interSystemFuelGas,
                    fuelInsufficient = fuelInsufficient, dualBeaconActive = dualBeaconActive,
                    tacticalIntelCard = tacticalIntelCard,
                    deadEndActions = deadEndActions, flagshipSection = flagshipSection, troopsSection = troopsSection,
                )
            }
            val spySection: @Composable () -> Unit = {
                RemoteSpySection(
                    accent = accent, selectedOrigin = selectedOrigin, freeScoutAvailable = freeScoutAvailable,
                    selectedSpyShips = selectedSpyShips, onSelectedSpyShipsChange = { selectedSpyShips = it },
                    hangarScoutCandidate = hangarScoutCandidate, onUnloadOneFromFlagship = onUnloadOneFromFlagship,
                    spyEta = spyEta, interSystemFuelGas = interSystemFuelGas, fuelInsufficient = fuelInsufficient,
                    dualBeaconActive = dualBeaconActive, intelView = intelView, state = state,
                    targetPlanet = targetPlanet, now = now, deadEndActions = deadEndActions,
                )
            }
            val transportSection: @Composable () -> Unit = {
                RemoteTransportSection(
                    state = state, targetPlanet = targetPlanet, selectedOrigin = selectedOrigin, accent = accent,
                    selectedFleet = selectedFleet, selectedShips = selectedShips,
                    onSelectedShipsChange = { selectedShips = it }, transportAvailable = transportAvailable,
                    transportsInTransit = transportsInTransit, cargoMetal = cargoMetal, cargoGas = cargoGas,
                    cargoCrystal = cargoCrystal, onCargoMetalChange = { cargoMetal = it },
                    onCargoGasChange = { cargoGas = it }, onCargoCrystalChange = { cargoCrystal = it },
                    cargoSelected = cargoSelected, cargoCapacity = cargoCapacity, cargoFree = cargoFree,
                    interSystemFuelGas = interSystemFuelGas, fuelInsufficient = fuelInsufficient,
                    dualBeaconActive = dualBeaconActive, deadEndActions = deadEndActions,
                )
            }
            val deploySection: @Composable () -> Unit = {
                RemoteDeploySection(
                    accent = accent, flagship = flagship, escortAvailable = escortAvailable,
                    selectedShips = selectedShips, onSelectedShipsChange = { selectedShips = it }, eta = eta,
                    interSystemFuelGas = interSystemFuelGas, fuelInsufficient = fuelInsufficient,
                    dualBeaconActive = dualBeaconActive, flagshipSection = flagshipSection,
                    deadEndActions = deadEndActions, troopsSection = troopsSection,
                )
            }
            when {
                isOwnTarget && tabIndex == 0 -> deploySection()
                isOwnTarget -> transportSection()
                tabIndex == 0 -> strikeSection()
                tabIndex == 1 -> spySection()
                else -> transportSection()
            }
        }
        RemoteFooterBar(
            accent = accent, isOwnTarget = isOwnTarget, tabIndex = tabIndex, isGasGiantTarget = isGasGiantTarget,
            targetPlanet = targetPlanet, selectedOrigin = selectedOrigin, selectedFleet = selectedFleet,
            selectedTroops = selectedTroops, combatSelectedFleet = combatSelectedFleet, spyFleet = spyFleet,
            cargoMetal = cargoMetal, cargoGas = cargoGas, cargoCrystal = cargoCrystal, planetCombatOdds = planetCombatOdds,
            blockReason = remotePlanetBlockReason(
                samePlanetBlocked = samePlanetBlocked, availableShipsEmpty = availableShips.isEmpty(),
                selectedOrigin = selectedOrigin, isOwnTarget = isOwnTarget, tabIndex = tabIndex,
                selectedFleetEmpty = selectedFleet.isEmpty(), transportSelectedFleetEmpty = transportSelectedFleet.isEmpty(),
                spyFleetEmpty = spyFleet.isEmpty(), targetOwnerIdNull = targetPlanet.ownerId == null, isGasGiantTarget = isGasGiantTarget,
                colonyLimitReached = colonyLimitReached, ownedColoniesCount = ownedColoniesCount, colonyLimit = colonyLimit,
                hasColonizeHull = hasColonizeHull, needsCarrierForColonize = needsCarrierForColonize, hasFlagship = hasFlagship,
                underProtectorate = underProtectorate, minCaptureHq = minCaptureHq, combatSelectedFleetEmpty = combatSelectedFleet.isEmpty(),
                fuelInsufficient = fuelInsufficient, interSystemFuelGas = interSystemFuelGas,
            ),
            samePlanetBlocked = samePlanetBlocked, canLaunch = canLaunch,
            fuelInsufficient = fuelInsufficient, onLaunchMission = onLaunchMission,
        )
    }
}

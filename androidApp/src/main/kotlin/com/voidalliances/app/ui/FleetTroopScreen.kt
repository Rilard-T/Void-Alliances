package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.voidalliances.app.ui.hud.HudIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopOverview
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import java.util.Locale

/** Вкладки единого меню флота. */
private enum class FleetTab(val label: String) {
    CARRIER("ФЛАГМАНЫ"),
    TRANSPORT("ТРАНСПОРТ"),
}

/**
 * Единое меню флота: «Флагманы» (носитель как ядро флота и десант на орбите)
 * и «Транспорт» (грузовые корабли, трюм и рейсы вне боевого строя).
 *
 * Все числа пересчитываются из авторитетного [GameState]; план десанта
 * (`plans`, ключ — планета) общий с окном отправки миссии, поэтому выбор не
 * теряется при переключении экранов. Имена флагманов индивидуальны и
 * адресуются по `flagshipId` (`planetId:ShipType.id`, см. [FlagshipNames]):
 * переименование одного носителя не трогает остальные.
 */
@Composable
fun FleetTroopScreen(
    state: GameState,
    accent: Color,
    plans: Map<String, Map<TroopType, Int>> = emptyMap(),
    onPlansChange: (Map<String, Map<TroopType, Int>>) -> Unit = {},
    flagshipLimit: Int = 1,
    now: Long = state.serverTimestamp,
    /** Быстрый вход из карточки колонии: сразу открыть «ТРАНСПОРТ» с этой целью. */
    initialTransportTargetId: String? = null,
    /** [V24-04] Стартовая вкладка из вкладки `ФЛОТ` базы: 1 — «ТРАНСПОРТ». */
    initialFleetTab: Int? = null,
    /** [V65h-2] Раскрыть карточку выбранного флагмана (`planetId:ShipType.id`). */
    initialFlagshipKey: String? = null,
    /** [V65h-2] Переход в Верфь для заказа транспорта из «ФЛОТ → ТРАНСПОРТ». */
    onOpenShipyard: ((planetId: String) -> Unit)? = null,
    onRenameFlagship: (flagshipId: String, name: String) -> Unit = { _, _ -> },
    /** [V71b] Переключить режим «Избегать боя» для конкретного флагмана. */
    onToggleFlagshipAvoidCombat: (flagshipId: String, avoidCombat: Boolean) -> Unit = { _, _ -> },
    onRelocateFlagship: (
        originPlanetId: String,
        targetPlanetId: String,
        flagship: ShipType,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int>,
    ) -> Unit = { _, _, _, _, _ -> },
    onLaunchTransport: (
        originPlanetId: String,
        targetPlanetId: String,
        ships: Map<ShipType, Int>,
        cargo: Resources,
    ) -> Unit = { _, _, _, _ -> },
    /** Апгрейд существующего флагмана на следующий тир на планете остановки. */
    onUpgradeFlagship: (planetId: String, flagship: ShipType) -> Unit = { _, _ -> },
    /** Ремонт повреждённого аварийным варпом флагмана со склада планеты. */
    onRepairFlagship: (planetId: String, flagship: ShipType) -> Unit = { _, _ -> },
    /** Сохранённые шаблоны предзагрузки флагмана (десант + эскорт). */
    templates: List<FlagshipLoadoutTemplate> = emptyList(),
    /** Применить шаблон к носителю на орбите планеты за один тап. */
    onApplyTemplate: (planetId: String, flagship: ShipType, template: FlagshipLoadoutTemplate) -> Unit =
        { _, _, _ -> },
    /** Сохранить текущий состав как названный шаблон. */
    onSaveTemplate: (String, Map<TroopType, Int>, Map<ShipType, Int>) -> Unit = { _, _, _ -> },
    /** Погрузить выбранные боевые корабли с орбиты планеты в ангар флагмана. */
    onLoadEscort: (planetId: String, flagship: ShipType, escorts: Map<ShipType, Int>) -> Unit =
        { _, _, _ -> },
    /** Перенести корабли эскорта: `delta > 0` — погрузить, `delta < 0` — выгрузить. */
    onTransferEscort: (planetId: String, flagship: ShipType, ship: ShipType, delta: Int) -> Unit =
        { _, _, _, _ -> },
    /** Выгрузить весь ангар флагмана обратно на планету. */
    onUnloadEscort: (planetId: String, flagship: ShipType) -> Unit = { _, _ -> },
    /** Авто-маршруты грузовых транспортов между своими колониями. */
    cargoRoutes: List<CargoAutoRoute> = emptyList(),
    cargoRouteLimit: Int = 0,
    onCreateCargoRoute: (CargoAutoRoute) -> Unit = {},
    onToggleCargoRoute: (routeId: String, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteCargoRoute: (routeId: String) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fleetKey = remember(state.player.id, state.planets, state.fleets, state.flagshipLoads) {
        val owned = state.planets
            .filter { it.ownerId == state.player.id }
            .map { listOf(it.id, it.hqLevel, it.stationedFleet, it.garrison, it.shipBuildQueue, it.troopBuildQueue) }
        val fleetKeys = state.fleets
            .filter { it.ownerId == state.player.id }
            .map { listOf(it.missionId, it.status, it.originPlanetId, it.targetPlanetId, it.ships, it.troops) }
        owned to fleetKeys
    }
    val summaries = remember(fleetKey) { FleetTroopOverview.summarize(state) }
    val totals = remember(fleetKey) { FleetTroopOverview.totals(state) }
    val flagshipCount = remember(fleetKey) { FleetLoadout.empireFlagshipCount(state) }
    // [V33-01] Строящиеся носители видны отдельной строкой, чтобы число в
    // шапке (`активные / лимит`) не выглядело «фантомным» вторым флагманом.
    val flagshipQueued = remember(fleetKey) { FleetLoadout.empireFlagshipBreakdown(state).queued }
    val ownedPlanets = remember(state.player.id, state.planets) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    // Для быстрого входа цель известна, а отправителя выбираем детерминированно:
    // ближайшая по списку своя колония с транспортом на орбите.
    val transportOriginId = remember(initialTransportTargetId, ownedPlanets) {
        val targetId = initialTransportTargetId
        if (targetId == null) null
        else ownedPlanets.firstOrNull {
            it.id != targetId && FleetLoadout.transportShips(it.stationedFleet).isNotEmpty()
        }?.id ?: ownedPlanets.firstOrNull { it.id != targetId }?.id
    }
    val transportMissions = remember(fleetKey) {
        state.fleets.filter { it.ownerId == state.player.id && it.missionType == MissionType.TRANSPORT }
    }
    // Флагманы в полёте: их карточки показываются отдельным компактным блоком,
    // а не «призраком» на планете, где носителя уже нет.
    val flagshipMissions = remember(fleetKey) {
        state.fleets.filter { mission ->
            mission.ownerId == state.player.id &&
                mission.ships.any { (ship, count) -> ship.hull == ShipClass.CARRIER && count > 0 }
        }
    }
    val flagshipEntries = remember(fleetKey, plans) {
        summaries.flatMap { summary ->
            val garrison = summary.garrison
            val savedPlan = plans[summary.planetId]
            FleetLoadout.flagshipCandidates(summary.ships).map { ship ->
                val count = summary.ships[ship] ?: 0
                val ships = mapOf(ship to count)
                val load = state.flagshipLoads
                    .firstOrNull { it.planetId == summary.planetId && it.flagship.id == ship.id }
                val escort = load?.escorts.orEmpty()
                // [V62e-7a] Погруженный десант хранится в FlagshipLoad.troops:
                // без локального черновика показываем именно его, а не 0.
                val rawPlan = savedPlan ?: load?.troops.orEmpty()
                FlagshipEntry(
                    planetId = summary.planetId,
                    planetName = summary.planetName,
                    systemName = summary.systemName,
                    orbit = ownedPlanets.firstOrNull { it.id == summary.planetId }?.orbit ?: 1,
                    ship = ship,
                    count = count,
                    escort = escort,
                    garrison = garrison,
                    planetResources = ownedPlanets.firstOrNull { it.id == summary.planetId }?.resources
                        ?: Resources.ZERO,
                    plan = FleetLoadout.normalize(ships, garrison, rawPlan),
                    troopCapacity = FleetLoadout.troopCapacity(ships),
                    // В ангар идут только малые боевые корабли: носитель и
                    // транспорт CARGO остаются отдельными юнитами.
                    planetEscorts = FleetLoadout.combatShips(summary.ships)
                        .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO },
                )
            }
        }
    }
    // Колонии без носителя, но с гарнизоном/эскортом: показываем отдельным
    // блоком «ГАРНИЗОН БЕЗ ФЛАГМАНА» без фантомных имён флагманов.
    val garrisonOnly = remember(fleetKey) {
        summaries.filter { summary ->
            FleetLoadout.flagshipCandidates(summary.ships).isEmpty() &&
                (summary.garrisonCount > 0 || FleetLoadout.combatShips(summary.ships).isNotEmpty())
        }
    }

    var tab by remember(initialTransportTargetId, initialFleetTab) {
        mutableStateOf(
            if (initialTransportTargetId != null || (initialFleetTab ?: 0) == 1) {
                FleetTab.TRANSPORT
            } else {
                FleetTab.CARRIER
            },
        )
    }
    // [QA-06] Аккордеон: по умолчанию все карточки свёрнуты, раскрыта одна.
    var expandedFlagshipKey by remember(initialFlagshipKey) { mutableStateOf(initialFlagshipKey) }
    var transportDonorId by remember(transportOriginId) { mutableStateOf(transportOriginId) }
    var transportTargetId by remember(initialTransportTargetId) { mutableStateOf(initialTransportTargetId) }
    var expandedTransportId by remember(transportOriginId) { mutableStateOf(transportOriginId) }
    // [QA-01] Диалог переименования живёт в едином модальном слое.
    var renameTarget by remember { mutableStateOf<FlagshipRenameTarget?>(null) }

    BackHandler(onBack = onClose)

    VisorModalBackdrop(
        onDismiss = onClose,
        modifier = modifier,
    ) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // [V65d-2] Компактный сегментный переключатель ФЛАГМАНЫ | ТРАНСПОРТ в шапке окна
                // вместо двух гигантских кнопок на пол-экрана.
                VisorModalHeader(
                    title = "ФЛОТ",
                    subtitle = "Флагманы: $flagshipCount / $flagshipLimit · Корабли: ${totals.shipCount} · Гарнизон: ${totals.garrisonCount}",
                    hudIcon = HudIcons.Fleet,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                    trailingExtra = {
                        VisorTabStrip(
                            tabs = FleetTab.entries.map { it.label to null },
                            selectedIndex = FleetTab.entries.indexOf(tab).coerceAtLeast(0),
                            accent = accent,
                            onSelect = { idx -> tab = FleetTab.entries[idx] },
                            height = 30.dp,
                            fillWidth = false,
                            segmentPadding = 18.dp,
                        )
                    },
                )

                when (tab) {
                    FleetTab.CARRIER -> {
                        LazyColumn(
                            // [V27-11] Мягкие края прокрутки: карточки уходят
                            // в фон панели без жёсткой линии обреза.
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .scrollEdgeFade(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            item(key = "fleet-summary") {
                                FlagshipSummaryWell(
                                    flagshipCount = flagshipCount,
                                    flagshipLimit = flagshipLimit,
                                    totals = totals,
                                    queuedFlagships = flagshipQueued,
                                )
                            }
                            item(key = "flagships-building") {
                                FlagshipsUnderConstruction(state = state, now = now, accent = accent)
                            }
                            if (flagshipMissions.isNotEmpty()) {
                                item(key = "flagships-in-flight") {
                                    FlagshipsInFlight(
                                        missions = flagshipMissions,
                                        player = state.player,
                                        now = now,
                                        accent = accent,
                                    )
                                }
                            }
                            items(
                                flagshipEntries,
                                key = { "flagship-${it.planetId}-${it.ship.id}" },
                            ) { entry ->
                                val nextTier = FlagshipUpgrade.nextTier(entry.ship.tier)
                                val upgradeCost = nextTier?.let { FlagshipUpgrade.cost(entry.ship, it) }
                                val donorColony = if (upgradeCost != null && !entry.planetResources.covers(upgradeCost)) {
                                    val needM = (upgradeCost.metal - entry.planetResources.metal).coerceAtLeast(0.0)
                                    val needG = (upgradeCost.gas - entry.planetResources.gas).coerceAtLeast(0.0)
                                    val needC = (upgradeCost.crystals - entry.planetResources.crystals).coerceAtLeast(0.0)
                                    ownedPlanets
                                        .filter {
                                            it.id != entry.planetId &&
                                                FleetLoadout.transportShips(it.stationedFleet).isNotEmpty()
                                        }
                                        .sortedByDescending { it.resources.totalUnits }
                                        .firstOrNull {
                                            it.resources.metal >= needM &&
                                                it.resources.gas >= needG &&
                                                it.resources.crystals >= needC
                                        }
                                } else {
                                    null
                                }
                                // [V62e-4c] Свободные боевые корабли на других
                                // колониях — чтобы подсказка объясняла, где они есть.
                                val otherColonyEscorts = ownedPlanets
                                    .filter { it.id != entry.planetId }
                                    .mapNotNull { colony ->
                                        val free = FleetLoadout.combatShips(colony.stationedFleet)
                                            .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
                                            .values.sum()
                                        if (free > 0) colony.name.uppercase(Locale.US) to free else null
                                    }
                                // [V63k] Колонии империи со свободным десантом —
                                // для быстрого перебазирования носителя к войскам.
                                val otherColonyTroops = ownedPlanets
                                    .filter { it.id != entry.planetId && it.garrison.values.sum() > 0 }
                                    .map { colony -> colony to colony.garrison.values.sum() }
                                    .sortedWith(compareByDescending<Pair<Planet, Int>> { it.second }.thenBy { it.first.name })
                                FlagshipEntryCard(
                                    entry = entry,
                                    name = FlagshipNames.nameOf(state.player, entry.planetId, entry.ship),
                                    accent = accent,
                                    now = now,
                                    playerFaction = state.player.faction,
                                    veteranRules = state.balanceConfig.flagshipVeteran,
                                    otherColonyEscorts = otherColonyEscorts,
                                    otherColonyTroops = otherColonyTroops,
                                    condition = com.voidalliances.core.model.FlagshipConditions.of(
                                        state.player,
                                        entry.planetId,
                                        entry.ship,
                                    ),
                                    repairCost = state.balanceConfig.flagshipRepair.cost(entry.ship.tier),
                                    onRepair = { onRepairFlagship(entry.planetId, entry.ship) },
                                    targets = ownedPlanets.filter { it.id != entry.planetId },
                                    donorColony = donorColony,
                                    onDeliverFromDonor = { donor ->
                                        transportDonorId = donor.id
                                        transportTargetId = entry.planetId
                                        expandedTransportId = donor.id
                                        tab = FleetTab.TRANSPORT
                                    },
                                    expanded = expandedFlagshipKey ==
                                        FlagshipNames.key(entry.planetId, entry.ship),
                                    onToggleExpanded = {
                                        val key = FlagshipNames.key(entry.planetId, entry.ship)
                                        expandedFlagshipKey = if (expandedFlagshipKey == key) null else key
                                    },
                                    onToggleAvoidCombat = { enabled ->
                                        onToggleFlagshipAvoidCombat(
                                            FlagshipNames.key(entry.planetId, entry.ship),
                                            enabled,
                                        )
                                    },
                                    onRequestRename = {
                                        renameTarget = FlagshipRenameTarget(
                                            flagshipId = FlagshipNames.key(entry.planetId, entry.ship),
                                            title = "ПЕРЕИМЕНОВАТЬ ФЛАГМАН",
                                            name = FlagshipNames.nameOf(state.player, entry.planetId, entry.ship),
                                        )
                                    },
                                    templates = templates,
                                    onApplyTemplate = { template ->
                                        // Один тап: сервер догружает/выгружает состав, а
                                        // локальный план сразу показывает новый десант.
                                        onApplyTemplate(entry.planetId, entry.ship, template)
                                        onPlansChange(plans + (entry.planetId to template.troops))
                                    },
                                    onSaveTemplate = { name ->
                                        onSaveTemplate(name, entry.plan, entry.escort)
                                    },
                                    onUpgrade = { onUpgradeFlagship(entry.planetId, entry.ship) },
                                    onRelocate = { targetId ->
                                        onRelocateFlagship(
                                            entry.planetId,
                                            targetId,
                                            entry.ship,
                                            mapOf(entry.ship to 1) + entry.escort,
                                            entry.plan,
                                        )
                                    },
                                    onPlanChange = { next ->
                                        onPlansChange(plans + (entry.planetId to next))
                                    },
                                    onTransferEscort = { ship, delta ->
                                        onTransferEscort(entry.planetId, entry.ship, ship, delta)
                                    },
                                    // Детерминированный автоподбор: корабли идут по
                                    // классу и тиру, пока в ангаре есть слоты.
                                    onLoadEscortAuto = {
                                        var free = entry.escortFree
                                        val load = linkedMapOf<ShipType, Int>()
                                        entry.planetEscorts.keys
                                            .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                            .forEach { ship ->
                                                val available = entry.planetEscorts[ship] ?: 0
                                                val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                                val fits = minOf(available, free / slot)
                                                if (fits > 0) {
                                                    load[ship] = fits
                                                    free -= fits * slot
                                                }
                                            }
                                        if (load.isNotEmpty()) {
                                            onLoadEscort(entry.planetId, entry.ship, load)
                                        }
                                    },
                                    onUnloadEscortAll = { onUnloadEscort(entry.planetId, entry.ship) },
                                )
                            }
                            items(garrisonOnly, key = { "garrison-${it.planetId}" }) { summary ->
                                GarrisonWithoutFlagship(summary = summary, accent = accent)
                            }
                            if (flagshipEntries.isEmpty() && flagshipMissions.isEmpty() && garrisonOnly.isEmpty()) {
                                item(key = "fleet-empty") {
                                    VisorText(
                                        "Нет подконтрольных колоний",
                                        style = VisorType.micro,
                                        color = VisorColors.TextSecondary,
                                    )
                                }
                            }
                        }
                    }

                    FleetTab.TRANSPORT -> {
                        val transportSummaries = remember(summaries) {
                            summaries.filter { FleetLoadout.transportShips(it.ships).isNotEmpty() }
                        }
                        TransportTabWorkspace(
                            summaries = summaries,
                            transportSummaries = transportSummaries,
                            ownedPlanets = ownedPlanets,
                            transportMissions = transportMissions,
                            cargoRoutes = cargoRoutes,
                            cargoRouteLimit = cargoRouteLimit,
                            state = state,
                            now = now,
                            accent = accent,
                            preferredOriginId = transportDonorId,
                            preferredTargetId = transportTargetId,
                            onSelectOrigin = { id ->
                                transportDonorId = id
                                expandedTransportId = id
                            },
                            onToggleCargoRoute = onToggleCargoRoute,
                            onDeleteCargoRoute = onDeleteCargoRoute,
                            onLaunchTransport = onLaunchTransport,
                            onCreateCargoRoute = onCreateCargoRoute,
                            onOpenShipyard = onOpenShipyard,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }
            }
        }

        // [QA-01] Модальный диалог переименования высек поверх карточки,
        // а не инлайн-полем, которое уезжало за край при появлении клавиатуры.
        renameTarget?.let { target ->
            FlagshipRenameDialog(
                title = target.title,
                initialName = target.name,
                accent = accent,
                onSave = { newName ->
                    onRenameFlagship(target.flagshipId, newName)
                    renameTarget = null
                },
                onDismiss = { renameTarget = null },
            )
        }
    }
}

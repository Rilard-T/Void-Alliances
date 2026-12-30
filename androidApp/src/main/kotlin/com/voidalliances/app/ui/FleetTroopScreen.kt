package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopOverview
import com.voidalliances.core.fleet.FleetTroopSummary
import com.voidalliances.core.fleet.FleetTroopTotals
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.TransportRunTimings
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.progression.CommanderProgression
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

/** Данные открытого диалога переименования флагмана. */
private data class FlagshipRenameTarget(
    val flagshipId: String,
    val title: String,
    val name: String,
)

/**
 * [QA-01] Центрированный модальный диалог переименования флагмана.
 * Используется и в окне ФЛОТ, и в орбитальной карточке `ActionDrawer`.
 */
@Composable
internal fun FlagshipRenameDialog(
    title: String,
    initialName: String,
    accent: Color,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialName) { mutableStateOf(initialName) }
    BackHandler(onBack = onDismiss)
    VisorModalBackdrop(onDismiss = onDismiss, applyImePadding = true, compact = true) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.99f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_compact,
            modifier = Modifier.fillMaxWidth(visorCompactModalWidthFraction()).widthIn(max = 420.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .scrollEdgeFade()
                    .verticalScroll(rememberScrollState()),
            ) {
                VisorModalHeader(
                    title = title,
                    subtitle = "БУКВЫ, ЦИФРЫ, ПРОБЕЛ И ДЕФИС · ДО 24 СИМВОЛОВ",
                    hudIcon = HudIcons.Fleet,
                    onClose = onDismiss,
                    accent = VisorColors.AccentPrimary,
                )
                Spacer(Modifier.height(8.dp))
                val inputShape = remember { CutCornerShape(5.dp) }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.take(24) },
                    singleLine = true,
                    cursorBrush = SolidColor(VisorColors.AccentPrimary),
                    textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VisorColors.BgDeep, inputShape)
                        .border(1.dp, VisorColors.BorderSubtle, inputShape)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    decorationBox = { inner ->
                        if (draft.isBlank()) {
                            VisorText("ИМЯ ФЛАГМАНА", style = VisorType.micro, color = VisorColors.TextSecondary)
                        }
                        inner()
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisorSecondaryButton(
                        label = "ОТМЕНА",
                        accent = accent,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                    VisorGlassButton(
                        label = "СОХРАНИТЬ",
                        accent = accent,
                        enabled = draft.trim().length >= 2,
                        onClick = { onSave(draft) },
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// ФЛАГМАНЫ
// ---------------------------------------------------------------------------------------------

/** Один конкретный носитель на орбите своей планеты остановки. */
private data class FlagshipEntry(
    val planetId: String,
    val planetName: String,
    val systemName: String,
    val orbit: Int,
    val ship: ShipType,
    val count: Int,
    val escort: Map<ShipType, Int>,
    val garrison: Map<TroopType, Int>,
    val planetResources: Resources,
    val plan: Map<TroopType, Int>,
    val troopCapacity: Double,
    /** Свободные боевые корабли на орбите — источник пополнения ангара. */
    val planetEscorts: Map<ShipType, Int> = emptyMap(),
) {
    val escortSlots: Int get() = FlagshipHangar.usedSlots(escort)
    val escortCapacity: Int get() = FlagshipHangar.capacitySlots(ship.tier)

    /**
     * [V33-02] Единственный источник числа загруженного десанта.
     * Свёрнутая шапка и раскрытое тело читают это значение, поэтому
     * `0 / 340` в шапке и `74 / 340` внутри больше не расходятся.
     */
    val troopUsed: Int get() = FleetLoadout.loadWeight(plan)
    val troopUsedText: String get() = FleetLoadout.formatCapacity(troopUsed.toDouble())
    val troopCapacityText: String get() = FleetLoadout.formatCapacity(troopCapacity)

    /** Свободные слоты ангара под эскорт. */
    val escortFree: Int get() = (escortCapacity - escortSlots).coerceAtLeast(0)
}

/**
 * [FL-01] Компактная сводка вместо старого сломанного блока: реальные
 * флагманы `N / ЛИМИТ` и честная подсказка. Кнопки «ДОБАВИТЬ MK1» при
 * достигнутом лимите нет — сервер всё равно отклонит постройку.
 */
@Composable
private fun FlagshipSummaryWell(
    flagshipCount: Int,
    flagshipLimit: Int,
    totals: FleetTroopTotals,
    /** Носители, которые ещё строятся на верфях колоний. */
    queuedFlagships: Int = 0,
) {
    val limitReached = flagshipCount >= flagshipLimit
    VisorStatWell(Modifier.fillMaxWidth()) {
        HudGlyph(
            icon = HudIcons.Fleet,
            size = 18.dp,
            tint = if (limitReached) HudColors.Warning else HudColors.Accent,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            VisorText(
                "ФЛАГМАНЫ $flagshipCount / $flagshipLimit" +
                    if (queuedFlagships > 0) " · строится: $queuedFlagships" else "",
                style = VisorType.label,
                color = if (limitReached) VisorColors.Warning else VisorColors.AccentHighlight,
            )
            VisorText(
                "Корабли: ${totals.shipCount} · десант на планетах: ${totals.garrisonCount} · " +
                    "в полёте: ${totals.inTransitShipCount} кор. / ${totals.inTransitTroopCount} дес.",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
        }
    }
    VisorText(
        if (limitReached) {
            "Лимит флагманов исчерпан. Развивайте существующие носители до MK2 / MK3."
        } else {
            "Свободных слотов ${(flagshipLimit - flagshipCount).coerceAtLeast(0)}. " +
                "Новый носитель строится на верфи базы."
        },
        style = VisorType.micro,
        color = VisorColors.TextSecondary,
        maxLines = 2,
    )
}

/**
 * [V33-01] Носители в очередях верфей: строка `СТРОИТСЯ` с планетой, тиром
 * и остатком времени. Пустой список не рисует пустой блок.
 */
@Composable
private fun FlagshipsUnderConstruction(
    state: GameState,
    now: Long,
    accent: Color,
) {
    val orders = state.planets
        .filter { it.ownerId == state.player.id }
        .flatMap { planet ->
            planet.shipBuildQueue
                .filter { it.shipType.hull == ShipClass.CARRIER && it.remainingCount > 0 }
                .map { planet to it }
        }
    if (orders.isEmpty()) return
    val total = orders.sumOf { it.second.remainingCount }
    VisorPanelShell(accent = VisorColors.AccentPrimary) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudGlyph(icon = HudIcons.Fleet, size = 15.dp, tint = HudColors.Warning)
            VisorText(
                "ФЛАГМАНЫ В СТРОЙКЕ: $total",
                style = VisorType.label,
                color = VisorColors.AccentHighlight,
            )
        }
        orders.forEach { (planet, order) ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorBadge(text = "СТРОИТСЯ", color = VisorColors.Warning)
                VisorText(
                    "${planet.name.uppercase(Locale.US)} · ${order.shipType.tier.name} × ${order.remainingCount}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText(
                    "ДО ${formatDuration((order.completesAt - now).coerceAtLeast(0L))}",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
            }
        }
    }
}

/** Флагманы, которые сейчас в миссии: имя берётся по планете вылета. */
@Composable
private fun FlagshipsInFlight(
    missions: List<FleetMission>,
    player: PlayerProfile,
    now: Long,
    accent: Color,
) {
    VisorPanelShell(accent = VisorColors.AccentPrimary) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudGlyph(icon = HudIcons.Fleet, size = 15.dp, tint = HudColors.Accent)
            VisorText("ФЛАГМАНЫ В ПОЛЁТЕ: ${missions.size}", style = VisorType.label, color = VisorColors.AccentHighlight)
        }
        missions.take(3).forEach { mission ->
            val carrier = mission.ships.entries
                .firstOrNull { it.key.hull == ShipClass.CARRIER && it.value > 0 }
                ?.key
            val name = carrier?.let { FlagshipNames.nameOf(player, mission.originPlanetId, it) }
                ?: FlagshipNames.DEFAULT
            VisorText(
                "${name.uppercase(Locale.US)} · ${mission.missionType.displayName.uppercase(Locale.US)} · " +
                    missionLine(mission, now),
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 2,
            )
        }
    }
}

/**
 * [V65d-2] Строка пассивной роли и ауры флагмана из реальных данных модели
 * (`ShipClass.CARRIER`, бонус фракции `FactionBonus` и ранг `FlagshipVeterancy`).
 */
private fun flagshipRoleAndAuraLine(
    faction: Faction,
    veteranXp: Int,
    rules: BalanceConfig.FlagshipVeteranRules,
): String {
    val factionTrait = when (faction) {
        Faction.AEGIS -> {
            val pct = ((FactionBonus.AEGIS_SHIELD_MULTIPLIER - 1.0) * 100.0).toInt()
            "доктрина Эгиды: броня и щит +$pct%"
        }
        Faction.XYLAR -> {
            val pct = ((FactionBonus.XYLAR_DAMAGE_MULTIPLIER - 1.0) * 100.0).toInt()
            "доктрина Ксилара: урон +$pct%"
        }
        Faction.VESPERA -> {
            val pct = ((FactionBonus.VESPERA_SPEED_MULTIPLIER - 1.0) * 100.0).toInt()
            "доктрина Весперы: скорость +$pct%"
        }
        Faction.PIRATES -> ""
    }
    val bonuses = FlagshipVeterancy.bonusesForXp(veteranXp, rules)
    val aura = if (bonuses.rank <= 0) {
        "аура ранга со ${rules.rank1Xp} оп."
    } else {
        val parts = buildList {
            if (bonuses.repairPercent > 0) add("ремонт −${bonuses.repairPercent}%")
            if (bonuses.warpPercent > 0) add("варп +${bonuses.warpPercent}%")
            if (bonuses.lootPercent > 0) add("трофеи +${bonuses.lootPercent}%")
            if (bonuses.escortSavePercent > 0) add("спасение эскорта +${bonuses.escortSavePercent}%")
        }
        "аура: " + parts.joinToString(", ")
    }
    return buildString {
        append("Носитель ангара и десанта · аварийный варп")
        if (factionTrait.isNotEmpty()) append(" · $factionTrait")
        append(" · $aura")
    }
}

/**
 * Карточка конкретного флагмана: имя, позиция, эскорт, обмен десантом,
 * апгрейд тира, переименование и переброска на свою планету.
 */
@Composable
private fun FlagshipEntryCard(
    entry: FlagshipEntry,
    name: String,
    accent: Color,
    targets: List<Planet>,
    /** Карточка раскрыта в аккордеоне (одна за раз). */
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    /** Открыть модальный диалог переименования. */
    onRequestRename: () -> Unit,
    onUpgrade: () -> Unit,
    onRelocate: (String) -> Unit,
    onPlanChange: (Map<TroopType, Int>) -> Unit,
    now: Long = 0L,
    playerFaction: Faction = Faction.AEGIS,
    veteranRules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules(),
    condition: com.voidalliances.core.model.FlagshipCondition =
        com.voidalliances.core.model.FlagshipCondition(),
    repairCost: Resources = Resources(),
    onRepair: () -> Unit = {},
    templates: List<FlagshipLoadoutTemplate> = emptyList(),
    onApplyTemplate: (FlagshipLoadoutTemplate) -> Unit = {},
    onSaveTemplate: (String) -> Unit = {},
    /** Перенос эскорта на один корабль: `delta > 0` — погрузить, `< 0` — выгрузить. */
    onTransferEscort: (ShipType, Int) -> Unit = { _, _ -> },
    /** Погрузить весь свободный эскорт, который влезает в ангар. */
    onLoadEscortAuto: () -> Unit = {},
    /** Выгрузить весь ангар на планету. */
    onUnloadEscortAll: () -> Unit = {},
    /** Колония-донор с транспортами и ресурсами на апгрейд при нехватке на месте. */
    donorColony: Planet? = null,
    onDeliverFromDonor: ((Planet) -> Unit)? = null,
    /** [V62e-4c] Другие колонии со свободными боевыми кораблями (имя → число). */
    otherColonyEscorts: List<Pair<String, Int>> = emptyList(),
    /** [V63k] Другие колонии со свободным десантом (планета → число войск). */
    otherColonyTroops: List<Pair<Planet, Int>> = emptyList(),
) {
    var moving by remember(entry.planetId, entry.ship.id) { mutableStateOf(false) }
    var targetId by remember(entry.planetId, entry.ship.id) { mutableStateOf<String?>(null) }

    val nextTier = FlagshipUpgrade.nextTier(entry.ship.tier)
    val upgradeCost = nextTier?.let { FlagshipUpgrade.cost(entry.ship, it) }
    val affordable = upgradeCost != null && entry.planetResources.covers(upgradeCost)
    val atMaxTier = entry.ship.tier == ShipTier.MK3
    val flagshipRepairLock = condition.damaged && !condition.isCombatReady(now)

    val shipStats = remember(entry.ship, playerFaction) { entry.ship.statsFor(playerFaction) }
    val hullPct = (100 - condition.damagePercent).coerceIn(0, 100)
    val currentHp = shipStats.hp * (hullPct / 100.0)
    val rank = FlagshipVeterancy.rankFor(condition.veteranXp, veteranRules)
    val rankTitle = FlagshipVeterancy.titleForRank(rank)
    val nextRankXp = FlagshipVeterancy.nextRankXp(condition.veteranXp, veteranRules)
    val safeXp = condition.veteranXp.coerceAtLeast(0)

    VisorPanelShell(
        accent = VisorColors.AccentPrimary,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorPressableBox(
                onClick = onToggleExpanded,
                accent = VisorColors.AccentPrimary,
                fill = VisorColors.HudGlass.copy(alpha = 0.88f),
                border = VisorColors.HudSteel.copy(alpha = 0.40f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // [V65d-2] Компактный силуэт/эмблема флагмана с тиром корпуса.
                    val emblemShape = remember { CutCornerShape(6.dp) }
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .clip(emblemShape)
                            .background(VisorColors.BgDeep.copy(alpha = 0.92f), emblemShape)
                            .border(
                                1.dp,
                                if (condition.damaged) VisorColors.Warning.copy(alpha = 0.70f)
                                else VisorColors.AccentPrimary.copy(alpha = 0.55f),
                                emblemShape,
                            )
                            .padding(vertical = 5.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.shipSilhouette(ShipClass.CARRIER),
                            tint = if (condition.damaged) VisorColors.Warning else VisorColors.AccentHighlight,
                            size = 24.dp,
                        )
                        VisorText(
                            entry.ship.tier.name,
                            style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                            color = VisorColors.AccentHighlight,
                        )
                    }

                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                name.uppercase(Locale.US),
                                style = VisorType.label,
                                color = VisorColors.TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            VisorBadge(
                                text = "РАНГ ${rank + 1} · ${rankTitle.uppercase(Locale.US)}",
                                color = VisorColors.VoidCores,
                            )
                            if (condition.damaged) {
                                VisorBadge(text = "РЕМОНТ", color = VisorColors.Warning)
                            }
                            VisorText(
                                "${entry.planetName} · орбита ${entry.orbit}" +
                                    if (entry.count > 1) " · ×${entry.count}" else "",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 1,
                            )
                        }

                        // Пассивная роль и аура из реальных данных модели.
                        VisorText(
                            flagshipRoleAndAuraLine(playerFaction, safeXp, veteranRules),
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )

                        // [V65d-2] Понятные русские подписи и иконки у всех четырёх счётчиков флагмана.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.ShieldDefense,
                                    tint = if (condition.damaged) VisorColors.Warning else VisorColors.AccentHighlight,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "Корпус ${formatWhole(currentHp)}/${formatWhole(shipStats.hp)} · Щит ${formatWhole(shipStats.shield)}",
                                    style = VisorType.micro,
                                    color = if (condition.damaged) VisorColors.Warning else VisorColors.TextPrimary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.EscortShip,
                                    tint = VisorColors.AccentPrimary,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "Ангар ${entry.escortSlots}/${entry.escortCapacity} сл.",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.Helmet,
                                    tint = VisorColors.Gas,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "Десант ${entry.troopUsedText}/${entry.troopCapacityText}",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudGlyph(
                                    icon = HudIcons.Bolt,
                                    tint = VisorColors.VoidCores,
                                    size = 11.dp,
                                )
                                VisorText(
                                    if (nextRankXp != null) "Опыт $safeXp/$nextRankXp" else "Опыт $safeXp (макс.)",
                                    style = VisorType.micro,
                                    color = VisorColors.VoidCores,
                                )
                            }
                        }

                        if (nextRankXp != null) {
                            VisorProgressBar(
                                fraction = FlagshipVeterancy.progress(safeXp, veteranRules),
                                fillColor = VisorColors.VoidCores,
                                height = 3.dp,
                            )
                        }
                    }
                }
            }
            VisorIconButton(
                icon = VisorIcons.Edit,
                contentDescription = "ПЕРЕИМЕНОВАТЬ ФЛАГМАН",
                onClick = onRequestRename,
                accent = VisorColors.AccentPrimary,
                size = 32.dp,
            )
            VisorIconButton(
                icon = if (expanded) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                contentDescription = if (expanded) "СВЕРНУТЬ КАРТОЧКУ" else "РАСКРЫТЬ КАРТОЧКУ",
                onClick = onToggleExpanded,
                accent = VisorColors.AccentPrimary,
                size = 32.dp,
            )
        }
        if (targets.isNotEmpty() && !condition.damaged && !expanded) {
            VisorSecondaryButton(
                label = "ПЕРЕБРОСИТЬ НА КОЛОНИЮ",
                accent = VisorColors.AccentPrimary,
                onClick = {
                    onToggleExpanded()
                    moving = true
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
            )
        }

        if (!expanded) return@VisorPanelShell

        // [V62e-6a] Переброска закреплена сразу под шапкой: погрузка десанта
        // добавляет строки ниже и больше не вытесняет кнопку за край карточки.
        if (!moving) {
            VisorSecondaryButton(
                label = when {
                    flagshipRepairLock -> "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА"
                    targets.isEmpty() -> "ПЕРЕБРОСИТЬ НЕКУДА"
                    else -> "ПЕРЕБРОСИТЬ НА КОЛОНИЮ"
                },
                accent = accent,
                enabled = targets.isNotEmpty() && !flagshipRepairLock,
                onClick = { moving = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
            )
        }

        // [FL-04] Переброска на свою планету: выбор цели чипами и одна кнопка.
        if (moving) {
            VisorText(
                "Выберите свою колонию назначения — десант и эскорт летят вместе с носителем",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
            if (targets.isEmpty()) {
                VisorText("НЕТ ДРУГИХ КОЛОНИЙ", style = VisorType.micro, color = VisorColors.TextSecondary)
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    targets.forEach { target ->
                        VisorChip(
                            label = shortLabel(target.name.uppercase(Locale.US), 20),
                            selected = targetId == target.id,
                            accent = accent,
                            onClick = { targetId = target.id },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorGlassButton(
                    label = "ПЕРЕБРОСИТЬ НА КОЛОНИЮ",
                    accent = accent,
                    enabled = targetId != null && !flagshipRepairLock,
                    onClick = {
                        targetId?.let { id ->
                            onRelocate(id)
                            moving = false
                            targetId = null
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                )
                VisorSecondaryButton(
                    label = "ОТМЕНА",
                    accent = accent,
                    onClick = {
                        moving = false
                        targetId = null
                    },
                    modifier = Modifier.heightIn(min = 26.dp),
                )
            }
        }

        // [BTL-03] Состояние повреждённого флагмана: ремонт и блокировка вылетов.
        if (condition.damaged) {
            val underRepair = condition.isUnderRepair(now)
            VisorBadge(
                text = if (underRepair) "РЕМОНТ В ПРОЦЕССЕ" else "ТРЕБУЕТСЯ РЕМОНТ",
                color = VisorColors.Warning,
            )
            VisorProgressBar(
                fraction = condition.repairProgress(now),
                fillColor = VisorColors.Warning,
                height = 4.dp,
            )
            if (underRepair) {
                val repairRemaining = (condition.repairCompletesAt - now).coerceAtLeast(0L)
                val etaClock = formatCompletionClock(repairRemaining, now)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "ГОТОВ ЧЕРЕЗ ${formatDuration(repairRemaining)}",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                    if (etaClock.isNotEmpty()) {
                        VisorText(
                            "· $etaClock",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                val affordableRepair = entry.planetResources.covers(repairCost)
                VisorStatWell(Modifier.fillMaxWidth()) {
                    HudGlyph(HudIcons.Wrench, 14.dp, HudColors.Warning)
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HudStatTag(HudIcons.Metal, "MTL ${formatAmount(repairCost.metal)}", textColor = HudColors.TextPrimary)
                        HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(repairCost.gas)}", textColor = HudColors.TextPrimary)
                        HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(repairCost.crystals)}", textColor = HudColors.TextPrimary)
                    }
                }
                VisorGlassButton(
                    label = "РЕМОНТИРОВАТЬ",
                    onClick = onRepair,
                    enabled = affordableRepair,
                    accent = VisorColors.AccentPrimary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                )
            }
        }

        // [V65h-2] Дублирующий блок «ЭСКОРТ 0 / 12» убран: счётчик ангара живёт
        // в шапке («Ангар X / Y») и в одной компактной строке секции ниже.
        EscortHangarSection(
            entry = entry,
            accent = accent,
            onTransfer = onTransferEscort,
            onLoadAuto = onLoadEscortAuto,
            onUnloadAll = onUnloadEscortAll,
            otherColonyEscorts = otherColonyEscorts,
        )

        // [QA-06] Пустой обмен десантом не разворачиваем в блок — только
        // честная подсказка, где десант берётся.
        if (entry.garrison.values.sum() == 0 && entry.plan.values.sum() == 0) {
            VisorText(
                "Десант обучается в казарме колонии",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        } else {
            TroopExchangeSection(
                garrison = entry.garrison,
                plan = entry.plan,
                ships = mapOf(entry.ship to entry.count),
                capacity = entry.troopCapacity,
                accent = accent,
                onPlanChange = onPlanChange,
            )
        }

        // Шаблоны предзагрузки: тап применяет состав в один тап, кнопка
        // сохраняет текущий десант и эскорт под новым именем.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            templates.forEach { template ->
                VisorChip(
                    label = template.name,
                    selected = false,
                    onClick = { onApplyTemplate(template) },
                    accent = VisorColors.AccentPrimary,
                )
            }
            // [V33-03] Стандартная вторичная кнопка HUD v2.1: рамка, фон и
            // тактильный отклик нажатия, а не плоский текст.
            VisorSecondaryButton(
                label = "СОХР. ШАБЛОН",
                accent = VisorColors.AccentPrimary,
                onClick = { onSaveTemplate("ШАБЛОН ${templates.size + 1}") },
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 26.dp),
            )
        }

        // [V63k] Если на планете носителя не хватает десанта под шаблон или вылет,
        // показываем тыловые колонии со свободными войсками и быстрый вылет DEPLOY.
        val localGarrisonTotal = entry.garrison.values.sum()
        val templateMissingTroops = templates.any { tpl ->
            tpl.troops.any { (troop, needed) -> needed > (entry.garrison[troop] ?: 0) }
        }
        val showEmpireTroopSummary = otherColonyTroops.isNotEmpty() &&
            (localGarrisonTotal == 0 || templateMissingTroops || localGarrisonTotal < entry.troopCapacity.toInt())
        if (showEmpireTroopSummary) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                    .border(1.dp, VisorColors.Gas.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(VisorIcons.Helmet, tint = VisorColors.Gas, size = 12.dp)
                    VisorText(
                        "СВОБОДНЫЙ ДЕСАНТ В ИМПЕРИИ: " + otherColonyTroops.joinToString(" · ") { (colony, count) ->
                            "${colony.name.uppercase(Locale.US)} ($count)"
                        },
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    otherColonyTroops.forEach { (colony, count) ->
                        VisorSecondaryButton(
                            label = "ПЕРЕБАЗИРОВАТЬ → ${shortLabel(colony.name.uppercase(Locale.US), 14)} ($count)",
                            accent = VisorColors.Gas,
                            enabled = !flagshipRepairLock,
                            onClick = { onRelocate(colony.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 26.dp),
                        )
                    }
                }
            }
        }

        // [FL-02] Апгрейд тира: цена — разница тиров, склад планеты остановки.
        if (atMaxTier) {
            VisorText(
                "МАКС. ТИР (MK3) · ДАЛЬШЕ УЛУЧШАТЬ НЕКУДА",
                style = VisorType.micro,
                color = VisorColors.AccentHighlight,
            )
        } else if (nextTier != null && upgradeCost != null) {
            VisorStatWell(Modifier.fillMaxWidth()) {
                VisorText("ДО ${nextTier.name}:", style = VisorType.micro, color = VisorColors.TextSecondary)
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (upgradeCost.metal > 0.0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorIcon(VisorIcons.ResourceMetal, VisorColors.Metal, size = 12.dp)
                            VisorText(formatAmount(upgradeCost.metal), style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                    if (upgradeCost.gas > 0.0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorIcon(VisorIcons.ResourceGas, VisorColors.Gas, size = 12.dp)
                            VisorText(formatAmount(upgradeCost.gas), style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                    if (upgradeCost.crystals > 0.0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorIcon(VisorIcons.ResourceCrystal, VisorColors.Crystals, size = 12.dp)
                            VisorText(formatAmount(upgradeCost.crystals), style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                }
            }
            VisorSecondaryButton(
                label = if (flagshipRepairLock) {
                    "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА"
                } else {
                    "УЛУЧШИТЬ ДО ${nextTier.name}"
                },
                accent = VisorColors.AccentPrimary,
                enabled = affordable && !flagshipRepairLock,
                onClick = onUpgrade,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
            if (flagshipRepairLock) {
                VisorText(
                    "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
            }
            if (!affordable) {
                VisorText(
                    "НЕ ХВАТАЕТ РЕСУРСОВ НА СКЛАДЕ ${entry.planetName.uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
                if (donorColony != null && onDeliverFromDonor != null) {
                    VisorSecondaryButton(
                        label = "ДОСТАВИТЬ С ${shortLabel(donorColony.name.uppercase(Locale.US), 16)}",
                        accent = VisorColors.AccentPrimary,
                        leading = { HudGlyph(HudIcons.Box, 12.dp, HudColors.Accent) },
                        onClick = { onDeliverFromDonor(donorColony) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                }
            }
        }

        // [QA-01] Переименование вынесено в центрированный модальный диалог
        // (карандаш в шапке); встроенного поля и дубля ОТМЕНА больше нет.
    }
}

/**
 * [V33-04] Блок «ЭСКОРТ / АНГАР»: погрузка малых боевых кораблей с орбиты
 * планеты в ангар флагмана и обратно.
 *
 * В ангар идут только перехватчики, истребители и бомбардировщики:
 * транспорт `CARGO` и второй носитель остаются отдельными юнитами.
 * Каждый шаг `− / +` уходит на сервер отдельной детерминированной командой,
 * `МАКС` грузит всё, что влезает по слотам, `ПОГРУЗИТЬ АВТО` — весь
 * оставшийся эскорт, `ВЫГРУЗИТЬ ВСЁ` возвращает ангар на планету.
 */
@Composable
private fun EscortHangarSection(
    entry: FlagshipEntry,
    accent: Color,
    onTransfer: (ShipType, Int) -> Unit,
    onLoadAuto: () -> Unit,
    onUnloadAll: () -> Unit,
    otherColonyEscorts: List<Pair<String, Int>> = emptyList(),
) {
    val onboard = entry.escort
        .filterKeys { FlagshipHangar.isHangarCapable(it) }
        .filterValues { it > 0 }
    val available = entry.planetEscorts.filterValues { it > 0 }
    val rows = (available.keys + onboard.keys).distinct()
        .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
    val canAuto = available.isNotEmpty() && entry.escortFree > 0

    // [V65h-2] Один компактный заголовок без дубля «ЭСКОРТ / АНГАР»: счётчик совпадает с шапкой.
    VisorText(
        "СЛОТЫ АНГАРА ${entry.escortSlots} / ${entry.escortCapacity} · СВОБОДНО ${entry.escortFree}",
        style = VisorType.label,
        color = if (entry.escortFree == 0) VisorColors.Warning else accent,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
    VisorProgressBar(
        fraction = if (entry.escortCapacity > 0) {
            entry.escortSlots.toFloat() / entry.escortCapacity.toFloat()
        } else {
            0f
        },
        fillColor = if (entry.escortFree == 0) VisorColors.Warning else VisorColors.AccentHighlight,
    )

    rows.forEach { ship ->
        val onBoard = onboard[ship] ?: 0
        val onPlanet = available[ship] ?: 0
        val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
        val canLoadMore = onPlanet > 0 && entry.escortFree >= slot
        FleetStepperRow {
            VisorIcon(
                imageVector = VisorIcons.shipSilhouette(ship.hull),
                tint = if (onBoard > 0) VisorColors.AccentHighlight else VisorColors.TextSecondary,
                size = 13.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                )
                VisorText(
                    "НА БОРТУ $onBoard · НА ПЛАНЕТЕ $onPlanet · СЛОТОВ $slot",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorSecondaryButton(
                    label = "−",
                    accent = accent,
                    enabled = onBoard > 0,
                    onClick = { onTransfer(ship, -1) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                )
                VisorSecondaryButton(
                    label = "+",
                    accent = accent,
                    enabled = canLoadMore,
                    onClick = { onTransfer(ship, 1) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                )
                VisorSecondaryButton(
                    label = "МАКС",
                    accent = accent,
                    enabled = canLoadMore,
                    onClick = { onTransfer(ship, onPlanet) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.widthIn(min = 60.dp).heightIn(min = 34.dp),
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorSecondaryButton(
            label = "ПОГРУЗИТЬ АВТО",
            accent = accent,
            enabled = canAuto,
            onClick = onLoadAuto,
            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
        )
        VisorSecondaryButton(
            label = "ВЫГРУЗИТЬ ВСЁ",
            accent = accent,
            enabled = onboard.values.any { it > 0 },
            onClick = onUnloadAll,
            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
        )
    }

    // Короткая и понятная причина, почему погрузка сейчас недоступна.
    // [V62e-4c] Явно называем планету флагмана и подсказываем, где есть корабли.
    val noneHere = "на ${entry.planetName} нет свободных боевых кораблей" +
        if (otherColonyEscorts.isEmpty()) {
            ""
        } else {
            " (есть на " + otherColonyEscorts.joinToString(", ") { "${it.first}: ${it.second}" } + ")"
        }
    val hangarFull = entry.escortFree == 0 && entry.escortCapacity > 0
    val reason = when {
        hangarFull -> null
        available.isEmpty() && onboard.isEmpty() -> noneHere
        available.isEmpty() -> "все боевые корабли планеты уже в ангаре"
        else -> null
    }
    VisorText(
        when {
            hangarFull -> "Ангар укомплектован · ${entry.escortSlots}/${entry.escortCapacity} слотов"
            reason != null -> "Погрузка недоступна: $reason"
            else -> "В ангар загружаются перехватчики, истребители и бомбардировщики"
        },
        style = VisorType.micro,
        color = when {
            hangarFull -> VisorColors.AccentHighlight
            reason != null -> VisorColors.Warning
            else -> VisorColors.TextSecondary
        },
        maxLines = 3,
    )
}

/** [V62e-3] Плотная полупрозрачная строка степпера на всю доступную ширину колонки. */
@Composable
internal fun FleetStepperRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = remember { CutCornerShape(4.dp) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(VisorColors.HudGlass.copy(alpha = 0.55f), shape)
            .border(1.dp, VisorColors.HudSteel.copy(alpha = 0.22f), shape)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * [FL-05] Обмен десантом «ПЛАНЕТА ⇄ ФЛАГМАН».
 *
 * Показывает реальную вместимость борта с полосой прогресса, русские названия
 * типов войск и двусторонний перенос: `−` (выгрузить на планету), `+`
 * (погрузить), `ВСЁ` (погрузить максимум) и отдельно «ВЫГРУЗИТЬ ВСЁ».
 */
@Composable
private fun TroopExchangeSection(
    garrison: Map<TroopType, Int>,
    plan: Map<TroopType, Int>,
    ships: Map<ShipType, Int>,
    capacity: Double,
    accent: Color,
    onPlanChange: (Map<TroopType, Int>) -> Unit,
) {
    val used = FleetLoadout.loadWeight(plan).toDouble()
    // [V11-08] Пустые счётчики `− / + / ВСЁ` не нужны: если и на планете, и на
    // борту ноль войск — одна подсказка про найм.
    val hasAnyTroops = (garrison.values + plan.values).any { it > 0 }
    VisorText("ПЛАНЕТА ⇄ ФЛАГМАН", style = VisorType.label, color = accent)
    VisorText(
        "НА БОРТУ: ${FleetLoadout.formatCapacity(used)} / ${FleetLoadout.formatCapacity(capacity)}",
        style = VisorType.micro,
        color = if (used > 0) VisorColors.Gas else VisorColors.TextSecondary,
    )
    VisorProgressBar(
        fraction = if (capacity > 0.0) (used / capacity).toFloat().coerceIn(0f, 1f) else 0f,
        fillColor = VisorColors.Gas,
    )

    when {
        !hasAnyTroops -> VisorText(
            "ДЕСАНТА НЕТ — НАЙМИТЕ В КАЗАРМЕ",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
        )

        capacity <= 0.0 -> VisorText(
            "ДЕСАНТ ПЕРЕВОЗИТ ТОЛЬКО НОСИТЕЛЬ — НУЖЕН ФЛАГМАН НА ОРБИТЕ",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )

        else -> {
            FleetLoadout.LOAD_ORDER.forEach { troop ->
                val onPlanet = garrison[troop] ?: 0
                val onboard = plan[troop] ?: 0
                // [V62e-6a] «НА ПЛАНЕТЕ» — реальный свободный остаток
                // гарнизона после вычета уже погруженного на борт десанта.
                val onPlanetFree = (onPlanet - onboard).coerceAtLeast(0)
                if (onPlanet <= 0 && onboard <= 0) return@forEach
                val otherWeight = FleetLoadout.loadWeight(plan - troop).toDouble()
                val max = FleetLoadout.maxTroops(troop, onPlanet, otherWeight, capacity)
                FleetStepperRow {
                    VisorIcon(
                        imageVector = VisorIcons.troopIcon(troop),
                        tint = if (onboard > 0) VisorColors.Gas else VisorColors.TextSecondary,
                        size = 13.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        VisorText(
                            troop.displayName.uppercase(Locale.US),
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                        VisorText(
                            "НА БОРТУ $onboard · НА ПЛАНЕТЕ $onPlanetFree",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisorSecondaryButton(
                            label = "−",
                            accent = accent,
                            enabled = onboard > 0,
                            onClick = {
                                onPlanChange(
                                    FleetLoadout.normalize(
                                        ships,
                                        garrison,
                                        plan + (troop to (onboard - 1).coerceAtLeast(0)),
                                    ),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                        )
                        VisorSecondaryButton(
                            label = "+",
                            accent = accent,
                            enabled = onboard < max,
                            onClick = {
                                onPlanChange(
                                    FleetLoadout.normalize(
                                        ships,
                                        garrison,
                                        plan + (troop to (onboard + 1).coerceAtMost(max)),
                                    ),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                        )
                        VisorSecondaryButton(
                            label = "ВСЁ",
                            accent = accent,
                            enabled = onboard < max,
                            onClick = {
                                onPlanChange(
                                    FleetLoadout.normalize(ships, garrison, plan + (troop to max)),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.widthIn(min = 52.dp).heightIn(min = 34.dp),
                        )
                    }
                }
            }
            if (plan.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorSecondaryButton(
                        label = "ВЫГРУЗИТЬ ВСЁ",
                        accent = accent,
                        onClick = { onPlanChange(emptyMap()) },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                    VisorSecondaryButton(
                        label = "ПОГРУЗИТЬ АВТО",
                        accent = accent,
                        onClick = { onPlanChange(FleetLoadout.suggestedLoad(ships, garrison)) },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }
            FleetLoadout.problems(ships, garrison, plan).forEach { problem ->
                VisorText(
                    problem,
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
            }
        }
    }
}

/** [FL-06] Колония без носителя, но с гарнизоном или боевым эскортом. */
@Composable
private fun GarrisonWithoutFlagship(
    summary: FleetTroopSummary,
    accent: Color,
) {
    VisorPanelShell(accent = accent) {
        VisorText(
            "${summary.planetName.uppercase(Locale.US)} · ГАРНИЗОН БЕЗ ФЛАГМАНА",
            style = VisorType.label,
            color = VisorColors.Warning,
        )
        VisorText(
            "ДЕСАНТ: " + if (summary.garrisonCount == 0) "НЕТ" else
                summary.garrison.entries.joinToString(" · ") { "${it.key.displayName} ${it.value}" },
            style = VisorType.micro,
            color = if (summary.garrisonCount == 0) VisorColors.TextSecondary else VisorColors.TextPrimary,
            maxLines = 2,
        )
        val combat = FleetLoadout.combatShips(summary.ships)
        VisorText(
            "ЭСКОРТ НА ОРБИТЕ: " + if (combat.isEmpty()) "НЕТ" else
                combat.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.key.tier.name} × ${it.value}" },
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
        VisorText(
            "ДЛЯ ПЕРЕВОЗКИ ДЕСАНТА НУЖЕН НОСИТЕЛЬ — ПОСТРОЙТЕ ИЛИ ПЕРЕБРОСЬТЕ ФЛАГМАН",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// ТРАНСПОРТ
// ---------------------------------------------------------------------------------------------

/**
 * Компактный аккордеон авто-маршрутов: счётчик, список рейсов и управление.
 * Форма создания живёт в карточке колонии, поэтому списки планет и объёмы
 * груза здесь не дублируются.
 */
@Composable
private fun CargoAutoRoutesBlock(
    routes: List<CargoAutoRoute>,
    limit: Int,
    state: GameState,
    accent: Color,
    onToggle: (routeId: String, enabled: Boolean) -> Unit,
    onDelete: (routeId: String) -> Unit,
) {
    var expanded by remember { mutableStateOf(routes.any { it.paused }) }
    val active = routes.count { route ->
        route.activeMissionId?.let { id -> state.fleets.any { it.missionId == id } } == true
    }
    val pausedCount = routes.count { it.paused }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VisorPressableBox(
            onClick = { expanded = !expanded },
            accent = if (pausedCount > 0) VisorColors.Warning else accent,
            fill = VisorColors.HudGlass.copy(alpha = 0.86f),
            border = if (pausedCount > 0) VisorColors.Warning.copy(alpha = 0.55f) else VisorColors.HudSteel.copy(alpha = 0.36f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(icon = HudIcons.Box, size = 13.dp, tint = HudColors.Accent)
                VisorText(
                    "Автомаршруты: ${routes.size} / $limit" +
                        if (active > 0) " · В пути $active" else "",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (pausedCount > 0) {
                    VisorBadge(text = "ПАУЗА $pausedCount", color = VisorColors.Warning)
                }
                VisorIcon(
                    imageVector = if (expanded) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                    tint = VisorColors.TextSecondary,
                    size = 14.dp,
                )
            }
        }
        if (expanded) {
            VisorPanelShell(
                accent = VisorColors.BorderSubtle,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                if (routes.isEmpty()) {
                    VisorText(
                        "Автомаршрутов пока нет — выберите колонию назначения и груз ниже, затем нажмите «СОЗДАТЬ АВТОМАРШРУТ»",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 2,
                    )
                } else {
                    routes.forEach { route ->
                        val fromName = state.planet(route.fromPlanetId)?.name ?: "КОЛОНИЯ ПОТЕРЯНА"
                        val toName = state.planet(route.toPlanetId)?.name ?: "КОЛОНИЯ ПОТЕРЯНА"
                        val inFlight = route.activeMissionId?.let { id ->
                            state.fleets.any { it.missionId == id }
                        } == true
                        val bidirectional = route.returnCargo.totalUnits > Resources.EPSILON
                        val directionArrow = if (bidirectional) "↔" else "→"
                        val targetCaptured = route.pausedReason == CargoRouteOps.PAUSE_TARGET_CAPTURED
                        val statusBadge = when {
                            route.paused -> "ПАУЗА"
                            inFlight -> "В ПУТИ"
                            else -> "АКТИВЕН"
                        }
                        val statusColor = when {
                            route.paused && targetCaptured -> VisorColors.Danger
                            route.paused -> VisorColors.Warning
                            inFlight -> accent
                            else -> VisorColors.Gas
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    VisorColors.BgDeep.copy(alpha = 0.65f),
                                    RoundedCornerShape(4.dp),
                                )
                                .border(
                                    1.dp,
                                    if (route.paused) statusColor.copy(alpha = 0.55f) else VisorColors.BorderSubtle,
                                    RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText(
                                    "${fromName.uppercase(Locale.US)} $directionArrow ${toName.uppercase(Locale.US)}",
                                    style = VisorType.label,
                                    color = VisorColors.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (route.reservePercent > 0) {
                                    VisorBadge(
                                        text = "Резерв ${route.reservePercent}%",
                                        color = VisorColors.AccentHighlight,
                                    )
                                }
                            }
                            VisorText(
                                "Туда: ${cargoResourcesLine(route.requestedCargo)}",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (bidirectional) {
                                VisorText(
                                    "Обратно: ${cargoResourcesLine(route.returnCargo)}",
                                    style = VisorType.micro,
                                    color = VisorColors.AccentHighlight,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            VisorBadge(
                                text = statusBadge,
                                color = statusColor,
                            )
                            if (route.paused && !route.pausedReason.isNullOrBlank()) {
                                VisorText(
                                    route.pausedReason,
                                    style = VisorType.micro,
                                    color = statusColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VisorSecondaryButton(
                                    label = if (route.paused) "ВОЗОБНОВИТЬ" else "ПАУЗА",
                                    onClick = { onToggle(route.id, route.paused) },
                                    accent = accent,
                                    modifier = Modifier.heightIn(min = 24.dp),
                                )
                                VisorDangerButton(
                                    label = "УДАЛИТЬ",
                                    onClick = { onDelete(route.id) },
                                    modifier = Modifier.heightIn(min = 24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Состав груза авто-маршрута: только ненулевые ресурсы MTL / GAS / CRY. */
private fun cargoResourcesLine(resources: Resources): String {
    val parts = buildList {
        if (resources.metal > 0.0) add("MTL ${wholeAmount(resources.metal)}")
        if (resources.gas > 0.0) add("GAS ${wholeAmount(resources.gas)}")
        if (resources.crystals > 0.0) add("CRY ${wholeAmount(resources.crystals)}")
    }
    return if (parts.isEmpty()) "ГРУЗ ПУСТОЙ" else parts.joinToString(" · ")
}

/** [FL-07] Активные рейсы: откуда → куда, груз или пустой перегон, таймер. */
@Composable
private fun ActiveTransportRuns(
    missions: List<FleetMission>,
    state: GameState,
    now: Long,
    accent: Color,
) {
    VisorStatWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    ) {
        if (missions.isEmpty()) {
            VisorText(
                "РЕЙСЫ В ПУТИ: 0 · транспорт вне боевого строя",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VisorText(
                    "РЕЙСЫ В ПУТИ: ${missions.size}",
                    style = VisorType.label,
                    color = accent,
                )
                missions.take(4).forEach { mission ->
                    VisorText(
                        transportRunLine(mission, state, now),
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/**
 * [V65d-2] Рабочая панель «ФЛОТ → ТРАНСПОРТ» с честной вместимостью ползунков,
 * автоматическим подбором минимально необходимого числа транспортов и закреплённой
 * (sticky) нижней панелью с временем полёта и кнопками отправки / автомаршрута.
 */
@Composable
private fun TransportTabWorkspace(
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
                        val originName = state.planet(mission.originPlanetId)?.name?.uppercase(Locale.US) ?: "—"
                        val targetName = localizedMissionTargetName(state, mission)?.uppercase(Locale.US)
                            ?: mission.targetPlanetId?.let { id -> state.planet(id)?.name?.uppercase(Locale.US) } ?: "—"
                        val returning = mission.status == MissionStatus.RETURNING
                        val from = if (returning) targetName else originName
                        val to = if (returning) originName else targetName
                        val phase = when (mission.status) {
                            MissionStatus.IN_TRANSIT -> "В ПУТИ"
                            MissionStatus.ARRIVED -> "РАЗГРУЗКА"
                            MissionStatus.RETURNING -> "ВОЗВРАТ"
                        }
                        val timerMs = when (mission.status) {
                            MissionStatus.ARRIVED -> mission.orbitRemainingSeconds(now) * 1000L
                            else -> mission.remainingSeconds(now) * 1000L
                        }
                        val shipCount = FleetLoadout.transportShips(mission.ships).values.sum()
                        VisorPanelShell(
                            accent = accent,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudGlyph(HudIcons.Box, 14.dp, HudColors.Accent)
                                VisorText(
                                    "$from → $to",
                                    style = VisorType.label,
                                    color = VisorColors.TextPrimary,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f),
                                )
                                VisorBadge(text = phase, color = accent)
                            }
                            VisorText(
                                "ГРУЗ: ${cargoLine(mission.cargo)} · ТРАНСПОРТОВ: $shipCount",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                            )
                            VisorText(
                                "ТАЙМЕР: ${formatDuration(timerMs)}",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 1,
                            )
                        }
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

                        val maxMetal = minOf(resources.metal, (totalHold - cargo.gas - cargo.crystals).coerceAtLeast(0.0))
                        val maxGas = minOf(resources.gas, (totalHold - cargo.metal - cargo.crystals).coerceAtLeast(0.0))
                        val maxCrystals = minOf(resources.crystals, (totalHold - cargo.metal - cargo.gas).coerceAtLeast(0.0))

                        VisorText(
                            "ТУДА (A → B)",
                            style = VisorType.micro,
                            color = VisorColors.AccentHighlight,
                            maxLines = 1,
                        )
                        TransportCargoRow(
                            icon = HudIcons.Metal,
                            label = "MTL",
                            barColor = VisorColors.Metal,
                            amount = cargo.metal,
                            stock = resources.metal,
                            maxLoadable = maxMetal,
                            step = 100.0,
                            onAmountChange = { updateCargo(Resources(metal = it, gas = cargo.gas, crystals = cargo.crystals)) },
                        )
                        TransportCargoRow(
                            icon = HudIcons.Fuel,
                            label = "GAS",
                            barColor = VisorColors.Gas,
                            amount = cargo.gas,
                            stock = resources.gas,
                            maxLoadable = maxGas,
                            step = 100.0,
                            onAmountChange = { updateCargo(Resources(metal = cargo.metal, gas = it, crystals = cargo.crystals)) },
                        )
                        TransportCargoRow(
                            icon = HudIcons.Crystal,
                            label = "CRY",
                            barColor = VisorColors.Crystals,
                            amount = cargo.crystals,
                            stock = resources.crystals,
                            maxLoadable = maxCrystals,
                            step = 50.0,
                            onAmountChange = { updateCargo(Resources(metal = cargo.metal, gas = cargo.gas, crystals = it)) },
                        )

                        // [V66b-2] Опциональный обратный груз (B -> A) для двустороннего автомаршрута A <-> B.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorChip(
                                label = if (returnCargoEnabled) {
                                    "Обратный груз (B → A): ВКЛ"
                                } else {
                                    "Обратный груз (B → A): ПОРОЖНЯКОМ"
                                },
                                selected = returnCargoEnabled,
                                accent = VisorColors.AccentHighlight,
                                onClick = {
                                    returnCargoEnabled = !returnCargoEnabled
                                    if (!returnCargoEnabled) {
                                        returnMetal = 0.0
                                        returnGas = 0.0
                                        returnCrystals = 0.0
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                        if (returnCargoEnabled) {
                            val maxRetMetal = (returnCapacity - clampedReturnCargo.gas - clampedReturnCargo.crystals).coerceAtLeast(0.0)
                            val maxRetGas = (returnCapacity - clampedReturnCargo.metal - clampedReturnCargo.crystals).coerceAtLeast(0.0)
                            val maxRetCrystals = (returnCapacity - clampedReturnCargo.metal - clampedReturnCargo.gas).coerceAtLeast(0.0)
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .background(VisorColors.BgDeep.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                    .border(1.dp, VisorColors.AccentHighlight.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VisorText(
                                    "ОБРАТНЫЙ ГРУЗ (B → A) · ТРЮМ ${wholeAmount(clampedReturnCargo.totalUnits)} / ${wholeAmount(returnCapacity)}",
                                    style = VisorType.micro,
                                    color = VisorColors.AccentHighlight,
                                    maxLines = 1,
                                )
                                TransportCargoRow(
                                    icon = HudIcons.Metal,
                                    label = "MTL",
                                    barColor = VisorColors.Metal,
                                    amount = clampedReturnCargo.metal,
                                    stock = targetResources.metal,
                                    maxLoadable = maxRetMetal,
                                    step = 100.0,
                                    onAmountChange = { returnMetal = it.coerceIn(0.0, maxRetMetal) },
                                )
                                TransportCargoRow(
                                    icon = HudIcons.Fuel,
                                    label = "GAS",
                                    barColor = VisorColors.Gas,
                                    amount = clampedReturnCargo.gas,
                                    stock = targetResources.gas,
                                    maxLoadable = maxRetGas,
                                    step = 100.0,
                                    onAmountChange = { returnGas = it.coerceIn(0.0, maxRetGas) },
                                )
                                TransportCargoRow(
                                    icon = HudIcons.Crystal,
                                    label = "CRY",
                                    barColor = VisorColors.Crystals,
                                    amount = clampedReturnCargo.crystals,
                                    stock = targetResources.crystals,
                                    maxLoadable = maxRetCrystals,
                                    step = 50.0,
                                    onAmountChange = { returnCrystals = it.coerceIn(0.0, maxRetCrystals) },
                                )
                            }
                        }

                        // [V66b-2] Неприкосновенный резерв склада для автомаршрута (0..50%).
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText(
                                    "Оставлять резерв на складе:",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                    maxLines = 1,
                                )
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    listOf(0, 10, 20, 30, 50).forEach { pct ->
                                        VisorChip(
                                            label = "$pct%",
                                            selected = reservePercent == pct,
                                            accent = VisorColors.AccentPrimary,
                                            onClick = { reservePercent = pct },
                                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                                            modifier = Modifier.heightIn(min = 24.dp),
                                        )
                                    }
                                }
                            }
                            VisorText(
                                "Не опускать склад ниже резерва",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // [V65d-2] Закреплённая (sticky) нижняя панель с расчётным временем полёта и кнопками запуска.
        VisorStatWell(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    when {
                        transportSummaries.isEmpty() -> "Транспорты недоступны"
                        selectedTarget == null -> "Выберите планету назначения"
                        sendCount <= 0 -> "Наберите груз ползунком или добавьте транспорт (+)"
                        timings != null && emptyRun ->
                            "Перегон без груза · в пути ${formatDuration(timings.outboundMs)} (останется на орбите)"
                        timings != null ->
                            "В пути ${formatDuration(timings.outboundMs)} · разгрузка ${formatDuration(timings.orbitMs)} · возврат ${formatDuration(timings.returnMs)}"
                        else -> "Расчёт маршрута…"
                    },
                    style = VisorType.micro,
                    color = if (canLaunch) VisorColors.TextPrimary else VisorColors.Warning,
                    maxLines = 1,
                )
                VisorText(
                    if (transportSummaries.isEmpty()) {
                        "Транспорт не входит в боевой строй и перевозит MTL, GAS и CRY между колониями"
                    } else {
                        "Груз: ${wholeAmount(cargo.totalUnits)} / ${wholeAmount(selectedCapacity)} · транспортов: $sendCount из $totalTransports"
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
            VisorSecondaryButton(
                label = if (routeLimitReached) "ЛИМИТ ${cargoRoutes.size}/$effectiveRouteLimit" else "СОЗДАТЬ АВТОМАРШРУТ",
                accent = accent,
                enabled = canCreateRoute,
                onClick = {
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
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 30.dp),
            )
            VisorPrimaryButton(
                label = "ОТПРАВИТЬ ФЛОТ",
                accent = accent,
                enabled = canLaunch,
                onClick = {
                    if (originId != null && selectedTarget != null && canLaunch) {
                        onLaunchTransport(originId, selectedTarget, sendShips, cargo)
                        resetDraft()
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 30.dp),
            )
        }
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

/** Тактический ползунок загрузки ресурса: честный потолок `maxLoadable` (не выше трюма доступных транспортов и склада). */
@Composable
private fun VisorCargoSlider(
    value: Double,
    maxValue: Double,
    fillColor: Color,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeMax = maxValue.coerceAtLeast(0.0)
    val fraction = if (safeMax > Resources.EPSILON) (value / safeMax).toFloat().coerceIn(0f, 1f) else 0f
    val currentMax by rememberUpdatedState(safeMax)
    val currentOnChange by rememberUpdatedState(onValueChange)
    var trackWidthPx by remember { mutableStateOf(1f) }
    val enabled = safeMax > Resources.EPSILON

    fun emitAt(xPx: Float) {
        val max = currentMax
        if (max <= Resources.EPSILON) return
        val ratio = (xPx / trackWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val raw = max * ratio.toDouble()
        val snapped = when {
            ratio >= 0.99f -> max
            ratio <= 0.01f -> 0.0
            else -> kotlin.math.round(raw)
        }
        currentOnChange(snapped.coerceIn(0.0, max))
    }

    Canvas(
        modifier = modifier
            .height(22.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> emitAt(offset.x) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset -> emitAt(offset.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        emitAt(change.position.x)
                    },
                )
            },
    ) {
        val trackH = 6.dp.toPx()
        val cy = size.height * 0.5f
        val top = cy - trackH * 0.5f
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        drawRoundRect(
            color = VisorColors.ProgressTrack,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackH),
            cornerRadius = corner,
        )
        val fillW = (size.width * fraction).coerceIn(0f, size.width)
        if (fillW > 0.5f) {
            drawRoundRect(
                color = if (enabled) fillColor else VisorColors.TextSecondary.copy(alpha = 0.35f),
                topLeft = Offset(0f, top),
                size = Size(fillW, trackH),
                cornerRadius = corner,
            )
        }
        val thumbR = 5.5.dp.toPx()
        val thumbX = fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
        drawCircle(
            color = if (enabled) VisorColors.BgDeep else VisorColors.HudGlass,
            radius = thumbR,
            center = Offset(thumbX, cy),
        )
        drawCircle(
            color = if (enabled) fillColor else VisorColors.BorderSubtle,
            radius = thumbR - 1.2.dp.toPx(),
            center = Offset(thumbX, cy),
        )
    }
}

/** Одна строка груза: иконка ресурса, честный ползунок по трюму базы и степперы `−` / `+` / `МАКС`. */
@Composable
private fun TransportCargoRow(
    icon: Int,
    label: String,
    barColor: Color,
    amount: Double,
    stock: Double,
    maxLoadable: Double,
    step: Double,
    onAmountChange: (Double) -> Unit,
) {
    FleetStepperRow {
        HudGlyph(icon = icon, size = 14.dp, tint = barColor)
        Column(
            modifier = Modifier.widthIn(min = 104.dp, max = 140.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            VisorText(
                "$label ${wholeAmount(amount)} / ${wholeAmount(maxLoadable)}",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
            )
            VisorText(
                "Склад: ${wholeAmount(stock)}",
                style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                color = VisorColors.TextSecondary,
                maxLines = 1,
            )
        }
        VisorCargoSlider(
            value = amount,
            maxValue = maxLoadable,
            fillColor = barColor,
            onValueChange = onAmountChange,
            modifier = Modifier.weight(1f),
        )
        VisorSecondaryButton(
            label = "−",
            enabled = amount > 0.0,
            onClick = { onAmountChange((amount - step).coerceAtLeast(0.0)) },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            modifier = Modifier.widthIn(min = 32.dp).heightIn(min = 28.dp),
        )
        VisorSecondaryButton(
            label = "+",
            enabled = amount + Resources.EPSILON < maxLoadable,
            onClick = { onAmountChange((amount + step).coerceAtMost(maxLoadable)) },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            modifier = Modifier.widthIn(min = 32.dp).heightIn(min = 28.dp),
        )
        VisorSecondaryButton(
            label = "МАКС",
            enabled = amount + Resources.EPSILON < maxLoadable,
            onClick = { onAmountChange(maxLoadable) },
            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 2.dp),
            modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 28.dp),
        )
    }
}

/**
 * [QA-06] Количество ресурсов в транспорте — строго целое число (`11657`,
 * `7235`), без дробных хвостов `.0` и прочих.
 */
internal fun wholeAmount(value: Double): String = kotlin.math.round(value).toLong().toString()

/** Строка прогноза плеч рейса — общая для «ФЛОТ → ТРАНСПОРТ» и `ActionDrawer`. */
internal fun transportTimingLine(timings: TransportRunTimings): String =
    "В ПУТИ: ${formatDuration(timings.outboundMs)} · " +
        "РАЗГРУЗКА: ${formatDuration(timings.orbitMs)} · " +
        "ВОЗВРАТ: ${formatDuration(timings.returnMs)}"

/** Строка полного цикла с реальной длительностью при ускорении симуляции. */
internal fun transportCycleLine(timings: TransportRunTimings, timeScale: Double): String =
    "ПОЛНЫЙ ЦИКЛ: ${formatDuration(timings.fullCycleMs)}" +
        if (timeScale > 1.05) {
            " · ПРИ ×${timeScale.toInt()}: ${formatDuration((timings.fullCycleMs / timeScale).toLong())}"
        } else {
            ""
        }

/**
 * Выбирает [count] транспортов для рейса: сначала самые вместительные тиры,
 * чтобы тот же выбор давал максимальный трюм. Не взятые транспорты остаются
 * на орбите планеты.
 */
private fun takeTransportShips(ships: Map<ShipType, Int>, count: Int): Map<ShipType, Int> {
    if (count <= 0) return emptyMap()
    var left = count
    val picked = linkedMapOf<ShipType, Int>()
    ships.entries
        .filter { it.value > 0 }
        .sortedWith(
            compareByDescending<Map.Entry<ShipType, Int>> { it.key.stats.cargoCapacity }
                .thenBy { it.key.id }
        )
        .forEach { (ship, available) ->
            if (left <= 0) return@forEach
            val take = minOf(left, available)
            if (take > 0) {
                picked[ship] = take
                left -= take
            }
        }
    return picked
}

/** Строка рейса в пути: откуда → куда, груз или пустой перегон, таймер. */
private fun transportRunLine(mission: FleetMission, state: GameState, now: Long): String {
    val origin = state.planet(mission.originPlanetId)?.name ?: mission.originPlanetId
    val target = localizedMissionTargetName(state, mission)
        ?: mission.targetPlanetId?.let { state.planet(it)?.name ?: it }
        ?: "—"
    val timer = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "ПОЛЁТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
        MissionStatus.ARRIVED -> "НА ОРБИТЕ ${formatDuration(mission.orbitRemainingSeconds(now) * 1000L)}"
        MissionStatus.RETURNING -> "ВОЗВРАТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
    }
    val cargo = cargoLine(mission.cargo)
    val returning = mission.status == MissionStatus.RETURNING
    val from = if (returning) target else origin
    val to = if (returning) origin else target
    return "${from.uppercase(Locale.US)} → ${to.uppercase(Locale.US)} · $cargo · $timer"
}

/** Груз рейса в терминологии `MTL / GAS / CRY`; пустой трюм — «ТРЮМ ПУСТ». */
private fun cargoLine(cargo: Resources): String {
    val parts = buildList {
        if (cargo.metal > Resources.EPSILON) add("MTL ${wholeAmount(cargo.metal)}")
        if (cargo.gas > Resources.EPSILON) add("GAS ${wholeAmount(cargo.gas)}")
        if (cargo.crystals > Resources.EPSILON) add("CRY ${wholeAmount(cargo.crystals)}")
    }
    return if (parts.isEmpty()) "ТРЮМ ПУСТ" else parts.joinToString(" · ")
}

/** Позиция флагмана в миссии: тип миссии, цель и таймер. */
private fun missionLine(mission: FleetMission, now: Long): String {
    val target = localizedMissionTargetName(null, mission)
        ?: mission.missionType.displayName
    val timer = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "ПОЛЁТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
        MissionStatus.ARRIVED -> "ОРБИТА ${formatDuration(mission.orbitRemainingSeconds(now) * 1000L)}"
        MissionStatus.RETURNING -> "ВОЗВРАТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
    }
    return "$target · $timer"
}

fun shipRoleBadge(hull: ShipClass): String = when (hull) {
    ShipClass.INTERCEPTOR -> "ПЕРЕХВАТ"
    ShipClass.FIGHTER -> "ШТУРМ"
    ShipClass.BOMBER -> "БОМБАРД"
    ShipClass.CARRIER -> "НОСИТЕЛЬ"
    ShipClass.CARGO -> "ТРАНСПОРТ"
}

// ---------------------------------------------------------------------------------------------
// Превью 800×360 (обычный шрифт и системный 1.3×)
// ---------------------------------------------------------------------------------------------

/**
 * Демо-состояние для `@Preview`: два носителя с разными именами, гарнизон,
 * эскорт, транспорт и колония без флагмана.
 */
private fun previewFleetState(now: Long = 1_700_000_000_000L): GameState {
    val carrierMk1 = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    val carrierMk2 = ShipType(ShipClass.CARRIER, ShipTier.MK2)
    val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    val player = PlayerProfile(
        id = "p1",
        nickname = "COMMANDER",
        faction = Faction.AEGIS,
        flagshipNames = mapOf(
            "pl_1:${carrierMk1.id}" to "Аврора",
            "pl_2:${carrierMk2.id}" to "Сириус",
        ),
    )
    val home = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        orbit = 1,
        resources = Resources(metal = 24_000.0, gas = 11_000.0, crystals = 2_400.0),
        stationedFleet = mapOf(carrierMk1 to 1, fighter to 2, cargo to 2),
        garrison = mapOf(TroopType.INFANTRY to 42, TroopType.MECH to 8),
    )
    val outpost = Planet(
        id = "pl_2",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Vesta Outpost",
        biome = Biome.ICE,
        orbit = 2,
        resources = Resources(metal = 900.0, gas = 120.0, crystals = 20.0),
        stationedFleet = mapOf(carrierMk2 to 1),
        garrison = mapOf(TroopType.INFANTRY to 6, TroopType.SIEGE_TANK to 1),
    )
    val border = Planet(
        id = "pl_3",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Krios Watch",
        biome = Biome.DESERT,
        orbit = 3,
        stationedFleet = mapOf(fighter to 3),
        garrison = mapOf(TroopType.INFANTRY to 12),
    )
    return GameState(
        player = player,
        planets = listOf(home, outpost, border),
        serverTimestamp = now,
    )
}

@Preview(name = "Fleet 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewFleet800x360() {
    val state = remember { previewFleetState() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        FleetTroopScreen(state = state, accent = VisorColors.AccentPrimary, flagshipLimit = 3, onClose = {})
    }
}

@Preview(
    name = "Fleet 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewFleetLargeFont800x360() {
    val state = remember { previewFleetState() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        FleetTroopScreen(state = state, accent = VisorColors.AccentPrimary, flagshipLimit = 3, onClose = {})
    }
}

@Preview(name = "Fleet Transport 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewFleetTransport800x360() {
    val state = remember { previewFleetState() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        FleetTroopScreen(
            state = state,
            accent = VisorColors.AccentPrimary,
            flagshipLimit = 3,
            initialTransportTargetId = "pl_2",
            onClose = {},
        )
    }
}

package com.voidalliances.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.economy.BusyQueueIntercept
import com.voidalliances.core.economy.BusyQueueInterceptRules
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RookieShield
import kotlinx.coroutines.delay
import java.util.Locale

internal data class AppActionDrawerState(
    val game: GameApiService,
    val state: GameState,
    val uiState: GameState,
    val ownPlanet: Planet,
    val accent: Color,
    val now: Long,
    val scale: MapScale,
    val drawerOpen: Boolean,
    val focusedPlanetId: String?,
    val pendingRemoteExitId: String?,
    val safeInsets: WindowInsets,
    val safeTopBelowBar: Dp,
    val hudTunerConfig: HudTunerConfig,
    val selectedSlotId: Int?,
    val selectedRemotePlanet: Planet?,
    val selectedRemotePlanetId: String?,
    val approachPlanetId: String?,
    val selectedAnomalyId: String?,
    val selectedCitadelId: String?,
    val selectedMissionId: String?,
    val selectedStationedFleetPlanetId: String?,
    val planetPanelOpen: Boolean,
    val remoteStartTab: Int,
    val troopPlans: Map<String, Map<TroopType, Int>>,
    val flagshipPlans: Map<String, ShipType>,
    val empireFlagshipCount: Int,
    val flagshipLimit: Int,
    val balanceConfig: BalanceConfig,
    val activeSystemId: String? = null,
)

internal class AppActionDrawerCallbacks(
    val runAction: (TacticalSound?, suspend () -> Unit) -> Unit,
    val onClearSelection: () -> Unit,
    val onClosePlanetFocus: () -> Unit,
    val onResetSystemCamera: () -> Unit,
    val onClearError: () -> Unit,
    val onCollectMission: (String) -> Unit,
    val onRequestRenameFlagship: (Pair<String, String>) -> Unit,
    val onOpenFleetTroops: () -> Unit,
    val onRequestTransportFor: (String) -> Unit,
    val onSwitchPlanet: (Planet) -> Unit,
    val onOpenStationedPlanet: (Planet) -> Unit,
    val onTroopPlanChange: (String, Map<TroopType, Int>) -> Unit,
    val onFlagshipPlanChange: (String, ShipType) -> Unit,
    val onClearRemotePlanet: () -> Unit,
    val onOpenShipyardFor: (String) -> Unit,
    val onClearAnomaly: () -> Unit,
    val onClearCitadel: () -> Unit,
    val onOpenBattleSummary: (BattleReport) -> Unit,
    val onOpenBaseFor: (String) -> Unit,
    /** [V65h-2] Открыть ФЛОТ → ФЛАГМАНЫ на выбранном флагмане (возврат к карточке вылета). */
    val onOpenFleetFlagship: ((String, ShipType) -> Unit)? = null,
    /** [V66b-2] Перевести фокус на активную газовую аномалию из карточки газового гиганта. */
    val onFocusAnomaly: ((String) -> Unit)? = null,
    /** [V70a-2] Переход к активному флоту операции аномалии (кнопка `К ФЛОТУ →`). */
    val onFocusMission: ((String) -> Unit)? = null,
)

@Composable
internal fun AppActionDrawerHost(
    drawerState: AppActionDrawerState,
    callbacks: AppActionDrawerCallbacks,
) {
    val game = drawerState.game
    val state = drawerState.state
    val uiState = drawerState.uiState
    val ownPlanet = drawerState.ownPlanet
    val accent = drawerState.accent
    val now = drawerState.now
    val balanceConfig = drawerState.balanceConfig
    val ownedPlanets = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    var pendingBusyStart by remember { mutableStateOf<PendingBusyStart?>(null) }
    var busyQueueNotice by remember { mutableStateOf<String?>(null) }
    // [V65d-1] Мгновенный VisorToast после заказа партии кораблей.
    var shipyardToast by remember { mutableStateOf<String?>(null) }
    // [V65h-2] Мгновенный VisorToast после найма десанта в казармах.
    var troopToast by remember { mutableStateOf<String?>(null) }
    // [V66b-2] Мгновенный VisorToast после 1-тап разведки вражеской планеты.
    var reconToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(busyQueueNotice) {
        if (busyQueueNotice != null) {
            delay(2_500L)
            busyQueueNotice = null
        }
    }
    LaunchedEffect(shipyardToast) {
        if (shipyardToast != null) {
            delay(2_200L)
            shipyardToast = null
        }
    }
    LaunchedEffect(troopToast) {
        if (troopToast != null) {
            delay(2_200L)
            troopToast = null
        }
    }
    LaunchedEffect(reconToast) {
        if (reconToast != null) {
            delay(2_400L)
            reconToast = null
        }
    }
    fun requestStartUpgrade(planet: Planet, slotId: Int, type: BuildingType) {
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = slotId,
            newType = type,
            voidCores = state.player.voidCores,
            now = now,
            config = balanceConfig,
            expectedOwnerId = state.player.id,
        )
        if (intercept == null) {
            callbacks.runAction(TacticalSound.BUILD_START) { game.startUpgrade(planet.id, slotId, type) }
        } else {
            pendingBusyStart = PendingBusyStart(planet.id, slotId, type)
        }
    }
    fun confirmBusyStart(intercept: BusyQueueIntercept) {
        val fresh = state.planet(intercept.planetId)?.let { planet ->
            BusyQueueInterceptRules.evaluate(
                planet = planet,
                newSlotId = intercept.newSlotId,
                newType = intercept.newType,
                voidCores = state.player.voidCores,
                now = now,
                config = balanceConfig,
                expectedOwnerId = state.player.id,
            )
        }
        when {
            fresh == null -> {
                pendingBusyStart = null
                callbacks.runAction(TacticalSound.BUILD_START) {
                    game.startUpgrade(intercept.planetId, intercept.newSlotId, intercept.newType)
                }
            }
            !fresh.canConfirm -> {
                // Повторная проверка заблокировала запуск (лимит Штаба, потолок уровня, VC или ресурсы):
                // оставляем диалог открытым с актуальной причиной и не списываем VC.
                pendingBusyStart = PendingBusyStart(intercept.planetId, intercept.newSlotId, intercept.newType)
            }
            else -> {
                pendingBusyStart = null
                callbacks.runAction(TacticalSound.BUILD_START) {
                    val liveState = game.state.value
                    val liveNow = maxOf(now, liveState.serverTimestamp)
                    val live = liveState.planet(intercept.planetId)?.let { livePlanet ->
                        BusyQueueInterceptRules.evaluate(
                            planet = livePlanet,
                            newSlotId = intercept.newSlotId,
                            newType = intercept.newType,
                            voidCores = liveState.player.voidCores,
                            now = liveNow,
                            config = balanceConfig,
                            expectedOwnerId = liveState.player.id,
                        )
                    }
                    when {
                        live == null -> game.startUpgrade(intercept.planetId, intercept.newSlotId, intercept.newType)
                        !live.canConfirm -> {
                            pendingBusyStart = PendingBusyStart(intercept.planetId, intercept.newSlotId, intercept.newType)
                        }
                        else -> {
                            // Сначала завершаем текущую стройку, затем сразу запускаем новую.
                            game.speedUpWithCores(live.planetId, live.busySlotId)
                            game.startUpgrade(live.planetId, live.newSlotId, live.newType)
                            busyQueueNotice = live.resultNotice
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // [V62e-6b] Шторки рисуются поверх центрированного дока (10f).
            .zIndex(16f),
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val slot = drawerState.selectedSlotId?.let { ownPlanet.slot(it) }
        // [V50] Тело шторки и её заголовок берут одну и ту же планету.
        val remotePlanet = drawerState.selectedRemotePlanet
        val selectedAnomaly = drawerState.selectedAnomalyId?.let { state.anomaly(it) }
        val selectedCitadel = drawerState.selectedCitadelId?.let { id ->
            state.pirateCitadels.firstOrNull { it.id == id }
        }
        val selectedMission = drawerState.selectedMissionId?.let { mid -> uiState.fleets.firstOrNull { it.missionId == mid } }
        val selectedStationedPlanet = drawerState.selectedStationedFleetPlanetId
            ?.let { pid -> uiState.planet(pid) }
            ?.takeIf { it.stationedFleet.values.any { count -> count > 0 } }
        // [V50] В планетарном зуме scrim выключен: иначе он перехватывает
        // свайпы вращения планеты и одиночный тап закрывает шторку.
        if (drawerState.drawerOpen && drawerState.focusedPlanetId == null && drawerState.pendingRemoteExitId == null) {
            // [V34-02] Scrim дровера активируется через ~280 мс после
            // появления: второй тап быстрого дабл-тапа не закрывает панель.
            var drawerDismissArmed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(280)
                drawerDismissArmed = true
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(drawerDismissArmed) {
                        detectTapGestures {
                            if (drawerDismissArmed) callbacks.onClearSelection()
                        }
                    },
            )
        }
        // [V50] Вертикаль шторки чужой планеты = шторка БАЗЫ:
        // от `safeTopBelowBar` до нижнего края экрана.
        val remoteDrawerHudScale = (maxHeight / 640.dp).coerceIn(0.5f, 1.25f)
        val safeBottomInset = drawerState.safeInsets.asPaddingValues().calculateBottomPadding()
        val remoteDrawerTop = (drawerState.safeTopBelowBar + drawerState.hudTunerConfig.planetDrawerTopOffsetDp.dp) * remoteDrawerHudScale
        // [V67b] Возвращаем стабильную высоту и нормальный правый отступ шторкам
        // чужих/нейтральных/газовых/пульсарных планет (без лишнего зазора справа на 20:9
        // и поджатости над доком, из-за которой обрезался текст над кнопкой АТАКА).
        val remoteDrawerBottom = ((drawerState.hudTunerConfig.bottomMarginDp.dp +
            drawerState.hudTunerConfig.planetDrawerBottomOffsetDp.dp) * remoteDrawerHudScale)
            .coerceIn(8.dp, 12.dp) + safeBottomInset
        val remoteDrawerEnd = 8.dp
        val isCompactSystemFocusDrawer = drawerState.scale == MapScale.SYSTEM &&
            (drawerState.planetPanelOpen || selectedMission != null || selectedStationedPlanet != null) &&
            slot == null &&
            remotePlanet == null &&
            selectedAnomaly == null
        // Карточка планеты сама владеет прокруткой (шапка закреплена,
        // содержимое — в LazyColumn), поэтому дровер не оборачивает её
        // во второй verticalScroll.
        val planetPanelOwnsScroll = drawerState.planetPanelOpen &&
            slot == null &&
            selectedMission == null &&
            selectedStationedPlanet == null &&
            remotePlanet == null &&
            selectedAnomaly == null
        val ownPlanetDamagedCount = ownPlanet.slots.count { CaptureDamage.needsRepair(it) }
        // [V57/V70b] Синхронизируем появление шторки чужой планеты со стартом
        // зума: при смене `RIGEL 2 -> RIGEL 3` мгновенный snapTo(0f) без
        // просвечивания старой/новой шторки поверх недолетевшей 3D-планеты,
        // короткая пауза 160 мс и плавный fade-in; при быстром закрытии эффект
        // отменяется автоматически.
        val remoteDrawerAlphaAnim = remember(remotePlanet?.id) {
            Animatable(if (remotePlanet != null) 0f else 1f)
        }
        LaunchedEffect(remotePlanet?.id) {
            if (remotePlanet != null) {
                remoteDrawerAlphaAnim.snapTo(0f)
                delay(160L)
                remoteDrawerAlphaAnim.animateTo(1f, tween(durationMillis = 160))
            } else {
                remoteDrawerAlphaAnim.snapTo(1f)
            }
        }
        val remoteDrawerAlpha = remoteDrawerAlphaAnim.value
        ActionDrawer(
            visible = drawerState.drawerOpen,
            accent = accent,
            onClose = {
                // [V50] Шторка уезжает до старта отлёта камеры.
                if (drawerState.scale == MapScale.SYSTEM &&
                    (drawerState.selectedRemotePlanetId != null || drawerState.approachPlanetId != null)
                ) {
                    callbacks.onClosePlanetFocus()
                } else {
                    callbacks.onClearSelection()
                    if (drawerState.scale == MapScale.SYSTEM) callbacks.onResetSystemCamera()
                }
            },
            scrollable = drawerState.drawerOpen && !planetPanelOwnsScroll && remotePlanet == null &&
                selectedAnomaly == null && selectedCitadel == null && selectedMission == null,
            // [V62e-7b] Шторка полёта/орбиты — по высоте контента, без пустого провала.
            wrapHeight = selectedMission != null,
            // [V44] Ширина дровера — из `HUD & 3D TUNER` (`МЕНЮ`).
            widthFraction = if (isCompactSystemFocusDrawer) {
                drawerState.hudTunerConfig.planetDrawerWidthFraction
            } else {
                spec.drawerMaxWidthFraction
            },
            // [V62e-7b] Полная высота шторки и ширина 335–380 dp.
            minWidth = 335.dp,
            maxWidth = 380.dp,
            // [QA-08] Заголовок слота постройки (или ПВО) закреплён
            // в шапке дровера вместе с `[ X ]` снаружи прокрутки.
            headerTitle = when {
                // [V11-07] Один заголовок: тип постройки или ПУСТОЙ
                // СЛОТ · #N (номер слота больше не отдельной строкой).
                slot != null -> slot.type?.displayName?.uppercase(Locale.US)
                    ?: "ПУСТОЙ СЛОТ"
                planetPanelOwnsScroll -> ownPlanet.name.uppercase(Locale.US)
                // [A5] Реальное имя выбранного объекта вместо `ПАНЕЛЬ`.
                remotePlanet != null -> remotePlanet.name.uppercase(Locale.US)
                selectedAnomaly != null ->
                    selectedAnomaly.type.displayName.uppercase(Locale.US)
                selectedCitadel != null ->
                    selectedCitadel.name.ifBlank { "ПИРАТСКАЯ ЦИТАДЕЛЬ" }
                        .uppercase(Locale.US)
                selectedMission != null ->
                    (localizedMissionTargetName(state, selectedMission)
                        ?: selectedMission.missionType.displayName)
                        .uppercase(Locale.US)
                selectedStationedPlanet != null ->
                    selectedStationedPlanet.name.uppercase(Locale.US)
                else -> null
            },
            headerBadge = when {
                slot != null && CaptureDamage.needsRepair(slot) -> "ПОВРЕЖДЕНО"
                planetPanelOwnsScroll && ownPlanetDamagedCount > 0 -> "ПОВР. $ownPlanetDamagedCount"
                planetPanelOwnsScroll -> "ИНФРА 100%"
                else -> null
            },
            headerBadgeColor = when {
                slot != null && CaptureDamage.needsRepair(slot) -> VisorColors.ProgressAttack
                planetPanelOwnsScroll && ownPlanetDamagedCount > 0 -> VisorColors.Warning
                planetPanelOwnsScroll -> VisorColors.Gas
                else -> VisorColors.ProgressAttack
            },
            headerIcon = when {
                slot != null -> slot.type?.let { VisorIcons.buildingIcon(it) }
                planetPanelOwnsScroll -> VisorIcons.factionEmblem(state.player.faction)
                else -> null
            },
            // Дровер зажат в безопасной зоне МЕЖДУ верхним HUD-баром
            // (MTL/GAS/CRY/VC + меню) и нижней навигацией.
            // [V33-10] Верхний отступ поднят до 66 dp: панель
            // `ПЕРЕБРОСКА` / `РЕЙД` / карточка планеты начинается
            // ниже ряда чипов `АЛЬЯНС / ФЛОТ / КОСМЕТИКА / 1X / DEV`
            // и не накрывает его даже при шрифте 1.3×.
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .graphicsLayer { alpha = if (remotePlanet != null) remoteDrawerAlpha else 1f }
                .padding(
                    top = if (remotePlanet != null) remoteDrawerTop else 60.dp,
                    bottom = if (remotePlanet != null) remoteDrawerBottom else 10.dp,
                    end = if (remotePlanet != null) remoteDrawerEnd else 6.dp,
                )
                .zIndex(16f),
        ) {
            when {
                slot != null -> {
                    SlotActionContent(
                        planet = ownPlanet,
                        slot = slot,
                        now = now,
                        voidCores = state.player.voidCores,
                        accent = accent,
                        onStartUpgrade = { type ->
                            requestStartUpgrade(ownPlanet, slot.slotId, type)
                        },
                        onSpeedUp = {
                            callbacks.runAction(null) { game.speedUpWithCores(ownPlanet.id, slot.slotId) }
                        },
                        onBuildShip = { shipType, count ->
                            callbacks.runAction(null) { game.buildShips(ownPlanet.id, shipType, count = count) }
                        },
                        onShipQueued = { message -> shipyardToast = message },
                        onSpeedUpShipOrder = { orderId ->
                            callbacks.runAction(null) { game.speedUpShipBuild(ownPlanet.id, orderId) }
                        },
                        onBuildTroop = { troop, count ->
                            callbacks.runAction(null) { game.buildTroops(ownPlanet.id, troop, count) }
                        },
                        onTroopQueued = { message -> troopToast = message },
                        onSpeedUpTroopOrder = { orderId ->
                            callbacks.runAction(null) { game.speedUpTroopBuild(ownPlanet.id, orderId) }
                        },
                        onBuildOrbitalDefense = { count ->
                            callbacks.runAction(null) { game.buildOrbitalDefense(ownPlanet.id, count) }
                        },
                        onSpeedUpOrbitalDefenseOrder = { orderId ->
                            callbacks.runAction(null) { game.speedUpOrbitalDefenseBuild(ownPlanet.id, orderId) }
                        },
                        onDemolish = {
                            callbacks.runAction(null) { game.demolishBuilding(ownPlanet.id, slot.slotId) }
                        },
                        onRepair = {
                            callbacks.runAction(null) { game.repairBuilding(ownPlanet.id, slot.slotId) }
                        },
                        onClearError = callbacks.onClearError,
                        localResources = ownPlanet.resources,
                        empireFlagshipCount = drawerState.empireFlagshipCount,
                        flagshipLimit = drawerState.flagshipLimit,
                        balanceConfig = balanceConfig,
                        techTree = state.techTree,
                        onScanDeepSpace = {
                            callbacks.runAction(null) { game.scanDeepSpace(ownPlanet.id) }
                        },
                        deepScanReadyAt = state.deepScanCooldowns[ownPlanet.id] ?: 0L,
                        revealedCitadelCount = state.pirateCitadels.count {
                            it.discoveredByPlayer && it.isActiveAt(now)
                        },
                        rookieShieldLiftsOnHqUpgrade = RookieShield.willLiftOnHqUpgrade(
                            playerCreatedAt = state.player.createdAt,
                            now = now,
                            currentEmpireMaxHq = state.planets
                                .filter { it.ownerId == state.player.id }
                                .maxOfOrNull { it.hqLevel } ?: 0,
                            targetHqLevel = slot.level + 1,
                            disabledManually = state.player.rookieShieldDisabledManually,
                            rules = balanceConfig.rookie,
                        ),
                        faction = state.player.faction,
                    )
                }
                selectedMission != null -> {
                    MissionFocusContent(
                        state = uiState,
                        mission = selectedMission,
                        now = now,
                        accent = accent,
                        onRecall = {
                            callbacks.runAction(null) { game.cancelMission(selectedMission.missionId) }
                        },
                        onBoost = {
                            callbacks.onCollectMission(selectedMission.missionId)
                        },
                        onReturnToSystem = callbacks.onClearSelection,
                        activeSystemId = drawerState.activeSystemId,
                    )
                }
                selectedStationedPlanet != null -> {
                    val stationedSystemName = state.system(selectedStationedPlanet.systemId)?.name
                        ?: selectedStationedPlanet.systemId
                    val stationedFlagship = FleetLoadout.resolveFlagship(
                        selectedStationedPlanet.stationedFleet,
                        drawerState.flagshipPlans[selectedStationedPlanet.id],
                    )
                    val stationedLoad = stationedFlagship?.let { carrier ->
                        state.flagshipLoads.firstOrNull {
                            it.planetId == selectedStationedPlanet.id && it.flagship.id == carrier.id
                        }
                    }
                    StationedFleetFocusContent(
                        planet = selectedStationedPlanet,
                        systemName = stationedSystemName,
                        flagship = stationedFlagship,
                        accent = accent,
                        flagshipName = stationedFlagship?.let {
                            FlagshipNames.nameOf(
                                state.player,
                                selectedStationedPlanet.id,
                                it,
                            )
                        }.orEmpty(),
                        onRequestRenameFlagship = {
                            if (stationedFlagship != null) {
                                val currentName = FlagshipNames.nameOf(
                                    state.player,
                                    selectedStationedPlanet.id,
                                    stationedFlagship,
                                ).ifBlank { FlagshipNames.DEFAULT }
                                callbacks.onRequestRenameFlagship(
                                    FlagshipNames.key(selectedStationedPlanet.id, stationedFlagship) to currentName,
                                )
                            }
                        },
                        onUpgradeFlagship = {
                            if (stationedFlagship != null) {
                                callbacks.runAction(null) {
                                    game.upgradeFlagship(
                                        selectedStationedPlanet.id,
                                        stationedFlagship,
                                    )
                                }
                            }
                        },
                        flagshipCondition = stationedFlagship?.let {
                            FlagshipConditions.of(
                                state.player,
                                selectedStationedPlanet.id,
                                it,
                            )
                        },
                        flagshipRepairCost = stationedFlagship?.let {
                            state.balanceConfig.flagshipRepair.cost(it.tier)
                        } ?: Resources(),
                        now = now,
                        onRepairFlagship = {
                            if (stationedFlagship != null) {
                                callbacks.runAction(null) {
                                    game.repairFlagship(
                                        selectedStationedPlanet.id,
                                        stationedFlagship,
                                    )
                                }
                            }
                        },
                        voidCores = state.player.voidCores,
                        speedupRules = balanceConfig.speedup,
                        onSpeedUpFlagshipRepair = {
                            if (stationedFlagship != null) {
                                callbacks.runAction(null) {
                                    game.speedUpFlagshipRepair(
                                        selectedStationedPlanet.id,
                                        stationedFlagship,
                                    )
                                }
                            }
                        },
                        // [V62e-7a] Карточка с карты системы работает с тем же
                        // ангаром, что и вкладка `БАЗА → ФЛОТ`: без этих
                        // колбэков эскорт выглядел сброшенным.
                        flagshipEscort = stationedLoad?.escorts.orEmpty(),
                        onTransferEscort = { ship, delta ->
                            stationedFlagship?.let { carrier ->
                                callbacks.runAction(null) {
                                    game.transferFlagshipEscort(
                                        selectedStationedPlanet.id,
                                        carrier,
                                        ship,
                                        delta,
                                    )
                                }
                            }
                        },
                        onLoadEscortAuto = {
                            stationedFlagship?.let { carrier ->
                                val hangar = stationedLoad?.escorts.orEmpty()
                                var free = (FlagshipHangar.capacitySlots(carrier.tier) -
                                    FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                                val available = FleetLoadout.combatShips(
                                    selectedStationedPlanet.stationedFleet,
                                ).filterKeys {
                                    it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO
                                }
                                val load = linkedMapOf<ShipType, Int>()
                                available.keys
                                    .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                    .forEach { ship ->
                                        val slotCost = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                        val fits = minOf(available[ship] ?: 0, free / slotCost)
                                        if (fits > 0) {
                                            load[ship] = fits
                                            free -= fits * slotCost
                                        }
                                    }
                                if (load.isNotEmpty()) {
                                    callbacks.runAction(null) {
                                        game.loadFlagship(
                                            selectedStationedPlanet.id,
                                            carrier,
                                            load,
                                        )
                                    }
                                }
                            }
                        },
                        onUnloadEscortAll = {
                            stationedFlagship?.let { carrier ->
                                callbacks.runAction(null) {
                                    game.unloadFlagship(
                                        selectedStationedPlanet.id,
                                        carrier,
                                    )
                                }
                            }
                        },
                        showRelocateAction = true,
                        relocateTargets = ownedPlanets,
                        onRelocateFlagship = { targetId ->
                            if (stationedFlagship != null) {
                                callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                    val relocateName = FlagshipNames.nameOf(
                                        state.player,
                                        selectedStationedPlanet.id,
                                        stationedFlagship,
                                    )
                                    game.launchFleet(
                                        LaunchFleetRequest(
                                            originPlanetId = selectedStationedPlanet.id,
                                            targetPlanetId = targetId,
                                            missionType = MissionType.DEPLOY,
                                            ships = mapOf(stationedFlagship to 1),
                                            troops = stationedLoad?.troops.orEmpty(),
                                        ),
                                    )
                                    game.renameFlagship(
                                        FlagshipNames.key(targetId, stationedFlagship),
                                        relocateName,
                                    )
                                }
                            }
                        },
                        onOpenFleetTroops = callbacks.onOpenFleetTroops,
                        onOpenPlanet = { callbacks.onOpenStationedPlanet(selectedStationedPlanet) },
                        onReturnToSystem = callbacks.onClearSelection,
                    )
                }
                remotePlanet != null -> {
                    RemotePlanetActionContent(
                        state = state,
                        originPlanet = ownPlanet,
                        originOptions = ownedPlanets,
                        targetPlanet = remotePlanet,
                        accent = accent,
                        twoColumns = spec.drawerTwoColumns,
                        troopPlans = drawerState.troopPlans,
                        onTroopPlanChange = callbacks.onTroopPlanChange,
                        flagships = drawerState.flagshipPlans,
                        onFlagshipChange = callbacks.onFlagshipPlanChange,
                        templates = state.player.flagshipTemplates,
                        onApplyTemplate = { planetId, flagship, template ->
                            callbacks.runAction(null) { game.applyFlagshipTemplate(template.id, planetId, flagship) }
                        },
                        onSaveTemplate = { name, troops ->
                            callbacks.runAction(null) { game.saveFlagshipTemplate(name, troops, emptyMap()) }
                        },
                        onLaunchMission = { origin, missionType, ships, troops, cargo ->
                            callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                // [V40-03] Эскорт флагмана лежит в ангаре
                                // (`flagshipLoads`), а не на орбите:
                                // перед вылетом возвращаем его на планету.
                                ships.keys
                                    .firstOrNull { it.hull == ShipClass.CARRIER }
                                    ?.let { carrier ->
                                        val load = state.flagshipLoads.firstOrNull {
                                            it.planetId == origin.id && it.flagship.id == carrier.id
                                        }
                                        if (load != null && load.escorts.isNotEmpty()) {
                                            game.unloadFlagship(origin.id, carrier)
                                        }
                                    }
                                game.launchFleet(
                                    LaunchFleetRequest(
                                        originPlanetId = origin.id,
                                        targetPlanetId = remotePlanet.id,
                                        missionType = missionType,
                                        ships = ships,
                                        troops = troops,
                                        cargo = cargo,
                                    ),
                                )
                                callbacks.onClearRemotePlanet()
                            }
                        },
                        onClose = {
                            if (drawerState.scale == MapScale.SYSTEM && drawerState.selectedRemotePlanetId != null) {
                                callbacks.onClosePlanetFocus()
                            } else {
                                callbacks.onClearRemotePlanet()
                            }
                        },
                        initialTabIndex = drawerState.remoteStartTab,
                        onOpenShipyard = callbacks.onOpenShipyardFor,
                        onOpenFleet = callbacks.onOpenFleetTroops,
                        onSwitchTarget = callbacks.onSwitchPlanet,
                        now = now,
                        onQuickScout = { origin, scoutShips ->
                            callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                game.launchFleet(
                                    LaunchFleetRequest(
                                        originPlanetId = origin.id,
                                        targetPlanetId = remotePlanet.id,
                                        missionType = MissionType.SPY,
                                        ships = scoutShips,
                                        troops = emptyMap(),
                                        cargo = Resources(),
                                    ),
                                )
                            }
                        },
                        onReconNotice = { message -> reconToast = message },
                        onFocusAnomaly = callbacks.onFocusAnomaly?.let { focus ->
                            { anomaly -> focus(anomaly.id) }
                        },
                        onUnloadOneFromFlagship = { planetId, carrier, ship ->
                            callbacks.runAction(null) {
                                game.transferFlagshipEscort(planetId, carrier, ship, delta = -1)
                            }
                        },
                        onRelocateCarrier = { originId, targetId, carrier ->
                            val load = state.flagshipLoads.firstOrNull {
                                it.planetId == originId && it.flagship.id == carrier.id
                            }
                            callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                val relocateName = FlagshipNames.nameOf(
                                    state.player,
                                    originId,
                                    carrier,
                                )
                                game.launchFleet(
                                    LaunchFleetRequest(
                                        originPlanetId = originId,
                                        targetPlanetId = targetId,
                                        missionType = MissionType.DEPLOY,
                                        ships = mapOf(carrier to 1),
                                        troops = load?.troops.orEmpty(),
                                    ),
                                )
                                game.renameFlagship(
                                    FlagshipNames.key(targetId, carrier),
                                    relocateName,
                                )
                            }
                        },
                    )
                }
                selectedAnomaly != null -> {
                    AnomalyActionContent(
                        state = state,
                        originPlanet = ownPlanet,
                        originOptions = ownedPlanets,
                        anomaly = selectedAnomaly,
                        now = now,
                        accent = accent,
                        flagships = drawerState.flagshipPlans,
                        onFlagshipChange = callbacks.onFlagshipPlanChange,
                        onRaid = { origin, ships ->
                            callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                // [V40-03] Эскорт флагмана из ангара
                                // возвращается на планету перед вылетом
                                // на боевой сигнал.
                                ships.keys
                                    .firstOrNull { it.hull == ShipClass.CARRIER }
                                    ?.let { carrier ->
                                        val load = state.flagshipLoads.firstOrNull {
                                            it.planetId == origin.id && it.flagship.id == carrier.id
                                        }
                                        if (load != null && load.escorts.isNotEmpty()) {
                                            game.unloadFlagship(origin.id, carrier)
                                        }
                                    }
                                game.raidAnomaly(
                                    RaidAnomalyRequest(
                                        originPlanetId = origin.id,
                                        anomalyId = selectedAnomaly.id,
                                        ships = ships,
                                    ),
                                )
                                callbacks.onClearAnomaly()
                            }
                        },
                        onClose = callbacks.onClearAnomaly,
                        onFocusMission = callbacks.onFocusMission,
                        onOpenShipyard = callbacks.onOpenShipyardFor,
                        onOpenFleet = callbacks.onOpenFleetTroops,
                        onOpenFlagshipComposition = callbacks.onOpenFleetFlagship?.let { open ->
                            { origin, ship -> open(origin.id, ship) }
                        },
                        onAutoLoadFlagshipEscort = { originId, carrier ->
                            val origin = state.planet(originId) ?: return@AnomalyActionContent
                            val load = state.flagshipLoads.firstOrNull {
                                it.planetId == originId && it.flagship.id == carrier.id
                            }
                            val hangar = load?.escorts.orEmpty()
                            var free = (FlagshipHangar.capacitySlots(carrier.tier) -
                                FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                            val available = FleetLoadout.combatShips(origin.stationedFleet)
                                .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
                            val toLoad = linkedMapOf<ShipType, Int>()
                            available.keys
                                .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                .forEach { ship ->
                                    val slotCost = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                    val fits = minOf(available[ship] ?: 0, free / slotCost)
                                    if (fits > 0) {
                                        toLoad[ship] = fits
                                        free -= fits * slotCost
                                    }
                                }
                            if (toLoad.isNotEmpty()) {
                                callbacks.runAction(null) { game.loadFlagship(originId, carrier, toLoad) }
                            }
                        },
                        onUnloadOneFromFlagship = { planetId, carrier, ship ->
                            callbacks.runAction(null) {
                                game.transferFlagshipEscort(planetId, carrier, ship, delta = -1)
                            }
                        },
                    )
                }
                selectedCitadel != null -> {
                    CitadelActionContent(
                        state = state,
                        citadel = selectedCitadel,
                        now = now,
                        accent = accent,
                        onAttack = { planet, chosenShips ->
                            if (chosenShips.isNotEmpty()) {
                                callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                    game.attackPirateCitadel(
                                        originPlanetId = planet.id,
                                        citadelId = selectedCitadel.id,
                                        ships = chosenShips,
                                    )
                                }
                                callbacks.onClearCitadel()
                            }
                        },
                        onClose = callbacks.onClearCitadel,
                    )
                }
                drawerState.planetPanelOpen -> {
                    val lastBattle = state.battleReports.lastOrNull()
                    val planetRaid = state.activeRaids
                        .filter { it.targetPlanetId == ownPlanet.id && it.arrivesAt > now }
                        .minByOrNull { it.arrivesAt }
                    PlanetActionContent(
                        planet = ownPlanet,
                        faction = state.player.faction,
                        now = now,
                        lastBattleId = lastBattle?.battleId,
                        accent = accent,
                        onOpenReplay = { battleId ->
                            val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                            if (rep != null) {
                                callbacks.onOpenBattleSummary(rep)
                            }
                        },
                        localResources = ownPlanet.resources,
                        onOpenBase = if (drawerState.scale == MapScale.SYSTEM) {
                            { callbacks.onOpenBaseFor(ownPlanet.id) }
                        } else {
                            null
                        },
                        onOpenFleetTroops = callbacks.onOpenFleetTroops,
                        onRequestTransport = { callbacks.onRequestTransportFor(ownPlanet.id) },
                        onRepairAll = {
                            callbacks.runAction(null) { game.repairAllBuildings(ownPlanet.id) }
                        },
                        onRepairSlot = { slotId ->
                            callbacks.runAction(null) { game.repairBuilding(ownPlanet.id, slotId) }
                        },
                        balanceConfig = balanceConfig,
                        incomingRaid = planetRaid,
                        raidScannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id),
                        techTree = state.techTree,
                        warpBeacon = state.warpBeacons[ownPlanet.systemId],
                        warpBeaconRules = balanceConfig.warpBeacons,
                        onBuildWarpBeacon = {
                            callbacks.runAction(TacticalSound.BUILD_START) { game.buildWarpBeacon(ownPlanet.id) }
                        },
                        onRepairWarpBeacon = {
                            callbacks.runAction(TacticalSound.BUILD_START) { game.repairWarpBeacon(ownPlanet.id) }
                        },
                    )
                }
            }
        }
        BusyQueueConfirmOverlay(
            pending = pendingBusyStart,
            state = state,
            now = now,
            balanceConfig = balanceConfig,
            onDismiss = { pendingBusyStart = null },
            onConfirm = { confirmBusyStart(it) },
            notice = busyQueueNotice,
        )
        shipyardToast?.let { message ->
            VisorToast(
                message = message,
                tone = VisorColors.AccentHighlight,
                prefix = "ВЕРФЬ",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .zIndex(22f),
            )
        }
        troopToast?.let { message ->
            VisorToast(
                message = message,
                tone = VisorColors.AccentHighlight,
                prefix = "КАЗАРМЫ",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .zIndex(22f),
            )
        }
        reconToast?.let { message ->
            VisorToast(
                message = message,
                tone = VisorColors.AccentHighlight,
                prefix = "РАЗВЕДКА",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .zIndex(22f),
            )
        }
    }
}

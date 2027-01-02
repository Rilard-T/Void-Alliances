package com.voidalliances.app.ui

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudScaleScope
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.HudTunerOverlay
import com.voidalliances.core.balance.SimulationSpeed
import com.voidalliances.core.economy.commanderProfile
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameState
import com.voidalliances.core.raid.RookieShield

/**
 * Верхние слои [VoidAlliancesApp] внутри корневого `Box`:
 * тосты (`42f`), выдвижная шторка (`14f..15f`), плашка боя (`22f`), Split-панель БАЗЫ,
 * модальный слой [AppModalHost] (`40f`), [ThermalMonitorHost] (`95f`), [HudTunerOverlay] (`100f`)
 * и сплэш [KeyArtSplashOverlay] (`90f`, объявляется последним ради приоритета его `BackHandler`).
 */
@Composable
internal fun BoxScope.VoidAlliancesOverlays(
    appState: VoidAlliancesAppState,
    state: GameState,
    frame: VoidAlliancesFrame,
) {
    val accent = StarlightVisorPalette.accent
    val balanceConfig = state.balanceConfig
    val safeTopBelowBar = frame.hudInsets.safeTopBelowBar
    val ownPlanet = frame.ownPlanet
    val highestHq = frame.ownedPlanets.maxOfOrNull { it.hqLevel } ?: 0
    val empireFlagshipCount = remember(state) { FleetLoadout.empireFlagshipCount(state) }
    // Глобальный лимит носителей на профиль: по ШТАБУ и технологии флота.
    val flagshipLimit = remember(state, balanceConfig.flagshipLimit) {
        FleetLoadout.empireFlagshipLimit(state, balanceConfig.flagshipLimit)
    }
    // Тумблер щита новичка в профиле: доступен, пока щит ещё может
    // действовать, и показывает ручное снятие из PlayerProfile.
    val rookieShield = RookieShield.toggleState(
        playerCreatedAt = state.player.createdAt,
        now = frame.now,
        hqLevel = highestHq,
        disabledManually = state.player.rookieShieldDisabledManually,
        rules = balanceConfig.rookie,
    )
    // Сводка бонусов и колоний считается по тем же формулам, что и на сервере.
    val commander = remember(state, balanceConfig) { state.commanderProfile(balanceConfig) }
    val debugBasePlanet = appState.debugPlanetId?.let { state.planet(it) } ?: ownPlanet
    val speedLabel = SimulationSpeed.labelFor(state.timeScale)

    // --- Тосты ошибок: капсула с подложкой вне зоны «ОПЕРАЦИИ» -------
    // [V62d-4] На БАЗЕ нехватка ресурсов уже показана красным в правой
    // панели: не дублируем её плашкой поверх 3D-планеты.
    val hideBaseResourceToast = appState.scale == MapScale.BASE &&
        appState.error.orEmpty().contains("Не хватает ресурс", ignoreCase = true)
    val activeError = appState.error?.takeUnless { hideBaseResourceToast }
    val activeNotice = appState.notice
    AnimatedVisibility(
        visible = activeError != null || activeNotice != null,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(200)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 62.dp)
            // [V27-13/V71a] Тост ошибок и выгрузки трофеев строго выше модального слоя (40f)
            // и баннера «БОЙ ЗАВЕРШЁН» (22f), и вынесен в нижнюю зону над доком.
            .zIndex(42f),
    ) {
        if (activeError != null) {
            VisorToast(
                message = activeError,
                tone = VisorColors.Danger,
                prefix = "ОШИБКА",
            )
        } else if (activeNotice != null) {
            // [V70b/V71a] Тост выгрузки трофеев получает явный акцент «ТРОФЕИ»,
            // остальные информационные уведомления идут спокойным акцентом без «ОШИБКА · ».
            val isTrophyDelivery = activeNotice.startsWith("Трофеи выгружены")
            val noticeTone = if (isTrophyDelivery || activeNotice.contains("+")) {
                VisorColors.Gas
            } else {
                VisorColors.AccentPrimary
            }
            VisorToast(
                message = activeNotice,
                tone = noticeTone,
                prefix = if (isTrophyDelivery) "ТРОФЕИ" else "",
            )
        }
    }

    // --- 3. Выдвижная шторка действий (zIndex 14f..15f) ---
    // [V9-06] Когда правый ActionDrawer закрыт, контейнер полностью исключается
    // из композиции и hit-test, чтобы правая часть экрана скроллила 3D-сцену.
    if (frame.drawerOpen && ownPlanet != null) {
        AppActionDrawerHost(
            drawerState = AppActionDrawerState(
                game = appState.game,
                state = state,
                uiState = frame.uiState,
                ownPlanet = ownPlanet,
                accent = accent,
                now = frame.now,
                scale = appState.scale,
                drawerOpen = frame.drawerOpen,
                focusedPlanetId = frame.focusedPlanetId,
                pendingRemoteExitId = appState.pendingRemoteExitId,
                safeInsets = frame.safeInsets,
                safeTopBelowBar = safeTopBelowBar,
                hudTunerConfig = appState.hudTunerConfig,
                selectedSlotId = appState.selectedSlotId,
                selectedRemotePlanet = frame.selectedRemotePlanet,
                selectedRemotePlanetId = appState.selectedRemotePlanetId,
                approachPlanetId = appState.approachPlanetId,
                selectedAnomalyId = appState.selectedAnomalyId,
                selectedCitadelId = appState.selectedCitadelId,
                selectedMissionId = appState.selectedMissionId,
                selectedStationedFleetPlanetId = appState.selectedStationedFleetPlanetId,
                planetPanelOpen = appState.planetPanelOpen,
                remoteStartTab = appState.remoteStartTab,
                troopPlans = appState.troopPlans,
                flagshipPlans = appState.flagshipPlans,
                empireFlagshipCount = empireFlagshipCount,
                flagshipLimit = flagshipLimit,
                balanceConfig = balanceConfig,
                activeSystemId = frame.activeSystemId,
            ),
            callbacks = AppActionDrawerCallbacks(
                runAction = { sound, block -> appState.run(sound, block) },
                onClearSelection = { appState.clearSelection() },
                onClosePlanetFocus = { appState.closePlanetFocus() },
                onResetSystemCamera = { appState.systemResetToken++ },
                onClearError = { appState.error = null },
                onCollectMission = { mid -> appState.collectMissionSafely(mid) },
                onRequestRenameFlagship = { target -> appState.orbitFlagshipRenameTarget = target },
                onOpenFleetTroops = {
                    appState.clearSelection()
                    appState.showFleetTroops = true
                },
                onRequestTransportFor = { planetId ->
                    appState.clearSelection()
                    appState.cargoRunTargetId = planetId
                    appState.fleetTabRequest = 1
                    appState.showFleetTroops = true
                },
                onSwitchPlanet = { planet -> appState.onPlanetFromMap(planet) },
                onOpenStationedPlanet = { planet ->
                    appState.clearSelection()
                    appState.selectedPlanetId = planet.id
                    appState.selectedSystemId = planet.systemId
                    appState.planetPanelOpen = true
                },
                onTroopPlanChange = { planetId, plan ->
                    if (plan.isEmpty()) {
                        appState.troopPlans = appState.troopPlans - planetId
                    } else if (appState.troopPlans[planetId] != plan) {
                        appState.troopPlans = appState.troopPlans + (planetId to plan)
                    }
                },
                onFlagshipPlanChange = { planetId, ship ->
                    if (appState.flagshipPlans[planetId] != ship) {
                        appState.flagshipPlans = appState.flagshipPlans + (planetId to ship)
                    }
                },
                onClearRemotePlanet = { appState.selectedRemotePlanetId = null },
                onOpenShipyardFor = { originId ->
                    appState.clearSelection()
                    appState.openBaseFor(originId)
                    appState.baseTab = BasePlanetTab.BUILDINGS
                },
                onClearAnomaly = { appState.selectedAnomalyId = null },
                onClearCitadel = { appState.selectedCitadelId = null },
                onOpenBattleSummary = { rep -> appState.battleSummaryReport = rep },
                onOpenBaseFor = { planetId -> appState.openBaseFor(planetId) },
                // [V65h-2] Вариант B: из карточки вылета открываем ФЛОТ → ФЛАГМАНЫ
                // на выбранном флагмане; выбор аномалии сохраняется — закрытие вернёт назад.
                onOpenFleetFlagship = { originId, ship ->
                    appState.fleetFlagshipFocusKey = FlagshipNames.key(originId, ship)
                    appState.fleetTabRequest = 0
                    appState.cargoRunTargetId = null
                    appState.showFleetTroops = true
                },
                onFocusAnomaly = { anomalyId ->
                    appState.clearSelection()
                    appState.selectedAnomalyId = anomalyId
                },
                onFocusMission = { missionId -> appState.focusMissionFromOps(missionId) },
            ),
        )
    }

    // [V63e/V63g] Единая заметная стеклянная плашка «БОЙ ЗАВЕРШЁН · ОТКРЫТЬ ОТЧЁТ →»
    // по центру сверху (под полосой ресурсов) на гарантированные 10 сек видимого показа.
    appState.battleBannerReport?.let { latestReport ->
        if (frame.battleBannerVisible) {
            BattleBannerOverlay(
                report = latestReport,
                localPlayerId = state.player.id,
                onOpenReport = {
                    appState.markBattleReportDismissed(latestReport.battleId)
                    appState.pendingBattleSummary = null
                    appState.battleSummaryReport = null
                    appState.activeReplay = latestReport.toReplay()
                },
                onDismiss = {
                    appState.markBattleReportDismissed(latestReport.battleId)
                    appState.pendingBattleSummary = null
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = safeTopBelowBar + 6.dp)
                    .zIndex(22f),
            )
        }
    }

    // --- 3a. [17a] Split-экран БАЗЫ: закреплённая правая панель колонии ---
    // Панель живёт независимо от `drawerOpen`: слот и ИНФО открываются
    // прямо здесь и не закрывают 3D-сферу слева.
    if (appState.visorVisible && ownPlanet != null && appState.scale == MapScale.BASE) {
        BaseSplitPanelOverlay(
            panelState = BaseSplitPanelState(
                game = appState.game,
                state = state,
                ownPlanet = ownPlanet,
                ownedPlanets = frame.ownedPlanets,
                ownedPlanetIds = frame.ownedPlanetIds,
                accent = accent,
                now = frame.now,
                hudScalePercent = appState.hudScalePercent,
                hudTunerConfig = appState.hudTunerConfig,
                safeTopBelowBar = safeTopBelowBar,
                basePanelVisible = appState.basePanelVisible,
                baseTab = appState.baseTab,
                selectedSlotId = appState.selectedSlotId,
                flagshipPlans = appState.flagshipPlans,
                empireFlagshipCount = empireFlagshipCount,
                flagshipLimit = flagshipLimit,
                balanceConfig = balanceConfig,
            ),
            callbacks = BaseSplitPanelCallbacks(
                runAction = { sound, block -> appState.run(sound, block) },
                onTabSelect = { appState.baseTab = it },
                onSlotSelect = { appState.selectedSlotId = it },
                onOpenBaseFor = { planetId -> appState.openBaseFor(planetId) },
                onOpenEmpireOverview = { appState.showEmpireOverview = true },
                onLeaveBaseForSystem = {
                    appState.clearSelection()
                    appState.leaveBaseForSystem()
                },
                onOpenFleetTroops = {
                    appState.clearSelection()
                    appState.showFleetTroops = true
                },
                onOpenFleetRelocate = {
                    appState.clearSelection()
                    appState.fleetTabRequest = 0
                    appState.cargoRunTargetId = null
                    appState.showFleetTroops = true
                },
                onOpenFleetTransport = {
                    appState.clearSelection()
                    appState.fleetTabRequest = 1
                    appState.cargoRunTargetId = null
                    appState.showFleetTroops = true
                },
                onRequestRenameFlagship = { target -> appState.orbitFlagshipRenameTarget = target },
                onOpenBattleSummary = { rep -> appState.battleSummaryReport = rep },
                onClearError = { appState.error = null },
            ),
        )
    }

    // --- 4. Единый верхний модальный слой строго поверх всего HUD и шторок (zIndex 40f) ---
    // Сдвиг и масштаб тюнера (`modalOffsetX/Y`, `modalWidthScale/HeightScale`) применяются
    // внутри `VisorModalBackdrop` строго к содержимому окна, чтобы scrim всегда закрывал весь экран.
    if (frame.modalOpen) {
        HudScaleScope(HudScalePrefs.factor(appState.hudScalePercent)) {
            AppModalHost(
                hostState = AppModalHostState(
                    game = appState.game,
                    state = state,
                    scope = appState.scope,
                    accent = accent,
                    now = frame.now,
                    safeInsets = frame.safeInsets,
                    ownPlanet = ownPlanet,
                    selectedPlanetId = appState.selectedPlanetId,
                    commander = commander,
                    rookieShieldAvailable = rookieShield.available,
                    rookieShieldEnabled = rookieShield.active,
                    visorVisible = appState.visorVisible,
                    hudScalePercent = appState.hudScalePercent,
                    debugPlanetName = debugBasePlanet?.name ?: "-",
                    debugBiomeName = (appState.debugBiomeOverride ?: debugBasePlanet?.biome)?.name ?: "-",
                    speedLabel = speedLabel,
                    galaxyDemoEnabled = appState.galaxyDemoEnabled,
                    hudChromeV41 = appState.hudChromeV41,
                    hudTunerEnabled = appState.hudTunerEnabled,
                    showExitConfirm = appState.showExitConfirm,
                    showAdminPanel = appState.showAdminPanel,
                    showProfile = appState.showProfile,
                    showCosmetics = appState.showCosmetics,
                    showSettings = appState.showSettings,
                    battleSummaryReport = appState.battleSummaryReport,
                    activeReplay = appState.activeReplay,
                    showAlliance = appState.showAlliance,
                    allianceNameInput = appState.allianceNameInput,
                    allianceTagInput = appState.allianceTagInput,
                    allianceMessageInput = appState.allianceMessageInput,
                    showContracts = appState.showContracts,
                    showBaseSlots = appState.showBaseSlots,
                    orbitFlagshipRenameTarget = appState.orbitFlagshipRenameTarget,
                    showEmpireOverview = appState.showEmpireOverview,
                    showPrologue = appState.showPrologue,
                    prologueStatus = frame.prologueStatus,
                    showTech = appState.showTech,
                    showFleetTroops = appState.showFleetTroops,
                    troopPlans = appState.troopPlans,
                    flagshipLimit = flagshipLimit,
                    cargoRunTargetId = appState.cargoRunTargetId,
                    fleetTabRequest = appState.fleetTabRequest,
                    fleetFlagshipFocusKey = appState.fleetFlagshipFocusKey,
                    showDebugLog = appState.showDebugLog,
                    showEmpireLog = appState.showEmpireLog,
                    showOfflineSummary = appState.showOfflineSummary,
                ),
                callbacks = AppModalHostCallbacks(
                    runAction = { sound, block -> appState.run(sound, block) },
                    onDismissExitConfirm = { appState.showExitConfirm = false },
                    onExitApp = {
                        appState.showExitConfirm = false
                        (appState.context as? Activity)?.finish()
                    },
                    onDismissAdminPanel = { appState.showAdminPanel = false },
                    onOpenDebugLogFromAdmin = {
                        appState.showAdminPanel = false
                        appState.showDebugLog = true
                    },
                    onToggleGalaxyDemo = { enabled ->
                        appState.galaxyDemoEnabled = enabled
                        if (enabled) {
                            appState.clearSelection()
                            appState.scale = MapScale.GALAXY
                        }
                    },
                    onToggleHudChrome = appState.toggleHudChrome,
                    onToggleHudTunerFromAdmin = { enabled ->
                        appState.toggleHudTuner(enabled)
                        if (enabled) {
                            appState.hudTunerExpandSignal++
                            appState.showAdminPanel = false
                        }
                    },
                    onSelectPlanetFromProfile = { planetId ->
                        val target = state.planet(planetId)
                        if (target != null && target.ownerId == state.player.id) {
                            appState.openBaseFor(target.id)
                        }
                        appState.showProfile = false
                    },
                    onDismissProfile = { appState.showProfile = false },
                    onDismissCosmetics = { appState.showCosmetics = false },
                    onToggleVisor = { appState.visorVisible = !appState.visorVisible },
                    onSelectHudScale = { percent ->
                        appState.hudScalePercent = HudScalePrefs.normalize(percent)
                        HudScalePrefs.save(appState.context, appState.hudScalePercent)
                    },
                    onCycleDebugPlanet = {
                        val planets = state.planets
                        if (planets.isNotEmpty()) {
                            val currentId = appState.debugPlanetId ?: ownPlanet?.id
                            val idx = planets.indexOfFirst { it.id == currentId }
                            val next = planets.getOrNull(if (idx < 0) 0 else (idx + 1) % planets.size)
                            appState.debugPlanetId = next?.id
                            appState.debugBiomeOverride = null
                        }
                    },
                    onCycleDebugBiome = {
                        val biomes = Biome.entries
                        val current = appState.debugBiomeOverride ?: debugBasePlanet?.biome ?: Biome.TERRAN
                        val idx = biomes.indexOf(current).coerceAtLeast(0)
                        appState.debugBiomeOverride = biomes[(idx + 1) % biomes.size]
                    },
                    onResetDebug = {
                        appState.debugPlanetId = null
                        appState.debugBiomeOverride = null
                    },
                    onOpenCosmeticsFromSettings = {
                        appState.showSettings = false
                        appState.showCosmetics = true
                    },
                    onOpenAllianceFromSettings = {
                        appState.showSettings = false
                        appState.showAlliance = true
                    },
                    onOpenDevMenuFromSettings = if (BuildConfig.ENABLE_DEV_MENU) {
                        {
                            appState.showSettings = false
                            appState.showAdminPanel = true
                        }
                    } else {
                        null
                    },
                    onCycleSpeed = appState.cycleSimulationSpeed,
                    onRequestExitFromSettings = {
                        appState.showSettings = false
                        appState.showExitConfirm = true
                    },
                    onDismissSettings = { appState.showSettings = false },
                    onDismissBattleSummary = { report ->
                        appState.markBattleReportDismissed(report.battleId)
                        appState.battleSummaryReport = null
                    },
                    onWatchBattleReplay = { report ->
                        appState.markBattleReportDismissed(report.battleId, clearBanner = false)
                        appState.battleSummaryReport = null
                        appState.activeReplay = report.toReplay()
                    },
                    onExitBattleReplay = { replay ->
                        appState.markBattleReportDismissed(replay.report.battleId)
                        appState.activeReplay = null
                        appState.battleSummaryReport = null
                        appState.pendingBattleSummary = null
                    },
                    onAllianceNameChange = { appState.allianceNameInput = it },
                    onAllianceTagChange = { appState.allianceTagInput = it },
                    onAllianceMessageChange = { appState.allianceMessageInput = it },
                    onCloseAlliance = { appState.showAlliance = false },
                    onCloseContracts = { appState.showContracts = false },
                    onCloseBaseSlots = { appState.showBaseSlots = false },
                    onPickBaseSlot = { slotId ->
                        appState.showBaseSlots = false
                        appState.baseTab = BasePlanetTab.BUILDINGS
                        appState.basePanelVisible = true
                        appState.selectedSlotId = slotId
                        appState.planetPanelOpen = false
                        appState.selectedRemotePlanetId = null
                        appState.selectedAnomalyId = null
                        appState.selectedMissionId = null
                        appState.selectedStationedFleetPlanetId = null
                    },
                    onSaveOrbitFlagshipRename = { flagshipKey, newName ->
                        appState.run { appState.game.renameFlagship(flagshipKey, newName) }
                        appState.orbitFlagshipRenameTarget = null
                    },
                    onDismissOrbitFlagshipRename = { appState.orbitFlagshipRenameTarget = null },
                    onSelectColonyFromOverview = { colony ->
                        appState.showEmpireOverview = false
                        appState.openBaseFor(colony.id, instant = true)
                    },
                    onSelectSystemFromOverview = { sys ->
                        appState.showEmpireOverview = false
                        appState.selectedSystemId = sys.id
                        frame.ownedPlanets.firstOrNull { it.systemId == sys.id }?.let {
                            appState.selectedPlanetId = it.id
                        }
                        appState.baseLeaving = false
                        appState.basePanelVisible = false
                        appState.approachPlanetId = null
                        appState.clearSelection()
                        appState.scale = MapScale.SYSTEM
                        appState.systemResetToken++
                    },
                    onCloseEmpireOverview = { appState.showEmpireOverview = false },
                    onDismissPrologue = {
                        appState.showPrologue = false
                        appState.run { appState.game.dismissPrologue() }
                    },
                    onClosePrologue = { appState.showPrologue = false },
                    onOpenBaseForLab = { targetPlanetId ->
                        appState.showTech = false
                        appState.openBaseFor(targetPlanetId, instant = true)
                        appState.baseTab = BasePlanetTab.BUILDINGS
                    },
                    onCloseTech = { appState.showTech = false },
                    onTroopPlansChange = { appState.troopPlans = it },
                    onCloseFleetTroops = { appState.closeFleetTroopsModal() },
                    onCloseDebugLog = { appState.showDebugLog = false },
                    onOpenBattleReportFromLog = { battleId ->
                        val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                        if (rep != null) {
                            appState.showEmpireLog = false
                            appState.activeReplay = rep.toReplay()
                        }
                    },
                    onCloseEmpireLog = { appState.showEmpireLog = false },
                    onDismissOfflineSummary = { appState.showOfflineSummary = false },
                    // [V65h-2] Из `ФЛОТ → ТРАНСПОРТ` открываем Верфь для заказа транспорта.
                    onOpenShipyardFor = { planetId ->
                        appState.closeFleetTroopsModal()
                        appState.openBaseFor(planetId)
                        appState.baseTab = BasePlanetTab.BUILDINGS
                    },
                ),
            )
        }
    }

    // [V67c] Встроенный `Термо / FPS монитор` из DEV MENU (0 нагрузки при выключенном тумблере).
    ThermalMonitorHost(
        suppressed = appState.splashVisible,
        modifier = Modifier.zIndex(95f),
    )

    // [V44b] Тюнер живёт в корневом слое поверх HUD и шторок: он не
    // зависит от `modalOpen`, поэтому чип и панель не исчезают вместе
    // с `DEV MENU`.
    // [A1-fix] На экране сплэша/проверки обновлений панель тюнера не
    // показывается: он появляется только на игровых экранах.
    if (appState.hudTunerEnabled && BuildConfig.ENABLE_DEV_MENU && !appState.splashVisible) {
        HudTunerOverlay(
            config = appState.hudTunerConfig,
            onChange = appState.updateHudTuner,
            onReset = { appState.updateHudTuner(HudTunerConfig.DEFAULT) },
            // [V44e] Выбор элемента тоже разворачивает панель.
            expandSignal = appState.hudTunerExpandSignal + appState.tunerPicker.expandSignal,
            picker = appState.tunerPicker,
            // [V62e-4a] Модалки и шторки важнее инспектора: панель временно скрывается.
            suppressed = frame.overlayOpen,
            modifier = Modifier.zIndex(100f),
        )
    }

    // [V27-10] Сплэш/гейт объявлен последним в корневом `Box`: его
    // `BackHandler` регистрируется после общего, поэтому «Назад» под
    // гейтом обновления ничего не закрывает. Отрисовка — по zIndex 90f.
    KeyArtSplashOverlay(
        modifier = Modifier.zIndex(90f),
        onVisibilityChange = { appState.splashVisible = it },
    )
}

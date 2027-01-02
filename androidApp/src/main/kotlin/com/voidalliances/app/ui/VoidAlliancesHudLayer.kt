package com.voidalliances.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ui.hud.HudChip
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudOverlay
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudTab
import com.voidalliances.app.ui.hud.NavDock
import com.voidalliances.app.ui.hud.PlayerCard
import com.voidalliances.core.balance.SimulationSpeed
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import java.util.Locale

/**
 * Основной адаптивный HUD визора поверх OpenGL-сцены (`zIndex 10f`):
 * кэшированные бейджи/сводки и диспетчеризация по масштабу (`SYSTEM` / `BASE` / `GALAXY` / fallback).
 */
@Composable
internal fun BoxScope.VoidAlliancesHudLayer(
    appState: VoidAlliancesAppState,
    state: GameState,
    frame: VoidAlliancesFrame,
) {
    val accent = StarlightVisorPalette.accent
    val balanceConfig = state.balanceConfig
    val ownedPlanets = frame.ownedPlanets
    val ownedPlanetIds = frame.ownedPlanetIds
    val ownPlanet = frame.ownPlanet
    val highestHq = ownedPlanets.maxOfOrNull { it.hqLevel } ?: 0
    val speedLabel = SimulationSpeed.labelFor(state.timeScale)
    val ownedSystems = remember(state.systems, ownedPlanets) {
        state.systems.filter { sys -> ownedPlanets.any { it.systemId == sys.id } }
    }
    val homeSystemId = ownedPlanets.firstOrNull()?.systemId ?: state.systems.firstOrNull()?.id
    val raidAlertTimeBucket = if (state.activeRaids.isEmpty()) 0L else frame.now / 1_000L
    val empireAlertLevel = remember(ownedPlanets, state.activeRaids, raidAlertTimeBucket) {
        computeEmpireAlertLevel(ownedPlanets, ownedPlanetIds, state.activeRaids, frame.now)
    }
    val productionTooltipText = remember(
        appState.scale,
        ownPlanet,
        ownedPlanets,
        state.player.faction,
        balanceConfig,
        state.techTree,
    ) {
        computeProductionTooltipText(
            appState.scale,
            ownPlanet,
            ownedPlanets,
            state.player.faction,
            balanceConfig,
            state.techTree,
        )
    }
    val unreadEmpireEvents = remember(state.empireEvents, appState.seenEmpireEventIds) {
        state.empireEvents.count {
            !isEmptyOfflineSummaryEvent(it) && it.id !in appState.seenEmpireEventIds
        }
    }
    val hasRaidUnread = remember(state.empireEvents, appState.seenEmpireEventIds) {
        state.empireEvents.any {
            !isEmptyOfflineSummaryEvent(it) &&
                it.id !in appState.seenEmpireEventIds &&
                (
                    it.kind == EmpireEventKind.PIRATE_RAID ||
                        it.kind == EmpireEventKind.PIRATE_RAID_WARNING ||
                        it.kind == EmpireEventKind.AI_RAID ||
                        it.kind == EmpireEventKind.AI_RAID_WARNING
                    )
        }
    }
    val activeSystemName = remember(state.systems, frame.activeSystemId) {
        frame.activeSystemId?.let { state.system(it)?.name } ?: "—"
    }
    val scaleHeaderLabel = remember(
        appState.scale,
        activeSystemName,
        ownPlanet?.name,
        appState.galaxyDemoEnabled,
        state.systems.size,
    ) {
        computeScaleHeaderLabel(
            scale = appState.scale,
            activeSystemName = activeSystemName,
            ownPlanetName = ownPlanet?.name,
            galaxyDemoEnabled = appState.galaxyDemoEnabled,
            systemsCount = state.systems.size,
        )
    }

    val pendingAllianceApps = remember(state.alliances, state.player.id) {
        state.playerAlliance()?.pendingApplications?.size ?: 0
    }
    // [QA-08/V67c] Бейджи разделов верхнего HUD в `remember` (не пересчитываются каждые 500 мс).
    val contractsTimeBucket = state.serverTimestamp / 5_000L
    val availableContracts = remember(state.contracts, state.planets, state.player.id, contractsTimeBucket) {
        computeAvailableContractsCount(state)
    }
    val availableTech = remember(state.techTree, state.planets, state.player.id) {
        computeAvailableTechCount(state)
    }
    // [V41] Живой счётчик карточки `ФЛОТ` в нижнем доке.
    val hudFleetCount = remember(state.fleets, ownedPlanets, state.player.id) {
        computeHudFleetCount(state.fleets, ownedPlanets, state.player.id)
    }

    if (appState.scale == MapScale.SYSTEM) {
        SystemHudSection(
            hudState = SystemHudState(
                game = appState.game,
                state = state,
                accent = accent,
                now = frame.now,
                scale = appState.scale,
                visorVisible = appState.visorVisible,
                hudChromeV41 = appState.hudChromeV41,
                hudScalePercent = appState.hudScalePercent,
                hudTunerConfig = appState.hudTunerConfig,
                hudTopInsetBelowBar = frame.hudInsets.hudTopInsetBelowBar,
                hudBottomInsetAboveOps = frame.hudInsets.hudBottomInsetAboveOps,
                activeSystemId = frame.activeSystemId,
                ownedPlanets = ownedPlanets,
                ownedSystems = ownedSystems,
                ownPlanet = ownPlanet,
                focusedPlanetId = frame.focusedPlanetId,
                pendingRemoteExitId = appState.pendingRemoteExitId,
                planetDepartureActive = appState.planetDepartureActive,
                systemCameraFocus = frame.systemCameraFocus,
                highestHq = highestHq,
                balanceConfig = balanceConfig,
                scaleHeaderLabel = scaleHeaderLabel,
                productionTooltipText = productionTooltipText,
                availableContracts = availableContracts,
                availableTech = availableTech,
                unreadEmpireEvents = unreadEmpireEvents,
                hasRaidUnread = hasRaidUnread,
                pendingAllianceApps = pendingAllianceApps,
                speedLabel = speedLabel,
                hudFleetCount = hudFleetCount,
                hudOpsExpanded = appState.hudOpsExpanded,
                hudOpsCount = appState.hudOpsCount,
                empireAlertLevel = empireAlertLevel,
                modalOpen = frame.modalOpen,
                overlayOpen = frame.overlayOpen,
                drawerOpen = frame.drawerOpen,
                basePanelVisible = appState.basePanelVisible,
                showPrologue = appState.showPrologue,
                prologueStatus = frame.prologueStatus,
            ),
            callbacks = SystemHudCallbacks(
                runAction = { sound, block -> appState.run(sound, block) },
                onShowVisor = { appState.visorVisible = true },
                onNavigateHud = { nextScale ->
                    if (nextScale == MapScale.BASE && ownPlanet != null) {
                        appState.openBaseFor(ownPlanet.id)
                    } else if (nextScale == MapScale.SYSTEM) {
                        if (frame.focusedPlanetId != null ||
                            appState.selectedRemotePlanetId != null ||
                            appState.approachPlanetId != null
                        ) {
                            appState.closePlanetFocus()
                        } else if (
                            appState.selectedAnomalyId != null || appState.selectedCitadelId != null ||
                            appState.selectedMissionId != null || appState.selectedStationedFleetPlanetId != null ||
                            appState.planetPanelOpen
                        ) {
                            appState.clearSelection()
                            appState.systemResetToken++
                        }
                    } else {
                        appState.approachPlanetId = null
                        appState.scale = nextScale
                        appState.clearSelection()
                    }
                },
                onOpenRaidPlanet = { raidPlanet ->
                    appState.clearSelection()
                    appState.selectedPlanetId = raidPlanet.id
                    appState.selectedSystemId = raidPlanet.systemId
                    appState.scale = MapScale.SYSTEM
                    appState.planetPanelOpen = true
                },
                onOpenPrologue = { appState.showPrologue = true },
                onOpenContracts = { appState.showContracts = true },
                onOpenTech = { appState.showTech = true },
                onOpenEmpireLog = {
                    appState.showEmpireLog = true
                    appState.seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                },
                onOpenSettings = { appState.showSettings = true },
                onOpenProfile = { appState.showProfile = true },
                onOpenAlliance = { appState.showAlliance = true },
                onOpenCosmetics = { appState.showCosmetics = true },
                onCycleSpeed = appState.cycleSimulationSpeed,
                onToggleAdminPanel = { appState.showAdminPanel = !appState.showAdminPanel },
                onSelectOwnedSystem = { sys ->
                    appState.selectedSystemId = sys.id
                    ownedPlanets.firstOrNull { it.systemId == sys.id }?.let { appState.selectedPlanetId = it.id }
                    appState.clearSelection()
                    appState.systemResetToken++
                },
                onOpenBeaconPlanet = { planet ->
                    appState.clearSelection()
                    appState.selectedPlanetId = planet.id
                    appState.selectedSystemId = planet.systemId
                    appState.planetPanelOpen = true
                },
                onCollectMission = { mid -> appState.collectMissionSafely(mid) },
                onFocusMission = { mid -> appState.focusMissionFromOps(mid) },
                onOpsExpandedChange = { appState.hudOpsExpanded = it },
                onOpsCountChange = { appState.hudOpsCount = it },
                onOpenFleetTroops = { appState.showFleetTroops = true },
                onOpenEmpireOverview = { appState.showEmpireOverview = true },
                onClosePlanetFocus = { appState.closePlanetFocus() },
            ),
        )
    } else if (appState.scale == MapScale.BASE && ownPlanet != null) {
        val basePlanet = ownPlanet
        BaseHudSection(
            hudState = BaseHudState(
                game = appState.game,
                state = state,
                basePlanet = basePlanet,
                accent = accent,
                now = frame.now,
                visorVisible = appState.visorVisible,
                hudChromeV41 = appState.hudChromeV41,
                hudScalePercent = appState.hudScalePercent,
                hudBottomInsetAboveOps = frame.hudInsets.hudBottomInsetAboveOps,
                scaleHeaderLabel = scaleHeaderLabel,
                productionTooltipText = productionTooltipText,
                availableContracts = availableContracts,
                availableTech = availableTech,
                unreadEmpireEvents = unreadEmpireEvents,
                hasRaidUnread = hasRaidUnread,
                pendingAllianceApps = pendingAllianceApps,
                hudOpsExpanded = appState.hudOpsExpanded,
                hudOpsCount = appState.hudOpsCount,
                empireAlertLevel = empireAlertLevel,
                modalOpen = frame.modalOpen,
                overlayOpen = frame.overlayOpen,
                drawerOpen = frame.drawerOpen,
                basePanelVisible = appState.basePanelVisible,
            ),
            callbacks = BaseHudCallbacks(
                runAction = { sound, block -> appState.run(sound, block) },
                onShowVisor = { appState.visorVisible = true },
                onNavigateHud = { nextScale ->
                    if (nextScale == MapScale.SYSTEM) {
                        appState.selectedSystemId = basePlanet.systemId
                        appState.clearSelection()
                        appState.leaveBaseForSystem()
                    } else {
                        appState.approachPlanetId = null
                        appState.scale = nextScale
                        appState.clearSelection()
                    }
                },
                onOpenContracts = { appState.showContracts = true },
                onOpenTech = { appState.showTech = true },
                onOpenEmpireLog = {
                    appState.showEmpireLog = true
                    appState.seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                },
                onOpenSettings = { appState.showSettings = true },
                onOpenProfile = { appState.showProfile = true },
                onCollectMission = { mid -> appState.collectMissionSafely(mid) },
                onFocusMission = { mid -> appState.focusMissionFromOps(mid) },
                onOpsExpandedChange = { appState.hudOpsExpanded = it },
                onOpsCountChange = { appState.hudOpsCount = it },
                onOpenEmpireOverview = { appState.showEmpireOverview = true },
                onOpenBaseSlots = { appState.showBaseSlots = true },
            ),
        )
    } else if (appState.scale == MapScale.GALAXY) {
        GalaxyHudSection(
            hudState = GalaxyHudState(
                game = appState.game,
                state = state,
                accent = accent,
                now = frame.now,
                scale = appState.scale,
                visorVisible = appState.visorVisible,
                hudChromeV41 = appState.hudChromeV41,
                hudScalePercent = appState.hudScalePercent,
                hudTunerConfig = appState.hudTunerConfig,
                hudTopInsetBelowBar = frame.hudInsets.hudTopInsetBelowBar,
                hudBottomInsetAboveOps = frame.hudInsets.hudBottomInsetAboveOps,
                galaxyMapActions = appState.galaxyMapActions,
                galaxyShowCosmos = appState.galaxyShowCosmos,
                galaxyShowAlliances = appState.galaxyShowAlliances,
                galaxyShowActivity = appState.galaxyShowActivity,
                focusedPlanetId = frame.focusedPlanetId,
                pendingRemoteExitId = appState.pendingRemoteExitId,
                planetDepartureActive = appState.planetDepartureActive,
                highestHq = highestHq,
                balanceConfig = balanceConfig,
                scaleHeaderLabel = scaleHeaderLabel,
                productionTooltipText = productionTooltipText,
                availableContracts = availableContracts,
                availableTech = availableTech,
                unreadEmpireEvents = unreadEmpireEvents,
                hasRaidUnread = hasRaidUnread,
                pendingAllianceApps = pendingAllianceApps,
                hudFleetCount = hudFleetCount,
                hudOpsExpanded = appState.hudOpsExpanded,
                hudOpsCount = appState.hudOpsCount,
                empireAlertLevel = empireAlertLevel,
                modalOpen = frame.modalOpen,
                overlayOpen = frame.overlayOpen,
                drawerOpen = frame.drawerOpen,
                basePanelVisible = appState.basePanelVisible,
                prologueStatus = frame.prologueStatus,
            ),
            callbacks = GalaxyHudCallbacks(
                runAction = { sound, block -> appState.run(sound, block) },
                onShowVisor = { appState.visorVisible = true },
                onNavigateHud = { nextScale ->
                    if (nextScale == MapScale.BASE && ownPlanet != null) {
                        appState.openBaseFor(ownPlanet.id)
                    } else if (nextScale == MapScale.SYSTEM) {
                        val targetSysId = appState.selectedSystemId?.takeIf { sid ->
                            state.systems.any { it.id == sid }
                        } ?: homeSystemId
                        appState.selectedSystemId = targetSysId
                        appState.approachPlanetId = null
                        appState.scale = MapScale.SYSTEM
                        appState.clearSelection()
                    } else {
                        appState.approachPlanetId = null
                        appState.scale = nextScale
                        appState.clearSelection()
                    }
                },
                onSelectGalaxyLayer = { cosmos, alliances, activity ->
                    appState.galaxyShowCosmos = cosmos
                    appState.galaxyShowAlliances = alliances
                    appState.galaxyShowActivity = activity
                },
                onOpenRaidPlanet = { raidPlanet ->
                    appState.clearSelection()
                    appState.selectedPlanetId = raidPlanet.id
                    appState.selectedSystemId = raidPlanet.systemId
                    appState.scale = MapScale.SYSTEM
                    appState.planetPanelOpen = true
                },
                onOpenPrologue = { appState.showPrologue = true },
                onOpenContracts = { appState.showContracts = true },
                onOpenTech = { appState.showTech = true },
                onOpenEmpireLog = {
                    appState.showEmpireLog = true
                    appState.seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                },
                onOpenSettings = { appState.showSettings = true },
                onOpenProfile = { appState.showProfile = true },
                onCollectMission = { mid -> appState.collectMissionSafely(mid) },
                onFocusMission = { mid -> appState.focusMissionFromOps(mid) },
                onOpsExpandedChange = { appState.hudOpsExpanded = it },
                onOpsCountChange = { appState.hudOpsCount = it },
                onOpenFleetTroops = { appState.showFleetTroops = true },
                onOpenSupplyRoutes = {
                    appState.fleetTabRequest = 1
                    appState.showFleetTroops = true
                },
                onOpenEmpireOverview = { appState.showEmpireOverview = true },
                onOpenCitadel = { citadel ->
                    appState.clearSelection()
                    appState.selectedCitadelId = citadel.id
                },
            ),
        )
    } else {
        // [HUD v2.1] Запасной слой: на «Базе» ещё нет своей планеты
        // (`ownPlanet == null`). Он не даёт экрану остаться без органов
        // управления: карточка игрока, кнопка визора и навигация.
        val fallbackDockIcons = mapOf(
            HudTab.GALAXY to HudIcons.NavGalaxy,
            HudTab.SYSTEM to HudIcons.NavSystem,
            HudTab.BASE to HudIcons.NavBase,
        )
        val fallbackSelect: (MapScale) -> Unit = { nextScale ->
            when {
                nextScale == MapScale.BASE && ownPlanet != null -> appState.openBaseFor(ownPlanet.id)
                // Планеты ещё нет — остаёмся на месте.
                nextScale == MapScale.BASE -> Unit
                else -> {
                    appState.approachPlanetId = null
                    appState.scale = nextScale
                    appState.clearSelection()
                }
            }
        }
        HudOverlay(
            modifier = Modifier.fillMaxSize().zIndex(10f),
            userScale = HudScalePrefs.factor(appState.hudScalePercent),
            topStart = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerCard(
                        title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                        subtitle = scaleHeaderLabel,
                        leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                        trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                        onClick = { appState.showProfile = true },
                    )
                }
            },
            topEnd = {
                HudChip(
                    text = "Скрыть визор",
                    compact = true,
                    onClick = { appState.visorVisible = false },
                )
            },
            bottomCenter = {
                NavDock(
                    selected = HudTab.BASE,
                    icons = fallbackDockIcons,
                    onSelect = { tab ->
                        fallbackSelect(
                            when (tab) {
                                HudTab.GALAXY -> MapScale.GALAXY
                                HudTab.SYSTEM -> MapScale.SYSTEM
                                HudTab.BASE -> MapScale.BASE
                            },
                        )
                    },
                )
            },
        )
    }
}

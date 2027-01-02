package com.voidalliances.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.ui.hud.EmpireAlertLevel
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.HudCalmChip
import com.voidalliances.app.ui.hud.HudChip
import com.voidalliances.app.ui.hud.HudChromeAction
import com.voidalliances.app.ui.hud.HudChromeResource
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudFleetCard
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIconButton
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudOverlay
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudTab
import com.voidalliances.app.ui.hud.HudTokens
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.NavDock
import com.voidalliances.app.ui.hud.PlayerCard
import com.voidalliances.app.ui.hud.PrologueHudChip
import com.voidalliances.app.ui.hud.ResourceBar
import com.voidalliances.app.ui.hud.ResourceUi
import com.voidalliances.app.ui.hud.SciFiBottomDock
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.tunerTarget
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tutorial.PrologueTracker
import java.util.Locale

internal data class GalaxyHudState(
    val game: GameApiService,
    val state: GameState,
    val accent: Color,
    val now: Long,
    val scale: MapScale,
    val visorVisible: Boolean,
    val hudChromeV41: Boolean,
    val hudScalePercent: Int,
    val hudTunerConfig: HudTunerConfig,
    val hudTopInsetBelowBar: Dp,
    val hudBottomInsetAboveOps: Dp,
    val galaxyMapActions: GalaxyMapActions,
    val galaxyShowCosmos: Boolean,
    val galaxyShowAlliances: Boolean,
    val galaxyShowActivity: Boolean,
    val focusedPlanetId: String?,
    val pendingRemoteExitId: String?,
    val planetDepartureActive: Boolean,
    val highestHq: Int,
    val balanceConfig: BalanceConfig,
    val scaleHeaderLabel: String,
    val productionTooltipText: String?,
    val availableContracts: Int,
    val availableTech: Int,
    val unreadEmpireEvents: Int,
    val hasRaidUnread: Boolean,
    val pendingAllianceApps: Int,
    val hudFleetCount: String?,
    val hudOpsExpanded: Boolean,
    val hudOpsCount: Int,
    val empireAlertLevel: EmpireAlertLevel,
    val modalOpen: Boolean,
    val overlayOpen: Boolean,
    val drawerOpen: Boolean,
    val basePanelVisible: Boolean,
    val prologueStatus: com.voidalliances.core.tutorial.PrologueTrackerStatus = PrologueTracker.status(state),
)

internal class GalaxyHudCallbacks(
    val runAction: (TacticalSound?, suspend () -> Unit) -> Unit,
    val onShowVisor: () -> Unit,
    val onNavigateHud: (MapScale) -> Unit,
    val onSelectGalaxyLayer: (cosmos: Boolean, alliances: Boolean, activity: Boolean) -> Unit,
    val onOpenRaidPlanet: (Planet) -> Unit,
    val onOpenPrologue: () -> Unit,
    val onOpenContracts: () -> Unit,
    val onOpenTech: () -> Unit,
    val onOpenEmpireLog: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenProfile: () -> Unit,
    val onCollectMission: (String) -> Unit,
    val onFocusMission: (String) -> Unit,
    val onOpsExpandedChange: (Boolean) -> Unit,
    val onOpsCountChange: (Int) -> Unit,
    val onOpenFleetTroops: () -> Unit,
    val onOpenSupplyRoutes: () -> Unit = onOpenFleetTroops,
    val onOpenEmpireOverview: () -> Unit,
    val onOpenCitadel: (PirateCitadel) -> Unit = {},
)

@Composable
internal fun GalaxyHudSection(
    hudState: GalaxyHudState,
    callbacks: GalaxyHudCallbacks,
) {
    val game = hudState.game
    val state = hudState.state
    val accent = hudState.accent
    val now = hudState.now
    val hudResources = remember(state.planets, state.player) {
        state.empireResources()
    }
    val hudDockIcons = remember {
        mapOf(
            HudTab.GALAXY to HudIcons.NavGalaxy,
            HudTab.SYSTEM to HudIcons.NavSystem,
            HudTab.BASE to HudIcons.NavBase,
        )
    }
    val hudAction: @Composable (Int, String?, Color?, () -> Unit) -> Unit =
        { icon, badgeText, badgeColor, action ->
            HudIconButton(
                onClick = action,
                badge = if (badgeText != null) badgeColor else null,
                badgeText = badgeText,
            ) {
                HudGlyph(icon, 24.dp)
            }
        }
    if (!hudState.visorVisible) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .zIndex(10f),
        ) {
            VisorToggle(
                hidden = true,
                accent = accent,
                onToggle = callbacks.onShowVisor,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            NavDock(
                selected = HudTab.GALAXY,
                icons = hudDockIcons,
                onSelect = { tab ->
                    callbacks.onNavigateHud(
                        when (tab) {
                            HudTab.GALAXY -> MapScale.GALAXY
                            HudTab.SYSTEM -> MapScale.SYSTEM
                            HudTab.BASE -> MapScale.BASE
                        },
                    )
                    callbacks.onShowVisor()
                },
                modifier = Modifier.align(Alignment.Center),
            )
        }
    } else if (hudState.hudChromeV41) {
        // [V41a] Новый каркас «Галактика»: верхний бар, нижний док
        // с кнопкой `ДОМ` и карточкой `ФЛОТ`.
        HudOverlay(
            modifier = Modifier.fillMaxSize().zIndex(10f),
            userScale = HudScalePrefs.factor(hudState.hudScalePercent),
            topStart = {
                DisposableEffect(Unit) {
                    onDispose { hudState.galaxyMapActions.topStartHudBoundsPx = null }
                }
                Column(
                    Modifier
                        .padding(top = hudState.hudTopInsetBelowBar)
                        .onGloballyPositioned { coords ->
                            hudState.galaxyMapActions.topStartHudBoundsPx = coords.boundsInRoot()
                        },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!hudState.overlayOpen) {
                        Row(
                            modifier = Modifier
                                .offset(
                                    x = hudState.hudTunerConfig.galaxyTabsOffsetX.dp,
                                    y = (hudState.hudTunerConfig.galaxyTabsTopOffsetDp + hudState.hudTunerConfig.galaxyTabsOffsetY).dp,
                                )
                                .graphicsLayer(
                                    scaleX = hudState.hudTunerConfig.galaxyTabsScale.coerceIn(0.4f, 2.5f),
                                    scaleY = hudState.hudTunerConfig.galaxyTabsScale.coerceIn(0.4f, 2.5f),
                                    transformOrigin = TransformOrigin(0f, 0.5f),
                                )
                                // [A1] Прокрутка вместо сжатия: при `85 / 95%`
                                // вкладки держат натуральную ширину и не
                                // налезают друг на друга.
                                .horizontalScroll(rememberScrollState())
                                .tunerTarget(TunerTarget.GALAXY_TABS),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HudChip(
                                text = "Космос",
                                compact = true,
                                active = hudState.galaxyShowCosmos,
                                onClick = { callbacks.onSelectGalaxyLayer(true, false, false) },
                            )
                            HudChip(
                                text = "Альянсы",
                                compact = true,
                                active = hudState.galaxyShowAlliances,
                                onClick = { callbacks.onSelectGalaxyLayer(false, true, false) },
                            )
                            HudChip(
                                text = "Активность",
                                compact = true,
                                active = hudState.galaxyShowActivity,
                                onClick = { callbacks.onSelectGalaxyLayer(false, false, true) },
                            )
                        }
                        // [V55] Строго один ряд вкладок под `ECHO` (как на Galaxy Map):
                        // 3-й ряд `КОЛОНИИ · N / ИМПЕРИЯ` убран (Империя по `Σ`, Колонии в Поиске).
                    }
                    val citadelActivityKey = run {
                        var acc = 17
                        for (i in state.pirateCitadels.indices) {
                            val c = state.pirateCitadels[i]
                            if (c.discoveredByPlayer && c.isActiveAt(now)) acc = acc * 31 + c.id.hashCode()
                        }
                        acc
                    }
                    val discoveredCitadels = remember(state.pirateCitadels, citadelActivityKey) {
                        if (state.pirateCitadels.isEmpty()) emptyList()
                        else state.pirateCitadels
                            .filter { it.discoveredByPlayer && it.isActiveAt(now) }
                            .sortedBy { it.expiresAtMs }
                    }
                    val activeCargoRouteCount = remember(state.player.cargoAutoRoutes, state.planets) {
                        val planetsById = state.planets.associateBy { it.id }
                        state.player.cargoAutoRoutes.count { route ->
                            if (!route.enabled || route.pausedReason != null) return@count false
                            val fromSys = planetsById[route.fromPlanetId]?.systemId
                            val toSys = planetsById[route.toPlanetId]?.systemId
                            fromSys != null && toSys != null && fromSys != toSys
                        }
                    }
                    val hasControlledTerritories = remember(state.planets, state.player.id) {
                        state.planets.any { it.ownerId == state.player.id || isRealFactionPlanet(it) }
                    }
                    if (!hudState.overlayOpen && (hudState.galaxyShowAlliances || hudState.galaxyShowActivity || hudState.galaxyShowCosmos)) {
                        // [V64e] Компактная легенда под верхними вкладками.
                        GalaxyMapLegend(
                            showAlliances = hudState.galaxyShowAlliances,
                            showActivity = hudState.galaxyShowActivity,
                            flightCount = state.fleets.count { it.ownerId == state.player.id },
                            threatCount = state.activeRaids.count { it.arrivesAt > now } +
                                state.anomalies.count { it.isActiveAt(now) },
                            citadelCount = discoveredCitadels.size,
                            cargoRouteCount = activeCargoRouteCount,
                            skirmishCount = state.aiSkirmishes.size,
                            showCosmos = hudState.galaxyShowCosmos,
                            hasControlledTerritories = hasControlledTerritories,
                            allianceCount = state.alliances.size,
                        )
                    }
                    if (!hudState.overlayOpen && (discoveredCitadels.isNotEmpty() || activeCargoRouteCount > 0)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            discoveredCitadels.firstOrNull()?.let { soonest ->
                                val rem = formatDuration((soonest.expiresAtMs - now).coerceAtLeast(0L))
                                val label = if (discoveredCitadels.size > 1) {
                                    "Цитадели (${discoveredCitadels.size})"
                                } else {
                                    "Цитадель"
                                }
                                HudChip(
                                    text = label,
                                    accent = rem,
                                    badge = HudTokens.BadgeAlert,
                                    compact = true,
                                    onClick = { callbacks.onOpenCitadel(soonest) },
                                )
                            }
                            if (activeCargoRouteCount > 0) {
                                HudChip(
                                    text = "Снабжение · $activeCargoRouteCount",
                                    badge = VisorColors.Gas,
                                    compact = true,
                                    onClick = callbacks.onOpenSupplyRoutes,
                                )
                            }
                        }
                    }
                    val v41Raid = if (state.activeRaids.isEmpty()) {
                        null
                    } else {
                        state.activeRaids
                            .filter { it.arrivesAt > now }
                            .minByOrNull { it.arrivesAt }
                    }
                    if (v41Raid != null) {
                        val raidPlanet = state.planet(v41Raid.targetPlanetId)
                        val raidPlanetName = (raidPlanet?.name ?: v41Raid.targetPlanetId).uppercase(Locale.US)
                        val raidIntel = RaidIntel.report(
                            v41Raid,
                            RaidIntel.empireScannerLevel(state.planets, state.player.id),
                            now,
                            raidPlanet?.name,
                        )
                        val raidPrefix = if (v41Raid.attackerKind == RaidAttackerKind.AI_ALLIANCE) {
                            "Налёт (${raidIntel.attackerLabel.ifBlank { v41Raid.attackerLabel.ifBlank { "ПИРАТЫ" } }})"
                        } else {
                            "Налёт"
                        }
                        HudChip(
                            text = "$raidPrefix · $raidPlanetName · ${raidIntel.threatLabel}",
                            accent = raidIntel.powerLabel,
                            badge = HudTokens.BadgeAlert,
                            compact = true,
                            onClick = {
                                if (raidPlanet != null) {
                                    callbacks.onOpenRaidPlanet(raidPlanet)
                                }
                            },
                        )
                    }
                    val v41Prologue = hudState.prologueStatus
                    // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                    if (state.profileInitialized && v41Prologue.visible &&
                        hudState.focusedPlanetId == null && hudState.pendingRemoteExitId == null &&
                        !hudState.planetDepartureActive
                    ) {
                        val hudDensity = LocalDensity.current
                        val prologueTune = hudState.hudTunerConfig.prologueChip
                        DisposableEffect(Unit) {
                            onDispose { hudState.galaxyMapActions.prologueChipBoundsPx = null }
                        }
                        // [V62a/V63k] Чип `ПРОЛОГ` — заметный акцент при доступной награде или активном шаге.
                        PrologueHudChip(
                            claimedCount = v41Prologue.claimedCount,
                            total = v41Prologue.total,
                            hasClaimable = v41Prologue.hasClaimable,
                            doneCount = v41Prologue.doneCount,
                            tune = prologueTune,
                            onClick = callbacks.onOpenPrologue,
                            animatePulse = !hudState.modalOpen && !hudState.overlayOpen,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                val ox = with(hudDensity) { prologueTune.offsetX.dp.toPx() }
                                val oy = with(hudDensity) { prologueTune.offsetY.dp.toPx() }
                                hudState.galaxyMapActions.prologueChipBoundsPx =
                                    coords.boundsInRoot().translate(ox, oy)
                            },
                            target = TunerTarget.PROLOGUE_CHIP,
                            compact = true,
                        )
                    }
                }
            },
            topCenter = {
                val galMetalText = formatAmount(hudResources.metal)
                val galGasText = formatAmount(hudResources.gas)
                val galCryText = formatAmount(hudResources.crystals)
                val topResources = remember(galMetalText, galGasText, galCryText, state.player.voidCores) {
                    listOf(
                        HudChromeResource(HudAssets.ResMetal, galMetalText, "MTL", untinted = true),
                        HudChromeResource(HudAssets.ResGas, galGasText, "GAS", untinted = true),
                        HudChromeResource(HudAssets.ResCrystal, galCryText, "CRY", untinted = true),
                        HudChromeResource(HudAssets.ResVc, state.player.voidCores.toString(), "VC", HudTokens.BadgeAmber, untinted = true),
                    )
                }
                val topActions = remember(
                    hudState.availableContracts,
                    hudState.availableTech,
                    hudState.unreadEmpireEvents,
                    hudState.hasRaidUnread,
                    callbacks,
                    hudState.galaxyMapActions,
                ) {
                    listOf(
                        HudChromeAction(
                            icon = HudAssets.TopQuest,
                            untinted = true,
                            onClick = callbacks.onOpenContracts,
                            alert = hudState.availableContracts > 0,
                            counter = hudState.availableContracts.takeIf { it > 0 }?.toString(),
                        ),
                        HudChromeAction(
                            icon = HudAssets.TopAtom,
                            untinted = true,
                            onClick = callbacks.onOpenTech,
                            alert = hudState.availableTech > 0,
                            counter = hudState.availableTech.takeIf { it > 0 }?.toString(),
                        ),
                        HudChromeAction(
                            icon = HudAssets.TopLog,
                            untinted = true,
                            onClick = callbacks.onOpenEmpireLog,
                            alert = hudState.unreadEmpireEvents > 0,
                        ),
                        HudChromeAction(
                            icon = HudAssets.TopSearch,
                            untinted = true,
                            onClick = { hudState.galaxyMapActions.openSearch() },
                        ),
                        HudChromeAction(
                            icon = HudAssets.TopBookmark,
                            untinted = true,
                            onClick = { hudState.galaxyMapActions.openBookmarks() },
                        ),
                        HudChromeAction(
                            icon = HudAssets.TopSettings,
                            untinted = true,
                            onClick = callbacks.onOpenSettings,
                            alert = hudState.hasRaidUnread || hudState.unreadEmpireEvents > 0,
                        ),
                    )
                }
                V41HudTopBar(
                    contextLabel = hudState.scaleHeaderLabel,
                    playerTitle = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                    resources = topResources,
                    actions = topActions,
                    profileAlert = hudState.pendingAllianceApps > 0,
                    onProfileClick = callbacks.onOpenProfile,
                    showSigma = true,
                    productionTooltipText = hudState.productionTooltipText,
                )
            },
            bottomStart = {
                Column(
                    Modifier.padding(bottom = hudState.hudBottomInsetAboveOps),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!hudState.overlayOpen) {
                        ActiveOperationsHud(
                            state = state,
                            now = now,
                            accent = accent,
                            onSpeedUpBuilding = { pid, sid -> callbacks.runAction(null) { game.speedUpWithCores(pid, sid) } },
                            onSpeedUpShipOrder = { pid, oid -> callbacks.runAction(null) { game.speedUpShipBuild(pid, oid) } },
                            onSpeedUpTroopOrder = { pid, oid -> callbacks.runAction(null) { game.speedUpTroopBuild(pid, oid) } },
                            onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                callbacks.runAction(null) { game.speedUpOrbitalDefenseBuild(pid, oid) }
                            },
                            onCollectMission = callbacks.onCollectMission,
                            onCancelMission = { mid -> callbacks.runAction(null) { game.cancelMission(mid) } },
                            onFocusMission = callbacks.onFocusMission,
                            contentMaxHeight = 180.dp,
                            forceCollapse = hudState.modalOpen || hudState.overlayOpen,
                            hudStyle = true,
                            anchorBottom = true,
                            showChip = false,
                            expandedOverride = hudState.hudOpsExpanded,
                            onExpandedChange = callbacks.onOpsExpandedChange,
                            onOperationCountChange = callbacks.onOpsCountChange,
                            // [V62d-3] Полная ширина слота: окно ОПЕРАЦИИ
                            // выравнивается влево и не зажато справа.
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            bottomCenter = {
                SciFiBottomDock(
                    selected = HudTab.GALAXY,
                    onSelect = { tab ->
                        callbacks.onNavigateHud(
                            when (tab) {
                                HudTab.GALAXY -> MapScale.GALAXY
                                HudTab.SYSTEM -> MapScale.SYSTEM
                                HudTab.BASE -> MapScale.BASE
                            },
                        )
                        callbacks.onOpsExpandedChange(false)
                    },
                    opsCount = hudState.hudOpsCount,
                    opsExpanded = hudState.hudOpsExpanded,
                    onOpsClick = { callbacks.onOpsExpandedChange(!hudState.hudOpsExpanded) },
                    onHomeClick = { hudState.galaxyMapActions.cycleHome() },
                    homeDirectionDeg = hudState.galaxyMapActions.homeDirectionDeg,
                    onFleetClick = callbacks.onOpenFleetTroops,
                    fleetCount = hudState.hudFleetCount,
                    onEmpireClick = {
                        callbacks.onOpenEmpireOverview()
                        callbacks.onOpsExpandedChange(false)
                    },
                    empireAlertLevel = hudState.empireAlertLevel,
                    hideFleetCard = hudState.drawerOpen,
                    // [V65h-1] Кнопка ИМПЕРИЯ всегда видна в нижнем доке без скрытия при открытой шторке.
                    hideRightWing = false,
                )
            },
        )
    } else {
        HudOverlay(
            modifier = Modifier.fillMaxSize().zIndex(10f),
            userScale = HudScalePrefs.factor(hudState.hudScalePercent),
            topStart = {
                DisposableEffect(Unit) {
                    onDispose { hudState.galaxyMapActions.topStartHudBoundsPx = null }
                }
                Column(
                    Modifier.onGloballyPositioned { coords ->
                        hudState.galaxyMapActions.topStartHudBoundsPx = coords.boundsInRoot()
                    },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayerCard(
                        title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                        subtitle = hudState.scaleHeaderLabel,
                        leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                        trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                        onClick = callbacks.onOpenProfile,
                    )
                    // [V27-06] Чип `ОПЕРАЦИИ · N` — сразу под верхним баром.
                    ActiveOperationsHud(
                        state = state,
                        now = now,
                        accent = accent,
                        onSpeedUpBuilding = { pid, sid -> callbacks.runAction(null) { game.speedUpWithCores(pid, sid) } },
                        onSpeedUpShipOrder = { pid, oid -> callbacks.runAction(null) { game.speedUpShipBuild(pid, oid) } },
                        onSpeedUpTroopOrder = { pid, oid -> callbacks.runAction(null) { game.speedUpTroopBuild(pid, oid) } },
                        onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                            callbacks.runAction(null) { game.speedUpOrbitalDefenseBuild(pid, oid) }
                        },
                        onCollectMission = callbacks.onCollectMission,
                        onCancelMission = { mid -> callbacks.runAction(null) { game.cancelMission(mid) } },
                        onFocusMission = callbacks.onFocusMission,
                        contentMaxHeight = 236.dp,
                        forceCollapse = hudState.modalOpen || hudState.overlayOpen,
                        hudStyle = true,
                    )
                    if (!hudState.overlayOpen) {
                        // [HUD v2.1] Три фильтра-чипа под карточкой игрока.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HudChip(
                                text = "Космос",
                                compact = true,
                                active = hudState.galaxyShowCosmos,
                                onClick = { callbacks.onSelectGalaxyLayer(true, false, false) },
                            )
                            HudChip(
                                text = "Альянсы",
                                compact = true,
                                active = hudState.galaxyShowAlliances,
                                onClick = { callbacks.onSelectGalaxyLayer(false, true, false) },
                            )
                            HudChip(
                                text = "Активность",
                                compact = true,
                                active = hudState.galaxyShowActivity,
                                onClick = { callbacks.onSelectGalaxyLayer(false, false, true) },
                            )
                        }
                        // [V55] Строго один ряд вкладок под `ECHO` (без 3-го ряда `КОЛОНИИ / ИМПЕРИЯ`).
                        if (hudState.galaxyShowAlliances || hudState.galaxyShowActivity) {
                            // [V47] Легенда компактно под верхними вкладками.
                            GalaxyMapLegend(
                                showAlliances = hudState.galaxyShowAlliances,
                                showActivity = hudState.galaxyShowActivity,
                                flightCount = state.fleets.count { it.ownerId == state.player.id },
                                threatCount = state.activeRaids.count { it.arrivesAt > now } +
                                    state.anomalies.count { it.isActiveAt(now) },
                                skirmishCount = state.aiSkirmishes.size,
                            )
                        }
                    }
                    val soonestRaid = if (state.activeRaids.isEmpty()) {
                        null
                    } else {
                        state.activeRaids
                            .filter { it.arrivesAt > now }
                            .minByOrNull { it.arrivesAt }
                    }
                    if (soonestRaid != null) {
                        val raidPlanet = state.planet(soonestRaid.targetPlanetId)
                        val raidPlanetName =
                            (raidPlanet?.name ?: soonestRaid.targetPlanetId).uppercase(Locale.US)
                        val raidIntel = RaidIntel.report(
                            soonestRaid,
                            RaidIntel.empireScannerLevel(state.planets, state.player.id),
                            now,
                            raidPlanet?.name,
                        )
                        val raidPrefix = if (soonestRaid.attackerKind == RaidAttackerKind.AI_ALLIANCE) {
                            "Налёт (${raidIntel.attackerLabel.ifBlank { soonestRaid.attackerLabel.ifBlank { "ПИРАТЫ" } }})"
                        } else {
                            "Налёт"
                        }
                        HudChip(
                            text = "$raidPrefix · $raidPlanetName · ${raidIntel.threatLabel}",
                            accent = raidIntel.powerLabel,
                            badge = HudColors.Alert,
                            compact = true,
                            onClick = {
                                if (raidPlanet != null) {
                                    callbacks.onOpenRaidPlanet(raidPlanet)
                                }
                            },
                        )
                    }
                    val prologueStatus = hudState.prologueStatus
                    // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                    if (state.profileInitialized && prologueStatus.visible &&
                        hudState.focusedPlanetId == null && hudState.pendingRemoteExitId == null &&
                        !hudState.planetDepartureActive
                    ) {
                        val hudDensity = LocalDensity.current
                        val prologueTune = hudState.hudTunerConfig.prologueChip
                        DisposableEffect(Unit) {
                            onDispose { hudState.galaxyMapActions.prologueChipBoundsPx = null }
                        }
                        PrologueHudChip(
                            claimedCount = prologueStatus.claimedCount,
                            total = prologueStatus.total,
                            hasClaimable = prologueStatus.hasClaimable,
                            doneCount = prologueStatus.doneCount,
                            tune = prologueTune,
                            onClick = callbacks.onOpenPrologue,
                            animatePulse = !hudState.modalOpen && !hudState.overlayOpen,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                val ox = with(hudDensity) { prologueTune.offsetX.dp.toPx() }
                                val oy = with(hudDensity) { prologueTune.offsetY.dp.toPx() }
                                hudState.galaxyMapActions.prologueChipBoundsPx =
                                    coords.boundsInRoot().translate(ox, oy)
                            },
                            target = TunerTarget.PROLOGUE_CHIP,
                            compact = true,
                        )
                    }
                }
            },
            topCenter = {
                ResourceBar(
                    sigma = true,
                    items = listOf(
                        ResourceUi(HudIcons.Metal, formatAmount(hudResources.metal), HudColors.TextPrimary),
                        ResourceUi(HudIcons.Fuel, formatAmount(hudResources.gas), HudColors.TextPrimary),
                        ResourceUi(HudIcons.Crystal, formatAmount(hudResources.crystals), HudColors.TextPrimary),
                        ResourceUi(HudIcons.Core, state.player.voidCores.toString(), HudColors.Warning),
                    ),
                )
            },
            topEnd = {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!hudState.overlayOpen) {
                        // [HUD v2.1] Шесть кнопок: задачи, наука, журнал,
                        // поиск, закладки, настройки (красная точка).
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            hudAction(
                                HudIcons.Tasks,
                                hudState.availableContracts.takeIf { it > 0 }?.toString(),
                                HudColors.Warning,
                                callbacks.onOpenContracts,
                            )
                            hudAction(
                                HudIcons.Science,
                                hudState.availableTech.takeIf { it > 0 }?.toString(),
                                HudColors.Warning,
                                callbacks.onOpenTech,
                            )
                            hudAction(
                                HudIcons.Codex,
                                when {
                                    hudState.hasRaidUnread -> "!"
                                    hudState.unreadEmpireEvents > 0 -> hudState.unreadEmpireEvents.toString()
                                    else -> null
                                },
                                if (hudState.hasRaidUnread) HudColors.Alert else HudColors.Warning,
                                callbacks.onOpenEmpireLog,
                            )
                            hudAction(HudIcons.Search, null, null) { hudState.galaxyMapActions.openSearch() }
                            hudAction(HudIcons.Bookmark, null, null) { hudState.galaxyMapActions.openBookmarks() }
                            HudIconButton(
                                onClick = callbacks.onOpenSettings,
                                badge = HudColors.Alert,
                            ) {
                                HudGlyph(HudIcons.Settings, 24.dp)
                            }
                        }
                        if (hudState.highestHq < hudState.balanceConfig.capture.minimumHqLevel) {
                            ProtectorateBadge()
                        }
                    }
                }
            },
            bottomStart = {
                if (!hudState.overlayOpen) {
                    // [HUD v2.1] Единственный экземпляр операций на «Галактике»:
                    // старый нижний слой удалён полностью.
                    // [V27-06] `ОПЕРАЦИИ · N` живёт наверху; здесь
                    // остались только кнопки карты `ДОМ` / `ИМПЕРИЯ`.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // [V53] Внизу слева — только `ДОМ`; колонии и империя
                        // живут компактным рядом под верхними вкладками.
                        val homeDeg = hudState.galaxyMapActions.homeDirectionDeg
                        HudChip(
                            text = "Дом",
                            compact = true,
                            leading = {
                                Box(
                                    Modifier.graphicsLayer {
                                        if (homeDeg != null) rotationZ = homeDeg
                                    },
                                ) {
                                    HudGlyph(HudIcons.HomeArrow, 16.dp, HudColors.Accent)
                                }
                            },
                            onClick = { hudState.galaxyMapActions.cycleHome() },
                        )
                    }
                }
            },
            bottomCenter = {
                NavDock(
                    selected = HudTab.GALAXY,
                    icons = hudDockIcons,
                    onSelect = { tab ->
                        callbacks.onNavigateHud(
                            when (tab) {
                                HudTab.GALAXY -> MapScale.GALAXY
                                HudTab.SYSTEM -> MapScale.SYSTEM
                                HudTab.BASE -> MapScale.BASE
                            },
                        )
                    },
                )
            },
            bottomEnd = {
                if (!hudState.overlayOpen) {
                    HudFleetCard(
                        title = "Флот",
                        icon = HudIcons.Fleet,
                        onClick = callbacks.onOpenFleetTroops,
                    )
                }
            },
        )
    }
}

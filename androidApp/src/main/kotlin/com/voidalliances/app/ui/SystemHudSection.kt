package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.render.SystemCameraFocus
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
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudStatusStrip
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
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tutorial.PrologueTracker
import java.util.Locale

internal data class SystemHudState(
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
    val activeSystemId: String?,
    val ownedPlanets: List<Planet>,
    val ownedSystems: List<StarSystem>,
    val ownPlanet: Planet?,
    val focusedPlanetId: String?,
    val pendingRemoteExitId: String?,
    val planetDepartureActive: Boolean,
    val systemCameraFocus: SystemCameraFocus?,
    val highestHq: Int,
    val balanceConfig: BalanceConfig,
    val scaleHeaderLabel: String,
    val productionTooltipText: String?,
    val availableContracts: Int,
    val availableTech: Int,
    val unreadEmpireEvents: Int,
    val hasRaidUnread: Boolean,
    val pendingAllianceApps: Int,
    val speedLabel: String,
    val hudFleetCount: String?,
    val hudOpsExpanded: Boolean,
    val hudOpsCount: Int,
    val empireAlertLevel: EmpireAlertLevel,
    val modalOpen: Boolean,
    val overlayOpen: Boolean,
    val drawerOpen: Boolean,
    val basePanelVisible: Boolean,
    val showPrologue: Boolean,
    val prologueStatus: com.voidalliances.core.tutorial.PrologueTrackerStatus = PrologueTracker.status(state),
)

internal class SystemHudCallbacks(
    val runAction: (TacticalSound?, suspend () -> Unit) -> Unit,
    val onShowVisor: () -> Unit,
    val onNavigateHud: (MapScale) -> Unit,
    val onOpenRaidPlanet: (Planet) -> Unit,
    val onOpenPrologue: () -> Unit,
    val onOpenContracts: () -> Unit,
    val onOpenTech: () -> Unit,
    val onOpenEmpireLog: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenProfile: () -> Unit,
    val onOpenAlliance: () -> Unit,
    val onOpenCosmetics: () -> Unit,
    val onCycleSpeed: () -> Unit,
    val onToggleAdminPanel: () -> Unit,
    val onSelectOwnedSystem: (StarSystem) -> Unit,
    val onOpenBeaconPlanet: (Planet) -> Unit,
    val onCollectMission: (String) -> Unit,
    val onFocusMission: (String) -> Unit,
    val onOpsExpandedChange: (Boolean) -> Unit,
    val onOpsCountChange: (Int) -> Unit,
    val onOpenFleetTroops: () -> Unit,
    val onOpenEmpireOverview: () -> Unit,
    val onClosePlanetFocus: () -> Unit,
)

@Composable
internal fun SystemHudSection(
    hudState: SystemHudState,
    callbacks: SystemHudCallbacks,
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
                selected = HudTab.SYSTEM,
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
        // [V41a] Новый каркас «Система»: верхний бар и нижний док.
        // Прежний HUD ниже не изменён и включается тумблером в DEV-меню.
        HudOverlay(
            modifier = Modifier.fillMaxSize().zIndex(10f),
            userScale = HudScalePrefs.factor(hudState.hudScalePercent),
            topStart = {
                Column(
                    Modifier.padding(top = hudState.hudTopInsetBelowBar),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val v41Raid = state.activeRaids
                        .filter { it.arrivesAt > now }
                        .minByOrNull { it.arrivesAt }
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
                        // [V62a/V63k] Чип `ПРОЛОГ` — заметный акцент при доступной награде или активном шаге.
                        PrologueHudChip(
                            claimedCount = v41Prologue.claimedCount,
                            total = v41Prologue.total,
                            hasClaimable = v41Prologue.hasClaimable,
                            doneCount = v41Prologue.doneCount,
                            tune = hudState.hudTunerConfig.prologueChip,
                            onClick = callbacks.onOpenPrologue,
                            target = TunerTarget.PROLOGUE_CHIP,
                            animatePulse = !hudState.modalOpen && !hudState.overlayOpen,
                        )
                    }
                }
            },
            topCenter = {
                val sysMetalText = formatAmount(hudResources.metal)
                val sysGasText = formatAmount(hudResources.gas)
                val sysCryText = formatAmount(hudResources.crystals)
                val topResources = remember(sysMetalText, sysGasText, sysCryText, state.player.voidCores) {
                    listOf(
                        HudChromeResource(HudAssets.ResMetal, sysMetalText, "MTL", untinted = true),
                        HudChromeResource(HudAssets.ResGas, sysGasText, "GAS", untinted = true),
                        HudChromeResource(HudAssets.ResCrystal, sysCryText, "CRY", untinted = true),
                        HudChromeResource(HudAssets.ResVc, state.player.voidCores.toString(), "VC", HudTokens.BadgeAmber, untinted = true),
                    )
                }
                val topActions = remember(
                    hudState.availableContracts,
                    hudState.availableTech,
                    hudState.unreadEmpireEvents,
                    hudState.hasRaidUnread,
                    callbacks,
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
                            icon = HudAssets.TopSettings,
                            untinted = true,
                            onClick = callbacks.onOpenSettings,
                            alert = hudState.hasRaidUnread || hudState.unreadEmpireEvents > 0,
                        ),
                    )
                }
                val onPrevContext = remember(hudState.ownedSystems, hudState.activeSystemId, callbacks) {
                    if (hudState.ownedSystems.size >= 2) {
                        {
                            val idx = hudState.ownedSystems.indexOfFirst { it.id == hudState.activeSystemId }.coerceAtLeast(0)
                            val prev = hudState.ownedSystems[(idx - 1 + hudState.ownedSystems.size) % hudState.ownedSystems.size]
                            callbacks.onSelectOwnedSystem(prev)
                        }
                    } else {
                        null
                    }
                }
                val onNextContext = remember(hudState.ownedSystems, hudState.activeSystemId, callbacks) {
                    if (hudState.ownedSystems.size >= 2) {
                        {
                            val idx = hudState.ownedSystems.indexOfFirst { it.id == hudState.activeSystemId }.coerceAtLeast(0)
                            val next = hudState.ownedSystems[(idx + 1) % hudState.ownedSystems.size]
                            callbacks.onSelectOwnedSystem(next)
                        }
                    } else {
                        null
                    }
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
                    onPrevContext = onPrevContext,
                    onNextContext = onNextContext,
                )
            },
            topEnd = {
                if (!hudState.overlayOpen && hudState.highestHq < hudState.balanceConfig.capture.minimumHqLevel) {
                    Column(
                        modifier = Modifier.padding(top = hudState.hudTopInsetBelowBar),
                        horizontalAlignment = Alignment.End,
                    ) {
                        // [V62a] `ПРОТЕКТОРАТ` — самостоятельный блок в `HUD-ИНСПЕКТОРЕ`.
                        HudCalmChip(
                            text = "ПРОТЕКТОРАТ",
                            tune = hudState.hudTunerConfig.protectorateChip,
                            target = TunerTarget.PROTECTORATE_CHIP,
                        )
                    }
                }
            },
            bottomStart = {
                Column(
                    Modifier.padding(bottom = hudState.hudBottomInsetAboveOps),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!hudState.overlayOpen) {
                        val systemBeacon = state.warpBeacons[hudState.activeSystemId]
                        // [V63d] Скрываем плашку ВАРП-МАЯК, пока не достигнут
                        // требуемый уровень ШТАБа; при доступности/наличии маяка
                        // плашка аккуратно кликабельна и открывает инфо-экран маяка.
                        if (hudState.focusedPlanetId == null &&
                            hudState.pendingRemoteExitId == null && !hudState.planetDepartureActive
                        ) {
                            val isOp = systemBeacon?.isOperational(
                                state.balanceConfig.warpBeacons.operationalIntegrityFloor,
                            ) == true
                            val beaconPlanet = state.planets
                                .filter { it.ownerId == state.player.id && it.systemId == hudState.activeSystemId }
                                .maxByOrNull { it.hqLevel }
                            val reqHq = state.balanceConfig.warpBeacons.requiredHqLevel
                            val maxHqInSystem = beaconPlanet?.hqLevel ?: 0
                            val beaconAvailable = beaconPlanet != null && maxHqInSystem >= reqHq
                            if (systemBeacon != null || beaconAvailable) {
                                val beaconAccent = when {
                                    systemBeacon == null -> HudTokens.BorderActive
                                    isOp -> HudTokens.BorderActive
                                    else -> HudTokens.BadgeAmber
                                }
                                // [V65h-2] Маяк может стоять на другой планете системы: показываем,
                                // на какой именно, чтобы «ШТАБ УР. 0» не вводил в заблуждение.
                                val beaconOnOtherPlanet = beaconPlanet != null &&
                                    hudState.ownPlanet?.id != beaconPlanet.id
                                val beaconPercent = Math.round(
                                    (1.0 - state.balanceConfig.warpBeacons.travelTimeFactor) * 100.0,
                                ).toInt()
                                val beaconLabel = when {
                                    systemBeacon == null -> "ВАРП-МАЯК · ПОСТРОИТЬ"
                                    beaconOnOtherPlanet && isOp ->
                                        "ВАРП-МАЯК СИСТЕМЫ (${beaconPlanet!!.name.uppercase(Locale.US)}): АКТИВЕН (-$beaconPercent%)"
                                    beaconOnOtherPlanet ->
                                        "ВАРП-МАЯК СИСТЕМЫ (${beaconPlanet!!.name.uppercase(Locale.US)}): ПОВРЕЖДЁН ${systemBeacon.integrity}%"
                                    isOp -> "ВАРП-МАЯК · АКТИВЕН"
                                    else -> "ВАРП-МАЯК · ПОВРЕЖДЁН ${systemBeacon.integrity}%"
                                }
                                HudCalmChip(
                                    text = beaconLabel,
                                    tune = hudState.hudTunerConfig.warpBeaconChip,
                                    indicatorColor = beaconAccent,
                                    leadingVector = VisorIcons.WarpGate,
                                    forceBorderColor = beaconAccent,
                                    enabled = beaconPlanet != null,
                                    onClick = beaconPlanet?.let { planet ->
                                        { callbacks.onOpenBeaconPlanet(planet) }
                                    },
                                    target = TunerTarget.WARP_BEACON_CHIP,
                                )
                            }
                        }
                    }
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
                        // [V62a] Ширину и высоту окна `ОПЕРАЦИИ` считает само окно.
                        modifier = Modifier,
                    )
                }
            },
            bottomCenter = {
                SciFiBottomDock(
                    selected = HudTab.SYSTEM,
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
                    onFleetClick = callbacks.onOpenFleetTroops,
                    fleetCount = hudState.hudFleetCount,
                    onEmpireClick = {
                        callbacks.onOpenEmpireOverview()
                        callbacks.onOpsExpandedChange(false)
                    },
                    empireAlertLevel = hudState.empireAlertLevel,
                    hideFleetCard = hudState.drawerOpen,
                    // [V65h-1] Кнопка ИМПЕРИЯ остаётся видимой в нижнем доке даже при открытой карточке планеты.
                    hideRightWing = false,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            },
        )
    } else {
        HudOverlay(
            modifier = Modifier.fillMaxSize().zIndex(10f),
            userScale = HudScalePrefs.factor(hudState.hudScalePercent),
            topStart = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerCard(
                        title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                        subtitle = hudState.scaleHeaderLabel,
                        leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                        trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                        onClick = callbacks.onOpenProfile,
                    )
                    // [V27-06] Компактный чип `ОПЕРАЦИИ · N` сразу под
                    // верхним баром; раскрытая панель растёт вниз.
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
                    if (!hudState.modalOpen && hudState.ownedPlanets.isNotEmpty()) {
                        HudChip(
                            text = "Империя · ${hudState.ownedPlanets.size}",
                            leading = { HudGlyph(HudIcons.Emblem, 16.dp) },
                            onClick = callbacks.onOpenEmpireOverview,
                        )
                    }
                    // [V43/V48] Чип возврата виден и при открытой шторке
                    // чужой планеты; выход идёт плавным отлётом в Overview.
                    if (!hudState.modalOpen &&
                        (hudState.focusedPlanetId != null || (hudState.systemCameraFocus != null && !hudState.overlayOpen))
                    ) {
                        HudChip(
                            text = if (hudState.focusedPlanetId != null) "← СИСТЕМА" else "← Обзор системы",
                            onClick = callbacks.onClosePlanetFocus,
                        )
                    }
                    val soonestRaid = state.activeRaids
                        .filter { it.arrivesAt > now }
                        .minByOrNull { it.arrivesAt }
                    if (soonestRaid != null) {
                        val raidPlanet = state.planet(soonestRaid.targetPlanetId)
                        val raidPlanetName = (raidPlanet?.name ?: soonestRaid.targetPlanetId).uppercase(Locale.US)
                        val raidIntel = RaidIntel.report(
                            soonestRaid,
                            RaidIntel.empireScannerLevel(state.planets, state.player.id),
                            now,
                            raidPlanet?.name,
                        )
                        val raidShape = remember { TacticalChamferShape(5.dp) }
                        // [V32-01] Баннер налёта тоже получил отклик нажатия.
                        HudPressSurface(
                            onClick = {
                                if (raidPlanet != null) {
                                    callbacks.onOpenRaidPlanet(raidPlanet)
                                }
                            },
                            flash = VisorColors.PirateRaid,
                            modifier = Modifier
                                .widthIn(max = 256.dp)
                                .clip(raidShape)
                                .background(VisorColors.Panel.copy(alpha = 0.94f), raidShape)
                                .border(1.dp, VisorColors.PirateRaid.copy(alpha = 0.85f), raidShape),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(VisorIcons.FactionPirates, tint = VisorColors.PirateRaid, size = 12.dp)
                                VisorBadge(text = "НАЛЁТ", color = VisorColors.PirateRaid)
                                val raidTargetText = if (soonestRaid.attackerKind == RaidAttackerKind.AI_ALLIANCE) {
                                    val attacker = raidIntel.attackerLabel.ifBlank {
                                        soonestRaid.attackerLabel.ifBlank { "ПИРАТЫ" }
                                    }
                                    "$attacker → $raidPlanetName · ${raidIntel.threatLabel}"
                                } else {
                                    "$raidPlanetName · ${raidIntel.threatLabel}"
                                }
                                VisorText(
                                    raidTargetText,
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                VisorText(raidIntel.powerLabel, style = VisorType.micro, color = VisorColors.PirateRaid)
                            }
                        }
                    }
                    val prologueStatus = hudState.prologueStatus
                    // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                    if (state.profileInitialized && prologueStatus.visible &&
                        hudState.focusedPlanetId == null && hudState.pendingRemoteExitId == null &&
                        !hudState.planetDepartureActive
                    ) {
                        VisorChip(
                            label = if (prologueStatus.hasClaimable) {
                                "ПРОЛОГ · ${prologueStatus.claimedCount}/${prologueStatus.total} · НАГРАДА"
                            } else {
                                "ПРОЛОГ · ${prologueStatus.claimedCount}/${prologueStatus.total}"
                            },
                            selected = hudState.showPrologue || prologueStatus.hasClaimable,
                            onClick = callbacks.onOpenPrologue,
                            accent = if (prologueStatus.hasClaimable) VisorColors.Warning else accent,
                            leading = {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (prologueStatus.hasClaimable) {
                                                VisorColors.Warning
                                            } else {
                                                VisorColors.AccentHighlight
                                            },
                                        ),
                                )
                            },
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
                if (!hudState.overlayOpen) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // [HUD v2.1] Основной ряд: задачи, наука, журнал, настройки.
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
                            hudAction(HudIcons.Settings, null, null, callbacks.onOpenSettings)
                        }
                        // [HUD v2.1] Второй ряд: остальные существующие кнопки компактными чипами.
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudChip(
                                text = "Альянс ·",
                                accent = hudState.pendingAllianceApps.takeIf { it > 0 }?.toString(),
                                badge = if (hudState.pendingAllianceApps > 0) HudColors.Warning else null,
                                compact = true,
                                leading = { HudGlyph(HudIcons.Emblem, 16.dp, HudColors.Accent) },
                                onClick = callbacks.onOpenAlliance,
                            )
                            HudChip(
                                text = "Косметика",
                                compact = true,
                                leading = { HudGlyph(HudIcons.Crystal, 16.dp, HudColors.Accent) },
                                onClick = callbacks.onOpenCosmetics,
                            )
                            HudChip(
                                text = hudState.speedLabel,
                                compact = true,
                                onClick = callbacks.onCycleSpeed,
                            )
                            if (BuildConfig.ENABLE_DEV_MENU) {
                                HudChip(
                                    text = "DEV",
                                    compact = true,
                                    leading = { HudGlyph(HudIcons.Wrench, 16.dp, HudColors.Accent) },
                                    onClick = callbacks.onToggleAdminPanel,
                                )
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
                    // [HUD v2.1] Единственный экземпляр операций и варп-маяка на экране «Система»:
                    // старый дублирующий чип варп-маяка в MapLayers удалён, а тап по полосе
                    // открывает карточку своей колонии системы.
                    val systemBeacon = state.warpBeacons[hudState.activeSystemId]
                    if (hudState.focusedPlanetId == null &&
                        hudState.pendingRemoteExitId == null && !hudState.planetDepartureActive
                    ) {
                        val isOp = systemBeacon?.isOperational(
                            state.balanceConfig.warpBeacons.operationalIntegrityFloor,
                        ) == true
                        val beaconPlanet = state.planets
                            .filter { it.ownerId == state.player.id && it.systemId == hudState.activeSystemId }
                            .maxByOrNull { it.hqLevel }
                        val reqHq = state.balanceConfig.warpBeacons.requiredHqLevel
                        val maxHqInSystem = beaconPlanet?.hqLevel ?: 0
                        val beaconAvailable = beaconPlanet != null && maxHqInSystem >= reqHq
                        if (systemBeacon != null || beaconAvailable) {
                            val beaconAccent = when {
                                systemBeacon == null -> HudColors.Accent
                                isOp -> HudColors.Accent
                                else -> HudColors.Warning
                            }
                            val beaconLabel = when {
                                systemBeacon == null -> "Варп-маяк · Построить"
                                isOp -> "Варп-маяк · Активен"
                                else -> "Варп-маяк · Повреждён ${systemBeacon.integrity}%"
                            }
                            HudStatusStrip(
                                text = beaconLabel,
                                color = beaconAccent,
                                onClick = beaconPlanet?.let { planet ->
                                    { callbacks.onOpenBeaconPlanet(planet) }
                                },
                                modifier = Modifier.widthIn(max = 236.dp),
                            )
                        }
                    }
                }
            },
            bottomCenter = {
                NavDock(
                    selected = HudTab.SYSTEM,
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudFleetCard(
                            title = "Флот",
                            icon = HudIcons.Fleet,
                            onClick = callbacks.onOpenFleetTroops,
                        )
                        // [V43] Технический `DEBUG LOG` перенесён в `DEV MENU`:
                        // в нижнем баре его больше нет.
                    }
                }
            },
        )
    }
}

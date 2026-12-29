package com.voidalliances.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.ui.hud.EmpireAlertLevel
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.HudChromeAction
import com.voidalliances.app.ui.hud.HudChromeResource
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIconButton
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudOverlay
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudScaleScope
import com.voidalliances.app.ui.hud.HudTab
import com.voidalliances.app.ui.hud.HudTokens
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.NavDock
import com.voidalliances.app.ui.hud.PlayerCard
import com.voidalliances.app.ui.hud.ResourceBar
import com.voidalliances.app.ui.hud.ResourceUi
import com.voidalliances.app.ui.hud.SciFiBottomDock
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
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RookieShield
import kotlinx.coroutines.delay
import java.util.Locale

internal data class BaseHudState(
    val game: GameApiService,
    val state: GameState,
    val basePlanet: Planet,
    val accent: Color,
    val now: Long,
    val visorVisible: Boolean,
    val hudChromeV41: Boolean,
    val hudScalePercent: Int,
    val hudBottomInsetAboveOps: Dp,
    val scaleHeaderLabel: String,
    val productionTooltipText: String?,
    val availableContracts: Int,
    val availableTech: Int,
    val unreadEmpireEvents: Int,
    val hasRaidUnread: Boolean,
    val pendingAllianceApps: Int,
    val hudOpsExpanded: Boolean,
    val hudOpsCount: Int,
    val empireAlertLevel: EmpireAlertLevel,
    val modalOpen: Boolean,
    val overlayOpen: Boolean,
    val drawerOpen: Boolean,
    val basePanelVisible: Boolean,
)

internal class BaseHudCallbacks(
    val runAction: (TacticalSound?, suspend () -> Unit) -> Unit,
    val onShowVisor: () -> Unit,
    val onNavigateHud: (MapScale) -> Unit,
    val onOpenContracts: () -> Unit,
    val onOpenTech: () -> Unit,
    val onOpenEmpireLog: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenProfile: () -> Unit,
    val onCollectMission: (String) -> Unit,
    val onFocusMission: (String) -> Unit,
    val onOpsExpandedChange: (Boolean) -> Unit,
    val onOpsCountChange: (Int) -> Unit,
    val onOpenEmpireOverview: () -> Unit,
    val onOpenBaseSlots: () -> Unit,
)

@Composable
internal fun BaseHudSection(
    hudState: BaseHudState,
    callbacks: BaseHudCallbacks,
) {
    val game = hudState.game
    val state = hudState.state
    val basePlanet = hudState.basePlanet
    val accent = hudState.accent
    val now = hudState.now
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
                selected = HudTab.BASE,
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
        // [V41a] Новый каркас «База»: верхний бар, нижний док и кнопка слотов.
        // Правая панель колонии пока остаётся прежней (её черёд — в V41b).
        HudOverlay(
            modifier = Modifier.fillMaxSize().zIndex(10f),
            userScale = HudScalePrefs.factor(hudState.hudScalePercent),
            topCenter = {
                val baseMetalText = formatAmount(basePlanet.resources.metal)
                val baseGasText = formatAmount(basePlanet.resources.gas)
                val baseCryText = formatAmount(basePlanet.resources.crystals)
                val topResources = remember(baseMetalText, baseGasText, baseCryText, state.player.voidCores) {
                    listOf(
                        HudChromeResource(HudAssets.ResMetal, baseMetalText, "MTL", untinted = true),
                        HudChromeResource(HudAssets.ResGas, baseGasText, "GAS", untinted = true),
                        HudChromeResource(HudAssets.ResCrystal, baseCryText, "CRY", untinted = true),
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
                V41HudTopBar(
                    // [V65d-1] Явный контекст: верхняя полоса БАЗЫ показывает локальный склад планеты, а не Σ империи.
                    contextLabel = "СКЛАД ПЛАНЕТЫ · ${basePlanet.name.uppercase(Locale.US)}",
                    playerTitle = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                    resources = topResources,
                    actions = topActions,
                    profileAlert = hudState.pendingAllianceApps > 0,
                    onProfileClick = callbacks.onOpenProfile,
                    showSigma = false,
                    productionTooltipText = hudState.productionTooltipText,
                )
            },
            bottomStart = {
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
                        // [V62d-3] Снимаем прежний потолок 340 dp: окно
                        // ОПЕРАЦИИ само считает ширину до 460 dp.
                        modifier = Modifier
                            .padding(bottom = hudState.hudBottomInsetAboveOps)
                            .fillMaxWidth(),
                    )
                }
            },
            bottomCenter = {
                val baseDamagedCount = basePlanet.slots.count { CaptureDamage.needsRepair(it) }
                SciFiBottomDock(
                    selected = HudTab.BASE,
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
                    // [V62e-8] Кнопка массового ремонта на БАЗЕ видна только при наличии повреждений.
                    baseActionLabel = baseDamagedCount.takeIf { it > 0 }?.toString(),
                    onBaseActionClick = if (baseDamagedCount > 0) {
                        { callbacks.runAction(null) { game.repairAllBuildings(basePlanet.id) } }
                    } else {
                        null
                    },
                    onEmpireClick = {
                        callbacks.onOpenEmpireOverview()
                        callbacks.onOpsExpandedChange(false)
                    },
                    empireAlertLevel = hudState.empireAlertLevel,
                    hideFleetCard = true,
                    // [V65h-1] Кнопка ИМПЕРИЯ всегда остаётся видимой в нижнем доке на БАЗЕ.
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
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerCard(
                        title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                        subtitle = hudState.scaleHeaderLabel,
                        leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                        trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                        onClick = callbacks.onOpenProfile,
                    )
                    // [V27-06] Чип `ОПЕРАЦИИ · N` — наверху под карточкой
                    // игрока: раскрытая панель растёт вниз и не закрывает док.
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
                }
            },
            topCenter = {
                ResourceBar(
                    items = listOf(
                        ResourceUi(HudIcons.Metal, formatAmount(basePlanet.resources.metal), HudColors.TextPrimary),
                        ResourceUi(HudIcons.Fuel, formatAmount(basePlanet.resources.gas), HudColors.TextPrimary),
                        ResourceUi(HudIcons.Crystal, formatAmount(basePlanet.resources.crystals), HudColors.TextPrimary),
                        ResourceUi(HudIcons.Core, state.player.voidCores.toString(), HudColors.Warning),
                    ),
                )
            },
            topEnd = {
                if (!hudState.overlayOpen) {
                    // [HUD v2.1] Один ряд из 4 основных кнопок — без второго
                    // ряда, чтобы не спорить по высоте с правой панелью.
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
                }
            },
            bottomStart = {
                if (!hudState.overlayOpen) {
                    // [V27-06] `ОПЕРАЦИИ · N` переехал наверх: в левом
                    // нижнем углу остался только реестр слотов (`Wrench`).
                    HudIconButton(
                        onClick = callbacks.onOpenBaseSlots,
                        modifier = Modifier.size(48.dp),
                    ) {
                        HudGlyph(HudIcons.Wrench, 24.dp)
                    }
                }
            },
            bottomCenter = {
                NavDock(
                    selected = HudTab.BASE,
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
        )
    }
}

internal data class BaseSplitPanelState(
    val game: GameApiService,
    val state: GameState,
    val ownPlanet: Planet,
    val ownedPlanets: List<Planet>,
    val ownedPlanetIds: Set<String>,
    val accent: Color,
    val now: Long,
    val hudScalePercent: Int,
    val hudTunerConfig: HudTunerConfig,
    val safeTopBelowBar: Dp,
    val basePanelVisible: Boolean,
    val baseTab: BasePlanetTab,
    val selectedSlotId: Int?,
    val flagshipPlans: Map<String, ShipType>,
    val empireFlagshipCount: Int,
    val flagshipLimit: Int,
    val balanceConfig: BalanceConfig,
)

internal class BaseSplitPanelCallbacks(
    val runAction: (TacticalSound?, suspend () -> Unit) -> Unit,
    val onTabSelect: (BasePlanetTab) -> Unit,
    val onSlotSelect: (Int?) -> Unit,
    val onOpenBaseFor: (String) -> Unit,
    val onOpenEmpireOverview: () -> Unit,
    val onLeaveBaseForSystem: () -> Unit,
    val onOpenFleetTroops: () -> Unit,
    val onOpenFleetRelocate: () -> Unit,
    val onOpenFleetTransport: () -> Unit,
    val onRequestRenameFlagship: (Pair<String, String>) -> Unit,
    val onOpenBattleSummary: (BattleReport) -> Unit,
    val onClearError: () -> Unit,
)

@Composable
internal fun BaseSplitPanelOverlay(
    panelState: BaseSplitPanelState,
    callbacks: BaseSplitPanelCallbacks,
) {
    val game = panelState.game
    val state = panelState.state
    val ownPlanet = panelState.ownPlanet
    val accent = panelState.accent
    val now = panelState.now
    val balanceConfig = panelState.balanceConfig
    var pendingBusyStart by remember { mutableStateOf<PendingBusyStart?>(null) }
    var busyQueueNotice by remember { mutableStateOf<String?>(null) }
    // [V65h-2] Мгновенный VisorToast после найма десанта в казармах.
    var troopToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(busyQueueNotice) {
        if (busyQueueNotice != null) {
            delay(2_500L)
            busyQueueNotice = null
        }
    }
    LaunchedEffect(troopToast) {
        if (troopToast != null) {
            delay(2_200L)
            troopToast = null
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
            // [V62e-6b] Панель БАЗЫ рисуется поверх центрированного дока (10f).
            .zIndex(16f),
    ) {
        HudScaleScope(HudScalePrefs.factor(panelState.hudScalePercent)) {
            val lastBattle = state.battleReports.lastOrNull()
            val planetRaid = remember(state.activeRaids, ownPlanet.id, now) {
                if (state.activeRaids.isEmpty()) null
                else state.activeRaids
                    .filter { it.targetPlanetId == ownPlanet.id && it.arrivesAt > now }
                    .minByOrNull { it.arrivesAt }
            }
            val raidScannerLevel = remember(state.planets, state.player.id) {
                RaidIntel.empireScannerLevel(state.planets, state.player.id)
            }
            val splitFlagship = remember(ownPlanet.stationedFleet, panelState.flagshipPlans[ownPlanet.id]) {
                FleetLoadout.resolveFlagship(
                    ownPlanet.stationedFleet,
                    panelState.flagshipPlans[ownPlanet.id],
                )
            }
            val splitSystemName = state.system(ownPlanet.systemId)?.name ?: ownPlanet.systemId
            // [V62e-4b] Реальные границы панели БАЗЫ от экрана и тюнера:
            // ширина 42–46% экрана (ориентир 340–380 dp на смартфоне в
            // ландшафте) с безопасным coerceIn, чтобы 3D-планета слева
            // оставалась хорошо видна и кликабельна, а названия построек
            // не резались троеточием. Верх — ниже правых кнопок бара
            // (`safeTopBelowBar + planetDrawerTopOffsetDp`), низ — выше
            // тап-зоны правого крыла дока, справа — `safeRightDp`.
            val hudToScreen = (maxHeight / 640.dp).coerceIn(0.5f, 1.25f)
            // [V62e-5a] Правая панель БАЗЫ: 37–40% ширины экрана
            // (~300–325 dp на смартфоне), полная высота от нижнего края
            // верхней панели кнопок до 8–10 dp от низа экрана.
            val basePanelWidthFraction = panelState.hudTunerConfig.planetDrawerWidthFraction
                .coerceIn(0.42f, 0.46f)
            // [V62e-7b] Ширина панели БАЗЫ 380 dp с адаптивным пределом
            // для узких экранов: 3D-планета слева остаётся видна.
            val basePanelWidth = (maxWidth * 0.47f)
                .coerceAtMost(380.dp)
                .coerceAtLeast(260.dp)
            val basePanelTop = (panelState.safeTopBelowBar + panelState.hudTunerConfig.planetDrawerTopOffsetDp.dp * 0.5f) * hudToScreen
            // [V65h-1] Оставляем зазор снизу над нижним доком (ИМПЕРИЯ), чтобы правая
            // панель БАЗЫ не перекрывала крыло ИМПЕРИИ и оно не промаргивало при закрытии.
            val basePanelBottomRaw = maxOf(
                (panelState.hudTunerConfig.planetDrawerBottomOffsetDp.dp * hudToScreen).coerceIn(8.dp, 10.dp),
                (56.dp * hudToScreen).coerceAtLeast(38.dp),
            )
            val basePanelBottom = basePanelBottomRaw / HudScalePrefs.factor(panelState.hudScalePercent)
            // [A1-fix] Раньше здесь складывались рамка `HudOverlay` (`24 dp`)
            // и `safeRightDp` (`24 dp`) — получалось `48 dp` на сторону.
            // Панель живёт вне `HudOverlay`, поэтому достаточно `safeRightDp`:
            // суммарный отступ `~24 dp`, как у верхнего бара и дока.
            val basePanelEnd = panelState.hudTunerConfig.safeRightDp.dp * hudToScreen
            // [V20-07] Панель выезжает слева→вправо 0 = на месте,
            // 1 = полностью за правым краем. Анимация та же при уходе.
            val basePanelShift by animateFloatAsState(
                targetValue = if (panelState.basePanelVisible) 0f else 1f,
                animationSpec = tween(durationMillis = if (panelState.basePanelVisible) 300 else 200),
                label = "baseSplitPanelShift",
            )
            if (basePanelShift < 0.995f || panelState.basePanelVisible) {
            val empireMaxHq = remember(state.planets, state.player.id) {
                state.planets
                    .filter { it.ownerId == state.player.id }
                    .maxOfOrNull { it.hqLevel } ?: 0
            }
            val rookieShieldLiftsOnHqUpgrade = remember(
                state.player.createdAt,
                state.serverTimestamp,
                empireMaxHq,
                ownPlanet.hqLevel,
                state.player.rookieShieldDisabledManually,
                balanceConfig.rookie,
            ) {
                RookieShield.willLiftOnHqUpgrade(
                    playerCreatedAt = state.player.createdAt,
                    now = now,
                    currentEmpireMaxHq = empireMaxHq,
                    targetHqLevel = ownPlanet.hqLevel + 1,
                    disabledManually = state.player.rookieShieldDisabledManually,
                    rules = balanceConfig.rookie,
                )
            }
            PlanetBaseSplitPanel(
                planet = ownPlanet,
                faction = state.player.faction,
                accent = accent,
                now = now,
                selectedTab = panelState.baseTab,
                onTabSelect = callbacks.onTabSelect,
                selectedSlotId = panelState.selectedSlotId,
                onSlotSelect = callbacks.onSlotSelect,
                techTree = state.techTree,
                balanceConfig = balanceConfig,
                rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
                // [V27-07] Компактные действия в строке слота идут в те же
                // существующие обработчики, что и карточка слота.
                onSpeedUpSlot = { slot ->
                    callbacks.runAction(null) { game.speedUpWithCores(ownPlanet.id, slot.slotId) }
                },
                onUpgradeSlot = { slot ->
                    slot.type?.let { type ->
                        requestStartUpgrade(ownPlanet, slot.slotId, type)
                    }
                },
                onPrevColony = if (panelState.ownedPlanets.size >= 2) {
                    {
                        val idx = panelState.ownedPlanets.indexOfFirst { it.id == ownPlanet.id }.coerceAtLeast(0)
                        val prev = panelState.ownedPlanets[(idx - 1 + panelState.ownedPlanets.size) % panelState.ownedPlanets.size]
                        callbacks.onOpenBaseFor(prev.id)
                    }
                } else {
                    null
                },
                onNextColony = if (panelState.ownedPlanets.size >= 2) {
                    {
                        val idx = panelState.ownedPlanets.indexOfFirst { it.id == ownPlanet.id }.coerceAtLeast(0)
                        val next = panelState.ownedPlanets[(idx + 1) % panelState.ownedPlanets.size]
                        callbacks.onOpenBaseFor(next.id)
                    }
                } else {
                    null
                },
                // [V62e-7b] Тап по заголовку открывает ИМПЕРИЮ поверх панели;
                // кнопка «✕» сразу закрывает планету и возвращает на СИСТЕМУ.
                onOpenEmpire = callbacks.onOpenEmpireOverview,
                onClosePanel = callbacks.onLeaveBaseForSystem,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(basePanelWidth)
                    .padding(top = basePanelTop, bottom = basePanelBottom, end = basePanelEnd)
                    .graphicsLayer {
                        translationX = basePanelShift * (size.width + basePanelEnd.toPx())
                        clip = false
                    }
                    .zIndex(16f),
                fleetContent = {
                    StationedFleetFocusContent(
                        planet = ownPlanet,
                        systemName = splitSystemName,
                        flagship = splitFlagship,
                        accent = accent,
                        onOpenFleetTroops = callbacks.onOpenFleetTroops,
                        onOpenPlanet = { callbacks.onTabSelect(BasePlanetTab.INFO) },
                        onReturnToSystem = callbacks.onLeaveBaseForSystem,
                        flagshipName = splitFlagship?.let {
                            FlagshipNames.nameOf(state.player, ownPlanet.id, it)
                        }.orEmpty(),
                        onRequestRenameFlagship = {
                            if (splitFlagship != null) {
                                val currentName = FlagshipNames.nameOf(
                                    state.player,
                                    ownPlanet.id,
                                    splitFlagship,
                                ).ifBlank { FlagshipNames.DEFAULT }
                                callbacks.onRequestRenameFlagship(
                                    FlagshipNames.key(ownPlanet.id, splitFlagship) to currentName,
                                )
                            }
                        },
                        onUpgradeFlagship = {
                            if (splitFlagship != null) {
                                callbacks.runAction(null) { game.upgradeFlagship(ownPlanet.id, splitFlagship) }
                            }
                        },
                        flagshipCondition = splitFlagship?.let {
                            FlagshipConditions.of(state.player, ownPlanet.id, it)
                        },
                        flagshipRepairCost = splitFlagship?.let {
                            state.balanceConfig.flagshipRepair.cost(it.tier)
                        } ?: Resources(),
                        now = now,
                        onRepairFlagship = {
                            if (splitFlagship != null) {
                                callbacks.runAction(null) { game.repairFlagship(ownPlanet.id, splitFlagship) }
                            }
                        },
                        voidCores = state.player.voidCores,
                        speedupRules = balanceConfig.speedup,
                        onSpeedUpFlagshipRepair = {
                            if (splitFlagship != null) {
                                callbacks.runAction(null) { game.speedUpFlagshipRepair(ownPlanet.id, splitFlagship) }
                            }
                        },
                        // [V33-04] Погрузка эскорта на вкладке `БАЗА → ФЛОТ`.
                        flagshipEscort = splitFlagship?.let { carrier ->
                            state.flagshipLoads.firstOrNull {
                                it.planetId == ownPlanet.id && it.flagship.id == carrier.id
                            }?.escorts.orEmpty()
                        }.orEmpty(),
                        onTransferEscort = { ship, delta ->
                            splitFlagship?.let { carrier ->
                                callbacks.runAction(null) { game.transferFlagshipEscort(ownPlanet.id, carrier, ship, delta) }
                            }
                        },
                        onLoadEscortAuto = {
                            splitFlagship?.let { carrier ->
                                val hangar = state.flagshipLoads.firstOrNull {
                                    it.planetId == ownPlanet.id && it.flagship.id == carrier.id
                                }?.escorts.orEmpty()
                                var free = (FlagshipHangar.capacitySlots(carrier.tier) -
                                    FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                                val available = FleetLoadout.combatShips(ownPlanet.stationedFleet)
                                    .filterKeys {
                                        it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO
                                    }
                                val load = linkedMapOf<ShipType, Int>()
                                available.keys
                                    .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                    .forEach { ship ->
                                        val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                        val fits = minOf(available[ship] ?: 0, free / slot)
                                        if (fits > 0) {
                                            load[ship] = fits
                                            free -= fits * slot
                                        }
                                    }
                                if (load.isNotEmpty()) {
                                    callbacks.runAction(null) { game.loadFlagship(ownPlanet.id, carrier, load) }
                                }
                            }
                        },
                        onUnloadEscortAll = {
                            splitFlagship?.let { carrier ->
                                callbacks.runAction(null) { game.unloadFlagship(ownPlanet.id, carrier) }
                            }
                        },
                        showRelocateAction = true,
                        relocateTargets = panelState.ownedPlanets,
                        onRelocateFlagship = { targetId ->
                            if (splitFlagship != null) {
                                val load = state.flagshipLoads.firstOrNull {
                                    it.planetId == ownPlanet.id && it.flagship.id == splitFlagship.id
                                }
                                callbacks.runAction(TacticalSound.WARP_ENGAGE) {
                                    val relocateName = FlagshipNames.nameOf(
                                        state.player,
                                        ownPlanet.id,
                                        splitFlagship,
                                    )
                                    game.launchFleet(
                                        LaunchFleetRequest(
                                            originPlanetId = ownPlanet.id,
                                            targetPlanetId = targetId,
                                            missionType = MissionType.DEPLOY,
                                            ships = mapOf(splitFlagship to 1),
                                            troops = load?.troops.orEmpty(),
                                        ),
                                    )
                                    game.renameFlagship(
                                        FlagshipNames.key(targetId, splitFlagship),
                                        relocateName,
                                    )
                                }
                            }
                        },
                    )
                    // Доступные транспорты CARGO этой колонии.
                    val transports = FleetLoadout.transportShips(ownPlanet.stationedFleet)
                        .filterValues { it > 0 }
                    VisorText(
                        "ГРУЗОВЫЕ ТРАНСПОРТЫ: ${transports.values.sum()}",
                        style = VisorType.micro,
                        color = VisorColors.VesperaSecondary,
                    )
                    if (transports.isEmpty()) {
                        VisorText(
                            "НЕТ ТРАНСПОРТОВ НА ОРБИТЕ — ЗАКАЖИТЕ НА ВЕРФИ",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 2,
                        )
                    } else {
                        transports.forEach { (ship, count) ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.ShipCargo,
                                    tint = VisorColors.VesperaSecondary,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "${ship.hull.displayName} ${ship.tier.name}: $count",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                            }
                        }
                    }
                    // [17a] Две разные отправки без дублей: боевой перенос
                    // носителя/эскорта и грузовой рейс CARGO.
                    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                    VisorText(
                        "ОТПРАВКА С ЭТОЙ КОЛОНИИ",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    // [V24-04] Кнопки действительно открывают сценарий
                    // вылета: нужна вкладка «ФЛОТ» с «ПЕРЕМЕСТИТЬ» или
                    // «ТРАНСПОРТ». Раньше они ставили цель = сама база,
                    // отправка блокировалась и тап ни к чему не вёл.
                    val canRelocate = splitFlagship != null && panelState.ownedPlanetIds.size > 1
                    val canTransport = transports.isNotEmpty() && panelState.ownedPlanetIds.size > 1
                    VisorPrimaryButton(
                        label = "ПЕРЕБРОСКА ФЛОТА",
                        accent = accent,
                        enabled = canRelocate,
                        onClick = callbacks.onOpenFleetRelocate,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                    if (!canRelocate) {
                        VisorText(
                            if (splitFlagship != null) {
                                "НУЖНА ВТОРАЯ КОЛОНИЯ ДЛЯ ПЕРЕБРОСКИ"
                            } else {
                                "НЕТ ДОСТУПНОГО ФЛАГМАНА НА ОРБИТЕ"
                            },
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 1,
                        )
                    }
                    VisorPrimaryButton(
                        label = "ТРАНСПОРТ",
                        accent = VisorColors.Gas,
                        enabled = canTransport,
                        onClick = callbacks.onOpenFleetTransport,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                    if (!canTransport) {
                        VisorText(
                            if (transports.isNotEmpty()) {
                                "НУЖНА ВТОРАЯ КОЛОНИЯ ДЛЯ РЕЙСА"
                            } else {
                                "НЕТ ТРАНСПОРТОВ НА ОРБИТЕ — ЗАКАЖИТЕ НА ВЕРФИ"
                            },
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 2,
                        )
                    }
                },
                infoContent = {
                    // [V62e-6b] Биом, орбита и бейдж ИНФРА перенесены из шапки
                    // БАЗЫ во вкладку ИНФО.
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                "${ownPlanet.biome.displayName.uppercase(Locale.US)} · ОРБИТА ${ownPlanet.orbit}",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val infoDamaged = ownPlanet.slots.count { CaptureDamage.needsRepair(it) }
                            if (infoDamaged > 0) {
                                VisorBadge(text = "ПОВР. $infoDamaged", color = VisorColors.Warning)
                            } else {
                                VisorBadge(text = "ИНФРА 100%", color = VisorColors.Gas)
                            }
                        }
                        Box(Modifier.fillMaxWidth().weight(1f)) {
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
                                onOpenFleetTroops = callbacks.onOpenFleetTroops,
                                onRequestTransport = { callbacks.onOpenFleetTransport() },
                                onRepairAll = {
                                    callbacks.runAction(null) { game.repairAllBuildings(ownPlanet.id) }
                                },
                                onRepairSlot = { slotId ->
                                    callbacks.runAction(null) { game.repairBuilding(ownPlanet.id, slotId) }
                                },
                                balanceConfig = balanceConfig,
                                incomingRaid = planetRaid,
                                raidScannerLevel = raidScannerLevel,
                                techTree = state.techTree,
                                warpBeacon = state.warpBeacons[ownPlanet.systemId],
                                warpBeaconRules = balanceConfig.warpBeacons,
                                onBuildWarpBeacon = {
                                    callbacks.runAction(TacticalSound.BUILD_START) { game.buildWarpBeacon(ownPlanet.id) }
                                },
                                onRepairWarpBeacon = {
                                    callbacks.runAction(TacticalSound.BUILD_START) { game.repairWarpBeacon(ownPlanet.id) }
                                },
                                showSubtitle = false,
                            )
                        }
                    }
                },
                // [V43] Кнопка `УЛУЧШИТЬ` закреплена внизу панели слота.
                onStartUpgrade = { slot, type ->
                    requestStartUpgrade(ownPlanet, slot.slotId, type)
                },
                slotDetailContent = { slot ->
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
                            callbacks.runAction(TacticalSound.BUILD_START) { game.buildShips(ownPlanet.id, shipType, count = count) }
                        },
                        onSpeedUpShipOrder = { orderId ->
                            callbacks.runAction(null) { game.speedUpShipBuild(ownPlanet.id, orderId) }
                        },
                        onBuildTroop = { troop, count ->
                            callbacks.runAction(TacticalSound.BUILD_START) { game.buildTroops(ownPlanet.id, troop, count) }
                        },
                        onTroopQueued = { message -> troopToast = message },
                        onSpeedUpTroopOrder = { orderId ->
                            callbacks.runAction(null) { game.speedUpTroopBuild(ownPlanet.id, orderId) }
                        },
                        onBuildOrbitalDefense = { count ->
                            callbacks.runAction(TacticalSound.BUILD_START) { game.buildOrbitalDefense(ownPlanet.id, count) }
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
                        empireFlagshipCount = panelState.empireFlagshipCount,
                        flagshipLimit = panelState.flagshipLimit,
                        balanceConfig = balanceConfig,
                        techTree = state.techTree,
                        onScanDeepSpace = {
                            callbacks.runAction(null) { game.scanDeepSpace(ownPlanet.id) }
                        },
                        deepScanReadyAt = state.deepScanCooldowns[ownPlanet.id] ?: 0L,
                        revealedCitadelCount = state.pirateCitadels.count {
                            it.discoveredByPlayer && it.isActiveAt(now)
                        },
                        // [V43] Кнопка `УЛУЧШИТЬ` уже закреплена внизу панели:
                        // в прокрутке её второй экземпляр не нужен.
                        showUpgradeButton = false,
                        rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
                        faction = state.player.faction,
                    )
                },
            )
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
        troopToast?.let { message ->
            Box(
                modifier = Modifier.fillMaxSize().zIndex(41f),
                contentAlignment = Alignment.TopCenter,
            ) {
                VisorToast(
                    message = message,
                    tone = VisorColors.AccentHighlight,
                    prefix = "КАЗАРМЫ",
                    modifier = Modifier.padding(top = 72.dp),
                )
            }
        }
    }
}

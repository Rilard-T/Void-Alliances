package com.voidalliances.app.ui

import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SimulationSpeed
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.economy.commanderProfile
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.raid.RookieShield
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Корневой экран Void Alliances.
 *
 * Подключён напрямую к [GameApiService.state] (StateFlow<GameState>): любой тик
 * авторитарного сервера перерисовывает HUD, а все действия уходят обратно
 * suspend-вызовами, поэтому UI не может рассинхронизироваться с сервером.
 */
@Composable
fun VoidAlliancesApp(
    game: GameApiService,
    modifier: Modifier = Modifier,
) {
    val state by game.state.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val otaState by OtaAssets.state.collectAsState()
    var otaOverlayDismissed by remember { mutableStateOf(false) }
    var otaOverlayMinimized by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        OtaAssets.initialize(context)
    }
    LaunchedEffect(otaState.phase, otaState.busy, otaState.cacheEmpty) {
        if (!otaState.busy && (otaState.phase == com.voidalliances.app.ota.OtaPhase.UPDATED || otaState.phase == com.voidalliances.app.ota.OtaPhase.UP_TO_DATE) && !otaState.cacheEmpty) {
            otaOverlayDismissed = true
        }
    }

    var scale by remember { mutableStateOf(MapScale.BASE) }
    var selectedPlanetId by remember {
        mutableStateOf(state.planets.firstOrNull { it.ownerId == state.player.id }?.id)
    }
    var selectedSystemId by remember {
        mutableStateOf(state.planets.firstOrNull { it.ownerId == state.player.id }?.systemId ?: state.systems.firstOrNull()?.id)
    }
    var selectedSlotId by remember { mutableStateOf<Int?>(null) }
    var selectedRemotePlanetId by remember { mutableStateOf<String?>(null) }
    var selectedAnomalyId by remember { mutableStateOf<String?>(null) }
    var showOfflineSummary by remember { mutableStateOf(game.offlineElapsedMs >= 5 * 60 * 1000L) }
    var debugPlanetId by remember { mutableStateOf<String?>(null) }
    var debugBiomeOverride by remember { mutableStateOf<Biome?>(null) }
    var planetPanelOpen by remember { mutableStateOf(false) }
    var visorVisible by remember { mutableStateOf(true) }
    var showProfile by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDebugLog by remember { mutableStateOf(false) }
    var showEmpireLog by remember { mutableStateOf(false) }
    var showAlliance by remember { mutableStateOf(false) }
    var showFleetTroops by remember { mutableStateOf(false) }
    // План загрузки «Флот и десант» по планетам: общий для раздела
    // и для окна отправки миссии с этой планеты-источника, чтобы десант
    // не приходилось набирать заново.
    var troopPlans by remember { mutableStateOf<Map<String, Map<TroopType, Int>>>(emptyMap()) }
    // Выбранный флагман по планетам: общий выбор для обоих окон состава.
    var flagshipPlans by remember { mutableStateOf<Map<String, ShipType>>(emptyMap()) }
    var allianceNameInput by remember { mutableStateOf("") }
    var allianceTagInput by remember { mutableStateOf("") }
    var allianceMessageInput by remember { mutableStateOf("") }
    var seenEmpireEventIds by remember { mutableStateOf(emptySet<String>()) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var activeReplay by remember { mutableStateOf<BattleReplay?>(null) }
    var battleSummaryReport by remember { mutableStateOf<BattleReport?>(null) }
    var battleBannerReport by remember { mutableStateOf<BattleReport?>(null) }
    var dismissedMissionIds by remember { mutableStateOf(emptySet<String>()) }
    var dismissedReportIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val seenReportIds = remember {
        state.battleReports.map { it.battleId }.toMutableSet()
    }

    val loggedEventIds = remember { mutableSetOf<String>() }
    LaunchedEffect(Unit) {
        DevLog.info("App", "Void Alliances started: planets=${state.planets.size}, systems=${state.systems.size}")
    }
    LaunchedEffect(state.empireEvents) {
        state.empireEvents.forEach { evt ->
            if (loggedEventIds.add(evt.id)) {
                DevLog.info("Empire", "${evt.kind.name}: ${evt.title}${if (evt.detail.isNotBlank()) " — ${evt.detail}" else ""}")
            }
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    // Все таймеры миссий и строек живут в серверных метках, поэтому HUD обязан
    // считать время по часам сервера. После ускорения симуляции serverTimestamp
    // законно опережает реальные часы, и системные часы давали таймеры на часы вперёд.
    var lastStateWallMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.serverTimestamp) {
        lastStateWallMs = System.currentTimeMillis()
    }
    // Игровые часы идут со скоростью сервера: на 5x/20x/60x таймеры, флоты и
    // орбиты не отстают от симуляции и не дёргаются между снимками.
    val now = state.serverTimestamp +
        ((System.currentTimeMillis() - lastStateWallMs).coerceAtLeast(0L) * state.timeScale).toLong()

    LaunchedEffect(Unit) {
        while (true) {
            runCatching { game.getPlayerState() }
            delay(500)
        }
    }
    LaunchedEffect(state.battleReports) {
        val newest = state.battleReports.lastOrNull {
            it.battleId !in seenReportIds && it.battleId !in dismissedReportIds
        }
        state.battleReports.forEach { seenReportIds += it.battleId }
        if (newest != null) {
            DevLog.info("Battle", "Report ${newest.battleId}: winner=${newest.winnerId ?: "none"}, captured=${newest.isPlanetCaptured}")
            battleBannerReport = newest
            if (newest.isPlanetCaptured) {
                val capturedPlanet = state.planet(newest.planetId)
                if (capturedPlanet != null) {
                    selectedPlanetId = capturedPlanet.id
                    selectedSystemId = capturedPlanet.systemId
                    selectedSlotId = null
                    planetPanelOpen = false
                    selectedRemotePlanetId = null
                    selectedAnomalyId = null
                    scale = MapScale.BASE
                }
            }
            if (activeReplay == null) {
                battleSummaryReport = newest
            }
        }
    }
    LaunchedEffect(error) {
        if (error != null) {
            delay(3500)
            error = null
        }
    }
    // После потери/смены владения выбранная планета может больше не принадлежать игроку.
    // Не позволяем UI показывать чужую планету как свою и переключаемся на ближайшую свою.
    LaunchedEffect(state.planets, state.player.id) {
        val selected = selectedPlanetId?.let { state.planet(it) }
        if (selected == null || selected.ownerId != state.player.id) {
            val fallback = state.planets.firstOrNull { it.ownerId == state.player.id }
            if (fallback != null) {
                selectedPlanetId = fallback.id
                selectedSystemId = fallback.systemId
            }
        }
    }

    val ownPlanet = selectedPlanetId
        ?.let { state.planet(it) }
        ?.takeIf { it.ownerId == state.player.id }
        ?: state.planets.firstOrNull { it.ownerId == state.player.id }
    val otaCacheIncomplete = otaState.declaredAssets > 0 &&
        otaState.storedAssets < otaState.declaredAssets
    val showOtaOverlay = !otaOverlayDismissed && !otaOverlayMinimized && (
        otaState.busy || otaState.cacheEmpty || otaCacheIncomplete ||
            otaState.phase == com.voidalliances.app.ota.OtaPhase.FAILED
    )
    val drawerOpen = visorVisible && ownPlanet != null && (selectedSlotId != null || planetPanelOpen || selectedRemotePlanetId != null || selectedAnomalyId != null)
    val modalOpen = showSettings || showProfile || battleSummaryReport != null ||
        showEmpireLog || showAlliance || showFleetTroops || showDebugLog ||
        showAdminPanel || showOfflineSummary || showOtaOverlay || !state.profileInitialized
    val overlayOpen = modalOpen || drawerOpen
    val debugBasePlanet = debugPlanetId?.let { state.planet(it) } ?: ownPlanet
    val debugViewPlanet = debugBasePlanet?.let { planet ->
        debugBiomeOverride?.let { planet.copy(biome = it) } ?: planet
    }
    val activeSystemId = selectedSystemId ?: ownPlanet?.systemId ?: state.systems.firstOrNull()?.id
    val safeInsets = WindowInsets.safeDrawing.union(WindowInsets.displayCutout)
    val accent = state.player.faction.visorAccent()
    val highestHq = state.planets
        .filter { it.ownerId == state.player.id }
        .maxOfOrNull { it.hqLevel } ?: 0
    val flagshipRules = (game as? com.voidalliances.core.transport.LocalServerTransport)
        ?.let { BalanceConfig.FlagshipRules() }
        ?: BalanceConfig.FlagshipRules()
    val empireFlagshipCount = remember(state) { FleetLoadout.empireFlagshipCount(state) }
    val flagshipLimit = remember(state, flagshipRules) { FleetLoadout.flagshipLimit(state, flagshipRules) }
    // Тумблер щита новичка в профиле: доступен, пока щит ещё может
    // действовать, и показывает ручное снятие из PlayerProfile.
    val rookieShield = RookieShield.toggleState(
        playerCreatedAt = state.player.createdAt,
        now = now,
        hqLevel = highestHq,
        disabledManually = state.player.rookieShieldDisabledManually,
    )
    // Сводка бонусов и колоний считается по тем же формулам, что и на сервере.
    val commander = remember(state) { state.commanderProfile() }
    val uiState = remember(state, dismissedMissionIds) {
        if (dismissedMissionIds.isEmpty()) state
        else state.copy(fleets = state.fleets.filterNot { it.missionId in dismissedMissionIds })
    }

    fun clearSelection() {
        selectedSlotId = null
        planetPanelOpen = false
        selectedRemotePlanetId = null
        selectedAnomalyId = null
    }

    fun run(block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onFailure { err ->
                    val msg = (err as? GameException)?.message ?: err.message ?: "Unknown error"
                    DevLog.warn("Action", msg)
                    error = msg
                }
        }
    }

    fun collectMissionSafely(missionId: String) {
        scope.launch {
            runCatching { game.collectMission(missionId) }
                .onSuccess { dismissedMissionIds = dismissedMissionIds + missionId }
                .onFailure { err ->
                    val gameErr = err as? GameException
                    val isMissing = gameErr?.code == GameErrorCode.NOT_FOUND ||
                        (err.message?.contains("не найдена", ignoreCase = true) == true)
                    if (isMissing) {
                        dismissedMissionIds = dismissedMissionIds + missionId
                    } else {
                        error = gameErr?.message ?: err.message
                    }
                }
        }
    }

    Box(modifier.fillMaxSize().background(VisorColors.Void)) {
        val replay = activeReplay
        if (replay != null) {
            BattleReplayScreen(
                replay = replay,
                accent = accent,
                attackerFaction = state.player.faction,
                onExit = {
                    activeReplay = null
                    battleSummaryReport = replay.report
                },
                modifier = Modifier.fillMaxSize().windowInsetsPadding(safeInsets),
            )
        } else {
            // --- 1. Слой OpenGL-сцены и карты (zIndex 0f..2f) ---
            when (scale) {
                MapScale.GALAXY -> {
                    GalaxyMapLayer(
                        state = uiState,
                        accent = accent,
                        selectedSystemId = activeSystemId,
                        onSystem = { system ->
                            selectedSystemId = system.id
                            clearSelection()
                            scale = MapScale.SYSTEM
                        },
                        showLabels = visorVisible && !overlayOpen,
                        now = now,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(safeInsets)
                            .zIndex(2f),
                    )
                }
                MapScale.SYSTEM -> {
                    // Fixed capacity prevents recreating ScreenProjection mid-flight when fleets launch/arrive.
                    val projection = remember(activeSystemId) {
                        ScreenProjection(64)
                    }
                    val systemFocusPlanetId = selectedRemotePlanetId ?: if (planetPanelOpen) ownPlanet?.id else null
                    Box(Modifier.fillMaxSize()) {
                        StarSystem3DView(
                            state = uiState,
                            accent = accent,
                            projection = projection,
                            systemId = activeSystemId,
                            focusPlanetId = systemFocusPlanetId,
                            now = now,
                            onBackgroundTap = { clearSelection() },
                            modifier = Modifier.fillMaxSize().zIndex(0f),
                        )
                        SystemMapLayer(
                            state = uiState,
                            accent = accent,
                            systemId = activeSystemId,
                            onPlanet = { planet ->
                                selectedSystemId = planet.systemId
                                if (planet.ownerId == state.player.id) {
                                    // Тап по своей планете в режиме SYSTEM плавно приближает камеру
                                    // и открывает инфо-шторку планеты вместо резкого прыжка в BASE.
                                    selectedPlanetId = planet.id
                                    selectedSlotId = null
                                    selectedRemotePlanetId = null
                                    selectedAnomalyId = null
                                    planetPanelOpen = true
                                } else {
                                    selectedAnomalyId = null
                                    selectedSlotId = null
                                    planetPanelOpen = false
                                    selectedRemotePlanetId = planet.id
                                }
                            },
                            onAnomaly = { anomaly ->
                                selectedRemotePlanetId = null
                                selectedSlotId = null
                                planetPanelOpen = false
                                selectedAnomalyId = anomaly.id
                            },
                            projection = projection,
                            backdrop = false,
                            selectedAnomalyId = selectedAnomalyId,
                            showLabels = visorVisible && !overlayOpen && selectedSlotId == null && !planetPanelOpen && selectedRemotePlanetId == null && selectedAnomalyId == null,
                            labelInsets = safeInsets,
                            now = now,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f),
                        )
                    }
                }
                MapScale.BASE -> {
                    val planet = ownPlanet
                    if (planet != null) {
                        val projection = remember(planet.id) {
                            ScreenProjection(32)
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(planet.id) {
                                    detectTapGestures { clearSelection() }
                                },
                        ) {
                            Planet3DView(
                                planet = debugViewPlanet ?: planet,
                                accent = accent,
                                projection = projection,
                                faction = state.player.faction,
                                onBackgroundTap = { clearSelection() },
                                modifier = Modifier.fillMaxSize().zIndex(0f),
                            )
                            PlanetBaseScreen(
                                planet = planet,
                                selectedSlotId = selectedSlotId,
                                onSlotSelected = { slotId ->
                                    selectedSlotId = slotId
                                    planetPanelOpen = false
                                    selectedRemotePlanetId = null
                                    selectedAnomalyId = null
                                },
                                onPlanetSelected = {
                                    selectedSlotId = null
                                    selectedRemotePlanetId = null
                                    selectedAnomalyId = null
                                    planetPanelOpen = true
                                },
                                now = now,
                                accent = accent,
                                projection = projection,
                                backdrop = false,
                                showCallouts = visorVisible && !overlayOpen,
                                showInfoButton = false,
                                labelInsets = safeInsets,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(2f),
                            )
                        }
                    } else {
                        StarfieldBackdrop(Modifier.fillMaxSize().zIndex(0f))
                    }
                }
            }

            // --- 2. Основной адаптивный HUD визора поверх OpenGL-сцены (zIndex 10f) ---
            val ownedPlanets = state.planets.filter { it.ownerId == state.player.id }
            val unreadEmpireEvents = state.empireEvents.count { it.id !in seenEmpireEventIds }
            val hasRaidUnread = state.empireEvents.any {
                it.id !in seenEmpireEventIds && it.kind == EmpireEventKind.PIRATE_RAID
            }
            val activeSystemName = activeSystemId?.let { state.system(it)?.name } ?: "—"
            val scaleHeaderLabel = when (scale) {
                MapScale.GALAXY -> "GALAXY // ${state.systems.size} SYSTEMS"
                MapScale.SYSTEM -> "SYSTEM // ${activeSystemName.uppercase()}"
                MapScale.BASE -> "BASE // ${(ownPlanet?.name ?: "—").uppercase()}"
            }

            AdaptiveHudScaffold(
                visorVisible = visorVisible,
                modifier = Modifier.zIndex(10f),
                topBar = { spec ->
                    TopTelemetryBar(
                        player = state.player,
                        // Локальный склад: вверху показываем ресурсы выбранной
                        // планеты — именно с них списывается стоимость.
                        resources = ownPlanet?.resources ?: Resources.ZERO,
                        voidCores = state.player.voidCores,
                        onProfileClick = { showProfile = true },
                        onSettingsClick = { showSettings = true },
                        settingsVisible = !overlayOpen,
                        compactOverride = !spec.showFullTelemetry,
                    )
                },
                leftContent = { _ ->
                    VisorText(scaleHeaderLabel, style = VisorType.micro, color = VisorColors.TextDim)
                    ActiveOperationsHud(
                        state = uiState,
                        now = now,
                        accent = accent,
                        onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                        onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                        onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                        onCollectMission = { mid -> collectMissionSafely(mid) },
                        onCancelMission = { mid -> run { game.cancelMission(mid) } },
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    battleBannerReport?.let { latestReport ->
                        if (battleSummaryReport == null) {
                            val won = latestReport.winnerId == state.player.id
                            val bannerAccent = if (won) accent else VisorColors.ProgressAttack
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(VisorColors.Panel.copy(alpha = 0.94f), RoundedCornerShape(2.dp))
                                    .border(1.dp, bannerAccent.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText(
                                    when {
                                        latestReport.isBloodlessCapture() -> "СЕКТОР ЗАНЯТ БЕЗ БОЯ"
                                        won -> "БОЙ ЗАВЕРШЁН · НАГРАДА НА СЧЕТУ"
                                        else -> "БОЙ ЗАВЕРШЁН"
                                    },
                                    style = VisorType.micro,
                                    color = bannerAccent,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f),
                                )
                                VisorButton(
                                    label = "ОТЧЁТ",
                                    accent = bannerAccent,
                                    onClick = { battleSummaryReport = latestReport },
                                    modifier = Modifier.width(56.dp).height(20.dp),
                                )
                                VisorButton(
                                    label = "×",
                                    accent = VisorColors.TextDim,
                                    onClick = { battleBannerReport = null },
                                    modifier = Modifier.width(22.dp).height(20.dp),
                                )
                            }
                        }
                    }
                    error?.let { message ->
                        VisorText(
                            "ERR // $message",
                            style = VisorType.micro,
                            color = VisorColors.ProgressAttack,
                            maxLines = 2,
                        )
                    }
                },
                rightContent = { _ ->
                    if (!overlayOpen) {
                        if (highestHq < 3) {
                            ProtectorateBadge()
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VisorButton(
                                label = "АЛЬЯНС",
                                accent = VisorColors.VesperaSecondary,
                                onClick = { showAlliance = true },
                                modifier = Modifier.weight(1f).height(22.dp),
                            )
                            VisorButton(
                                label = if (unreadEmpireEvents > 0) "ЖУРНАЛ $unreadEmpireEvents" else "ЖУРНАЛ",
                                accent = when {
                                    hasRaidUnread -> VisorColors.PirateRaid
                                    unreadEmpireEvents > 0 -> VisorColors.VesperaSecondary
                                    else -> VisorColors.TextDim
                                },
                                onClick = {
                                    showEmpireLog = true
                                    seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                },
                                modifier = Modifier.weight(1f).height(22.dp),
                            )
                        }
                        VisorButton(
                            label = "ФЛОТ И ДЕСАНТ",
                            accent = accent,
                            onClick = { showFleetTroops = true },
                            modifier = Modifier.fillMaxWidth().height(22.dp),
                        )
                        val speedLabel = SimulationSpeed.labelFor(state.timeScale)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VisorButton(
                                label = "LOG",
                                accent = VisorColors.VesperaSecondary,
                                onClick = { showDebugLog = true },
                                modifier = Modifier.weight(1f).height(22.dp),
                            )
                            VisorButton(
                                label = speedLabel,
                                accent = VisorColors.VesperaSecondary,
                                onClick = {
                                    val nextScale = SimulationSpeed.nextScale(game.state.value.timeScale)
                                    val transport = game as? com.voidalliances.core.transport.LocalServerTransport
                                    scope.launch {
                                        runCatching {
                                            transport?.submitCommand(
                                                com.voidalliances.core.protocol.SetSimulationSpeedCommand(scale = nextScale)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).height(22.dp),
                            )
                            VisorButton(
                                label = "DEV",
                                accent = VisorColors.VesperaSecondary,
                                onClick = { showAdminPanel = !showAdminPanel },
                                modifier = Modifier.weight(1f).height(22.dp),
                            )
                        }
                    }
                },
                bottomBar = { spec ->
                    AdaptiveBottomHudBar(
                        spec = spec,
                        scale = scale,
                        accent = accent,
                        ownedPlanets = ownedPlanets,
                        selectedPlanetId = ownPlanet?.id,
                        showInfoButton = scale == MapScale.BASE && ownPlanet != null,
                        overlayOpen = overlayOpen,
                        onInfoClick = {
                            clearSelection()
                            planetPanelOpen = true
                        },
                        onSelectColony = { colony ->
                            selectedPlanetId = colony.id
                            selectedSystemId = colony.systemId
                            clearSelection()
                            scale = MapScale.BASE
                        },
                        onSelectScale = { nextScale ->
                            scale = nextScale
                            if (nextScale == MapScale.BASE && ownPlanet != null) {
                                selectedSystemId = ownPlanet.systemId
                            }
                            clearSelection()
                        },
                        onToggleVisor = { visorVisible = !visorVisible },
                    )
                },
                minimizedToggle = {
                    VisorToggle(
                        hidden = true,
                        accent = accent,
                        onToggle = { visorVisible = true },
                    )
                },
            )

            // --- 3. Выдвижная шторка действий (zIndex 14f..15f) ---
            if (visorVisible && ownPlanet != null) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .zIndex(14f),
                ) {
                    val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
                    val slot = selectedSlotId?.let { ownPlanet.slot(it) }
                    val remotePlanet = selectedRemotePlanetId?.let { state.planet(it) }
                    val selectedAnomaly = selectedAnomalyId?.let { state.anomaly(it) }
                    if (drawerOpen) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) { detectTapGestures { clearSelection() } },
                        )
                    }
                    val isCompactOwnPlanetDrawer = scale == MapScale.SYSTEM &&
                        planetPanelOpen &&
                        slot == null &&
                        remotePlanet == null &&
                        selectedAnomaly == null
                    ActionDrawer(
                        visible = drawerOpen,
                        accent = accent,
                        onClose = { clearSelection() },
                        scrollable = drawerOpen && remotePlanet == null && selectedAnomaly == null,
                        widthFraction = if (isCompactOwnPlanetDrawer) 0.44f else spec.drawerMaxWidthFraction,
                        minWidth = if (isCompactOwnPlanetDrawer) 230.dp else 260.dp,
                        maxWidth = if (isCompactOwnPlanetDrawer) 420.dp else 640.dp,
                        modifier = Modifier.align(Alignment.CenterEnd).zIndex(15f),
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
                                        run { game.startUpgrade(ownPlanet.id, slot.slotId, type) }
                                    },
                                    onSpeedUp = {
                                        run { game.speedUpWithCores(ownPlanet.id, slot.slotId) }
                                    },
                                    onBuildShip = { shipType ->
                                        run { game.buildShips(ownPlanet.id, shipType, count = 1) }
                                    },
                                    onSpeedUpShipOrder = { orderId ->
                                        run { game.speedUpShipBuild(ownPlanet.id, orderId) }
                                    },
                                    onBuildTroop = { troop, count ->
                                        run { game.buildTroops(ownPlanet.id, troop, count) }
                                    },
                                    onBuildOrbitalDefense = { count ->
                                        run { game.buildOrbitalDefense(ownPlanet.id, count) }
                                    },
                                    onDemolish = {
                                        run { game.demolishBuilding(ownPlanet.id, slot.slotId) }
                                    },
                                    onClearError = { error = null },
                                    localResources = ownPlanet.resources,
                                    empireFlagshipCount = empireFlagshipCount,
                                    flagshipLimit = flagshipLimit,
                                )
                            }
                            remotePlanet != null -> {
                                RemotePlanetActionContent(
                                    state = state,
                                    originPlanet = ownPlanet,
                                    originOptions = state.planets.filter { it.ownerId == state.player.id },
                                    targetPlanet = remotePlanet,
                                    accent = accent,
                                    twoColumns = spec.drawerTwoColumns,
                                    troopPlans = troopPlans,
                                    onTroopPlanChange = { planetId, plan ->
                                        if (plan.isEmpty()) {
                                            troopPlans = troopPlans - planetId
                                        } else if (troopPlans[planetId] != plan) {
                                            troopPlans = troopPlans + (planetId to plan)
                                        }
                                    },
                                    flagships = flagshipPlans,
                                    onFlagshipChange = { planetId, ship ->
                                        if (flagshipPlans[planetId] != ship) {
                                            flagshipPlans = flagshipPlans + (planetId to ship)
                                        }
                                    },
                                    onLaunchMission = { origin, missionType, ships, troops, cargo ->
                                        run {
                                            game.launchFleet(
                                                LaunchFleetRequest(
                                                    originPlanetId = origin.id,
                                                    targetPlanetId = remotePlanet.id,
                                                    missionType = missionType,
                                                    ships = ships,
                                                    troops = troops,
                                                    cargo = cargo,
                                                )
                                            )
                                            selectedRemotePlanetId = null
                                        }
                                    },
                                    onClose = { selectedRemotePlanetId = null },
                                )
                            }
                            selectedAnomaly != null -> {
                                AnomalyActionContent(
                                    state = state,
                                    originPlanet = ownPlanet,
                                    originOptions = state.planets.filter { it.ownerId == state.player.id },
                                    anomaly = selectedAnomaly,
                                    now = now,
                                    accent = accent,
                                    flagships = flagshipPlans,
                                    onFlagshipChange = { planetId, ship ->
                                        if (flagshipPlans[planetId] != ship) {
                                            flagshipPlans = flagshipPlans + (planetId to ship)
                                        }
                                    },
                                    onRaid = { origin, ships ->
                                        run {
                                            game.raidAnomaly(
                                                RaidAnomalyRequest(
                                                    originPlanetId = origin.id,
                                                    anomalyId = selectedAnomaly.id,
                                                    ships = ships,
                                                )
                                            )
                                            selectedAnomalyId = null
                                        }
                                    },
                                    onClose = { selectedAnomalyId = null },
                                )
                            }
                            planetPanelOpen -> {
                                val lastBattle = state.battleReports.lastOrNull()
                                PlanetActionContent(
                                    planet = ownPlanet,
                                    faction = state.player.faction,
                                    now = now,
                                    lastBattleId = lastBattle?.battleId,
                                    accent = accent,
                                    onOpenReplay = { battleId ->
                                        val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                                        if (rep != null) {
                                            battleSummaryReport = rep
                                        }
                                    },
                                    localResources = ownPlanet.resources,
                                    onOpenBase = if (scale == MapScale.SYSTEM) {
                                        {
                                            selectedSystemId = ownPlanet.systemId
                                            clearSelection()
                                            scale = MapScale.BASE
                                        }
                                    } else {
                                        null
                                    },
                                    onOpenFleetTroops = {
                                        clearSelection()
                                        showFleetTroops = true
                                    },
                                    onOpenTransfer = if (ownedPlanets.size > 1) {
                                        {
                                            planetPanelOpen = false
                                            selectedSlotId = null
                                            selectedAnomalyId = null
                                            selectedRemotePlanetId = ownPlanet.id
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (showAdminPanel) {
                DevMenuDialog(
                    game = game,
                    state = state,
                    selectedPlanetId = selectedPlanetId,
                    onDismiss = { showAdminPanel = false },
                    scope = scope,
                )
            }

            // Новый мир: пока профиль не инициализирован, показываем стартовый экран
            // с вводом имени и выбором расы. Без него игра не начинается.
            if (!state.profileInitialized) {
                StartProfileDialog(
                    initialFaction = state.player.faction,
                    onConfirm = { nickname, faction ->
                        run { game.initializeProfile(nickname, faction) }
                    },
                )
            }
            if (showProfile) {
                ProfileDialog(
                    player = state.player,
                    profile = commander,
                    ownedCosmetics = state.ownedCosmetics,
                    onEquip = { itemId -> run { game.equipCosmetic(itemId) } },
                    rookieShieldAvailable = rookieShield.available,
                    rookieShieldEnabled = rookieShield.active,
                    onToggleRookieShield = { enabled -> run { game.setRookieShieldEnabled(enabled) } },
                    onSelectPlanet = { planetId ->
                        val target = state.planet(planetId)
                        if (target != null && target.ownerId == state.player.id) {
                            selectedPlanetId = target.id
                            selectedSystemId = target.systemId
                            selectedSlotId = null
                            selectedRemotePlanetId = null
                            selectedAnomalyId = null
                            planetPanelOpen = false
                            scale = MapScale.BASE
                        }
                        showProfile = false
                    },
                    onDismiss = { showProfile = false },
                )
            }
            if (showSettings) {
                SettingsDialog(
                    visorVisible = visorVisible,
                    onToggleVisor = { visorVisible = !visorVisible },
                    debugPlanetName = debugBasePlanet?.name ?: "-",
                    debugBiomeName = (debugBiomeOverride ?: debugBasePlanet?.biome)?.name ?: "-",
                    onCyclePlanet = {
                        val planets = state.planets
                        if (planets.isNotEmpty()) {
                            val currentId = debugPlanetId ?: ownPlanet?.id
                            val idx = planets.indexOfFirst { it.id == currentId }
                            val next = planets.getOrNull(if (idx < 0) 0 else (idx + 1) % planets.size)
                            debugPlanetId = next?.id
                            debugBiomeOverride = null
                        }
                    },
                    onCycleBiome = {
                        val biomes = Biome.entries
                        val current = debugBiomeOverride ?: debugBasePlanet?.biome ?: Biome.TERRAN
                        val idx = biomes.indexOf(current).coerceAtLeast(0)
                        debugBiomeOverride = biomes[(idx + 1) % biomes.size]
                    },
                    onResetDebug = {
                        debugPlanetId = null
                        debugBiomeOverride = null
                    },
                    onResetSession = { run { game.resetSession() } },
                    onDismiss = { showSettings = false },
                )
            }
            battleSummaryReport?.let { report ->
                BattleSummaryDialog(
                    report = report,
                    localPlayerId = state.player.id,
                    accent = accent,
                    onDismiss = {
                        if (report.battleId !in dismissedReportIds) {
                            dismissedReportIds = dismissedReportIds + report.battleId
                        }
                        battleSummaryReport = null
                    },
                    onWatchReplay = {
                        if (report.battleId !in dismissedReportIds) {
                            dismissedReportIds = dismissedReportIds + report.battleId
                        }
                        battleSummaryReport = null
                        activeReplay = report.toReplay()
                    },
                )
            }
            if (showOtaOverlay) {
                OtaLoadingOverlay(
                    state = otaState,
                    onRetry = { OtaAssets.checkForUpdates(scope) },
                    onEnterWithoutDownload = { otaOverlayDismissed = true },
                    onMinimize = { otaOverlayMinimized = true },
                    modifier = Modifier.zIndex(30f),
                )
            }
            if (showAlliance) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .zIndex(30f)
                        .background(VisorColors.Void.copy(alpha = 0.96f))
                        .safeDrawingPadding()
                        .imePadding()
                        .pointerInput(Unit) { detectTapGestures { showAlliance = false } },
                    contentAlignment = Alignment.Center,
                ) {
                    val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
                    VisorPanel(
                        accent = VisorColors.VesperaSecondary,
                        containerAlpha = 0.98f,
                        consumeClicks = true,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .widthIn(max = spec.modalMaxWidth.coerceAtMost(500.dp))
                            .heightIn(max = (maxHeight * 0.90f).coerceAtLeast(240.dp)),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val alliance = state.playerAlliance()
                            VisorText("АЛЬЯНС", style = VisorType.title, color = VisorColors.TextPrimary)
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (alliance == null) {
                                    VisorText("ВЫ НЕ СОСТОИТЕ В АЛЬЯНСЕ", style = VisorType.micro, color = VisorColors.TextDim)
                                    state.alliances.take(8).forEach { candidate ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            VisorText("${candidate.tag} · ${candidate.name} · ${candidate.members.size}", style = VisorType.micro, color = VisorColors.TextPrimary, modifier = Modifier.weight(1f))
                                            VisorButton(
                                                label = "ВСТУПИТЬ",
                                                accent = VisorColors.VesperaAccent,
                                                onClick = { run { game.joinAlliance(candidate.id) } },
                                                modifier = Modifier.width(84.dp).height(20.dp),
                                            )
                                        }
                                    }
                                    BasicTextField(
                                        value = allianceNameInput,
                                        onValueChange = { allianceNameInput = it },
                                        textStyle = TextStyle(color = VisorColors.TextPrimary),
                                        modifier = Modifier.fillMaxWidth().background(VisorColors.Void).border(1.dp, VisorColors.Hairline).padding(6.dp),
                                        decorationBox = { inner ->
                                            if (allianceNameInput.isBlank()) VisorText("НАЗВАНИЕ", style = VisorType.micro, color = VisorColors.TextDim)
                                            inner()
                                        },
                                    )
                                    BasicTextField(
                                        value = allianceTagInput,
                                        onValueChange = { allianceTagInput = it },
                                        textStyle = TextStyle(color = VisorColors.TextPrimary),
                                        modifier = Modifier.fillMaxWidth().background(VisorColors.Void).border(1.dp, VisorColors.Hairline).padding(6.dp),
                                        decorationBox = { inner ->
                                            if (allianceTagInput.isBlank()) VisorText("ТЕГ", style = VisorType.micro, color = VisorColors.TextDim)
                                            inner()
                                        },
                                    )
                                    VisorButton(
                                        label = "СОЗДАТЬ",
                                        accent = VisorColors.VesperaAccent,
                                        onClick = { run { game.createAlliance(allianceNameInput, allianceTagInput) } },
                                        modifier = Modifier.width(100.dp).height(22.dp),
                                    )
                                } else {
                                    VisorText("${alliance.tag} · ${alliance.name}", style = VisorType.label, color = VisorColors.TextPrimary)
                                    VisorText("УЧАСТНИКИ", style = VisorType.micro, color = VisorColors.TextDim)
                                    alliance.members.take(12).forEach { member ->
                                        VisorText("${member.nickname} · ${member.role.displayName} · ${member.faction.displayName}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                    }
                                    VisorText("ЧАТ", style = VisorType.micro, color = VisorColors.TextDim)
                                    alliance.messages.takeLast(8).forEach { message ->
                                        VisorText("${message.senderId}: ${message.text}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                    }
                                    BasicTextField(
                                        value = allianceMessageInput,
                                        onValueChange = { allianceMessageInput = it },
                                        textStyle = TextStyle(color = VisorColors.TextPrimary),
                                        modifier = Modifier.fillMaxWidth().background(VisorColors.Void).border(1.dp, VisorColors.Hairline).padding(6.dp),
                                        decorationBox = { inner ->
                                            if (allianceMessageInput.isBlank()) VisorText("СООБЩЕНИЕ", style = VisorType.micro, color = VisorColors.TextDim)
                                            inner()
                                        },
                                    )
                                    val canSendAllianceMessage = allianceMessageInput.trim().isNotEmpty()
                                    VisorButton(
                                        label = "ОТПРАВИТЬ",
                                        accent = VisorColors.VesperaAccent,
                                        enabled = canSendAllianceMessage,
                                        onClick = {
                                            val text = allianceMessageInput.trim()
                                            if (text.isNotEmpty()) {
                                                scope.launch {
                                                    runCatching { game.sendAllianceMessage(text) }
                                                }
                                                allianceMessageInput = ""
                                            }
                                        },
                                        modifier = Modifier.width(100.dp).height(22.dp),
                                    )
                                    VisorText("ДИПЛОМАТИЯ", style = VisorType.micro, color = VisorColors.TextDim)
                                    state.otherPlayers.take(6).forEach { other ->
                                        val status = alliance.diplomacy[other.id] ?: DiplomaticStatus.NEUTRAL
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            VisorText("${other.nickname} · ${status.displayName}", style = VisorType.micro, color = VisorColors.TextPrimary, modifier = Modifier.weight(1f))
                                            VisorButton(label = "С", accent = VisorColors.VesperaAccent, onClick = { run { game.setAllianceDiplomacy(other.id, DiplomaticStatus.ALLY) } }, modifier = Modifier.width(24.dp).height(18.dp))
                                            VisorButton(label = "Н", accent = VisorColors.TextDim, onClick = { run { game.setAllianceDiplomacy(other.id, DiplomaticStatus.NEUTRAL) } }, modifier = Modifier.width(24.dp).height(18.dp))
                                            VisorButton(label = "В", accent = VisorColors.ProgressAttack, onClick = { run { game.setAllianceDiplomacy(other.id, DiplomaticStatus.ENEMY) } }, modifier = Modifier.width(24.dp).height(18.dp))
                                        }
                                    }
                                    VisorButton(
                                        label = "ПОКИНУТЬ",
                                        accent = VisorColors.ProgressAttack,
                                        onClick = { run { game.leaveAlliance() } },
                                        modifier = Modifier.width(100.dp).height(22.dp),
                                    )
                                }
                            }
                            VisorButton(
                                label = "ЗАКРЫТЬ",
                                accent = VisorColors.TextDim,
                                onClick = { showAlliance = false },
                                modifier = Modifier.width(80.dp).height(22.dp),
                            )
                        }
                    }
                }
            }
            if (showFleetTroops) {
                FleetTroopScreen(
                    state = state,
                    accent = accent,
                    plans = troopPlans,
                    onPlansChange = { troopPlans = it },
                    flagships = flagshipPlans,
                    onFlagshipsChange = { flagshipPlans = it },
                    flagshipLimit = flagshipLimit,
                    onClose = { showFleetTroops = false },
                    modifier = Modifier.zIndex(30f),
                )
            }
            if (showDebugLog) {
                DebugLogOverlay(
                    onClose = { showDebugLog = false },
                    modifier = Modifier.zIndex(30f),
                )
            }
            if (showEmpireLog) {
                // Плотный фон (>= 0.96f) поверх HUD (zIndex 30f) с перехватом всех кликов.
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .zIndex(30f)
                        .background(VisorColors.Void.copy(alpha = 0.97f))
                        .safeDrawingPadding()
                        .pointerInput(Unit) { detectTapGestures { showEmpireLog = false } },
                    contentAlignment = Alignment.Center,
                ) {
                    val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
                    VisorPanel(
                        accent = accent,
                        containerAlpha = 0.98f,
                        consumeClicks = true,
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .widthIn(max = spec.modalMaxWidth)
                            .heightIn(max = (maxHeight * 0.88f).coerceAtLeast(240.dp)),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText("ЖУРНАЛ СОБЫТИЙ ИМПЕРИИ", style = VisorType.title, color = VisorColors.TextPrimary)
                                VisorButton(
                                    label = "[ X ]",
                                    accent = VisorColors.TextDim,
                                    onClick = { showEmpireLog = false },
                                    modifier = Modifier.width(42.dp).height(22.dp),
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                            val events = state.empireEvents.takeLast(24).reversed()
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (events.isEmpty()) {
                                    VisorText("СОБЫТИЙ ПОКА НЕТ", style = VisorType.micro, color = VisorColors.TextDim)
                                } else {
                                    events.forEach { event ->
                                        val isRaid = event.kind == EmpireEventKind.PIRATE_RAID
                                        val eventColor = when {
                                            isRaid -> VisorColors.PirateRaid
                                            event.kind == EmpireEventKind.BATTLE_LOST || event.kind == EmpireEventKind.ANOMALY_FAILED -> VisorColors.ProgressAttack
                                            else -> accent
                                        }
                                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                VisorBadge(
                                                    text = if (isRaid) "PIRATE_RAID" else event.kind.displayName,
                                                    color = eventColor,
                                                )
                                                VisorText(formatEventTime(event.timestamp, now), style = VisorType.micro, color = VisorColors.TextDim)
                                            }
                                            VisorText(event.title, style = VisorType.micro, color = VisorColors.TextPrimary, maxLines = 2)
                                            if (event.detail.isNotBlank()) {
                                                VisorText(event.detail, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
                                            }
                                            if (event.battleId != null) {
                                                VisorButton(
                                                    label = "ОТЧЁТ",
                                                    accent = VisorColors.VesperaSecondary,
                                                    onClick = {
                                                        val rep = state.battleReports.firstOrNull { it.battleId == event.battleId }
                                                        if (rep != null) battleSummaryReport = rep
                                                    },
                                                    modifier = Modifier.width(72.dp).height(20.dp),
                                                )
                                            }
                                        }
                                        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                                    }
                                }
                            }
                            VisorButton(
                                label = "ЗАКРЫТЬ",
                                accent = VisorColors.TextDim,
                                onClick = { showEmpireLog = false },
                                modifier = Modifier.width(80.dp).height(22.dp),
                            )
                        }
                    }
                }
            }
            if (showOfflineSummary) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(30f)
                        .background(VisorColors.Void.copy(alpha = 0.96f))
                        .safeDrawingPadding()
                        .pointerInput(Unit) { detectTapGestures { showOfflineSummary = false } },
                    contentAlignment = Alignment.Center,
                ) {
                    VisorPanel(
                        accent = accent,
                        containerAlpha = 0.98f,
                        consumeClicks = true,
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .widthIn(max = 380.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            VisorText("ПОКА ВАС НЕ БЫЛО", style = VisorType.label, color = VisorColors.TextPrimary)
                            VisorText("Прошло: ${formatDuration(game.offlineElapsedMs)}", style = VisorType.micro, color = VisorColors.TextDim)
                            VisorText("Сервер начислил офлайн-прогресс", style = VisorType.micro, color = VisorColors.TextDim)
                            VisorButton(
                                label = "OK",
                                accent = accent,
                                onClick = { showOfflineSummary = false },
                                modifier = Modifier.width(80.dp).height(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun formatEventTime(timestamp: Long, now: Long): String {
    val diff = (now - timestamp).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "только что"
        diff < 3_600_000L -> "${diff / 60_000L} мин назад"
        else -> java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    }
}

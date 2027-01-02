package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.economy.CommanderProfile
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class AppModalHostState(
    val game: GameApiService,
    val state: GameState,
    val scope: CoroutineScope,
    val accent: Color,
    val now: Long,
    val safeInsets: WindowInsets,
    val ownPlanet: Planet?,
    val selectedPlanetId: String?,
    val commander: CommanderProfile,
    val rookieShieldAvailable: Boolean,
    val rookieShieldEnabled: Boolean,
    val visorVisible: Boolean,
    val hudScalePercent: Int,
    val debugPlanetName: String,
    val debugBiomeName: String,
    val speedLabel: String,
    val galaxyDemoEnabled: Boolean,
    val hudChromeV41: Boolean,
    val hudTunerEnabled: Boolean,
    val showExitConfirm: Boolean,
    val showAdminPanel: Boolean,
    val showProfile: Boolean,
    val showCosmetics: Boolean,
    val showSettings: Boolean,
    val battleSummaryReport: BattleReport?,
    val activeReplay: BattleReplay?,
    val showAlliance: Boolean,
    val allianceNameInput: String,
    val allianceTagInput: String,
    val allianceMessageInput: String,
    val showContracts: Boolean,
    val showBaseSlots: Boolean,
    val orbitFlagshipRenameTarget: Pair<String, String>?,
    val showEmpireOverview: Boolean,
    val showPrologue: Boolean,
    val prologueStatus: com.voidalliances.core.tutorial.PrologueTrackerStatus =
        com.voidalliances.core.tutorial.PrologueTracker.status(state),
    val showTech: Boolean,
    val showFleetTroops: Boolean,
    val troopPlans: Map<String, Map<TroopType, Int>>,
    val flagshipLimit: Int,
    val cargoRunTargetId: String?,
    val fleetTabRequest: Int?,
    /** [V65h-2] Фокус `ФЛОТ → ФЛАГМАНЫ` на выбранном флагмане (ключ `FlagshipNames.key`). */
    val fleetFlagshipFocusKey: String? = null,
    val showDebugLog: Boolean,
    val showEmpireLog: Boolean,
    val showOfflineSummary: Boolean,
)

internal class AppModalHostCallbacks(
    val runAction: (TacticalSound?, suspend () -> Unit) -> Unit,
    val onDismissExitConfirm: () -> Unit,
    val onExitApp: () -> Unit,
    val onDismissAdminPanel: () -> Unit,
    val onOpenDebugLogFromAdmin: () -> Unit,
    val onToggleGalaxyDemo: (Boolean) -> Unit,
    val onToggleHudChrome: (Boolean) -> Unit,
    val onToggleHudTunerFromAdmin: (Boolean) -> Unit,
    val onSelectPlanetFromProfile: (String) -> Unit,
    val onDismissProfile: () -> Unit,
    val onDismissCosmetics: () -> Unit,
    val onToggleVisor: () -> Unit,
    val onSelectHudScale: (Int) -> Unit,
    val onCycleDebugPlanet: () -> Unit,
    val onCycleDebugBiome: () -> Unit,
    val onResetDebug: () -> Unit,
    val onOpenCosmeticsFromSettings: () -> Unit,
    val onOpenAllianceFromSettings: () -> Unit,
    val onOpenDevMenuFromSettings: (() -> Unit)?,
    val onCycleSpeed: () -> Unit,
    val onRequestExitFromSettings: () -> Unit,
    val onDismissSettings: () -> Unit,
    val onDismissBattleSummary: (BattleReport) -> Unit,
    val onWatchBattleReplay: (BattleReport) -> Unit,
    val onExitBattleReplay: (BattleReplay) -> Unit,
    val onAllianceNameChange: (String) -> Unit,
    val onAllianceTagChange: (String) -> Unit,
    val onAllianceMessageChange: (String) -> Unit,
    val onCloseAlliance: () -> Unit,
    val onCloseContracts: () -> Unit,
    val onCloseBaseSlots: () -> Unit,
    val onPickBaseSlot: (Int) -> Unit,
    val onSaveOrbitFlagshipRename: (String, String) -> Unit,
    val onDismissOrbitFlagshipRename: () -> Unit,
    val onSelectColonyFromOverview: (Planet) -> Unit,
    val onSelectSystemFromOverview: (StarSystem) -> Unit,
    val onCloseEmpireOverview: () -> Unit,
    val onDismissPrologue: () -> Unit,
    val onClosePrologue: () -> Unit,
    val onOpenBaseForLab: (String) -> Unit,
    val onCloseTech: () -> Unit,
    val onTroopPlansChange: (Map<String, Map<TroopType, Int>>) -> Unit,
    val onCloseFleetTroops: () -> Unit,
    val onCloseDebugLog: () -> Unit,
    val onOpenBattleReportFromLog: (String) -> Unit,
    val onCloseEmpireLog: () -> Unit,
    val onDismissOfflineSummary: () -> Unit,
    /** [V65h-2] Переход в Верфь для заказа нового транспорта из `ФЛОТ → ТРАНСПОРТ`. */
    val onOpenShipyardFor: (String) -> Unit = {},
)

/**
 * Единый верхний модальный слой строго поверх всего HUD и шторок (`zIndex 40f`).
 *
 * `HudScaleScope` и `CompositionLocalProvider` остаются снаружи вызова хоста
 * в [VoidAlliancesApp]. Порядок веток `if (showX)` фиксирован 1-в-1.
 */
@Composable
internal fun AppModalHost(
    hostState: AppModalHostState,
    callbacks: AppModalHostCallbacks,
) {
    val game = hostState.game
    val state = hostState.state
    val scope = hostState.scope
    val accent = hostState.accent
    val now = hostState.now
    val ownPlanet = hostState.ownPlanet
    fun run(sound: TacticalSound? = null, block: suspend () -> Unit) {
        callbacks.runAction(sound, block)
    }

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(40f),
    ) {
        // [V54] Плотная подложка поверх всего `HudOverlay`: визор, боковые
        // бары и шар дока не просвечивают сквозь текст модалки.
        Box(
            Modifier
                .fillMaxSize()
                .background(VisorColors.HudModalScrim),
        )
        if (hostState.showExitConfirm) {
            ExitConfirmDialog(
                accent = accent,
                onDismiss = callbacks.onDismissExitConfirm,
                onExit = callbacks.onExitApp,
            )
        }
        if (hostState.showAdminPanel && BuildConfig.ENABLE_DEV_MENU) {
            DevMenuDialog(
                game = game,
                state = state,
                selectedPlanetId = hostState.selectedPlanetId,
                onDismiss = callbacks.onDismissAdminPanel,
                scope = scope,
                accent = accent,
                galaxyDemoEnabled = hostState.galaxyDemoEnabled,
                // [V43] Технический `DEBUG LOG` живёт только в `DEV MENU`.
                onOpenDebugLog = callbacks.onOpenDebugLogFromAdmin,
                onToggleGalaxyDemo = callbacks.onToggleGalaxyDemo,
                hudChromeV41 = hostState.hudChromeV41,
                onToggleHudChrome = callbacks.onToggleHudChrome,
                hudTunerEnabled = hostState.hudTunerEnabled,
                // [V44b] Включение сразу закрывает `DEV MENU`: чип и
                // панель тюнера живут в корневом слое, а не в модалке.
                onToggleHudTuner = callbacks.onToggleHudTunerFromAdmin,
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
        if (hostState.showProfile) {
            ProfileDialog(
                player = state.player,
                profile = hostState.commander,
                rookieShieldAvailable = hostState.rookieShieldAvailable,
                rookieShieldEnabled = hostState.rookieShieldEnabled,
                onToggleRookieShield = { enabled -> run { game.setRookieShieldEnabled(enabled) } },
                themeAccent = accent,
                activeRaids = state.activeRaids,
                now = now,
                flagshipCount = FleetLoadout.empireFlagshipCount(state),
                autoRouteCount = state.player.cargoAutoRoutes.size,
                onSelectPlanet = callbacks.onSelectPlanetFromProfile,
                onDismiss = callbacks.onDismissProfile,
            )
        }
        if (hostState.showCosmetics) {
            CosmeticsDialog(
                player = state.player,
                ownedCosmetics = state.ownedCosmetics,
                onEquip = { itemId -> run { game.equipCosmetic(itemId) } },
                themeAccent = accent,
                onDismiss = callbacks.onDismissCosmetics,
            )
        }
        if (hostState.showSettings) {
            SettingsDialog(
                visorVisible = hostState.visorVisible,
                onToggleVisor = callbacks.onToggleVisor,
                accent = accent,
                playerFaction = state.player.faction,
                hudScale = hostState.hudScalePercent,
                onSelectHudScale = callbacks.onSelectHudScale,
                debugPlanetName = hostState.debugPlanetName,
                debugBiomeName = hostState.debugBiomeName,
                onCyclePlanet = callbacks.onCycleDebugPlanet,
                onCycleBiome = callbacks.onCycleDebugBiome,
                onResetDebug = callbacks.onResetDebug,
                onResetSession = { run { game.resetSession() } },
                // [V41-polish2] Экраны, чьих кнопок больше нет в верхнем баре,
                // остаются доступны из `НАСТРОЕК`.
                onOpenCosmetics = callbacks.onOpenCosmeticsFromSettings,
                onOpenAlliance = callbacks.onOpenAllianceFromSettings,
                // [V43] Быстрый доступ к `DEV MENU` и скорости
                // времени без кнопки `1x` в верхнем баре.
                onOpenDevMenu = callbacks.onOpenDevMenuFromSettings,
                speedLabel = hostState.speedLabel,
                onCycleSpeed = callbacks.onCycleSpeed,
                onRequestExit = callbacks.onRequestExitFromSettings,
                onDismiss = callbacks.onDismissSettings,
            )
        }
        hostState.battleSummaryReport?.let { report ->
            BattleSummaryDialog(
                report = report,
                localPlayerId = state.player.id,
                accent = accent,
                onDismiss = { callbacks.onDismissBattleSummary(report) },
                onWatchReplay = { callbacks.onWatchBattleReplay(report) },
            )
        }
        hostState.activeReplay?.let { replay ->
            BattleReplayScreen(
                replay = replay,
                accent = accent,
                attackerFaction = state.player.faction,
                localPlayerId = state.player.id,
                onExit = { callbacks.onExitBattleReplay(replay) },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(hostState.safeInsets),
            )
        }
        if (hostState.showAlliance) {
            AllianceCompactModal(
                state = state,
                accent = accent,
                allianceNameInput = hostState.allianceNameInput,
                onAllianceNameChange = callbacks.onAllianceNameChange,
                allianceTagInput = hostState.allianceTagInput,
                onAllianceTagChange = callbacks.onAllianceTagChange,
                messageInput = hostState.allianceMessageInput,
                onMessageInputChange = callbacks.onAllianceMessageChange,
                onJoinAlliance = { id -> run { game.joinAlliance(id) } },
                onCreateAlliance = { name, tag -> run { game.createAlliance(name, tag) } },
                onSendMessage = { text ->
                    scope.launch {
                        runCatching { game.sendAllianceMessage(text) }
                    }
                },
                onSetDiplomacy = { playerId, status ->
                    run { game.setAllianceDiplomacy(playerId, status) }
                },
                onLeaveAlliance = { run { game.leaveAlliance() } },
                onClose = callbacks.onCloseAlliance,
                onAcceptApplication = { applicationId ->
                    run { game.acceptAllianceApplication(applicationId) }
                },
                onRejectApplication = { applicationId ->
                    run { game.rejectAllianceApplication(applicationId) }
                },
            )
        }
        if (hostState.showContracts) {
            ContractsScreen(
                state = state,
                accent = accent,
                now = now,
                onAccept = { contractId, planetId ->
                    run { game.acceptContract(contractId, planetId) }
                },
                onDeliver = { contractId, planetId ->
                    run { game.deliverContract(contractId, planetId) }
                },
                onDecline = { contractId -> run { game.declineContract(contractId) } },
                onReplace = { contractId -> run { game.replaceContract(contractId) } },
                onSpeedUpRefresh = { run { game.speedUpContractRefresh() } },
                onClaimDailyTask = { taskId, planetId ->
                    run { game.claimDailyTask(taskId, planetId) }
                },
                onClaimDailySeriesBonus = { planetId ->
                    run { game.claimDailySeriesBonus(planetId) }
                },
                onClose = callbacks.onCloseContracts,
            )
        }

        // [UX-01] Реестр слотов: тап по строке закрывает его и
        // сразу открывает выбранный слот в `ActionDrawer`.
        if (hostState.showBaseSlots && ownPlanet != null) {
            ColonySlotsRegistryModal(
                planet = ownPlanet,
                accent = accent,
                now = now,
                onClose = callbacks.onCloseBaseSlots,
                onPickSlot = callbacks.onPickBaseSlot,
            )
        }
        hostState.orbitFlagshipRenameTarget?.let { (flagshipKey, initialName) ->
            FlagshipRenameDialog(
                title = "ПЕРЕИМЕНОВАТЬ ФЛАГМАН",
                initialName = initialName,
                accent = accent,
                onSave = { newName -> callbacks.onSaveOrbitFlagshipRename(flagshipKey, newName) },
                onDismiss = callbacks.onDismissOrbitFlagshipRename,
            )
        }
        // [UX-02] Сводка колоний «Империя»: тап по колонии закрывает окно и
        // переводит камеру/контекст в режим БАЗА.
        if (hostState.showEmpireOverview) {
            EmpireOverviewDialog(
                state = state,
                selectedPlanetId = hostState.selectedPlanetId ?: ownPlanet?.id,
                accent = accent,
                now = now,
                onSelectColony = callbacks.onSelectColonyFromOverview,
                onSelectSystem = callbacks.onSelectSystemFromOverview,
                onClose = callbacks.onCloseEmpireOverview,
            )
        }
        if (hostState.showPrologue) {
            PrologueDialog(
                state = state,
                accent = accent,
                status = hostState.prologueStatus,
                onClaim = { stepId -> run { game.claimPrologueReward(stepId) } },
                onDismiss = callbacks.onDismissPrologue,
                onClose = callbacks.onClosePrologue,
            )
        }
        if (hostState.showTech) {
            TechScreen(
                state = state,
                accent = accent,
                now = now,
                initialPlanetId = ownPlanet?.id,
                onStartResearch = { techId, planetId ->
                    run(TacticalSound.BUILD_START) { game.startResearch(techId, planetId) }
                },
                onCancelResearch = { run { game.cancelResearch() } },
                onSpeedUpResearch = { run { game.speedUpResearch() } },
                onOpenBaseForLab = callbacks.onOpenBaseForLab,
                onClose = callbacks.onCloseTech,
            )
        }
        if (hostState.showFleetTroops) {
            FleetTroopScreen(
                state = state,
                accent = accent,
                plans = hostState.troopPlans,
                onPlansChange = callbacks.onTroopPlansChange,
                flagshipLimit = hostState.flagshipLimit,
                now = now,
                initialTransportTargetId = hostState.cargoRunTargetId,
                initialFleetTab = hostState.fleetTabRequest,
                initialFlagshipKey = hostState.fleetFlagshipFocusKey,
                onOpenShipyard = callbacks.onOpenShipyardFor,
                onRenameFlagship = { flagshipId, name ->
                    run { game.renameFlagship(flagshipId, name) }
                },
                onToggleFlagshipAvoidCombat = { flagshipId, enabled ->
                    run { game.setFlagshipAvoidCombat(flagshipId, enabled) }
                },
                onUpgradeFlagship = { planetId, flagship ->
                    run { game.upgradeFlagship(planetId, flagship) }
                },
                onRepairFlagship = { planetId, flagship ->
                    run { game.repairFlagship(planetId, flagship) }
                },
                templates = state.player.flagshipTemplates,
                onApplyTemplate = { planetId, flagship, template ->
                    run { game.applyFlagshipTemplate(template.id, planetId, flagship) }
                },
                onSaveTemplate = { name, troops, escorts ->
                    run { game.saveFlagshipTemplate(name, troops, escorts) }
                },
                onLoadEscort = { planetId, flagship, escorts ->
                    run { game.loadFlagship(planetId, flagship, escorts) }
                },
                onTransferEscort = { planetId, flagship, ship, delta ->
                    run { game.transferFlagshipEscort(planetId, flagship, ship, delta) }
                },
                onUnloadEscort = { planetId, flagship ->
                    run { game.unloadFlagship(planetId, flagship) }
                },
                cargoRoutes = state.player.cargoAutoRoutes,
                cargoRouteLimit = CargoRouteOps.limitFor(state),
                onCreateCargoRoute = { route ->
                    run {
                        game.createBidirectionalCargoAutoRoute(
                            fromPlanetId = route.fromPlanetId,
                            toPlanetId = route.toPlanetId,
                            metalAmount = route.metalAmount,
                            gasAmount = route.gasAmount,
                            crystalsAmount = route.crystalAmount,
                            keepReserveMetal = route.keepReserveMetal,
                            keepReserveGas = route.keepReserveGas,
                            keepReserveCrystals = route.keepReserveCrystal,
                            returnMetalAmount = route.returnMetalAmount,
                            returnGasAmount = route.returnGasAmount,
                            returnCrystalAmount = route.returnCrystalAmount,
                            reservePercent = route.reservePercent,
                        )
                    }
                },
                onToggleCargoRoute = { routeId, enabled ->
                    run { game.toggleCargoAutoRoute(routeId, enabled) }
                },
                onDeleteCargoRoute = { routeId ->
                    run { game.deleteCargoAutoRoute(routeId) }
                },
                onRelocateFlagship = { originId, targetId, flagship, ships, troops ->
                    run(TacticalSound.WARP_ENGAGE) {
                        // Личное имя носителя кочует на ключ планеты назначения:
                        // иначе после переброски флагман потерял бы своё название.
                        // [V62e-4c] Сначала фиксируем имя, затем выполняем
                        // успешную переброску, и только после неё переименовываем:
                        // при отказе launchFleet состояние остаётся прежним.
                        val relocateName = FlagshipNames.nameOf(state.player, originId, flagship)
                        // [V62e-7a] Сервер сам забирает ангар (эскорт и
                        // погруженный десант) из FlagshipLoad: выгружать
                        // его перед стартом больше не нужно.
                        game.launchFleet(
                            LaunchFleetRequest(
                                originPlanetId = originId,
                                targetPlanetId = targetId,
                                missionType = MissionType.DEPLOY,
                                ships = mapOf(flagship to 1),
                                troops = troops,
                            )
                        )
                        game.renameFlagship(
                            FlagshipNames.key(targetId, flagship),
                            relocateName,
                        )
                    }
                },
                onLaunchTransport = { originId, targetId, ships, cargo ->
                    run(TacticalSound.WARP_ENGAGE) {
                        game.launchFleet(
                            LaunchFleetRequest(
                                originPlanetId = originId,
                                targetPlanetId = targetId,
                                missionType = MissionType.TRANSPORT,
                                ships = ships,
                                cargo = cargo,
                            )
                        )
                    }
                },
                onClose = callbacks.onCloseFleetTroops,
            )
        }
        if (hostState.showDebugLog) {
            DebugLogOverlay(
                onClose = callbacks.onCloseDebugLog,
            )
        }
        if (hostState.showEmpireLog) {
            EmpireLogDialog(
                events = state.empireEvents,
                now = now,
                onOpenBattleReport = callbacks.onOpenBattleReportFromLog,
                onClose = callbacks.onCloseEmpireLog,
            )
        }
        if (hostState.showOfflineSummary) {
            OfflineSummaryDialog(
                summary = state.lastOfflineSummary,
                elapsedMs = game.offlineElapsedMs,
                accent = accent,
                onDismiss = callbacks.onDismissOfflineSummary,
            )
        }
    }
}

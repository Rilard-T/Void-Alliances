package com.voidalliances.core.server

import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.protocol.CommandAcceptedEvent
import com.voidalliances.core.protocol.CommandFailedEvent
import com.voidalliances.core.protocol.GameSnapshot
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.ServerEvent
import com.voidalliances.core.protocol.SetSimulationSpeedCommand
import com.voidalliances.core.protocol.SnapshotUpdatedEvent
import com.voidalliances.core.protocol.StateDelta
import com.voidalliances.core.protocol.TimeScaleChangedEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

class LocalGameServer(
    val underlying: GameApiService,
    val runtimeConfig: ServerRuntimeConfig = ServerRuntimeConfig(),
    val adminEnabled: Boolean = runtimeConfig.adminEnabled,
    override val sessionId: String = "session_${UUID.randomUUID()}",
    val idempotencyEnabled: Boolean = true,
    private val playerId: String? = null,
    private val requestIdFactory: () -> String = { "req_${UUID.randomUUID()}" }
) : GameApiService by underlying, GameServer {

    private val mutex = Mutex()
    private val revisionCounter = AtomicLong(0L)
    private val requestResults = mutableMapOf<String, com.voidalliances.core.protocol.CommandResult>()

    private val _snapshots: MutableStateFlow<GameSnapshot> =
        MutableStateFlow(initialSnapshot())
    override val snapshots: StateFlow<GameSnapshot> = _snapshots.asStateFlow()

    private val _events: MutableSharedFlow<ServerEvent> =
        MutableSharedFlow(replay = 32, extraBufferCapacity = 128)
    override val events: SharedFlow<ServerEvent> = _events.asSharedFlow()

    private fun initialSnapshot(): GameSnapshot {
        val state = underlying.state.value
        return GameSnapshot(
            revision = revisionCounter.incrementAndGet(),
            serverTimestamp = state.serverTimestamp,
            state = state,
            lastCommandId = null,
            delta = null,
            sessionId = sessionId
        )
    }

    private fun refreshSnapshot(
        reason: String,
        lastCommandId: String? = null,
        event: ServerEvent? = null
    ): GameSnapshot {
        val state = underlying.state.value
        val revision = revisionCounter.incrementAndGet()
        val snapshot = GameSnapshot(
            revision = revision,
            serverTimestamp = state.serverTimestamp,
            state = state,
            lastCommandId = lastCommandId,
            delta = StateDelta(),
            sessionId = sessionId
        )
        _snapshots.value = snapshot
        val toEmit = event ?: SnapshotUpdatedEvent(
            timestamp = state.serverTimestamp,
            revision = revision,
            reason = reason
        )
        _events.tryEmit(toEmit)
        return snapshot
    }

    private suspend fun executeCommand(command: PlayerCommand): com.voidalliances.core.protocol.CommandResult {
        if (command.sessionId != null && command.sessionId != sessionId) {
            return com.voidalliances.core.protocol.CommandResult.Rejected(
                requestId = command.requestId,
                code = com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST.name,
                message = "Несовпадение сессии",
                snapshot = _snapshots.value
            )
        }
        if (idempotencyEnabled) {
            requestResults[command.requestId]?.let { return it }
        }
        val now = underlying.state.value.serverTimestamp
        return mutex.withLock {
            try {
                if (command is com.voidalliances.core.protocol.SyncStateCommand) {
                    val snapshot = syncState(command.sinceRevision)
                    val result = com.voidalliances.core.protocol.CommandResult.Accepted(snapshot, "SyncStateCommand")
                    if (idempotencyEnabled) requestResults[command.requestId] = result
                    return result
                }
                if (command is com.voidalliances.core.protocol.AdminMarked && !adminEnabled) {
                    throw GameException(
                        com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST,
                        "Админ-команды отключены в этом билде"
                    )
                }
                when (command) {
                is com.voidalliances.core.protocol.SyncStateCommand -> underlying.getPlayerState()
                is com.voidalliances.core.protocol.GetPlayerStateCommand -> underlying.getPlayerState()
                is com.voidalliances.core.protocol.StartUpgradeCommand ->
                    underlying.startUpgrade(command.planetId, command.slotId, command.buildingType)
                is com.voidalliances.core.protocol.SpeedUpWithCoresCommand ->
                    underlying.speedUpWithCores(command.planetId, command.slotId)
                is com.voidalliances.core.protocol.BuildShipsCommand ->
                    underlying.buildShips(command.planetId, command.shipType, command.count)
                is com.voidalliances.core.protocol.BuildTroopsCommand ->
                    underlying.buildTroops(command.planetId, command.troopType, command.count)
                is com.voidalliances.core.protocol.BuildOrbitalDefenseCommand ->
                    underlying.buildOrbitalDefense(command.planetId, command.count)
                is com.voidalliances.core.protocol.SpeedUpShipBuildCommand ->
                    underlying.speedUpShipBuild(command.planetId, command.orderId)
                is com.voidalliances.core.protocol.SpeedUpTroopBuildCommand ->
                    underlying.speedUpTroopBuild(command.planetId, command.orderId)
                is com.voidalliances.core.protocol.SpeedUpOrbitalDefenseBuildCommand ->
                    underlying.speedUpOrbitalDefenseBuild(command.planetId, command.orderId)
                is com.voidalliances.core.protocol.LaunchFleetCommand ->
                    underlying.launchFleet(command.request)
                is com.voidalliances.core.protocol.CollectMissionCommand ->
                    underlying.collectMission(command.missionId)
                is com.voidalliances.core.protocol.CancelMissionCommand ->
                    underlying.cancelMission(command.missionId)
                is com.voidalliances.core.protocol.DemolishBuildingCommand ->
                    underlying.demolishBuilding(command.planetId, command.slotId)
                is com.voidalliances.core.protocol.RaidAnomalyCommand ->
                    underlying.raidAnomaly(command.request)
                is com.voidalliances.core.protocol.EquipCosmeticCommand ->
                    underlying.equipCosmetic(command.itemId)
                is com.voidalliances.core.protocol.InitializeProfileCommand ->
                    underlying.initializeProfile(command.nickname, command.faction)
                is com.voidalliances.core.protocol.ClaimPrologueRewardCommand ->
                    underlying.claimPrologueReward(command.stepId)
                is com.voidalliances.core.protocol.DismissPrologueCommand ->
                    underlying.dismissPrologue()
                is com.voidalliances.core.protocol.AdminAddResourcesCommand -> {
                    val server = underlying as? LocalAuthoritativeServer
                        ?: throw GameException(com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST, "Админ-команды доступны только локальному серверу")
                    server.adminAddResources(command.planetId, command.metal, command.gas, command.crystals, command.cap)
                }
                is com.voidalliances.core.protocol.AdminAddRareCurrencyCommand -> {
                    val server = underlying as? LocalAuthoritativeServer
                        ?: throw GameException(com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST, "Админ-команды доступны только локальному серверу")
                    server.adminAddRareCurrency(command.stellarCredits, command.voidCores)
                }
                is com.voidalliances.core.protocol.AdminSpawnAnomalyCommand -> {
                    val server = underlying as? LocalAuthoritativeServer
                        ?: throw GameException(com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST, "Админ-команды доступны только локальному серверу")
                    server.adminSpawnAnomaly(command.systemId, command.anomalyType)
                }
                is com.voidalliances.core.protocol.AdminAdjustTimersCommand -> {
                    val server = underlying as? LocalAuthoritativeServer
                        ?: throw GameException(com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST, "Админ-команды доступны только локальному серверу")
                    server.adminAdjustTimers(command.planetId, command.deltaMs, command.reset)
                }
                is com.voidalliances.core.protocol.AdminTriggerRaidCommand -> {
                    val server = underlying as? LocalAuthoritativeServer
                        ?: throw GameException(com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST, "Админ-команды доступны только локальному серверу")
                    server.adminTriggerRaid(command.planetId, command.arrivalDelayMs)
                }
                is com.voidalliances.core.protocol.AdminApplyQaMidgamePresetCommand -> {
                    val server = underlying as? LocalAuthoritativeServer
                        ?: throw GameException(com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST, "Админ-команды доступны только локальному серверу")
                    server.adminApplyQaMidgamePreset(command.planetId)
                }
                is com.voidalliances.core.protocol.CreateAllianceCommand ->
                    underlying.createAlliance(command.name, command.tag)
                is com.voidalliances.core.protocol.JoinAllianceCommand ->
                    underlying.joinAlliance(command.allianceId)
                is com.voidalliances.core.protocol.LeaveAllianceCommand ->
                    underlying.leaveAlliance()
                is com.voidalliances.core.protocol.SendAllianceMessageCommand ->
                    underlying.sendAllianceMessage(command.text)
                is com.voidalliances.core.protocol.SetAllianceDiplomacyCommand ->
                    underlying.setAllianceDiplomacy(command.targetPlayerId, command.status)
                is com.voidalliances.core.protocol.AcceptAllianceApplicationCommand ->
                    underlying.acceptAllianceApplication(command.applicationId)
                is com.voidalliances.core.protocol.RejectAllianceApplicationCommand ->
                    underlying.rejectAllianceApplication(command.applicationId)
                is SetSimulationSpeedCommand -> {
                    if (underlying is LocalAuthoritativeServer) {
                        underlying.timeScale = command.scale
                    }
                    underlying.getPlayerState()
                }
            }

            val event = if (command is SetSimulationSpeedCommand) {
                TimeScaleChangedEvent(
                    timestamp = underlying.state.value.serverTimestamp,
                    scale = if (underlying is LocalAuthoritativeServer) underlying.timeScale else command.scale
                )
            } else {
                CommandAcceptedEvent(
                    timestamp = now,
                    requestId = command.requestId,
                    commandType = command::class.simpleName ?: "PlayerCommand"
                )
            }
            val snapshot = refreshSnapshot("command", command.requestId, event)
            val result = com.voidalliances.core.protocol.CommandResult.Accepted(snapshot, command::class.simpleName)
            if (idempotencyEnabled) requestResults[command.requestId] = result
            result
        } catch (ex: GameException) {
            _events.tryEmit(
                CommandFailedEvent(
                    timestamp = now,
                    requestId = command.requestId,
                    code = ex.code.name,
                    message = ex.message ?: ex.code.name
                )
            )
            val result = com.voidalliances.core.protocol.CommandResult.Rejected(
                requestId = command.requestId,
                code = ex.code.name,
                message = ex.message ?: ex.code.name,
                snapshot = _snapshots.value
            )
            if (idempotencyEnabled) requestResults[command.requestId] = result
            result
        }
    }
}

    override suspend fun submitCommand(command: PlayerCommand): GameSnapshot {
        return when (val result = executeCommand(command)) {
            is com.voidalliances.core.protocol.CommandResult.Accepted -> result.snapshot
            is com.voidalliances.core.protocol.CommandResult.Rejected -> throw GameException(
                try { com.voidalliances.core.model.GameErrorCode.valueOf(result.code) }
                catch (_: IllegalArgumentException) { com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST },
                result.message
            )
        }
    }

    override suspend fun submitCommandResult(command: PlayerCommand): com.voidalliances.core.protocol.CommandResult =
        executeCommand(command)

    override suspend fun syncState(sinceRevision: Long?): GameSnapshot {
        underlying.getPlayerState()
        val current = _snapshots.value
        if (sinceRevision == null || sinceRevision != current.revision) {
            // Снимок уже обновлён тиком/командой; при необходимости можно
            // инкрементировать ревизию, но для ресинхронизации достаточно текущего.
            return current
        }
        return current
    }

    override fun startAutoTick(scope: CoroutineScope, intervalMs: Long) {
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(intervalMs)
                try {
                    underlying.getPlayerState()
                    refreshSnapshot("tick")
                } catch (_: Throwable) {
                    // Тик не должен ронять сервер; ошибки команд обрабатываются отдельно.
                }
            }
        }
    }
}
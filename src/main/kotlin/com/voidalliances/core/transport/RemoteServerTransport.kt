package com.voidalliances.core.transport

import com.voidalliances.core.model.GameState
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.protocol.AdminAddRareCurrencyCommand
import com.voidalliances.core.protocol.AdminAddResourcesCommand
import com.voidalliances.core.protocol.AdminAdjustTimersCommand
import com.voidalliances.core.protocol.BuildOrbitalDefenseCommand
import com.voidalliances.core.protocol.BuildShipsCommand
import com.voidalliances.core.protocol.BuildTroopsCommand
import com.voidalliances.core.protocol.CollectMissionCommand
import com.voidalliances.core.protocol.CommandResult
import com.voidalliances.core.protocol.DemolishBuildingCommand
import com.voidalliances.core.protocol.EquipCosmeticCommand
import com.voidalliances.core.protocol.GameSnapshot
import com.voidalliances.core.protocol.GetPlayerStateCommand
import com.voidalliances.core.protocol.LaunchFleetCommand
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.RaidAnomalyCommand
import com.voidalliances.core.protocol.SetSimulationSpeedCommand
import com.voidalliances.core.protocol.SpeedUpOrbitalDefenseBuildCommand
import com.voidalliances.core.protocol.SpeedUpShipBuildCommand
import com.voidalliances.core.protocol.SpeedUpTroopBuildCommand
import com.voidalliances.core.protocol.SpeedUpWithCoresCommand
import com.voidalliances.core.protocol.StartUpgradeCommand
import com.voidalliances.core.protocol.SyncStateCommand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

interface RemoteTransportClient {
    suspend fun connect(sessionId: String?, playerId: String?): String
    suspend fun disconnect()
    suspend fun sendCommand(command: PlayerCommand): CommandResult
    suspend fun syncState(sinceRevision: Long?): GameSnapshot?
    val incomingSnapshots: Flow<GameSnapshot>
    val incomingEvents: Flow<com.voidalliances.core.protocol.ServerEvent>
}

/**
 * Заготовка удалённого транспорта. Реальный сетевой клиент (Ktor/Netty)
 * реализует [RemoteTransportClient]; UI работает через тот же интерфейс.
 */
class RemoteServerTransport(
    private val client: RemoteTransportClient,
    private val playerId: String? = null,
    private val requestIdFactory: () -> String = { "req_${UUID.randomUUID()}" }
) : GameApiService, ServerTransport {

    private val _connectionState = MutableStateFlow(TransportConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

    private val _snapshots = MutableStateFlow<GameSnapshot?>(null)
    override val snapshots: StateFlow<GameSnapshot?> = _snapshots.asStateFlow()

    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<com.voidalliances.core.protocol.ServerEvent>(replay = 32, extraBufferCapacity = 128)
    override val events: SharedFlow<com.voidalliances.core.protocol.ServerEvent> = _events.asSharedFlow()

    private val _state = MutableStateFlow(GameStateSeed.newGame(0L))
    override val state: StateFlow<GameState> = _state.asStateFlow()

    override val offlineElapsedMs: Long = 0L

    override suspend fun connect(sessionId: String?, playerId: String?): String {
        _connectionState.value = TransportConnectionState.CONNECTING
        val sid = client.connect(sessionId, playerId ?: this.playerId)
        _connectionState.value = TransportConnectionState.CONNECTED
        syncState()
        return sid
    }

    override suspend fun disconnect() {
        client.disconnect()
        _connectionState.value = TransportConnectionState.DISCONNECTED
    }

    override suspend fun reconnect(): String {
        _connectionState.value = TransportConnectionState.RECONNECTING
        val sid = client.connect(null, playerId)
        _connectionState.value = TransportConnectionState.CONNECTED
        syncState()
        return sid
    }

    override suspend fun submitCommand(command: PlayerCommand): CommandResult {
        val result = client.sendCommand(command)
        if (result is CommandResult.Accepted) {
            _snapshots.value = result.snapshot
            _state.value = result.snapshot.state
        }
        return result
    }

    override suspend fun syncState(sinceRevision: Long?): GameSnapshot? {
        val snapshot = client.syncState(sinceRevision ?: _snapshots.value?.revision)
        if (snapshot != null) {
            _snapshots.value = snapshot
            _state.value = snapshot.state
        }
        return snapshot
    }

    private suspend fun cmd(command: PlayerCommand): GameState {
        return when (val result = submitCommand(command)) {
            is CommandResult.Accepted -> result.snapshot.state
            is CommandResult.Rejected -> throw com.voidalliances.core.model.GameException(
                try { com.voidalliances.core.model.GameErrorCode.valueOf(result.code) }
                catch (_: IllegalArgumentException) { com.voidalliances.core.model.GameErrorCode.INVALID_REQUEST },
                result.message
            )
        }
    }

    override suspend fun getPlayerState(): GameState = syncState()?.state ?: _state.value

    override suspend fun startUpgrade(planetId: String, slotId: Int, buildingType: com.voidalliances.core.model.BuildingType): GameState =
        cmd(StartUpgradeCommand(requestIdFactory(), playerId, planetId, slotId, buildingType))

    override suspend fun speedUpWithCores(planetId: String, slotId: Int): GameState =
        cmd(SpeedUpWithCoresCommand(requestIdFactory(), playerId, planetId, slotId))

    override suspend fun buildShips(planetId: String, shipType: com.voidalliances.core.model.ShipType, count: Int): GameState =
        cmd(BuildShipsCommand(requestIdFactory(), playerId, planetId, shipType, count))

    override suspend fun buildTroops(planetId: String, troopType: com.voidalliances.core.model.TroopType, count: Int): GameState =
        cmd(BuildTroopsCommand(requestIdFactory(), playerId, planetId, troopType, count))

    override suspend fun buildOrbitalDefense(planetId: String, count: Int): GameState =
        cmd(BuildOrbitalDefenseCommand(requestIdFactory(), playerId, planetId, count))

    override suspend fun speedUpShipBuild(planetId: String, orderId: String): GameState =
        cmd(SpeedUpShipBuildCommand(requestIdFactory(), playerId, planetId, orderId))

    override suspend fun speedUpTroopBuild(planetId: String, orderId: String): GameState =
        cmd(SpeedUpTroopBuildCommand(requestIdFactory(), playerId, planetId, orderId))

    override suspend fun speedUpOrbitalDefenseBuild(planetId: String, orderId: String): GameState =
        cmd(SpeedUpOrbitalDefenseBuildCommand(requestIdFactory(), playerId, planetId, orderId))

    override suspend fun launchFleet(request: LaunchFleetRequest): GameState =
        cmd(LaunchFleetCommand(requestIdFactory(), playerId, request))

    override suspend fun collectMission(missionId: String): GameState =
        cmd(CollectMissionCommand(requestIdFactory(), playerId, missionId))

    override suspend fun demolishBuilding(planetId: String, slotId: Int): GameState =
        cmd(DemolishBuildingCommand(requestIdFactory(), playerId, planetId, slotId))

    override suspend fun raidAnomaly(request: RaidAnomalyRequest): GameState =
        cmd(RaidAnomalyCommand(requestIdFactory(), playerId, request))

    override suspend fun equipCosmetic(itemId: String): GameState =
        cmd(EquipCosmeticCommand(requestIdFactory(), playerId, itemId))

    override suspend fun createAlliance(name: String, tag: String): GameState =
        cmd(com.voidalliances.core.protocol.CreateAllianceCommand(requestIdFactory(), playerId, name, tag))

    override suspend fun joinAlliance(allianceId: String): GameState =
        cmd(com.voidalliances.core.protocol.JoinAllianceCommand(requestIdFactory(), playerId, allianceId))

    override suspend fun leaveAlliance(): GameState =
        cmd(com.voidalliances.core.protocol.LeaveAllianceCommand(requestIdFactory(), playerId))

    override suspend fun sendAllianceMessage(text: String): GameState =
        cmd(com.voidalliances.core.protocol.SendAllianceMessageCommand(requestIdFactory(), playerId, text))

    override suspend fun setAllianceDiplomacy(targetPlayerId: String, status: com.voidalliances.core.model.DiplomaticStatus): GameState =
        cmd(com.voidalliances.core.protocol.SetAllianceDiplomacyCommand(requestIdFactory(), playerId, targetPlayerId, status))

    override suspend fun acceptAllianceApplication(applicationId: String): GameState =
        cmd(com.voidalliances.core.protocol.AcceptAllianceApplicationCommand(requestIdFactory(), playerId, applicationId))

    override suspend fun rejectAllianceApplication(applicationId: String): GameState =
        cmd(com.voidalliances.core.protocol.RejectAllianceApplicationCommand(requestIdFactory(), playerId, applicationId))
}
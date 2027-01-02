package com.voidalliances.core.transport

import com.voidalliances.core.model.GameState
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.protocol.BuildOrbitalDefenseCommand
import com.voidalliances.core.protocol.BuildShipsCommand
import com.voidalliances.core.protocol.BuildTroopsCommand
import com.voidalliances.core.protocol.CollectMissionCommand
import com.voidalliances.core.protocol.CancelMissionCommand
import com.voidalliances.core.protocol.DemolishBuildingCommand
import com.voidalliances.core.protocol.EquipCosmeticCommand
import com.voidalliances.core.protocol.GetPlayerStateCommand
import com.voidalliances.core.protocol.LaunchFleetCommand
import com.voidalliances.core.protocol.RaidAnomalyCommand
import com.voidalliances.core.protocol.SpeedUpOrbitalDefenseBuildCommand
import com.voidalliances.core.protocol.SpeedUpShipBuildCommand
import com.voidalliances.core.protocol.SpeedUpTroopBuildCommand
import com.voidalliances.core.protocol.SpeedUpWithCoresCommand
import com.voidalliances.core.protocol.StartUpgradeCommand
import com.voidalliances.core.protocol.CommandResult
import com.voidalliances.core.protocol.GameSnapshot
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.ServerEvent
import com.voidalliances.core.server.GameServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * Адаптер между внутрипроцессным сервером ([GameServer]) и существующим UI,
 * который работает через [GameApiService]. Переводит прямые вызовы методов
 * в команды протокола и возвращает GameState из снимка сервера.
 */
class LocalServerTransport(
    private val server: GameServer,
    private val playerId: String? = null,
    private val requestIdFactory: () -> String = { "req_${UUID.randomUUID()}" }
) : GameApiService, ServerTransport {

    override val state: StateFlow<GameState> = server.state

    override val offlineElapsedMs: Long
        get() = server.offlineElapsedMs

    override suspend fun getPlayerState(): GameState =
        server.submitCommand(GetPlayerStateCommand(requestIdFactory(), playerId)).state

    override suspend fun startUpgrade(planetId: String, slotId: Int, buildingType: com.voidalliances.core.model.BuildingType): GameState =
        server.submitCommand(StartUpgradeCommand(requestIdFactory(), playerId, planetId, slotId, buildingType)).state

    override suspend fun speedUpWithCores(planetId: String, slotId: Int): GameState =
        server.submitCommand(SpeedUpWithCoresCommand(requestIdFactory(), playerId, planetId, slotId)).state

    override suspend fun buildShips(planetId: String, shipType: com.voidalliances.core.model.ShipType, count: Int): GameState =
        server.submitCommand(BuildShipsCommand(requestIdFactory(), playerId, planetId, shipType, count)).state

    override suspend fun buildTroops(planetId: String, troopType: com.voidalliances.core.model.TroopType, count: Int): GameState =
        server.submitCommand(BuildTroopsCommand(requestIdFactory(), playerId, planetId, troopType, count)).state

    override suspend fun buildOrbitalDefense(planetId: String, count: Int): GameState =
        server.submitCommand(BuildOrbitalDefenseCommand(requestIdFactory(), playerId, planetId, count)).state

    override suspend fun speedUpShipBuild(planetId: String, orderId: String): GameState =
        server.submitCommand(SpeedUpShipBuildCommand(requestIdFactory(), playerId, planetId, orderId)).state

    override suspend fun speedUpTroopBuild(planetId: String, orderId: String): GameState =
        server.submitCommand(SpeedUpTroopBuildCommand(requestIdFactory(), playerId, planetId, orderId)).state

    override suspend fun speedUpOrbitalDefenseBuild(planetId: String, orderId: String): GameState =
        server.submitCommand(SpeedUpOrbitalDefenseBuildCommand(requestIdFactory(), playerId, planetId, orderId)).state

    override suspend fun launchFleet(request: LaunchFleetRequest): GameState =
        server.submitCommand(LaunchFleetCommand(requestIdFactory(), playerId, request)).state

    override suspend fun collectMission(missionId: String): GameState =
        server.submitCommand(CollectMissionCommand(requestIdFactory(), playerId, missionId)).state

    override suspend fun cancelMission(missionId: String): GameState =
        server.submitCommand(CancelMissionCommand(requestIdFactory(), playerId, missionId)).state

    override suspend fun abortMission(missionId: String): GameState = cancelMission(missionId)

    override suspend fun demolishBuilding(planetId: String, slotId: Int): GameState =
        server.submitCommand(DemolishBuildingCommand(requestIdFactory(), playerId, planetId, slotId)).state

    // Прямые вызовы сервера (как `pirateRaid`): без новых команд протокола.
    override suspend fun repairBuilding(planetId: String, slotId: Int): GameState =
        server.repairBuilding(planetId, slotId)

    override suspend fun repairAllBuildings(planetId: String): GameState =
        server.repairAllBuildings(planetId)

    override suspend fun setRookieShieldEnabled(enabled: Boolean): GameState =
        server.setRookieShieldEnabled(enabled)

    override suspend fun raidAnomaly(request: RaidAnomalyRequest): GameState =
        server.submitCommand(RaidAnomalyCommand(requestIdFactory(), playerId, request)).state

    override suspend fun equipCosmetic(itemId: String): GameState =
        server.submitCommand(EquipCosmeticCommand(requestIdFactory(), playerId, itemId)).state

    override suspend fun initializeProfile(nickname: String, faction: com.voidalliances.core.model.Faction): GameState =
        server.initializeProfile(nickname, faction)

    override suspend fun renameFlagship(name: String): GameState = server.renameFlagship(name)

    /**
     * Переименование конкретного флагмана обязано дойти до сервера: раньше
     * этот метод не был переопределён, и вызов молча падал в no-op-дефолт
     * `GameApiService.renameFlagship(flagshipId, name)` — имя откатывалось.
     */
    override suspend fun renameFlagship(flagshipId: String, name: String): GameState =
        server.renameFlagship(flagshipId, name)

    override suspend fun setFlagshipAvoidCombat(flagshipId: String, avoidCombat: Boolean): GameState =
        server.setFlagshipAvoidCombat(flagshipId, avoidCombat)

    override suspend fun saveFlagshipTemplate(
        name: String,
        troops: Map<com.voidalliances.core.model.TroopType, Int>,
        escorts: Map<com.voidalliances.core.model.ShipType, Int>,
    ): GameState = server.saveFlagshipTemplate(name, troops, escorts)

    override suspend fun renameFlagshipTemplate(templateId: String, name: String): GameState =
        server.renameFlagshipTemplate(templateId, name)

    override suspend fun deleteFlagshipTemplate(templateId: String): GameState =
        server.deleteFlagshipTemplate(templateId)

    override suspend fun applyFlagshipTemplate(
        templateId: String,
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
    ): GameState = server.applyFlagshipTemplate(templateId, planetId, flagship)

    override suspend fun createCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double,
        keepReserveGas: Double,
        keepReserveCrystals: Double,
    ): GameState = server.createCargoAutoRoute(
        fromPlanetId = fromPlanetId,
        toPlanetId = toPlanetId,
        metalAmount = metalAmount,
        gasAmount = gasAmount,
        crystalsAmount = crystalsAmount,
        keepReserveMetal = keepReserveMetal,
        keepReserveGas = keepReserveGas,
        keepReserveCrystals = keepReserveCrystals
    )

    override suspend fun toggleCargoAutoRoute(routeId: String, enabled: Boolean): GameState =
        server.toggleCargoAutoRoute(routeId, enabled)

    override suspend fun deleteCargoAutoRoute(routeId: String): GameState =
        server.deleteCargoAutoRoute(routeId)

    override suspend fun upgradeFlagship(
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
    ): GameState = server.upgradeFlagship(planetId, flagship)

    override suspend fun repairFlagship(
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
    ): GameState = server.repairFlagship(planetId, flagship)

    override suspend fun acceptContract(contractId: String, planetId: String): GameState =
        server.acceptContract(contractId, planetId)

    override suspend fun deliverContract(contractId: String, planetId: String): GameState =
        server.deliverContract(contractId, planetId)

    override suspend fun declineContract(contractId: String): GameState =
        server.declineContract(contractId)

    override suspend fun replaceContract(contractId: String): GameState =
        server.replaceContract(contractId)

    override suspend fun speedUpContractRefresh(): GameState =
        server.speedUpContractRefresh()

    override suspend fun claimDailyTask(taskId: String, targetPlanetId: String): GameState =
        server.claimDailyTask(taskId, targetPlanetId)

    override suspend fun claimDailySeriesBonus(targetPlanetId: String): GameState =
        server.claimDailySeriesBonus(targetPlanetId)

    override suspend fun startResearch(techId: String, planetId: String?): GameState =
        server.startResearch(techId, planetId)

    override suspend fun cancelResearch(): GameState =
        server.cancelResearch()

    override suspend fun speedUpResearch(): GameState =
        server.speedUpResearch()

    override suspend fun speedUpFlagshipRepair(
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
    ): GameState = server.speedUpFlagshipRepair(planetId, flagship)

    override suspend fun resetSession(): GameState = server.resetSession()
    override suspend fun pirateRaid(planetId: String?): GameState = server.pirateRaid(planetId)
    override suspend fun triggerPirateRaid(planetId: String?): GameState = server.triggerPirateRaid(planetId)
    override suspend fun defendColony(planetId: String?): GameState = server.defendColony(planetId)
    override suspend fun resetTestSession(): GameState = server.resetTestSession()
    override suspend fun clearSession(): GameState = server.clearSession()
    override suspend fun resetProfile(): GameState = server.resetProfile()

    override suspend fun markPrologueStep(step: com.voidalliances.core.tutorial.PrologueStep): GameState =
        server.markPrologueStep(step)

    override suspend fun dismissPrologue(): GameState =
        server.dismissPrologue()

    override suspend fun claimPrologueReward(stepId: String): GameState =
        server.claimPrologueReward(stepId)

    override suspend fun scanForEvent(systemId: String): GameState =
        server.scanForEvent(systemId)

    override suspend fun buildWarpBeacon(planetId: String): GameState =
        server.buildWarpBeacon(planetId)

    override suspend fun repairWarpBeacon(planetId: String): GameState =
        server.repairWarpBeacon(planetId)

    override suspend fun scanDeepSpace(planetId: String): GameState =
        server.scanDeepSpace(planetId)

    override suspend fun attackPirateCitadel(
        originPlanetId: String,
        citadelId: String,
        ships: Map<com.voidalliances.core.model.ShipType, Int>,
        troops: Map<com.voidalliances.core.model.TroopType, Int>,
    ): GameState = server.attackPirateCitadel(originPlanetId, citadelId, ships, troops)

    override suspend fun applyBalance(json: String): GameState =
        server.applyBalance(json)

    override suspend fun resetBalance(): GameState =
        server.resetBalance()

    override fun exportBalance(): String =
        server.exportBalance()

    override suspend fun loadFlagship(
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
        escorts: Map<com.voidalliances.core.model.ShipType, Int>,
    ): GameState = server.loadFlagship(planetId, flagship, escorts)

    override suspend fun unloadFlagship(
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
    ): GameState = server.unloadFlagship(planetId, flagship)

    /**
     * Шаг эскорта `− / + / МАКС` обязан дойти до сервера.
     *
     * Раньше метод не был переопределён, и вызов из власти `ФЛОТ → ЭСКОРТ`
     * молча уходил в no-op-дефолт `GameApiService.transferFlagshipEscort`
     * (он возвращает `getPlayerState()`), поэтому `НА БОРТУ` и `СЛОТЫ`
     * не менялись ни на один корабль.
     */
    override suspend fun transferFlagshipEscort(
        planetId: String,
        flagship: com.voidalliances.core.model.ShipType,
        ship: com.voidalliances.core.model.ShipType,
        delta: Int,
    ): GameState = server.transferFlagshipEscort(planetId, flagship, ship, delta)

    override suspend fun saveFleetPreset(preset: com.voidalliances.core.model.FleetPreset): GameState =
        server.saveFleetPreset(preset)

    override suspend fun deleteFleetPreset(presetId: String): GameState =
        server.deleteFleetPreset(presetId)

    override suspend fun launchFleets(request: com.voidalliances.core.net.LaunchFleetsRequest): GameState =
        server.launchFleets(request)

    override suspend fun createAlliance(name: String, tag: String): GameState =
        server.submitCommand(com.voidalliances.core.protocol.CreateAllianceCommand(requestIdFactory(), playerId, name, tag)).state

    override suspend fun joinAlliance(allianceId: String): GameState =
        server.submitCommand(com.voidalliances.core.protocol.JoinAllianceCommand(requestIdFactory(), playerId, allianceId)).state

    override suspend fun leaveAlliance(): GameState =
        server.submitCommand(com.voidalliances.core.protocol.LeaveAllianceCommand(requestIdFactory(), playerId)).state

    override suspend fun sendAllianceMessage(text: String): GameState =
        server.submitCommand(com.voidalliances.core.protocol.SendAllianceMessageCommand(requestIdFactory(), playerId, text)).state

    override suspend fun setAllianceDiplomacy(targetPlayerId: String, status: com.voidalliances.core.model.DiplomaticStatus): GameState =
        server.submitCommand(com.voidalliances.core.protocol.SetAllianceDiplomacyCommand(requestIdFactory(), playerId, targetPlayerId, status)).state

    override suspend fun acceptAllianceApplication(applicationId: String): GameState =
        server.submitCommand(com.voidalliances.core.protocol.AcceptAllianceApplicationCommand(requestIdFactory(), playerId, applicationId)).state

    override suspend fun rejectAllianceApplication(applicationId: String): GameState =
        server.submitCommand(com.voidalliances.core.protocol.RejectAllianceApplicationCommand(requestIdFactory(), playerId, applicationId)).state

    private val _connectionState = MutableStateFlow(TransportConnectionState.CONNECTED)
    override val connectionState: StateFlow<TransportConnectionState> = _connectionState

    @Suppress("UNCHECKED_CAST")
    override val snapshots: StateFlow<GameSnapshot?> =
        server.snapshots as StateFlow<GameSnapshot?>

    override val events: SharedFlow<ServerEvent> = server.events

    override suspend fun connect(sessionId: String?, playerId: String?): String {
        _connectionState.value = TransportConnectionState.CONNECTED
        return server.sessionId
    }

    override suspend fun disconnect() {
        _connectionState.value = TransportConnectionState.DISCONNECTED
    }

    override suspend fun reconnect(): String {
        _connectionState.value = TransportConnectionState.RECONNECTING
        _connectionState.value = TransportConnectionState.CONNECTED
        return server.sessionId
    }

    override suspend fun submitCommand(command: PlayerCommand): CommandResult =
        server.submitCommandResult(command)

    override suspend fun syncState(sinceRevision: Long?): GameSnapshot? =
        server.syncState(sinceRevision)
}
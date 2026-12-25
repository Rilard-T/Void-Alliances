package com.voidalliances.core.protocol

import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Входящая команда клиента. Каждая команда идемпотентна по [requestId]:
 * сервер может использовать его для дедупликации и сопоставления ответа.
 *
 * Команды не содержат ownerId: сервер берёт его из аутентифицированной сессии,
 * поэтому клиент не может выдать себя за другого игрока.
 */
@Serializable
sealed interface PlayerCommand {
    val requestId: String
    val sessionId: String? get() = null
    val playerId: String? get() = null
    /** Клиентский tick/версия снимка для ресинхронизации. */
    val clientTick: Long? get() = null
}

@Serializable
data class GetPlayerStateCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null
) : PlayerCommand

@Serializable
data class StartUpgradeCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val slotId: Int,
    val buildingType: BuildingType
) : PlayerCommand

@Serializable
data class SpeedUpWithCoresCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val slotId: Int
) : PlayerCommand

@Serializable
data class BuildShipsCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val shipType: com.voidalliances.core.model.ShipType,
    val count: Int
) : PlayerCommand

@Serializable
data class BuildTroopsCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val troopType: TroopType,
    val count: Int
) : PlayerCommand

@Serializable
data class BuildOrbitalDefenseCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val count: Int
) : PlayerCommand

@Serializable
data class SpeedUpShipBuildCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val orderId: String
) : PlayerCommand

@Serializable
data class SpeedUpTroopBuildCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val orderId: String
) : PlayerCommand

@Serializable
data class SpeedUpOrbitalDefenseBuildCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val orderId: String
) : PlayerCommand

@Serializable
data class LaunchFleetCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val request: LaunchFleetRequest
) : PlayerCommand

@Serializable
data class CollectMissionCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val missionId: String
) : PlayerCommand

@Serializable
data class CancelMissionCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val missionId: String
) : PlayerCommand

@Serializable
data class DemolishBuildingCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String,
    val slotId: Int
) : PlayerCommand

@Serializable
data class RaidAnomalyCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val request: RaidAnomalyRequest
) : PlayerCommand

@Serializable
data class EquipCosmeticCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val itemId: String
) : PlayerCommand

@Serializable
data class InitializeProfileCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val nickname: String,
    val faction: com.voidalliances.core.model.Faction
) : PlayerCommand

/** Забрать награду выполненного шага 7-шагового пролога. */
@Serializable
data class ClaimPrologueRewardCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val stepId: String = ""
) : PlayerCommand

/** Скрыть трекер пролога в HUD (игровой прогресс не меняется). */
@Serializable
data class DismissPrologueCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null
) : PlayerCommand

@Serializable
data class SetSimulationSpeedCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val scale: Double
) : PlayerCommand

/**
 * Дельта состояния для экономии трафика. Пока опциональна: клиент всегда может
 * применить полный [GameSnapshot.state].
 */
@Serializable
data class StateDelta(
    val changedPlanetIds: List<String> = emptyList(),
    val changedFleetIds: List<String> = emptyList(),
    val removedMissionIds: List<String> = emptyList()
)

/**
 * Полный снимок состояния, отдаваемый сервером клиенту.
 */
@Serializable
data class GameSnapshot(
    val revision: Long,
    val serverTimestamp: Long,
    val state: GameState,
    val lastCommandId: String? = null,
    val delta: StateDelta? = null,
    val sessionId: String? = null
) {
    /** Tick/версия снимка для клиентов. */
    val tick: Long get() = revision
}

/**
 * Событие сервера, на которое реагирует UI/3D-рендер.
 */
@Serializable
sealed interface ServerEvent {
    val eventId: String
    val timestamp: Long
}

@Serializable
data class SnapshotUpdatedEvent(
    override val eventId: String = newEventId(),
    override val timestamp: Long,
    val revision: Long,
    val reason: String = "state"
) : ServerEvent

@Serializable
data class CommandAcceptedEvent(
    override val eventId: String = newEventId(),
    override val timestamp: Long,
    val requestId: String,
    val commandType: String
) : ServerEvent

@Serializable
data class CommandFailedEvent(
    override val eventId: String = newEventId(),
    override val timestamp: Long,
    val requestId: String,
    val code: String,
    val message: String
) : ServerEvent

@Serializable
data class TimeScaleChangedEvent(
    override val eventId: String = newEventId(),
    override val timestamp: Long,
    val scale: Double
) : ServerEvent

/**
 * Маркер отладочных/админ-команд. Такие команды явно помечаются и могут быть
 * отключены для релиза через флаг сервера.
 */
interface AdminMarked {
    val admin: Boolean get() = true
}

/** Явный результат выполнения команды на сервере. */
@Serializable
sealed interface CommandResult {
    @Serializable
    data class Accepted(
        val snapshot: GameSnapshot,
        val commandType: String? = null
    ) : CommandResult

    @Serializable
    data class Rejected(
        val requestId: String? = null,
        val code: String,
        val message: String,
        val snapshot: GameSnapshot? = null
    ) : CommandResult
}

/** Добавить базовые ресурсы планете/всем планетам с капом (только dev/admin). */
@Serializable
data class AdminAddResourcesCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String? = null,
    val metal: Double = 0.0,
    val gas: Double = 0.0,
    val crystals: Double = 0.0,
    val cap: Double = 1_000_000.0
) : PlayerCommand, AdminMarked

/** Добавить редкую валюту игроку (только dev/admin). */
@Serializable
data class AdminAddRareCurrencyCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val stellarCredits: Long = 0L,
    val voidCores: Long = 0L
) : PlayerCommand, AdminMarked

/**
 * Изменить таймеры/кулдауны: deltaMs может быть отрицательным для ускорения,
 * reset=true завершает активные таймеры (только dev/admin).
 */
@Serializable
data class AdminAdjustTimersCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String? = null,
    val deltaMs: Long = 0L,
    val reset: Boolean = false
) : PlayerCommand, AdminMarked

/**
 * Заспавнить PvE-событие в системе (только dev/admin).
 * `systemId = null` — текущая система игрока, `anomalyType = null` — случайный тип.
 */
@Serializable
data class AdminSpawnAnomalyCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val systemId: String? = null,
    val anomalyType: AnomalyType? = null
) : PlayerCommand, AdminMarked

/**
 * Запланировать/вызвать пиратский налёт на выбранную планету (только dev/admin).
 * При `arrivalDelayMs > 0` создаёт видимый [com.voidalliances.core.raid.ActiveRaid] с таймером
 * предупреждения; при `arrivalDelayMs == 0` разрешает налёт мгновенно.
 */
@Serializable
data class AdminTriggerRaidCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String? = null,
    val arrivalDelayMs: Long = 30_000L
) : PlayerCommand, AdminMarked

/**
 * [V63g] QA-пресет «Мидгейм» (только DEV MENU): ШТАБ домашней планеты ур. 4
 * + 3 подряд завершённых записи постройки кораблей в журнал.
 */
@Serializable
data class AdminApplyQaMidgamePresetCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val planetId: String? = null
) : PlayerCommand, AdminMarked

/** Создать альянс. Имя и тег проверяются сервером. */
@Serializable
data class CreateAllianceCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val name: String = "",
    val tag: String = ""
) : PlayerCommand

/** Вступить в альянс по id. */
@Serializable
data class JoinAllianceCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val allianceId: String = ""
) : PlayerCommand

/** Покинуть текущий альянс. */
@Serializable
data class LeaveAllianceCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null
) : PlayerCommand

/** Отправить сообщение в общий чат альянса. */
@Serializable
data class SendAllianceMessageCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val text: String = ""
) : PlayerCommand

/** Задать дипломатический статус по отношению к игроку (лидер/офицер). */
@Serializable
data class SetAllianceDiplomacyCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val targetPlayerId: String = "",
    val status: DiplomaticStatus = DiplomaticStatus.NEUTRAL
) : PlayerCommand

/** Лидер альянса принимает заявку кандидата по id. */
@Serializable
data class AcceptAllianceApplicationCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val applicationId: String = ""
) : PlayerCommand

/** Лидер альянса отклоняет заявку кандидата по id. */
@Serializable
data class RejectAllianceApplicationCommand(
    override val requestId: String = newRequestId(),
    override val playerId: String? = null,
    val applicationId: String = ""
) : PlayerCommand

/** Запрос синхронизации состояния после переподключения. */
@Serializable
data class SyncStateCommand(
    override val requestId: String = newRequestId(),
    override val sessionId: String? = null,
    override val playerId: String? = null,
    override val clientTick: Long? = null,
    val sinceRevision: Long? = null
) : PlayerCommand

private fun newRequestId(): String = "req_${UUID.randomUUID()}"
private fun newEventId(): String = "evt_${UUID.randomUUID()}"
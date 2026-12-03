package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** Назначение флота. */
@Serializable
enum class MissionType(val displayName: String) {
    ATTACK("Атака"),
    TRANSPORT("Транспорт"),
    DEPLOY("Переброска"),
    COLONIZE("Колонизация"),
    SPY("Разведка")
}

/** Жизненный цикл миссии. */
@Serializable
enum class MissionStatus {
    IN_TRANSIT,
    ARRIVED,
    RETURNING
}

/**
 * Куда летит флот: на планету или на PvE-аномалию.
 * В миссии заполнено ровно одно из полей — `targetPlanetId` или `targetAnomalyId`.
 */
@Serializable
enum class MissionTargetKind {
    PLANET,
    ANOMALY
}

/**
 * Флот в пути или прибывший в точку назначения.
 *
 * Тайминги хранятся в UTC-мс. Клиент отображает прогресс по формуле
 * `(now - departureTime) / (arrivalTime - departureTime)`, но не может
 * изменить статус: его выставляет только сервер.
 *
 * @property cargo ресурсы на борту; при старте списываются с планеты-источника,
 *   а при возвращении домой начисляются обратно.
 * @property status при достижении arrivalTime сервер переводит IN_TRANSIT -> ARRIVED,
 *   для боевых миссий бой считается сразу, а выжившие уходят в RETURNING.
 * @property targetPlanetId планета-цель; `null` для рейда на аномалию.
 * @property targetAnomalyId PvE-аномалия; `null` для полёта на планету.
 */
@Serializable
data class FleetMission(
    val missionId: String,
    val ownerId: String,
    val originPlanetId: String,
    val targetPlanetId: String? = null,
    val missionType: MissionType,
    val ships: Map<ShipType, Int> = emptyMap(),
    val troops: Map<TroopType, Int> = emptyMap(),
    val cargo: Resources = Resources(),
    val departureTime: Long,
    val arrivalTime: Long,
    val status: MissionStatus = MissionStatus.IN_TRANSIT,
    val targetAnomalyId: String? = null
) {
    /** Оставшееся время полёта в секундах (0, если уже прибыл). */
    fun remainingSeconds(now: Long): Long =
        ((arrivalTime - now) / 1000L).coerceAtLeast(0L)

    val targetKind: MissionTargetKind
        get() = if (targetAnomalyId != null) MissionTargetKind.ANOMALY else MissionTargetKind.PLANET

    /** id цели без привязки к её типу — для логов и UI. */
    val targetId: String
        get() = targetAnomalyId ?: targetPlanetId.orEmpty()
}

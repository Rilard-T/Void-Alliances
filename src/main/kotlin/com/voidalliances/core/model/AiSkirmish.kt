package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** Тип локальной стычки между ИИ-альянсами или против пиратов. */
@Serializable
enum class AiSkirmishKind {
    RELAY_CONTEST,
    PIRATE_RAID,
    BORDER_RAID
}

/**
 * Активная стычка ИИ-альянса на 24-системной карте.
 *
 * Отряд списывается из [originPlanetId] при вылете и возвращается
 * (уцелевшая часть) при разрешении в [resolvesAtMs]. Все поля имеют
 * безопасные дефолты для совместимости сейвов (`schemaVersion = 2`).
 */
@Serializable
data class AiSkirmish(
    val id: String = "",
    val kind: AiSkirmishKind = AiSkirmishKind.BORDER_RAID,
    val attackerAllianceId: String = "",
    val attackerLeaderId: String = "",
    val defenderOwnerId: String = "",
    val originPlanetId: String = "",
    val targetPlanetId: String = "",
    val fromSystemId: String = "",
    val toSystemId: String = "",
    val attackerShips: Map<ShipType, Int> = emptyMap(),
    val departedAtMs: Long = 0L,
    val resolvesAtMs: Long = 0L
)

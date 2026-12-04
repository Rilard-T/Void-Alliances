package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** Роль участника альянса. */
@Serializable
enum class AllianceRole(val displayName: String) {
    LEADER("Лидер"),
    OFFICER("Офицер"),
    MEMBER("Участник")
}

/** Базовый дипломатический статус по отношению к другому игроку/альянсу. */
@Serializable
enum class DiplomaticStatus(val displayName: String) {
    ALLY("Союзник"),
    NEUTRAL("Нейтрал"),
    ENEMY("Враг")
}

/** Участник альянса. */
@Serializable
data class AllianceMember(
    val playerId: String = "",
    val nickname: String = "",
    val faction: Faction = Faction.AEGIS,
    val role: AllianceRole = AllianceRole.MEMBER,
    val joinedAt: Long = 0L
)

/** Сообщение общего чата альянса. */
@Serializable
data class AllianceMessage(
    val id: String = "",
    val senderId: String = "",
    val text: String = "",
    val timestamp: Long = 0L
)

/**
 * Альянс: состав, роли, общий чат и базовые дипломатические статусы.
 *
 * Все поля имеют безопасные дефолты для совместимости старых снимков.
 */
@Serializable
data class Alliance(
    val id: String = "",
    val name: String = "",
    val tag: String = "",
    val leaderId: String = "",
    val members: List<AllianceMember> = emptyList(),
    val messages: List<AllianceMessage> = emptyList(),
    val diplomacy: Map<String, DiplomaticStatus> = emptyMap(),
    val createdAt: Long = 0L
) {
    fun member(playerId: String): AllianceMember? = members.firstOrNull { it.playerId == playerId }

    fun role(playerId: String): AllianceRole? = member(playerId)?.role

    fun contains(playerId: String): Boolean = members.any { it.playerId == playerId }

    fun isOfficerOrLeader(playerId: String): Boolean {
        val role = role(playerId)
        return role == AllianceRole.LEADER || role == AllianceRole.OFFICER
    }
}

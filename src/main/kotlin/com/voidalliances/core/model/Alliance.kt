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
    val joinedAt: Long = 0L,
    /** Участником управляет лёгкая ИИ-симуляция (`AllianceAi`). */
    val ai: Boolean = false
)

/** Сообщение общего чата альянса. */
@Serializable
data class AllianceMessage(
    val id: String = "",
    val senderId: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    /** Ник отправителя для отображения в чате (у ИИ-участников обязателен). */
    val senderName: String = ""
)

/**
 * Заявка ИИ-кандидата (или игрока) на вступление в альянс.
 *
 * Заявка живёт до истечения, а решение по ней принимает лидер по
 * детерминированному расписанию (`AllianceAi`).
 */
@Serializable
data class AllianceApplication(
    val id: String = "",
    val playerId: String = "",
    val nickname: String = "",
    val faction: Faction = Faction.AEGIS,
    val appliedAt: Long = 0L,
    /** Заявку подал ИИ-кандидат. */
    val ai: Boolean = false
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
    val createdAt: Long = 0L,
    /** Заявки, ожидающие решения лидера (ИИ или игрока). */
    val pendingApplications: List<AllianceApplication> = emptyList(),
    /** Идентификаторы уже рассмотренных/истёкших заявок, чтобы ИИ-тик не пересоздавал их. */
    val resolvedApplicationIds: Set<String> = emptySet(),
    /** Момент последнего сообщения: антиспам-кулдаун ИИ-чата. */
    val lastMessageAt: Long = 0L,
    /** Сколько ИИ-союзников поддержали налёт: id налёта -> число помощников. */
    val supportGiven: Map<String, Int> = emptyMap(),
    /** Момент последней поддержки: глобальный кулдаун помощи союзников. */
    val lastSupportAt: Long = 0L,
    /** [V69a] Приграничная напряжённость альянса по отношению к игроку (0..100). */
    val aiBorderTension: Int = 0,
    /** [V69a] Момент последнего налёта этого ИИ-альянса на колонию игрока. */
    val aiLastRaidAtMs: Long = 0L,
    /** [V69a] Момент последнего захвата планеты этим ИИ-альянсом в стычке. */
    val aiLastCaptureAtMs: Long = 0L
) {
    init {
        // [V66a-1] Жёсткий инвариант: пираты никогда не состоят в альянсах.
        require(members.none { AllianceRules.isPirateFaction(it.faction) || AllianceRules.isPirateId(it.playerId) }) {
            "Пираты не могут состоять в альянсе"
        }
        require(pendingApplications.none { AllianceRules.isPirateFaction(it.faction) || AllianceRules.isPirateId(it.playerId) }) {
            "Пираты не могут подавать заявку в альянс"
        }
    }
    fun member(playerId: String): AllianceMember? = members.firstOrNull { it.playerId == playerId }

    /** Участники под управлением ИИ-симуляции. */
    val aiMembers: List<AllianceMember> get() = members.filter { it.ai }

    fun role(playerId: String): AllianceRole? = member(playerId)?.role

    fun contains(playerId: String): Boolean = members.any { it.playerId == playerId }

    fun isOfficerOrLeader(playerId: String): Boolean {
        val role = role(playerId)
        return role == AllianceRole.LEADER || role == AllianceRole.OFFICER
    }

    /** Есть ли место для нового участника при лимите [maxMembers]. */
    fun hasRoom(maxMembers: Int): Boolean = members.size < maxMembers.coerceAtLeast(1)
}

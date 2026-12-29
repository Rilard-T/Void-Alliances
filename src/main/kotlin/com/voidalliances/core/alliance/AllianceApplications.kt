package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceApplication
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState

/** Почему лидер не может принять/отклонить заявку. */
enum class AllianceApplicationRefusal(val code: GameErrorCode, val message: String) {
    NO_ALLIANCE(GameErrorCode.NOT_FOUND, "Игрок не состоит в альянсе"),
    NOT_LEADER(GameErrorCode.INVALID_REQUEST, "Решать по заявкам может только лидер альянса"),
    NOT_FOUND(GameErrorCode.NOT_FOUND, "Заявка не найдена"),
    EXPIRED(GameErrorCode.INVALID_REQUEST, "Срок заявки истёк"),
    ALREADY_MEMBER(GameErrorCode.INVALID_REQUEST, "Кандидат уже состоит в альянсе"),
    ALLIANCE_FULL(GameErrorCode.INVALID_REQUEST, "Состав альянса заполнен"),
    PIRATES_FORBIDDEN(GameErrorCode.INVALID_REQUEST, "Пираты не могут состоять в альянсе");

    fun toException(): GameException = GameException(code, message)
}

/** Итог решения лидера по заявке: новое состояние или причина отказа. */
sealed interface AllianceApplicationResult {
    data class Done(val state: GameState) : AllianceApplicationResult
    data class Refused(val reason: AllianceApplicationRefusal) : AllianceApplicationResult

    /** Состояние после решения или [GameException] с понятной причиной. */
    fun stateOrThrow(): GameState = when (this) {
        is Done -> state
        is Refused -> throw reason.toException()
    }
}

/**
 * Решения лидера-игрока по входящим заявкам в альянс.
 *
 * Чистые функции без случайности: время передаётся снаружи ([now]),
 * поэтому логика детерминирована и легко тестируется. ИИ-лидеры
 * по-прежнему решают сами в [AllianceAi.tick]; здесь — ручные решения
 * того, кто является лидером альянса (обычно живой игрок).
 */
object AllianceApplications {

    private const val MAX_EVENTS = 80

    /** Заявка истекла: такая же граница, как в [AllianceAi.tick]. */
    fun isExpired(application: AllianceApplication, now: Long, rules: BalanceConfig.AllianceAiRules): Boolean =
        now - application.appliedAt >= rules.applicationExpireMs

    /** Сколько осталось до истечения заявки (мс, не меньше нуля). */
    fun remainingMs(application: AllianceApplication, now: Long, rules: BalanceConfig.AllianceAiRules): Long =
        (application.appliedAt + rules.applicationExpireMs - now).coerceAtLeast(0L)

    /** Может ли [playerId] решать по заявкам [alliance]. */
    fun canDecide(alliance: Alliance, playerId: String): Boolean =
        alliance.leaderId == playerId && alliance.contains(playerId)

    /** Есть ли место для ещё одного участника. */
    fun hasRoom(alliance: Alliance, rules: BalanceConfig.AllianceAiRules): Boolean =
        alliance.hasRoom(rules.maxMembers)

    /**
     * Принять заявку [applicationId] от имени [actorId].
     *
     * Проверки: актёр состоит в альянсе и является лидером, заявка есть и
     * не истекла, кандидат ещё не в составе, лимит `maxMembers` не превышен.
     */
    fun accept(
        state: GameState,
        actorId: String,
        applicationId: String,
        now: Long,
        rules: BalanceConfig.AllianceAiRules
    ): AllianceApplicationResult {
        val alliance = state.alliances.firstOrNull { it.contains(actorId) }
            ?: return AllianceApplicationResult.Refused(AllianceApplicationRefusal.NO_ALLIANCE)
        if (!canDecide(alliance, actorId)) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.NOT_LEADER)
        }
        val application = alliance.pendingApplications.firstOrNull { it.id == applicationId }
            ?: return AllianceApplicationResult.Refused(AllianceApplicationRefusal.NOT_FOUND)
        if (isExpired(application, now, rules)) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.EXPIRED)
        }
        if (alliance.contains(application.playerId)) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.ALREADY_MEMBER)
        }
        if (!com.voidalliances.core.model.AllianceRules.canJoinAlliance(application.playerId, application.faction)) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.PIRATES_FORBIDDEN)
        }
        if (!hasRoom(alliance, rules)) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.ALLIANCE_FULL)
        }
        val updated = alliance.copy(
            members = alliance.members + AllianceMember(
                playerId = application.playerId,
                nickname = application.nickname,
                faction = application.faction,
                role = AllianceRole.MEMBER,
                joinedAt = now,
                ai = application.ai
            ),
            pendingApplications = alliance.pendingApplications.filterNot { it.id == applicationId },
            resolvedApplicationIds = (alliance.resolvedApplicationIds + applicationId).toList().takeLast(64).toSet()
        )
        val event = EmpireEvent(
            id = "evt_leader_join_${application.id}",
            timestamp = now,
            kind = EmpireEventKind.ALLIANCE_MEMBER_JOINED,
            title = "АЛЬЯНС ${updated.tag}: +${application.nickname}",
            detail = "${application.faction.displayNameRu} · ${updated.members.size}/${rules.maxMembers}"
        )
        return AllianceApplicationResult.Done(
            state.copy(
                alliances = state.alliances.map { if (it.id == alliance.id) updated else it },
                empireEvents = (state.empireEvents + event).takeLast(MAX_EVENTS)
            )
        )
    }

    /** Отклонить заявку [applicationId]: она удаляется, состав не меняется. */
    fun reject(
        state: GameState,
        actorId: String,
        applicationId: String
    ): AllianceApplicationResult {
        val alliance = state.alliances.firstOrNull { it.contains(actorId) }
            ?: return AllianceApplicationResult.Refused(AllianceApplicationRefusal.NO_ALLIANCE)
        if (!canDecide(alliance, actorId)) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.NOT_LEADER)
        }
        if (alliance.pendingApplications.none { it.id == applicationId }) {
            return AllianceApplicationResult.Refused(AllianceApplicationRefusal.NOT_FOUND)
        }
        val updated = alliance.copy(
            pendingApplications = alliance.pendingApplications.filterNot { it.id == applicationId },
            resolvedApplicationIds = (alliance.resolvedApplicationIds + applicationId).toList().takeLast(64).toSet()
        )
        return AllianceApplicationResult.Done(
            state.copy(alliances = state.alliances.map { if (it.id == alliance.id) updated else it })
        )
    }
}
